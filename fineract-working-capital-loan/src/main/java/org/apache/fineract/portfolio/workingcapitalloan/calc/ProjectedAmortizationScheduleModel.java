/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.portfolio.workingcapitalloan.calc;

import com.google.gson.annotations.SerializedName;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.serialization.gson.JsonExclude;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;

/**
 * Projected Amortization Schedule model for Working Capital loans.
 *
 * <h3>Amortization type</h3>
 * <p>
 * Under {@code EIR} the balance accrues at the effective rate and each day earns that accrual as discount fee. Under
 * {@code FLAT} nothing accrues: every payment earns the same share of itself,
 * {@code discountFee / (netDisbursement + discountFee)}, so a fully paid loan has earned exactly its fee and a rate
 * change resizes the payments without moving the share. Everything else - the date grid, payment allocation, undo, rate
 * changes, restatement on a discount adjustment - is common to both; see {@link AmortizationWalk}.
 *
 * <h3>Lifecycle</h3>
 * <ol>
 * <li>{@link #generate} - create initial schedule (at loan creation)</li>
 * <li>{@link #regenerate} - recalculate with new amounts (at approval / disbursement)</li>
 * <li>{@link #applyPayment} - record payments by date; schedule rebuilds after each</li>
 * <li>{@link #applyRateChange} - record a mid-lifecycle rate change and rebuild</li>
 * <li>{@link #applyChargeback} - record principal charged back as a negative payment on its own date and rebuild</li>
 * <li>Discount fee adjustment - regenerate schedule with the new discount and re-apply actual payments only</li>
 * </ol>
 *
 * <h3>What this class holds</h3>
 * <p>
 * The six figures the loan was written with, the payments recorded against it, the rate changes it has seen, and the
 * date it has been calculated to. Nothing else. Every period of the schedule is derived from those by
 * {@link AmortizationWalk} and rebuilt whenever one of them moves, so there is exactly one account of how a schedule is
 * produced and no stored figure that can fall out of step with it.
 *
 * <h3>Expected against actual</h3>
 * <p>
 * Each day carries both what the schedule planned and what really happened. The two are not independent: every recorded
 * payment restates the projection that follows it from the balance the borrower actually owes, so a loan running behind
 * is projected forward from its real position rather than from instalments it never made. Days before the first payment
 * keep the plan they were written with, because nothing is known about them yet.
 * <p>
 * Where the term is not enough to clear what is left, the walk simply keeps going - same instalment, balance still
 * declining, fee still being earned - until the balance reaches zero. There is no separate run of catch-up periods,
 * because the schedule ends wherever the loan closes.
 */
@Getter
@Accessors(fluent = true)
@Slf4j
public final class ProjectedAmortizationScheduleModel {

    private static final String MODEL_VERSION = "11";

    /**
     * Cap on Total Days: beyond this the schedule materialises an unreasonable number of rows and the EIR is
     * meaningless.
     */
    public static final int MAX_CALCULABLE_TOTAL_DAYS = 100_000;

    /**
     * Cap on the calculated annual EIR, as a percentage: the largest value the {@code DECIMAL(19,6)} columns an annual
     * EIR is stored in can hold, at the six decimals it is rounded to. The rate is effective - the daily rate
     * compounded over the NPV day count - so this cap is about 7.29 % of the balance a day. A schedule whose payments
     * repay the balance in a handful of days earns its whole discount fee over that handful of days, and compounding
     * that daily return produces a rate of astronomical magnitude - 5.8E+55 % for a 100 balance against a 150 fee
     * repaid in five days - which no column could store, so such a schedule is rejected with the ordinary "not
     * calculable" error every entry point already handles, the feasibility pre-checks included. It caps the loan's EIR,
     * solved when the plan is written and when a rate change re-rates it, not the projection rate the schedule
     * re-solves after an off-plan payment; see {@link AmortizationParams#requireAnnualEirWithinCap}.
     */
    public static final BigDecimal MAX_CALCULABLE_ANNUAL_EIR = new BigDecimal("9999999999999.999999");

    @SerializedName(value = "discountFeeAmount", alternate = "originationFeeAmount")
    private final Money discountFeeAmount;
    private final Money netDisbursementAmount;
    private final Money totalPaymentVolume;
    private final BigDecimal periodPaymentRate;
    private final BigDecimal annualEir;
    private final BigDecimal paymentAmount;
    private final WorkingCapitalPaymentAmountCalculationStrategy paymentAmountCalculationStrategy;
    private final int npvDayCount;
    private final LocalDate expectedDisbursementDate;

    /** Both {@code null} on models persisted before the schedule followed the repayment frequency; those are daily. */
    @Getter(AccessLevel.NONE)
    private final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType;
    @Getter(AccessLevel.NONE)
    private final Integer repaymentEvery;

    /**
     * What every period but the last bills: {@code (TPV x periodPaymentRate x unitsPerPeriod) / unitsPerYear / 100}
     * under TPV, which is {@code (TPV x periodPaymentRate) / npvDayCount / 100} for a daily schedule.
     */
    private final Money expectedPaymentAmount;

    /**
     * Final-period payment: the remainder {@code (netDisbursementAmount + discountFeeAmount) - (originalPaymentNumber -
     * 1) x expectedPaymentAmount}. Equals {@link #expectedPaymentAmount} when the schedule divides evenly.
     */
    private final Money finalPaymentAmount;

    /** {@code roundUp((netDisbursementAmount + discountFeeAmount) / expectedPaymentAmount)} */
    @SerializedName(value = "originalPaymentNumber", alternate = "loanTerm")
    private final int originalPaymentNumber;

    /**
     * Periodic rate every balance and amortization is discounted by: {@link #calculatedAnnualEir()} spread back over
     * {@link #npvDayCount}. Models persisted before that field hold the solved IRR instead, left as it is.
     * <p>
     * Zero when the loan carries no discount fee, and when the annual rate rounds to zero. {@code null} for a FLAT
     * schedule, which solves no rate.
     */
    private final BigDecimal effectiveInterestRate;

    /**
     * The rate the loan was priced at and the source {@link #effectiveInterestRate} is derived from, compounded over
     * {@link #npvDayCount} rather than a calendar year, and held as a percentage like {@link #periodPaymentRate}.
     * <p>
     * Not restated by a payment rate change: the walk re-solves from the day a change takes effect, and the rate in
     * force on a date comes from the rate-change history. Matches the period payment rate beside it, likewise as
     * created.
     * <p>
     * Null on models written before it existed — read through {@link #calculatedAnnualEir()} — and on a FLAT schedule.
     */
    @Getter(AccessLevel.NONE)
    private final BigDecimal calculatedAnnualEir;

    /** {@code null} on models persisted before FLAT existed; every one of those is EIR. */
    @Getter(AccessLevel.NONE)
    private final WorkingCapitalAmortizationType amortizationType;

    @JsonExclude
    private final MathContext mc;

    @JsonExclude
    private final CurrencyData currency;

    @Getter(AccessLevel.NONE)
    @SerializedName(value = "actualPayments", alternate = "appliedPayments")
    private final List<ActualPayment> actualPayments;

    @Getter(AccessLevel.NONE)
    private final List<RateChange> rateChanges;

    @Getter(AccessLevel.NONE)
    private final List<PrincipalAdjustment> principalAdjustments;

    /**
     * Principal charged back, each on its own date: negative payments, kept apart from {@link #actualPayments} so the
     * row of a day can show the repayment and the chargeback side by side. {@code null} on models written before
     * chargebacks were kept.
     */
    @Getter(AccessLevel.NONE)
    private final List<Chargeback> chargebacks;

    /**
     * Derived, and deliberately not persisted. The payment list is a pure function of the fields above - the amounts,
     * the rate, the dates, the recorded payments, the rate changes, the principal adjustments, the chargebacks and
     * {@link #calculatedTillDate} - so storing it buys nothing and costs a great deal: a slow-amortizing product (10000
     * at 1% of a 10000 volume is a 35716-period schedule) serialized to 15MB, which COB then re-read and rewrote for
     * every loan on every business date it caught up through. Rebuilding on load is roughly fifteen times cheaper than
     * parsing the stored copy.
     */
    @JsonExclude
    @Getter(AccessLevel.NONE)
    @SerializedName(value = "projectedPayments", alternate = "payments")
    private List<ProjectedPayment> projectedPayments;

    /**
     * The day the rate currently in force was solved to close on. Produced by the walk alongside the payment list and
     * cached beside it, so it is only ever as fresh as that list is: a model read back from JSON has no term of its own
     * until it rebuilds, which is why every read of it goes through {@link #materializeDerivedPayments()}. That cannot
     * recurse - the rebuild clears the staleness flag before it walks anything.
     */
    @JsonExclude
    @Getter(AccessLevel.NONE)
    private int contractualTerm;

    /**
     * What each rate change was solved to on the day the walk reached it, keyed by its effective date. Derived with the
     * payment list and not persisted for the same reason.
     */
    @JsonExclude
    @Getter(AccessLevel.NONE)
    private Map<LocalDate, RateChangeSolve> rateChangeSolves;

    /**
     * Set whenever the list above is known to be out of date - on load, and whenever {@link #calculatedTillDate} moves
     * without a rebuild behind it: an elapsed-period acknowledgement, or the date a rate change reaches before it reads
     * the schedule back. The rebuild is deferred until something actually reads a period, because most callers want
     * only the stored scalars beside it (the rate, the payment amount) and a same-date acknowledgement changes nothing
     * at all. On a 35716-period schedule an eager rebuild costs a quarter of a second, so doing it for readers that
     * never look at a period is what made COB time out.
     */
    @JsonExclude
    @Getter(AccessLevel.NONE)
    private boolean derivedPaymentsStale;

    private LocalDate calculatedTillDate;

    private ProjectedAmortizationScheduleModel(final Money discountFeeAmount, final Money netDisbursementAmount,
            final Money totalPaymentVolume, final BigDecimal periodPaymentRate, final BigDecimal annualEir, final BigDecimal paymentAmount,
            final WorkingCapitalPaymentAmountCalculationStrategy paymentAmountCalculationStrategy, final int npvDayCount,
            final RepaymentFrequency frequency, final LocalDate expectedDisbursementDate, final Money expectedPaymentAmount,
            final Money finalPaymentAmount, final int originalPaymentNumber, final BigDecimal effectiveInterestRate,
            final BigDecimal calculatedAnnualEir, final WorkingCapitalAmortizationType amortizationType, final MathContext mc,
            final CurrencyData currency, final LocalDate currentBusinessDate) {
        this.amortizationType = amortizationType;
        this.discountFeeAmount = discountFeeAmount;
        this.netDisbursementAmount = netDisbursementAmount;
        this.totalPaymentVolume = totalPaymentVolume;
        this.periodPaymentRate = periodPaymentRate;
        this.annualEir = annualEir;
        this.paymentAmount = paymentAmount;
        this.paymentAmountCalculationStrategy = paymentAmountCalculationStrategy;
        this.npvDayCount = npvDayCount;
        this.repaymentFrequencyType = frequency.type();
        this.repaymentEvery = frequency.every();
        this.expectedDisbursementDate = expectedDisbursementDate;
        this.expectedPaymentAmount = expectedPaymentAmount;
        this.finalPaymentAmount = finalPaymentAmount;
        this.originalPaymentNumber = originalPaymentNumber;
        this.effectiveInterestRate = effectiveInterestRate;
        this.calculatedAnnualEir = calculatedAnnualEir;
        this.mc = mc;
        this.currency = currency;
        this.actualPayments = new ArrayList<>();
        this.rateChanges = new ArrayList<>();
        this.principalAdjustments = new ArrayList<>();
        this.chargebacks = new ArrayList<>();
        this.contractualTerm = originalPaymentNumber;
        this.calculatedTillDate = expectedDisbursementDate != null ? expectedDisbursementDate : currentBusinessDate;
        rebuildPayments();
    }

    /**
     * Creates a skeleton instance for Gson deserialization. Gson overwrites the final fields via reflection. The
     * payment list is not stored, so the instance is born stale and rebuilds it on the first read of a period - the
     * parser has nothing to remember.
     */
    public static ProjectedAmortizationScheduleModel forDeserialization(final MathContext mc, final CurrencyData currency) {
        return new ProjectedAmortizationScheduleModel(mc, currency);
    }

    private ProjectedAmortizationScheduleModel(final MathContext mc, final CurrencyData currency) {
        this.amortizationType = null;
        this.discountFeeAmount = null;
        this.netDisbursementAmount = null;
        this.totalPaymentVolume = null;
        this.periodPaymentRate = null;
        this.annualEir = null;
        this.paymentAmount = null;
        this.paymentAmountCalculationStrategy = null;
        this.npvDayCount = 0;
        this.repaymentFrequencyType = null;
        this.repaymentEvery = null;
        this.expectedDisbursementDate = null;
        this.expectedPaymentAmount = null;
        this.finalPaymentAmount = null;
        this.originalPaymentNumber = 0;
        this.effectiveInterestRate = null;
        this.calculatedAnnualEir = null;
        this.mc = mc;
        this.currency = currency;
        this.actualPayments = new ArrayList<>();
        this.rateChanges = new ArrayList<>();
        this.principalAdjustments = new ArrayList<>();
        this.chargebacks = new ArrayList<>();
        this.projectedPayments = List.of();
        this.contractualTerm = 0;
        this.rateChangeSolves = Map.of();
        // Nothing has been read off the JSON yet, and the list is never in it.
        this.derivedPaymentsStale = true;
        this.calculatedTillDate = null;
    }

    /** Marks the payment list as out of date. Re-armable: the schedule goes stale again every time a date moves. */
    private void invalidateDerivedPayments() {
        this.derivedPaymentsStale = true;
    }

    /** Rebuilds the payment list if anything has invalidated it. Every read of a period goes through here. */
    private void materializeDerivedPayments() {
        if (derivedPaymentsStale) {
            rebuildPayments();
        }
    }

    public List<ProjectedPayment> projectedPayments() {
        materializeDerivedPayments();
        return projectedPayments;
    }

    public WorkingCapitalAmortizationType amortizationType() {
        return amortizationType != null ? amortizationType : WorkingCapitalAmortizationType.EIR;
    }

    public boolean isFlat() {
        return amortizationType().isFlat();
    }

    private RepaymentFrequency frequency() {
        return RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery);
    }

    /** The unit this schedule's periods were dated in; a schedule stored without one was daily. */
    public WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType() {
        return frequency().type();
    }

    /** The number of {@link #repaymentFrequencyType()} units in one period; a schedule stored without one was daily. */
    public int repaymentEvery() {
        return frequency().every();
    }

    /**
     * The scheduled maturity is the date of the last real projected payment (a period with {@code paymentNo > 0}, i.e.
     * excluding the disbursement row). Returns {@code null} when the schedule has no real payments.
     */
    public LocalDate scheduledMaturityDate() {
        materializeDerivedPayments();
        if (projectedPayments == null) {
            return null;
        }
        return projectedPayments.stream().filter(payment -> payment.paymentNo() > 0).map(ProjectedPayment::date).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
    }

    public List<RateChange> rateChanges() {
        return rateChanges != null ? List.copyOf(rateChanges) : List.of();
    }

    public List<PrincipalAdjustment> principalAdjustments() {
        return principalAdjustments != null ? List.copyOf(principalAdjustments) : List.of();
    }

    /**
     * Records principal re-injected into the loan on {@code adjustmentDate} by an over-refunding credit balance refund,
     * and rebuilds the payment list.
     *
     * <p>
     * The adjustment is deliberately kept out of the amortization: it does not enter the EIR, the NPV, the expected
     * balance or the fee. It only raises {@code expectedPaymentAmount} of its own period, because the re-injected
     * principal is owned by the loan balance ({@code principalAdjustment} / {@code principalOutstanding}), while this
     * model stays the projection of the originally disbursed amount.
     *
     * <p>
     * The date is clamped into the amortization term the same way {@link #applyPayment} clamps a payment date. A credit
     * balance refund lands on an overpaid loan, so its date is often at or past maturity; without the clamp the
     * adjustment would match no period at all and silently vanish from the projection while the balance still owed it.
     * Unlike a payment it does not advance {@code calculatedTillDate}: that would move which days count as passed and
     * so change the NPV source, and the adjustment must leave the amortization alone.
     */
    public void applyPrincipalAdjustment(final LocalDate adjustmentDate, final BigDecimal amount) {
        Objects.requireNonNull(adjustmentDate, "adjustmentDate");
        Objects.requireNonNull(amount, "amount");
        principalAdjustments.add(new PrincipalAdjustment(calculateAllocationDate(adjustmentDate, currentFirstPeriodDayOffset()), //
                money(amount)));
        rebuildPayments();
    }

    /**
     * Removes a principal adjustment recorded by {@link #applyPrincipalAdjustment(LocalDate, BigDecimal)} and rebuilds
     * the payment list. The date is clamped the same way, so the same arguments find the same adjustment; when the
     * clamp has moved since (the first period offset changed), the latest adjustment of the same amount is taken.
     */
    public void undoPrincipalAdjustment(final LocalDate adjustmentDate, final BigDecimal amount) {
        Objects.requireNonNull(adjustmentDate, "adjustmentDate");
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() == 0) {
            return;
        }
        final LocalDate allocationDate = calculateAllocationDate(adjustmentDate, currentFirstPeriodDayOffset());
        final PrincipalAdjustment adjustment = principalAdjustments.stream()
                .filter(a -> a.date().equals(allocationDate) && a.amount().getAmount().compareTo(amount) == 0).findFirst()
                .or(() -> principalAdjustments.reversed().stream().filter(a -> a.amount().getAmount().compareTo(amount) == 0).findFirst())
                .orElseThrow(() -> new IllegalStateException(
                        "principal adjustment not found: date=" + adjustmentDate + " with amount=" + amount));
        principalAdjustments.remove(adjustment);
        rebuildPayments();
    }

    public List<Chargeback> chargebacks() {
        return chargebacks != null ? List.copyOf(chargebacks) : List.of();
    }

    /**
     * The chargebacks dated after the loan was paid off, in date order. Such a chargeback comes after the last row that
     * the schedule had, so the schedule continues again on its date. Empty rows fill the days between.
     *
     * <p>
     * When two chargebacks are on one row, only the first one is after the maturity date. The second one comes when
     * principal is already owed again.
     */
    public List<ChargebackAfterMaturity> chargebacksAfterMaturity() {
        final Map<LocalDate, LocalDate> firstChargebackByRow = chargebacks().stream()
                .collect(Collectors.toMap(Chargeback::date, Chargeback::effectiveDate, (a, b) -> a.isBefore(b) ? a : b));
        if (firstChargebackByRow.isEmpty()) {
            return List.of();
        }
        final List<ChargebackAfterMaturity> result = new ArrayList<>();
        LocalDate paidOffOn = null;
        for (final ProjectedPayment row : projectedPayments()) {
            final LocalDate chargebackDate = row.paymentNo() > 0 ? firstChargebackByRow.get(row.date()) : null;
            if (paidOffOn != null && chargebackDate != null) {
                result.add(new ChargebackAfterMaturity(chargebackDate, paidOffOn));
            }
            final boolean paidOff = row.actualBalance() != null && row.actualBalance().getAmount().signum() <= 0;
            if (!paidOff) {
                paidOffOn = null;
            } else if (paidOffOn == null) {
                paidOffOn = row.date();
            }
        }
        return List.copyOf(result);
    }

    /**
     * Records principal charged back on {@code chargebackDate} as a negative payment on that date, and rebuilds.
     *
     * <p>
     * Nothing before the date changes: the charged-back repayment stays where it was, and the rows before the date keep
     * what they show. On the date itself the money collected goes down by {@code amount} and the actual balance goes up
     * by it; the fee is read off the plan after the day's payments and again after its chargebacks, and the difference
     * is the chargeback amortization of the day. The expected payment of the day goes up by {@code amount}, so a
     * borrower who pays it on the day is back on the plan.
     *
     * <p>
     * Only the principal portion of a chargeback belongs here, less any principal the overpayment paid back at once.
     * The date is placed the way {@link #applyPayment} places a payment date, and it moves {@code calculatedTillDate}
     * forward the same way.
     */
    public void applyChargeback(final LocalDate chargebackDate, final BigDecimal amount) {
        Objects.requireNonNull(chargebackDate, "chargebackDate");
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            return;
        }
        updateCalculatedTillDate(chargebackDate);
        final LocalDate allocationDate = calculateAllocationDate(chargebackDate, currentFirstPeriodDayOffset());
        chargebacks.add(new Chargeback(allocationDate, money(amount), chargebackDate));
        rebuildPayments();
    }

    /**
     * Removes a chargeback recorded by {@link #applyChargeback(LocalDate, BigDecimal)} and rebuilds. Matches on the day
     * the chargeback was posted and its amount.
     */
    public void undoChargeback(final LocalDate chargebackDate, final BigDecimal amount) {
        Objects.requireNonNull(chargebackDate, "chargebackDate");
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            return;
        }
        final Chargeback chargeback = chargebacks.stream()
                .filter(c -> chargebackDate.equals(c.chargebackDate()) && c.amount().getAmount().compareTo(amount) == 0).findFirst()
                .orElseThrow(() -> new IllegalStateException("chargeback not found: date=" + chargebackDate + " with amount=" + amount));
        chargebacks.remove(chargeback);
        rebuildPayments();
    }

    /** Snapshot of the chargebacks already applied; restated together with {@link #snapshotActualPayments()}. */
    public List<Chargeback> snapshotChargebacks() {
        return chargebacks();
    }

    /** Snapshot of repayments already applied; used when restating the schedule after a discount fee adjustment. */
    public List<ActualPayment> snapshotActualPayments() {
        return List.copyOf(actualPayments);
    }

    /**
     * Snapshot of the principal adjustments already applied; used alongside {@link #snapshotActualPayments()} when
     * restating the schedule after a discount fee adjustment, so an over-refund CBR's adjustment survives the restate.
     */
    public List<PrincipalAdjustment> snapshotPrincipalAdjustments() {
        return List.copyOf(principalAdjustments);
    }

    /**
     * Sum of {@code actualAmortizationAmount} and {@code chargebackAmortizationAmount} across all applied payment
     * periods (paymentNo &gt; 0).
     */
    public BigDecimal totalActualAmortization() {
        materializeDerivedPayments();
        if (projectedPayments == null) {
            return BigDecimal.ZERO;
        }
        return projectedPayments.stream().filter(p -> p.paymentNo() > 0).map(ProjectedAmortizationScheduleModel::netActualAmortization)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** What a period really earned: its payment amortization plus its (negative) chargeback amortization. */
    private static BigDecimal netActualAmortization(final ProjectedPayment payment) {
        BigDecimal amortization = BigDecimal.ZERO;
        if (payment.actualAmortizationAmount() != null) {
            amortization = amortization.add(payment.actualAmortizationAmount().getAmount());
        }
        if (payment.chargebackAmortizationAmount() != null) {
            amortization = amortization.add(payment.chargebackAmortizationAmount().getAmount());
        }
        return amortization;
    }

    /**
     * The amortization earned by the payments dated on or before {@code asOfDate}, measured against
     * {@code asOfDiscount}.
     */
    public BigDecimal totalActualAmortizationAsOf(final BigDecimal asOfDiscount, final LocalDate asOfDate) {
        Objects.requireNonNull(asOfDate, "asOfDate");
        Objects.requireNonNull(discountFeeAmount, "discountFeeAmount");
        // The ordinary case, and the cheap one: the discount that was in force on asOfDate is the one the live schedule
        // was built with, so its rows already carry the right figures. A row's actual amortization is a function of the
        // payments up to its own day, so the as-of answer is simply the rows up to that day - no rebuild needed. This
        // is the path every COB day takes.
        // A payment made before the instalment it is allocated to falls due earns its fee on the day it is made, so a
        // day
        // between the two needs the rebuild as well: the row date alone would leave that fee out until the due date.
        final boolean paidAheadOfItsInstalment = actualPayments.stream()
                .anyMatch(payment -> !payment.effectiveDate().isAfter(asOfDate) && payment.date().isAfter(asOfDate))
                || chargebacks().stream()
                        .anyMatch(chargeback -> !chargeback.effectiveDate().isAfter(asOfDate) && chargeback.date().isAfter(asOfDate));
        if ((asOfDiscount == null || asOfDiscount.compareTo(discountFeeAmount.getAmount()) == 0) && !paidAheadOfItsInstalment) {
            return totalActualAmortizationUpTo(asOfDate);
        }
        // Otherwise the discounts differ, which means an adjustment landed after asOfDate. The model keeps only one
        // discount, the
        // latest, and restates the whole schedule whenever it changes - so every row now reports what it would have
        // earned under the new discount, including the rows dated before the adjustment. Those rows are answering the
        // wrong question, and filtering cannot fix it: it drops rows, it never restates the ones it keeps. The schedule
        // has to be rebuilt at the discount that was actually in force on the day.
        return asOfModel(asOfDiscount != null ? asOfDiscount : discountFeeAmount.getAmount(), asOfDate).totalActualAmortization();
    }

    /**
     * Sum of {@code actualAmortizationAmount} and {@code chargebackAmortizationAmount} across the applied payment
     * periods dated on or before {@code asOfDate}.
     */
    private BigDecimal totalActualAmortizationUpTo(final LocalDate asOfDate) {
        materializeDerivedPayments();
        if (projectedPayments == null) {
            return BigDecimal.ZERO;
        }
        return projectedPayments.stream().filter(p -> p.paymentNo() > 0 && !p.date().isAfter(asOfDate))
                .map(ProjectedAmortizationScheduleModel::netActualAmortization).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * The model as it stood at the end of {@code asOfDate}: the discount in force then, and only the payments, rate
     * changes, principal adjustments and chargebacks dated on or before it. {@code calculatedTillDate} is pinned to
     * that day too, so the days after it are not billed as elapsed.
     */
    private ProjectedAmortizationScheduleModel asOfModel(final BigDecimal asOfDiscount, final LocalDate asOfDate) {
        final LocalDate reachedDate = calculatedTillDate != null && calculatedTillDate.isBefore(asOfDate) ? calculatedTillDate : asOfDate;
        // Rebuilt through whichever generator the live schedule was built with: an annual EIR or payment amount model
        // carries no total payment volume or period payment rate to regenerate from.
        final ProjectedAmortizationScheduleModel asOfModel = rebuildThroughSameStrategy(asOfDiscount, netDisbursementAmount.getAmount(),
                expectedDisbursementDate, reachedDate);
        // Rate changes first: a payment is walked at the rate in force on its day, so the rates have to be in place
        // before any payment is applied. periodPaymentRate is the rate the schedule was generated at and nothing moves
        // it - the changes live only in this list - so a copy that skipped them would amortize a re-rated loan at its
        // original rate.
        if (rateChanges != null) {
            for (final RateChange rateChange : rateChanges) {
                if (!rateChange.effectiveDate().isAfter(reachedDate)) {
                    asOfModel.rateChanges.add(rateChange);
                }
            }
        }
        if (principalAdjustments != null) {
            for (final PrincipalAdjustment adjustment : principalAdjustments) {
                if (!adjustment.date().isAfter(reachedDate)) {
                    asOfModel.principalAdjustments.add(adjustment);
                }
            }
        }
        // Added straight to the list, the way regenerate does: these dates were already resolved to their allocation
        // day when they were first applied, and applyPayment would rebuild the whole schedule once per payment.
        for (final ActualPayment payment : actualPayments) {
            if (!payment.effectiveDate().isAfter(reachedDate)) {
                asOfModel.actualPayments.add(payment);
            }
        }
        for (final Chargeback chargeback : chargebacks()) {
            if (!chargeback.effectiveDate().isAfter(reachedDate)) {
                asOfModel.chargebacks.add(chargeback);
            }
        }
        asOfModel.updateCalculatedTillDate(reachedDate);
        asOfModel.rebuildPayments();
        return asOfModel;
    }

    /**
     * How many days the schedule is measured over: the term the rate in force was solved to close on, or the number of
     * days that have already gone by if the borrower has fallen past it.
     *
     * <p>
     * A working capital loan does not stop having a schedule because its original last day went by unpaid. The debt is
     * still there and still being billed, so the days keep coming: a borrower who pays nothing for two years has two
     * years of missed instalments behind them and the same remaining days ahead, pushed out day by day. Bounding this
     * at the contractual term instead froze it one term past maturity, and everything measured from it - what a payment
     * can be dated, where a rate change may take effect - froze with it.
     */
    private int scheduleTerm() {
        // Today's day counts: it is due now, so it must have a row for a payment or a rate change dated today to land
        // on. Only the days before it have elapsed.
        return Math.max(effectiveTotalTerm(), elapsedPeriodCount() + 1);
    }

    /** Periods whose date has already gone by, counted from the dates alone so it cannot depend on the schedule. */
    private int elapsedPeriodCount() {
        if (calculatedTillDate == null) {
            return 0;
        }
        final long elapsed = frequency().periodsUntil(expectedDisbursementDate, calculatedTillDate) - currentFirstPeriodDayOffset();
        return (int) Math.clamp(elapsed, 0L, MAX_CALCULABLE_TOTAL_DAYS);
    }

    /**
     * The base schedule's annual rate, as the field of the same name holds it. Models predating that field compound
     * their stored periodic rate rather than re-solving, so they keep reporting the rate they were built on.
     *
     * <p>
     * Compounding needs a day count to compound over, and no schedule this module writes lacks one - but this is read
     * to fill in a loan details response, so a model that somehow reached that state reports no rate rather than
     * failing the whole read.
     *
     * @return null when neither rate is stored, and when only the periodic rate is stored but {@link #npvDayCount} is
     *         not positive
     */
    public BigDecimal calculatedAnnualEir() {
        if (calculatedAnnualEir != null) {
            return calculatedAnnualEir;
        }
        if (effectiveInterestRate == null || npvDayCount <= 0) {
            return null;
        }
        return AmortizationParams.calculatedAnnualEir(effectiveInterestRate, npvDayCount, frequency(), mc);
    }

    /**
     * The day the rate currently in force was solved to close on - what the schedule would run to if the borrower paid
     * exactly to plan from here. Equals {@link #originalPaymentNumber} until a rate change moves it.
     */
    public int effectiveTotalTerm() {
        if (rateChanges == null || rateChanges.isEmpty()) {
            return originalPaymentNumber;
        }
        materializeDerivedPayments();
        return contractualTerm > 0 ? contractualTerm : originalPaymentNumber;
    }

    /**
     * Feasibility pre-check reusing {@link #generate}'s exact formulas, without building the schedule. Null mandatory
     * inputs are treated as calculable so the caller's mandatory-field validation reports them instead. A FLAT schedule
     * solves no rate, so it is subject to the structural checks only; an EIR schedule must also admit an IRR.
     */
    public static boolean isScheduleCalculable(final WorkingCapitalAmortizationType amortizationType, final BigDecimal discountFeeAmount,
            final BigDecimal netDisbursementAmount, final BigDecimal totalPaymentVolume, final BigDecimal periodPaymentRate,
            final int npvDayCount, final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final MonetaryCurrency currency, final MathContext mc) {
        if (discountFeeAmount == null || netDisbursementAmount == null || totalPaymentVolume == null || periodPaymentRate == null) {
            return true;
        }
        // Normalised to the currency exactly as generate() stores them, so this pre-check and the schedule it approves
        // size the term from the same amounts.
        final BigDecimal net = Money.of(currency, netDisbursementAmount, mc).getAmount();
        final BigDecimal fee = Money.of(currency, discountFeeAmount, mc).getAmount();
        final BigDecimal volume = Money.of(currency, totalPaymentVolume, mc).getAmount();
        if (net.signum() <= 0 || npvDayCount <= 0) {
            return false;
        }
        try {
            AmortizationParams.requireAnnualEirWithinCap(AmortizationParams.solve(amortizationType, net, fee, volume, periodPaymentRate,
                    npvDayCount, RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery), currency.getDigitsAfterDecimal(), mc));
        } catch (final ArithmeticException | IllegalArgumentException | IllegalStateException e) {
            return false;
        }
        return true;
    }

    public static ProjectedAmortizationScheduleModel generate(final WorkingCapitalAmortizationType amortizationType,
            final BigDecimal discountFeeAmount, final BigDecimal netDisbursementAmount, final BigDecimal totalPaymentVolume,
            final BigDecimal periodPaymentRate, final int npvDayCount, final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType,
            final Integer repaymentEvery, final LocalDate expectedDisbursementDate, final MathContext mc, final CurrencyData currency,
            final LocalDate currentDate) {

        Objects.requireNonNull(discountFeeAmount, "discountFeeAmount");
        Objects.requireNonNull(netDisbursementAmount, "netDisbursementAmount");
        Objects.requireNonNull(totalPaymentVolume, "totalPaymentVolume");
        Objects.requireNonNull(periodPaymentRate, "periodPaymentRate");
        Objects.requireNonNull(expectedDisbursementDate, "expectedDisbursementDate");
        Objects.requireNonNull(currency, "currency");
        // Normalised to the currency before anything is derived from them. The model stores these as Money, so a
        // sub-cent input would otherwise size the term and the closing payment from amounts the schedule never carries
        // - a 9000.004 / 1000.004 loan would run to 201 days while its stored 9000.00 / 1000.00 closes on the 200th -
        // and a sub-cent disbursement would pass a raw sign check only to be stored as zero (under FLAT, a ratio of
        // one). The same goes for the payment volume, which regenerate() reads back from the stored Money.
        final Money net = Money.of(currency, netDisbursementAmount, mc);
        final Money fee = Money.of(currency, discountFeeAmount, mc);
        final Money volume = Money.of(currency, totalPaymentVolume, mc);
        if (!net.isGreaterThanZero()) {
            throw new IllegalArgumentException("netDisbursementAmount must be positive in the loan currency");
        }
        if (npvDayCount <= 0) {
            throw new IllegalArgumentException("npvDayCount must be positive");
        }

        final RepaymentFrequency frequency = RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery);
        final WorkingCapitalAmortizationType type = amortizationType != null ? amortizationType : WorkingCapitalAmortizationType.EIR;
        final AmortizationParams.Solved solved = AmortizationParams
                .requireAnnualEirWithinCap(AmortizationParams.solve(type, net.getAmount(), fee.getAmount(), volume.getAmount(),
                        periodPaymentRate, npvDayCount, frequency, currency.getDecimalPlaces(), mc));

        return new ProjectedAmortizationScheduleModel(fee, net, volume, periodPaymentRate, null, null,
                WorkingCapitalPaymentAmountCalculationStrategy.TPV, npvDayCount, frequency, expectedDisbursementDate,
                Money.of(currency, solved.periodPayment(), mc), Money.of(currency, solved.closingPayment(), mc), solved.term(),
                solved.eir(), solved.calculatedAnnualEir(), type, mc, currency, currentDate);
    }

    /**
     * Creates a schedule from net disbursement, discount fee, annual EIR (percentage) and NPV day count. The period
     * payment is found by binary search so that the discounted cash-flow NPV equals the net disbursement; term, closing
     * and IRR then follow the same path as TPV for that payment, so the walk matches an equivalent period-payment-rate
     * schedule.
     */
    public static ProjectedAmortizationScheduleModel generateFromAnnualEir(final WorkingCapitalAmortizationType amortizationType,
            final BigDecimal discountFeeAmount, final BigDecimal netDisbursementAmount, final BigDecimal annualEirPercent,
            final int npvDayCount, final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final LocalDate expectedDisbursementDate, final MathContext mc, final CurrencyData currency, final LocalDate currentDate) {

        Objects.requireNonNull(discountFeeAmount, "discountFeeAmount");
        Objects.requireNonNull(netDisbursementAmount, "netDisbursementAmount");
        Objects.requireNonNull(annualEirPercent, "annualEir");
        Objects.requireNonNull(expectedDisbursementDate, "expectedDisbursementDate");
        Objects.requireNonNull(currency, "currency");
        final Money net = Money.of(currency, netDisbursementAmount, mc);
        final Money fee = Money.of(currency, discountFeeAmount, mc);
        if (!fee.isGreaterThanZero()) {
            throw new IllegalArgumentException("discountFeeAmount must be positive for annual EIR strategy in the loan currency");
        }
        if (!net.isGreaterThanZero()) {
            throw new IllegalArgumentException("netDisbursementAmount must be positive in the loan currency");
        }
        if (npvDayCount <= 0) {
            throw new IllegalArgumentException("npvDayCount must be positive");
        }

        final RepaymentFrequency frequency = RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery);
        final WorkingCapitalAmortizationType type = amortizationType != null ? amortizationType : WorkingCapitalAmortizationType.EIR;
        final AmortizationParams.Solved solved = AmortizationParams.requireAnnualEirWithinCap(AmortizationParams.solveFromAnnualEir(type,
                net.getAmount(), fee.getAmount(), annualEirPercent, npvDayCount, frequency, currency.getDecimalPlaces(), mc));

        return new ProjectedAmortizationScheduleModel(fee, net, null, null, annualEirPercent, null,
                WorkingCapitalPaymentAmountCalculationStrategy.ANNUAL_EIR, npvDayCount, frequency, expectedDisbursementDate,
                Money.of(currency, solved.periodPayment(), mc), Money.of(currency, solved.closingPayment(), mc), solved.term(),
                solved.eir(), solved.calculatedAnnualEir(), type, mc, currency, currentDate);
    }

    /**
     * Feasibility pre-check reusing {@link #generateFromAnnualEir}'s formulas, without building the schedule. Callers
     * must supply non-null inputs; missing mandatory fields are validated elsewhere before this is invoked.
     */
    public static boolean isAnnualEirCalculable(final WorkingCapitalAmortizationType amortizationType, final BigDecimal discountFeeAmount,
            final BigDecimal netDisbursementAmount, final BigDecimal annualEirPercent, final int npvDayCount,
            final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final MonetaryCurrency currency, final MathContext mc) {
        Objects.requireNonNull(discountFeeAmount, "discountFeeAmount");
        Objects.requireNonNull(netDisbursementAmount, "netDisbursementAmount");
        Objects.requireNonNull(annualEirPercent, "annualEir");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(mc, "mc");
        final BigDecimal net = Money.of(currency, netDisbursementAmount, mc).getAmount();
        final BigDecimal fee = Money.of(currency, discountFeeAmount, mc).getAmount();
        if (fee.signum() <= 0 || net.signum() <= 0 || npvDayCount <= 0 || annualEirPercent.signum() <= 0) {
            return false;
        }
        try {
            final WorkingCapitalAmortizationType type = amortizationType != null ? amortizationType : WorkingCapitalAmortizationType.EIR;
            AmortizationParams.requireAnnualEirWithinCap(AmortizationParams.solveFromAnnualEir(type, net, fee, annualEirPercent,
                    npvDayCount, RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery), currency.getDigitsAfterDecimal(), mc));
        } catch (final ArithmeticException | IllegalArgumentException | IllegalStateException e) {
            return false;
        }
        return true;
    }

    /** {@code paymentAmount} is what every period bills, whatever the period's length. */
    public static ProjectedAmortizationScheduleModel generateFromPaymentAmount(final WorkingCapitalAmortizationType amortizationType,
            final BigDecimal discountFeeAmount, final BigDecimal netDisbursementAmount, final BigDecimal paymentAmount,
            final int npvDayCount, final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final LocalDate expectedDisbursementDate, final MathContext mc, final CurrencyData currency, final LocalDate currentDate) {

        Objects.requireNonNull(discountFeeAmount, "discountFeeAmount");
        Objects.requireNonNull(netDisbursementAmount, "netDisbursementAmount");
        Objects.requireNonNull(paymentAmount, "paymentAmount");
        Objects.requireNonNull(expectedDisbursementDate, "expectedDisbursementDate");
        Objects.requireNonNull(currency, "currency");
        final Money net = Money.of(currency, netDisbursementAmount, mc);
        final Money fee = Money.of(currency, discountFeeAmount, mc);
        if (!fee.isGreaterThanZero()) {
            throw new IllegalArgumentException("discountFeeAmount must be positive for payment amount strategy in the loan currency");
        }
        if (!net.isGreaterThanZero()) {
            throw new IllegalArgumentException("netDisbursementAmount must be positive in the loan currency");
        }
        if (npvDayCount <= 0) {
            throw new IllegalArgumentException("npvDayCount must be positive");
        }

        final RepaymentFrequency frequency = RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery);
        final WorkingCapitalAmortizationType type = amortizationType != null ? amortizationType : WorkingCapitalAmortizationType.EIR;
        final AmortizationParams.Solved solved = AmortizationParams.requireAnnualEirWithinCap(AmortizationParams.solveFromKnownPayment(type,
                net.getAmount(), fee.getAmount(), paymentAmount, mc, npvDayCount, frequency, currency.getDecimalPlaces()));

        return new ProjectedAmortizationScheduleModel(fee, net, null, null, null, paymentAmount,
                WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, npvDayCount, frequency, expectedDisbursementDate,
                Money.of(currency, solved.periodPayment(), mc), Money.of(currency, solved.closingPayment(), mc), solved.term(),
                solved.eir(), solved.calculatedAnnualEir(), type, mc, currency, currentDate);
    }

    public static boolean isPaymentAmountCalculable(final WorkingCapitalAmortizationType amortizationType,
            final BigDecimal discountFeeAmount, final BigDecimal netDisbursementAmount, final BigDecimal paymentAmount,
            final int npvDayCount, final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final MonetaryCurrency currency, final MathContext mc) {
        Objects.requireNonNull(discountFeeAmount, "discountFeeAmount");
        Objects.requireNonNull(netDisbursementAmount, "netDisbursementAmount");
        Objects.requireNonNull(paymentAmount, "paymentAmount");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(mc, "mc");
        final BigDecimal net = Money.of(currency, netDisbursementAmount, mc).getAmount();
        final BigDecimal fee = Money.of(currency, discountFeeAmount, mc).getAmount();
        if (fee.signum() <= 0 || net.signum() <= 0 || npvDayCount <= 0 || paymentAmount.signum() <= 0) {
            return false;
        }
        try {
            final WorkingCapitalAmortizationType type = amortizationType != null ? amortizationType : WorkingCapitalAmortizationType.EIR;
            AmortizationParams.requireAnnualEirWithinCap(AmortizationParams.solveFromKnownPayment(type, net, fee, paymentAmount, mc,
                    npvDayCount, RepaymentFrequency.of(repaymentFrequencyType, repaymentEvery), currency.getDigitsAfterDecimal()));
        } catch (final ArithmeticException | IllegalArgumentException | IllegalStateException e) {
            return false;
        }
        return true;
    }

    /** First-period offset: 0 when a disbursement-date repayment shifts the grid onto the disbursement date, else 1. */
    private int currentFirstPeriodDayOffset() {
        return hasDisbursementDatePayment() ? 0 : 1;
    }

    private boolean hasDisbursementDatePayment() {
        return actualPayments.stream()
                .anyMatch(payment -> payment.date().equals(expectedDisbursementDate) && payment.amount().isGreaterThanZero());
    }

    /** Date of payment period {@code periodNo} (1-based) for the given first-period day offset. */
    private LocalDate dateOfPeriod(final int periodNo, final int firstPeriodDayOffset) {
        return frequency().dueDate(expectedDisbursementDate, (long) periodNo - 1 + firstPeriodDayOffset);
    }

    private LocalDate calculateAllocationDate(final LocalDate paymentDate, final int firstPeriodDayOffset) {
        final LocalDate firstInstallmentDate = dateOfPeriod(1, firstPeriodDayOffset);
        final LocalDate lastInstallmentDate = dateOfPeriod(scheduleTerm(), firstPeriodDayOffset);
        if (paymentDate.isBefore(firstInstallmentDate) || paymentDate.equals(expectedDisbursementDate)) {
            return firstInstallmentDate;
        }
        if (paymentDate.isAfter(lastInstallmentDate)) {
            return lastInstallmentDate;
        }
        // A date between two due dates belongs to the period falling due next.
        return dateOfPeriod(resolvePaymentIndex(paymentDate, firstPeriodDayOffset) + 1, firstPeriodDayOffset);
    }

    /** A payment carrying no principal leaves the schedule untouched, as the rebuild from history skips it too. */
    public void applyPayment(final LocalDate paymentDate, final BigDecimal amount) {
        Objects.requireNonNull(paymentDate, "paymentDate");
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            return;
        }
        updateCalculatedTillDate(paymentDate);
        // Offset includes the payment being added now, so the range check matches the subsequent rebuild.
        final int firstPeriodDayOffset = hasDisbursementDatePayment() || paymentDate.equals(expectedDisbursementDate) ? 0 : 1;
        final LocalDate allocationDate = calculateAllocationDate(paymentDate, firstPeriodDayOffset);
        final int index = resolvePaymentIndex(allocationDate, firstPeriodDayOffset);
        if (index < 0 || index >= scheduleTerm()) {
            throw new IllegalArgumentException("paymentDate " + paymentDate + " is outside the valid range ["
                    + dateOfPeriod(1, firstPeriodDayOffset) + " .. " + dateOfPeriod(scheduleTerm(), firstPeriodDayOffset) + "]");
        }
        actualPayments.add(new ActualPayment(allocationDate, money(amount), paymentDate));
        rebuildPayments();
    }

    /**
     * Matches on the day the payment was made, since several payments can share the instalment they are allocated to.
     * Payments stored before that day was kept are matched on their instalment instead.
     */
    public void undoPayment(final LocalDate paymentDate, final BigDecimal amount) {
        Objects.requireNonNull(paymentDate, "paymentDate");
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            return;
        }
        final Optional<ActualPayment> paidThatDay = actualPayments.stream()
                .filter(p -> paymentDate.equals(p.paymentDate()) && p.amount().getAmount().compareTo(amount) == 0).findFirst();
        final ActualPayment payment = paidThatDay.or(() -> findLegacyPayment(paymentDate, amount))
                .orElseThrow(() -> new IllegalStateException("payment not found: date=" + paymentDate + " with amount=" + amount));
        actualPayments.remove(payment);
        rebuildPayments();
    }

    private Optional<ActualPayment> findLegacyPayment(final LocalDate paymentDate, final BigDecimal amount) {
        final int firstPeriodDayOffset = hasDisbursementDatePayment() || paymentDate.equals(expectedDisbursementDate) ? 0 : 1;
        final LocalDate allocationDate = calculateAllocationDate(paymentDate, firstPeriodDayOffset);
        return actualPayments.stream()
                .filter(p -> p.paymentDate() == null && p.date().equals(allocationDate) && p.amount().getAmount().compareTo(amount) == 0)
                .findFirst();
    }

    /**
     * Records that time has moved on to {@code businessDate}, so every instalment date it has passed with no payment
     * against it reports a nil payment rather than nothing at all.
     *
     * <p>
     * This fills the actual columns and stops there. It does not re-base the projection: a zeroed date is not a
     * transaction, it only says nothing has come in for that day yet, and the plan is restated when money actually
     * lands. A loan that has never paid therefore keeps the schedule it was written with, with the actual balance
     * standing at the full amount beside it.
     *
     * <p>
     * Payments and rate changes already carry the date forward on their own; this is what covers the loan where nothing
     * happens at all. The date only ever moves forward, so a call that would take it backwards - a COB re-run, a loan
     * whose last action is already later than today - leaves the schedule untouched.
     *
     * @return {@code true} when the schedule was rebuilt
     */
    public boolean acknowledgeElapsedPeriods(final LocalDate businessDate) {
        Objects.requireNonNull(businessDate, "businessDate");
        if (calculatedTillDate != null && !businessDate.isAfter(calculatedTillDate)) {
            return false;
        }
        updateCalculatedTillDate(businessDate);
        // Invalidated rather than rebuilt: COB acknowledges one loan-day at a time, and only the caller that goes on to
        // read a period needs the schedule materialised.
        invalidateDerivedPayments();
        return true;
    }

    private void updateCalculatedTillDate(final LocalDate actionDate) {
        if (calculatedTillDate == null || actionDate.isAfter(calculatedTillDate)) {
            this.calculatedTillDate = actionDate;
        }
    }

    /** Creates a new model with updated parameters, preserving applied payments. */
    public ProjectedAmortizationScheduleModel regenerate(final BigDecimal newDiscountAmount, final BigDecimal newNetAmount,
            final LocalDate newStartDate, final LocalDate currentDate) {
        final ProjectedAmortizationScheduleModel newModel = rebuildThroughSameStrategy(newDiscountAmount, newNetAmount, newStartDate,
                currentDate);
        newModel.actualPayments.addAll(actualPayments);
        newModel.copyPrincipalAdjustmentsFrom(this);
        newModel.chargebacks.addAll(chargebacks());
        newModel.rebuildPayments();
        return newModel;
    }

    private ProjectedAmortizationScheduleModel rebuildThroughSameStrategy(final BigDecimal discountAmount, final BigDecimal netAmount,
            final LocalDate startDate, final LocalDate currentDate) {
        return switch (strategy()) {
            case PAYMENT_AMOUNT -> generateFromPaymentAmount(amortizationType(), discountAmount, netAmount, paymentAmount, npvDayCount,
                    frequency().type(), frequency().every(), startDate, mc, currency, currentDate);
            case ANNUAL_EIR -> generateFromAnnualEir(amortizationType(), discountAmount, netAmount, annualEir, npvDayCount,
                    frequency().type(), frequency().every(), startDate, mc, currency, currentDate);
            case TPV -> generate(amortizationType(), discountAmount, netAmount, totalPaymentVolume.getAmount(), periodPaymentRate,
                    npvDayCount, frequency().type(), frequency().every(), startDate, mc, currency, currentDate);
        };
    }

    /**
     * The strategy this model was built under. JSON that does not carry it records the strategy only through which
     * input it holds; every input is inferred, not just the ones old JSON can have, because stored JSON is read without
     * a version check and a model misread as TPV would fail on the total payment volume it does not have.
     */
    public WorkingCapitalPaymentAmountCalculationStrategy strategy() {
        if (paymentAmountCalculationStrategy != null) {
            return paymentAmountCalculationStrategy;
        }
        if (paymentAmount != null) {
            return WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT;
        }
        if (annualEir != null) {
            return WorkingCapitalPaymentAmountCalculationStrategy.ANNUAL_EIR;
        }
        return WorkingCapitalPaymentAmountCalculationStrategy.TPV;
    }

    private void copyPrincipalAdjustmentsFrom(final ProjectedAmortizationScheduleModel source) {
        if (source.principalAdjustments != null) {
            this.principalAdjustments.addAll(source.principalAdjustments);
        }
    }

    /**
     * Null unless a change was recorded on exactly that day: a change never replayed into this model must get nothing
     * rather than a neighbouring change's numbers.
     */
    public RateChangeSolve rateChangeSolveOn(final LocalDate effectiveDate) {
        Objects.requireNonNull(effectiveDate, "effectiveDate");
        materializeDerivedPayments();
        return rateChangeSolves.get(effectiveDate);
    }

    /**
     * Records a rate change taking effect on {@code rateChangeDate} and rebuilds.
     *
     * <p>
     * Only the date and the new rate are kept. What the change has to re-price - the balance still outstanding and the
     * fee not yet earned against it - is whatever the walk is carrying when it reaches that day, so the two can never
     * disagree about how much of the loan the days before the change already accounted for. It was exactly that
     * disagreement, between a balance measured one way and a deduction measured another, that let a schedule bill the
     * loan twice.
     *
     * <p>
     * Changes must arrive in ascending effective-date order, and a caller that breaks that is rejected rather than
     * quietly given a wrong schedule. This method can only append: it has no way to insert a change ahead of ones
     * already recorded, because each change is sized against the balance and unearned fee reached on its own day and a
     * change slotted in earlier moves both for every change after it. A backdated change is therefore applied by
     * replaying the whole history in effective-date order onto a fresh model - which is what
     * {@code regenerateAmortizationScheduleOnRateChange} does - not by calling this with an earlier date.
     *
     * <p>
     * A change already recorded on this exact date is replaced, so booking twice on one day overwrites rather than
     * leaving the day with two rates.
     *
     * @param newPeriodPaymentRate
     *            the new period payment rate as a <strong>percentage</strong>
     * @param rateChangeDate
     *            the date the new rate takes effect (must not precede disbursement, and must not precede a change
     *            already recorded); may be in the future
     * @param currentDate
     *            today's business date, capping how far {@code calculatedTillDate} may advance; {@code null} lets the
     *            effective date advance it unchecked
     */
    public void applyRateChange(final BigDecimal newPeriodPaymentRate, final LocalDate rateChangeDate, final LocalDate currentDate) {
        Objects.requireNonNull(newPeriodPaymentRate, "newPeriodPaymentRate");
        Objects.requireNonNull(rateChangeDate, "rateChangeDate");
        if (!strategy().isTpv()) {
            throw new IllegalStateException("rate change is not supported for the " + strategy().name() + " strategy");
        }
        if (rateChangeDate.isBefore(expectedDisbursementDate)) {
            throw new IllegalArgumentException("rateChangeDate must not be before expectedDisbursementDate");
        }
        if (rateChanges == null) {
            throw new IllegalStateException("Model not properly initialized; rateChanges is null");
        }
        // A rate change proves time has advanced only as far as the day it was booked on. Letting a future effective
        // date carry calculatedTillDate with it would mark the days between today and that date as elapsed, so the
        // catch-up machinery would bill them as missed and the NPV would be taken from the wrong days.
        final LocalDate reachedDate = currentDate != null && rateChangeDate.isAfter(currentDate) ? currentDate : rateChangeDate;
        updateCalculatedTillDate(reachedDate);
        // Moving the date reached lengthens the schedule, and both the clamp and the balance check below are measured
        // against it, so the old schedule must not be the one they read.
        invalidateDerivedPayments();

        // Clamped to the day the schedule currently runs to, so a change dated at or past the end of an
        // already-lengthened schedule takes effect on its final day rather than falling off it.
        //
        // Deliberately not clamped up to the first instalment the way a payment date is. Which calendar day the
        // schedule starts on depends on whether anything was paid on the disbursement date, so the first instalment is
        // a day that moves - and a stored date normalized against it is only right for the offset it was normalized
        // under. Two changes a day apart both pulled onto that day would share one effective date, and recording the
        // second would overwrite the first: a change the loan still reports as in force, silently absent from the
        // schedule it was meant to re-rate. Kept raw, the walk resolves a date before the first instalment onto the
        // first day instead, where a later change supersedes an earlier one as it does on any other day.
        final LocalDate effectiveDate = clampToLastScheduledDay(rateChangeDate);
        if (owedOn(effectiveDate).signum() <= 0) {
            throw new IllegalArgumentException("balance at a rate change must be positive");
        }

        // Appending only. Dropping the later changes to make room - which is what this used to do - left a backdated
        // call returning normally having silently deleted them, and the schedule wrong with no signal. The service
        // replays in effective-date order, so nothing reaches here out of order; saying so here is what keeps that a
        // property of the code rather than of a comment.
        final Optional<RateChange> laterChange = rateChanges.stream().filter(change -> change.effectiveDate().isAfter(effectiveDate))
                .findFirst();
        if (laterChange.isPresent()) {
            throw new IllegalArgumentException("rate changes must be applied in ascending effective-date order; " + effectiveDate
                    + " precedes the change already recorded for " + laterChange.get().effectiveDate());
        }
        rateChanges.removeIf(change -> change.effectiveDate().equals(effectiveDate));
        rateChanges.add(new RateChange(effectiveDate, newPeriodPaymentRate));

        rebuildPayments();
    }

    /**
     * What the loan still owes going into {@code date}: the balance the day before it closed on, or the whole net
     * disbursement when the date is the first instalment. Read off the finished schedule rather than re-walked, so it
     * is the same figure the schedule is showing.
     */
    private BigDecimal owedOn(final LocalDate date) {
        materializeDerivedPayments();
        BigDecimal owed = netDisbursementAmount.getAmount();
        for (final ProjectedPayment payment : projectedPayments) {
            if (payment.paymentNo() <= 0 || !payment.date().isBefore(date)) {
                continue;
            }
            final Money actual = payment.actualBalance();
            owed = actual != null ? actual.getAmount() : payment.expectedBalance().getAmount();
        }
        return owed;
    }

    /**
     * {@code date}, or the last day the schedule currently runs to when it falls past it. Unlike
     * {@link #calculateAllocationDate} this only bounds the top: a rate change needs its own day to re-rate anything,
     * and the last day of the schedule is the last one that exists.
     */
    private LocalDate clampToLastScheduledDay(final LocalDate date) {
        final LocalDate lastScheduledDay = dateOfPeriod(scheduleTerm(), currentFirstPeriodDayOffset());
        return date.isAfter(lastScheduledDay) ? lastScheduledDay : date;
    }

    private void rebuildPayments() {
        // Cleared up front rather than on the way out: the rebuild reads the list it is replacing, and a read that saw
        // the flag still set would recurse. It also means every direct caller leaves the model fresh.
        this.derivedPaymentsStale = false;
        final Map<LocalDate, BigDecimal> paymentsByDate = aggregatePaymentsByDate();
        final Map<LocalDate, BigDecimal> chargebacksByDate = aggregateChargebacksByDate();
        final AmortizationWalk amortizationWalk = switch (strategy()) {
            case PAYMENT_AMOUNT ->
                AmortizationWalk.forPaymentAmount(amortizationType(), netDisbursementAmount.getAmount(), discountFeeAmount.getAmount(),
                        paymentAmount, npvDayCount, frequency(), expectedDisbursementDate, currentFirstPeriodDayOffset(),
                        calculatedTillDate, paymentsByDate, chargebacksByDate, minimumScheduleDays(), currency, mc);
            case ANNUAL_EIR -> new AmortizationWalk(amortizationType(), netDisbursementAmount.getAmount(), discountFeeAmount.getAmount(),
                    annualEir, npvDayCount, frequency(), expectedDisbursementDate, currentFirstPeriodDayOffset(), calculatedTillDate,
                    paymentsByDate, chargebacksByDate, minimumScheduleDays(), currency, mc);
            case TPV -> new AmortizationWalk(amortizationType(), netDisbursementAmount.getAmount(), discountFeeAmount.getAmount(),
                    totalPaymentVolume.getAmount(), periodPaymentRate, npvDayCount, frequency(), expectedDisbursementDate,
                    currentFirstPeriodDayOffset(), calculatedTillDate, paymentsByDate, chargebacksByDate, rateChanges,
                    minimumScheduleDays(), currency, mc);
        };
        final AmortizationWalk.Result walked = amortizationWalk.walk();
        this.contractualTerm = walked.contractualTerm();
        final Map<LocalDate, RateChangeSolve> solves = new LinkedHashMap<>();
        walked.rateChangeSolves().forEach((effectiveDate, solved) -> solves.put(effectiveDate, new RateChangeSolve(effectiveDate,
                money(solved.periodPayment()), solved.term(), solved.eir(), solved.calculatedAnnualEir())));
        this.rateChangeSolves = Collections.unmodifiableMap(solves);
        this.projectedPayments = List.copyOf(buildPayments(walked.days()));
    }

    /**
     * How far the schedule has to run whatever the balance does: to the last day something is recorded against.
     *
     * <p>
     * Every payment needs its own day, including one dated past the day the balance closed - a payment on a loan
     * already square is an overpayment, and the schedule has to account for it rather than end before the day it
     * arrived on. A principal adjustment needs its own day for the same reason, and a stronger one: the re-injected
     * principal is owed again, so the projection has to bill it. So does a chargeback, for the same reason.
     *
     * <p>
     * Days that merely elapsed are not a reason to run on. While the loan still owes something the walk reaches today
     * anyway - it keeps billing until the balance closes, and a day gone by unpaid does not bring that closer - so this
     * would only ever extend a schedule whose balance had already closed, where every further day bills nothing against
     * nothing. Those rows carry no information, and the last of them would date the loan's maturity months after it was
     * actually repaid.
     */
    private int minimumScheduleDays() {
        int minimum = 1;
        final int offset = currentFirstPeriodDayOffset();
        for (final ActualPayment payment : actualPayments) {
            minimum = Math.max(minimum, resolvePaymentIndex(payment.date(), offset) + 1);
        }
        if (principalAdjustments != null) {
            for (final PrincipalAdjustment adjustment : principalAdjustments) {
                minimum = Math.max(minimum, resolvePaymentIndex(adjustment.date(), offset) + 1);
            }
        }
        for (final Chargeback chargeback : chargebacks()) {
            minimum = Math.max(minimum, resolvePaymentIndex(chargeback.date(), offset) + 1);
        }
        return minimum;
    }

    private Map<LocalDate, BigDecimal> aggregateChargebacksByDate() {
        final List<Chargeback> recorded = chargebacks();
        if (recorded.isEmpty()) {
            return Map.of();
        }
        final Map<LocalDate, BigDecimal> result = new LinkedHashMap<>();
        for (final Chargeback chargeback : recorded) {
            result.merge(chargeback.date(), chargeback.amount().getAmount(), BigDecimal::add);
        }
        return result;
    }

    private Map<LocalDate, BigDecimal> aggregatePaymentsByDate() {
        final Map<LocalDate, BigDecimal> result = new LinkedHashMap<>();
        // Every elapsed instalment date is seeded with zero and then overwritten by whatever really landed on it, so a
        // day the borrower missed is recorded as a nil payment rather than left absent. This has to happen for a loan
        // that has never paid too - that is precisely the loan whose every day was missed.
        //
        // Elapsed means strictly before the date reached, matching the passed-day test the actual columns are drawn
        // from: the instalment falling due today has not been missed, the borrower still has the day to pay it. Seeding
        // it would re-base the projection off a day that is still open, holding the next day at today's balance.
        final int elapsedPeriods = elapsedPeriodCount();
        final int offset = currentFirstPeriodDayOffset();
        for (int periodNo = 1; periodNo <= elapsedPeriods; periodNo++) {
            result.put(dateOfPeriod(periodNo, offset), BigDecimal.ZERO);
        }
        for (final ActualPayment payment : actualPayments) {
            result.merge(payment.date(), payment.amount().getAmount(), BigDecimal::add);
        }
        return result;
    }

    private int resolvePaymentIndex(final LocalDate date, final int firstPeriodDayOffset) {
        return (int) frequency().periodsUntil(expectedDisbursementDate, date) - firstPeriodDayOffset;
    }

    /**
     * Turns the walk into the rows the schedule is read from. Every figure here is either a field of the day or the
     * difference of two of them - the arithmetic all happened in the walk, at full precision, and what is left is
     * deciding which columns a day is entitled to fill in.
     *
     * <p>
     * A day with no record at all leaves its actual columns empty: nothing is known about it yet. A day that elapsed
     * with nothing on it reports nil rather than nothing, because a missed instalment is a fact about the loan.
     */
    private List<ProjectedPayment> buildPayments(final List<AmortizationDay> days) {
        final BigDecimal fee = discountFeeAmount.getAmount();
        final List<ProjectedPayment> result = new ArrayList<>(days.size() + 1);
        result.add(createDisbursementPayment());

        for (final AmortizationDay day : days) {
            final boolean known = day.hasPayment() || day.elapsed();
            final BigDecimal chargedBack = day.chargebackAmount() == null ? BigDecimal.ZERO : day.chargebackAmount();
            // The day's chargebacks are owed again on the day, so they raise what the day bills; the expected balance
            // counts them as a negative payment and is left where the plan had it.
            result.add(new ProjectedPayment(day.dayIndex(), day.date(), day.paymentsLeft(),
                    money(day.billedInstalment().add(chargedBack, mc)), day.discountFactor(), money(day.npvValue()), money(day.balance()),
                    known ? money(day.actualBalance()) : null, money(day.normExpected()),
                    known ? money(day.paidAmount() == null ? BigDecimal.ZERO : day.paidAmount()) : null,
                    known ? money(day.normActual()) : null, known ? money(chargedBack) : null, known ? money(day.normChargeback()) : null,
                    day.hasPayment() ? money(day.normActual().add(day.normChargeback(), mc).subtract(day.normExpected(), mc)) : null,
                    money(fee.subtract(day.aggNormExpected(), mc)), known ? money(fee.subtract(day.aggNormActual(), mc)) : null));
        }

        addPrincipalAdjustments(result, aggregatePrincipalAdjustmentsByDate());
        return result;
    }

    private Map<LocalDate, BigDecimal> aggregatePrincipalAdjustmentsByDate() {
        if (principalAdjustments == null || principalAdjustments.isEmpty()) {
            return Map.of();
        }
        final Map<LocalDate, BigDecimal> result = new LinkedHashMap<>();
        for (final PrincipalAdjustment adjustment : principalAdjustments) {
            result.merge(adjustment.date(), adjustment.amount().getAmount(), (a, b) -> a.add(b, mc));
        }
        return result;
    }

    /**
     * Adds each principal adjustment to the expected payment of the period falling on its own date. An adjustment dated
     * outside the amortization term has no period to carry it and is left out of the projection rather than attached to
     * an unrelated period; the loan balance still owns the amount.
     */
    private void addPrincipalAdjustments(final List<ProjectedPayment> payments, final Map<LocalDate, BigDecimal> adjustmentsByDate) {
        if (adjustmentsByDate.isEmpty()) {
            return;
        }
        for (int i = 0; i < payments.size(); i++) {
            final ProjectedPayment payment = payments.get(i);
            final BigDecimal adjustment = payment.paymentNo() > 0 ? adjustmentsByDate.get(payment.date()) : null;
            if (adjustment == null) {
                continue;
            }
            payments.set(i, withExpectedPaymentAmount(payment, payment.expectedPaymentAmount().getAmount().add(adjustment, mc)));
        }
    }

    private ProjectedPayment withExpectedPaymentAmount(final ProjectedPayment payment, final BigDecimal expectedPaymentAmount) {
        return new ProjectedPayment(payment.paymentNo(), payment.date(), payment.paymentsLeft(), money(expectedPaymentAmount),
                payment.discountFactor(), payment.npvValue(), payment.expectedBalance(), payment.actualBalance(),
                payment.expectedAmortizationAmount(), payment.actualPaymentAmount(), payment.actualAmortizationAmount(),
                payment.chargebackAmount(), payment.chargebackAmortizationAmount(), payment.incomeModification(),
                payment.expectedDiscountFeeBalance(), payment.actualDiscountFeeBalance());
    }

    private ProjectedPayment createDisbursementPayment() {
        final Money negDisbursement = netDisbursementAmount.negated(mc);
        return new ProjectedPayment(0, expectedDisbursementDate, 0L, negDisbursement, BigDecimal.ONE, negDisbursement,
                netDisbursementAmount, netDisbursementAmount, null, null, null, null, null, null, discountFeeAmount, discountFeeAmount);
    }

    private Money money(final BigDecimal amount) {
        return Money.of(currency, amount, mc);
    }

    /**
     * A payment applied to the schedule: {@code date} is the instalment it is allocated to, {@code paymentDate} the day
     * it was made. Models written before the payment day was kept carry no {@code paymentDate} and read it as the
     * instalment date.
     */
    public record ActualPayment(LocalDate date, Money amount, LocalDate paymentDate) {

        public LocalDate effectiveDate() {
            return paymentDate != null ? paymentDate : date;
        }
    }

    /** A rate change: the day the new rate takes effect and the rate itself, as a percentage. */
    public record RateChange(LocalDate effectiveDate, BigDecimal periodPaymentRate) {
    }

    /**
     * The solve the schedule bills by from the change's day on, as it was then: a later re-solve on divergence does not
     * restate it. {@code eir} is {@code null} on a FLAT schedule.
     */
    public record RateChangeSolve(LocalDate effectiveDate, Money periodPayment, int term, BigDecimal eir, BigDecimal calculatedAnnualEir) {
    }

    /** Principal re-injected on a date by an over-refunding credit balance refund. */
    public record PrincipalAdjustment(LocalDate date, Money amount) {
    }

    /**
     * Principal charged back: {@code date} is the period it is placed on, {@code chargebackDate} the day it was posted.
     */
    public record Chargeback(LocalDate date, Money amount, LocalDate chargebackDate) {

        public LocalDate effectiveDate() {
            return chargebackDate != null ? chargebackDate : date;
        }
    }

    /**
     * A chargeback dated after the loan was paid off: the day it was posted, and the last row that the schedule had
     * without it.
     */
    public record ChargebackAfterMaturity(LocalDate chargebackDate, LocalDate maturityDate) {
    }

    public static String getModelVersion() {
        return MODEL_VERSION;
    }
}
