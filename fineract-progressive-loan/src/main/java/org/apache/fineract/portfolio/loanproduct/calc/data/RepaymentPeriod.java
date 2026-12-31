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
package org.apache.fineract.portfolio.loanproduct.calc.data;

import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.isInPeriod;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.apache.fineract.infrastructure.core.serialization.gson.JsonExclude;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.util.Memo;

@ToString(exclude = { "previous" })
// The hash code of the previous period is a memo dependency, so it must change only with the state of the period.
// The Money getters turn a null field into a new zero instance on every call, and Money hashes by identity, so the
// fields are read directly.
// The memos and the currency are created lazily on first use, so they are left out as well.
@EqualsAndHashCode(exclude = { "previous", "rateFactorPlus1Calculation", "calculatedDueInterestCalculation", "dueInterestCalculation",
        "outstandingBalanceCalculation", "currency" }, doNotUseGetters = true)
public class RepaymentPeriod {

    @JsonExclude
    private final RepaymentPeriod previous;
    @Setter
    @Getter
    private LocalDate fromDate;
    @Setter
    @Getter
    private LocalDate dueDate;
    @Getter
    @Setter
    private List<InterestPeriod> interestPeriods;
    @Setter
    private Money emi;
    @Setter
    private Money originalEmi;
    private Money paidPrincipal;
    private Money paidInterest;
    @Setter
    private Money futureUnrecognizedInterest;
    /**
     * The part of the interest of this period that another period already contains and that is already paid there. The
     * value is negative on a later period that contains such interest of an earlier period.
     */
    @Setter
    private Money interestMovedToOtherPeriod;

    @JsonExclude
    @Getter
    private final MathContext mc;

    @JsonExclude
    private Memo<BigDecimal> rateFactorPlus1Calculation;
    @JsonExclude
    private Memo<Money> calculatedDueInterestCalculation;
    @JsonExclude
    private Memo<Money> dueInterestCalculation;
    @JsonExclude
    private Memo<Money> outstandingBalanceCalculation;
    @Getter
    @Setter
    private boolean isInterestMovedUpward = false;
    @Getter
    @Setter
    private boolean interestPaymentGrace = false;
    @Getter
    @Setter
    private boolean principalPaymentGrace = false;

    @Setter
    private Money totalDisbursedAmount;

    @Setter
    private Money totalCapitalizedIncomeAmount;
    @JsonExclude
    @Getter
    private final ILoanConfigurationDetails loanProductRelatedDetail;
    @JsonExclude
    @Setter
    private MonetaryCurrency currency;

    @Getter
    @Setter
    private Money creditedPrincipalMovedDueReAge;
    @Getter
    @Setter
    private Money creditedInterestMovedDueReAge;
    @Setter
    @Getter
    private boolean isInterestMovedDownward;
    @Setter
    @Getter
    private boolean reAged;
    @Setter
    @Getter
    private boolean reAgedEarlyRepaymentHolder;
    @Setter
    private Money fixedInterest;

    protected RepaymentPeriod(RepaymentPeriod previous, LocalDate fromDate, LocalDate dueDate, List<InterestPeriod> interestPeriods,
            Money emi, Money originalEmi, Money paidPrincipal, Money paidInterest, Money futureUnrecognizedInterest, MathContext mc,
            ILoanConfigurationDetails loanProductRelatedDetail, boolean isInterestMovedDownward, boolean reAged,
            boolean reAgedEarlyRepaymentHolder, Money fixedInterest) {
        this.previous = previous;
        this.fromDate = fromDate;
        this.dueDate = dueDate;
        this.interestPeriods = interestPeriods;
        this.emi = emi;
        this.originalEmi = originalEmi;
        this.paidPrincipal = paidPrincipal;
        this.paidInterest = paidInterest;
        this.futureUnrecognizedInterest = futureUnrecognizedInterest;
        this.mc = mc;
        this.loanProductRelatedDetail = loanProductRelatedDetail;
        this.isInterestMovedDownward = isInterestMovedDownward;
        this.reAged = reAged;
        this.reAgedEarlyRepaymentHolder = reAgedEarlyRepaymentHolder;
        this.fixedInterest = fixedInterest;
        this.creditedInterestMovedDueReAge = Money.zero(loanProductRelatedDetail.getCurrencyData(), mc);
        this.creditedInterestMovedDueReAge = Money.zero(loanProductRelatedDetail.getCurrencyData(), mc);
    }

    public static RepaymentPeriod empty(RepaymentPeriod previous, MathContext mc, ILoanConfigurationDetails loanProductRelatedDetail) {
        return new RepaymentPeriod(previous, null, null, new ArrayList<>(), null, null, null, null, null, mc, loanProductRelatedDetail,
                false, false, false, null);
    }

    public static RepaymentPeriod create(RepaymentPeriod previous, LocalDate fromDate, LocalDate dueDate, Money emi, MathContext mc,
            ILoanConfigurationDetails loanProductRelatedDetail) {
        final Money zero = emi.zero();
        final RepaymentPeriod newRepaymentPeriod = new RepaymentPeriod(previous, fromDate, dueDate, new ArrayList<>(), emi, emi, zero, zero,
                zero, mc, loanProductRelatedDetail, false, false, false, zero);
        // There is always at least 1 interest period, by default with same from-due date as repayment period
        newRepaymentPeriod.getInterestPeriods().add(InterestPeriod.withEmptyAmounts(newRepaymentPeriod, fromDate, dueDate));
        return newRepaymentPeriod;
    }

    public static RepaymentPeriod copy(RepaymentPeriod previous, RepaymentPeriod repaymentPeriod, MathContext mc) {
        final RepaymentPeriod newRepaymentPeriod = new RepaymentPeriod(previous, repaymentPeriod.getFromDate(),
                repaymentPeriod.getDueDate(), new ArrayList<>(), repaymentPeriod.getEmi(), repaymentPeriod.getOriginalEmi(),
                repaymentPeriod.getPaidPrincipal(), repaymentPeriod.getPaidInterest(), repaymentPeriod.getFutureUnrecognizedInterest(), mc,
                repaymentPeriod.getLoanProductRelatedDetail(), repaymentPeriod.isInterestMovedDownward(), repaymentPeriod.isReAged(),
                repaymentPeriod.isReAgedEarlyRepaymentHolder(), repaymentPeriod.getFixedInterest());
        newRepaymentPeriod.setCreditedPrincipalMovedDueReAge(repaymentPeriod.getCreditedPrincipalMovedDueReAge());
        newRepaymentPeriod.setCreditedInterestMovedDueReAge(repaymentPeriod.getCreditedInterestMovedDueReAge());
        newRepaymentPeriod.setTotalDisbursedAmount(repaymentPeriod.getTotalDisbursedAmount());
        newRepaymentPeriod.setTotalCapitalizedIncomeAmount(repaymentPeriod.getTotalCapitalizedIncomeAmount());
        newRepaymentPeriod.setInterestMovedUpward(repaymentPeriod.isInterestMovedUpward());
        newRepaymentPeriod.setInterestMovedToOtherPeriod(repaymentPeriod.getInterestMovedToOtherPeriod());
        newRepaymentPeriod.setInterestPaymentGrace(repaymentPeriod.isInterestPaymentGrace());
        newRepaymentPeriod.setPrincipalPaymentGrace(repaymentPeriod.isPrincipalPaymentGrace());
        newRepaymentPeriod.setCurrency(repaymentPeriod.getCurrency());
        // There is always at least 1 interest period, by default with same from-due date as repayment period
        for (InterestPeriod interestPeriod : repaymentPeriod.getInterestPeriods()) {
            newRepaymentPeriod.getInterestPeriods().add(InterestPeriod.copy(newRepaymentPeriod, interestPeriod, mc));
        }
        return newRepaymentPeriod;
    }

    public static RepaymentPeriod copyWithoutPaidAmounts(RepaymentPeriod previous, RepaymentPeriod repaymentPeriod, MathContext mc) {
        final Money zero = Money.zero(repaymentPeriod.getCurrency(), mc);
        final RepaymentPeriod newRepaymentPeriod = new RepaymentPeriod(previous, repaymentPeriod.getFromDate(),
                repaymentPeriod.getDueDate(), new ArrayList<>(), repaymentPeriod.getEmi(), repaymentPeriod.getOriginalEmi(), zero, zero,
                zero, mc, repaymentPeriod.getLoanProductRelatedDetail(), repaymentPeriod.isInterestMovedDownward(),
                repaymentPeriod.isReAged(), repaymentPeriod.isReAgedEarlyRepaymentHolder(), repaymentPeriod.getFixedInterest());
        newRepaymentPeriod.setCreditedPrincipalMovedDueReAge(repaymentPeriod.getCreditedPrincipalMovedDueReAge());
        newRepaymentPeriod.setCreditedInterestMovedDueReAge(repaymentPeriod.getCreditedInterestMovedDueReAge());
        if (repaymentPeriod.isInterestMovedDownward()) {
            newRepaymentPeriod.setFixedInterest(repaymentPeriod.getPaidInterest());
        }
        newRepaymentPeriod.setTotalDisbursedAmount(repaymentPeriod.getTotalDisbursedAmount());
        newRepaymentPeriod.setTotalCapitalizedIncomeAmount(repaymentPeriod.getTotalCapitalizedIncomeAmount());
        newRepaymentPeriod.setInterestMovedUpward(repaymentPeriod.isInterestMovedUpward());
        newRepaymentPeriod.setInterestPaymentGrace(repaymentPeriod.isInterestPaymentGrace());
        newRepaymentPeriod.setPrincipalPaymentGrace(repaymentPeriod.isPrincipalPaymentGrace());
        newRepaymentPeriod.setCurrency(repaymentPeriod.getCurrency());
        // There is always at least 1 interest period, by default with same from-due date as repayment period
        for (InterestPeriod interestPeriod : repaymentPeriod.getInterestPeriods()) {
            var interestPeriodCopy = InterestPeriod.copy(newRepaymentPeriod, interestPeriod);
            if (!interestPeriodCopy.getBalanceCorrectionAmount().isZero()) {
                interestPeriodCopy.addBalanceCorrectionAmount(interestPeriodCopy.getBalanceCorrectionAmount().negated());
            }
            newRepaymentPeriod.getInterestPeriods().add(interestPeriodCopy);
        }
        return newRepaymentPeriod;
    }

    public Optional<RepaymentPeriod> getPrevious() {
        return Optional.ofNullable(previous);
    }

    /**
     * This method gives back sum of (Rate Factor +1) from the interest periods
     */
    public BigDecimal getRateFactorPlus1() {
        if (rateFactorPlus1Calculation == null) {
            rateFactorPlus1Calculation = Memo.of(this::calculateRateFactorPlus1, () -> this.interestPeriods);
        }
        return rateFactorPlus1Calculation.get();
    }

    private BigDecimal calculateRateFactorPlus1() {
        return interestPeriods.stream().map(InterestPeriod::getRateFactor).reduce(BigDecimal.ONE, BigDecimal::add);
    }

    /**
     * Gives back calculated due interest + credited interest
     */
    @NotNull
    public Money getCalculatedDueInterest() {
        if (calculatedDueInterestCalculation == null) {
            calculatedDueInterestCalculation = Memo.of(this::calculateCalculatedDueInterest,
                    () -> new Object[] { previous, interestPeriods, futureUnrecognizedInterest, isInterestMovedUpward,
                            isInterestMovedDownward, totalDisbursedAmount, fixedInterest, reAged, interestMovedToOtherPeriod });
        }
        return calculatedDueInterestCalculation.get();
    }

    /**
     * Day-prorated fixed interest, where the elapsed part of the period is taken from the interest periods this period
     * currently holds. Suitable for a model whose interest periods have already been truncated to the date of interest.
     */
    public Money calculateFixedInterestTillDate() {
        if (getFixedInterest().isZero()) {
            return getZero();
        }
        if (getInterestPeriods() == null || getInterestPeriods().isEmpty()) {
            return getFixedInterest();
        }
        return prorateFixedInterest(
                DateUtils.getDifferenceInDays(getInterestPeriods().getFirst().getFromDate(), getInterestPeriods().getLast().getDueDate()));
    }

    /**
     * Day-prorated fixed interest as of the given date, for a model whose interest periods cannot be relied on to mark
     * the elapsed part of the period. Shares its arithmetic with {@link #calculateFixedInterestTillDate()} so that the
     * two cannot drift apart: a period that has not started yet yields nothing, one already at or past its due date
     * yields the full fixed interest, and anything in between is prorated by elapsed days.
     */
    public Money calculateFixedInterestTillDate(LocalDate targetDate) {
        if (getFixedInterest().isZero()) {
            return getZero();
        }
        return prorateFixedInterest(DateUtils.getDifferenceInDays(getFromDate(), targetDate));
    }

    private Money prorateFixedInterest(final long elapsedDays) {
        final long length = DateUtils.getDifferenceInDays(getFromDate(), getDueDate());
        if (length == 0) {
            // if the repayment period length is zero. return reAgedInterest.
            return getFixedInterest();
        }
        if (elapsedDays <= 0) {
            return getZero();
        }
        if (elapsedDays >= length) {
            return getFixedInterest();
        }
        return Money.of(getZero().getCurrencyData(), BigDecimal.valueOf(elapsedDays).divide(BigDecimal.valueOf(length), getMc())
                .multiply(getFixedInterest().getAmount(), getMc()));
    }

    public Money calculateCalculatedDueInterest() {
        Money calculatedDueInterest = getZero();
        if (!isInterestMovedUpward() && !isInterestMovedDownward()) {
            calculatedDueInterest = getInterestOfInterestPeriods().minus(getInterestMovedToOtherPeriod(), mc);
        } else if (isInterestMovedUpward()) {
            // The interest of an earlier period that is already paid here does not move
            calculatedDueInterest = MathUtil.negativeToZero(getInterestMovedToOtherPeriod().negated(), mc);
        }
        calculatedDueInterest = calculatedDueInterest.add(getFixedInterest());
        calculatedDueInterest = calculatedDueInterest.add(getFutureUnrecognizedInterest(), getMc());
        if (getPrevious().isPresent()) {
            calculatedDueInterest = calculatedDueInterest.add(getPrevious().get().getUnrecognizedInterest(), getMc());
        }
        return MathUtil.negativeToZero(calculatedDueInterest, getMc());
    }

    public Money getInterestOfInterestPeriods() {
        return Money.of(getEmi().getCurrencyData(),
                getInterestPeriods().stream().map(InterestPeriod::getCalculatedDueInterest).reduce(BigDecimal.ZERO, BigDecimal::add), mc);
    }

    /**
     * Gives back due interest + credited interest OR paid interest
     */
    public Money getDueInterest() {
        if (isInterestPaymentGrace()) {
            return getPaidInterest();
        }
        if (dueInterestCalculation == null) {
            // Due interest might be the maximum paid if there is pay-off or early repayment
            dueInterestCalculation = Memo.of(
                    () -> MathUtil.max(getPaidPrincipal().isGreaterThan(getCalculatedDuePrincipal()) ? getPaidInterest()
                            : MathUtil.min(getCalculatedDueInterest(), getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest(), false),
                            getPaidInterest(), false),
                    () -> new Object[] { paidPrincipal, paidInterest, interestPeriods, futureUnrecognizedInterest, totalDisbursedAmount,
                            fixedInterest, reAged, emi, interestPaymentGrace, isInterestMovedUpward, isInterestMovedDownward,
                            interestMovedToOtherPeriod });
        }
        return dueInterestCalculation.get();
    }

    /**
     * Gives back an EMI amount which includes credited amounts and future unrecognized interest as well
     */
    public Money getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest() {
        return getEmi().plus(getTotalCreditedAmount(), mc).plus(getFutureUnrecognizedInterest(), getMc()); //
    }

    /**
     * Gives back principal due + charge back principal based on (EMI - Calculated Due Interest)
     */
    public Money getCalculatedDuePrincipal() {
        return MathUtil.negativeToZero(getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest().minus(getCalculatedDueInterest(), getMc()),
                getMc());
    }

    /**
     * Sum of credited principals
     */
    public Money getCreditedPrincipal() {
        return MathUtil.negativeToZero(getInterestPeriods().stream() //
                .map(InterestPeriod::getCreditedPrincipal) //
                .reduce(getZero(), (value, previous) -> value.plus(previous, getMc())), getMc()); //
    }

    /**
     * Sum of credited interests
     */
    public Money getCreditedInterest() {
        return MathUtil.negativeToZero(getInterestPeriods().stream() //
                .map(InterestPeriod::getCreditedInterest) //
                .reduce(getZero(), (value, previous) -> value.plus(previous, getMc())), getMc()); //
    }

    /**
     * Sum of capitalized income principals
     */
    public Money getCapitalizedIncomePrincipal() {
        return MathUtil.negativeToZero(getInterestPeriods().stream() //
                .map(InterestPeriod::getCapitalizedIncomePrincipal) //
                .reduce(getZero(), (value, previous) -> value.plus(previous, getMc())), getMc()); //
    }

    /**
     * Gives back due principal + credited principal or paid principal
     */
    public Money getDuePrincipal() {
        // Due principal might be the maximum paid if there is pay-off or early repayment
        return MathUtil.max(MathUtil
                .negativeToZero(getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest().minus(getDueInterest(), getMc()), getMc()),
                getPaidPrincipal(), false);
    }

    /**
     * Gives back sum of all credited principal + credited interest
     */
    public Money getTotalCreditedAmount() {
        return getCreditedPrincipal().plus(getCreditedInterest(), getMc()).minus(getCreditedInterestMovedDueReAge(), getMc())
                .minus(getCreditedPrincipalMovedDueReAge(), getMc());
    }

    /**
     * Total paid amounts has everything: paid principal + paid interest + paid charge principal + paid charge interest
     */
    public Money getTotalPaidAmount() {
        return getPaidPrincipal().plus(getPaidInterest(), getMc());
    }

    public boolean isFullyPaid() {
        return getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest().isEqualTo(getTotalPaidAmount());
    }

    /**
     * This method counts those interest amounts when there is no place in EMI. Which typically can happen if there is a
     * not full paid early repayment. In this case we can count in the next repayment period.
     */
    public Money getUnrecognizedInterest() {
        return MathUtil.negativeToZero(getCalculatedDueInterest().minus(getDueInterest(), getMc()), getMc());
    }

    public Money getCreditedAmounts() {
        return interestPeriods.stream().map(InterestPeriod::getCreditedAmounts).reduce(getZero(), (m1, m2) -> m1.plus(m2, getMc()));
    }

    public Money getOutstandingLoanBalance() {
        if (outstandingBalanceCalculation == null) {
            outstandingBalanceCalculation = Memo.of(() -> {
                InterestPeriod lastInterestPeriod = getInterestPeriods().getLast();
                Money calculatedOutStandingLoanBalance = lastInterestPeriod.getOutstandingLoanBalance() //
                        .plus(lastInterestPeriod.getBalanceCorrectionAmount(), getMc()) //
                        .plus(lastInterestPeriod.getCapitalizedIncomePrincipal(), getMc()) //
                        .plus(lastInterestPeriod.getDisbursementAmount(), getMc()) //
                        .plus(getPaidPrincipal(), getMc()) //
                        .minus(getDuePrincipal(), getMc()); //
                return MathUtil.negativeToZero(calculatedOutStandingLoanBalance, getMc());
            }, () -> new Object[] { paidPrincipal, paidInterest, interestPeriods, totalDisbursedAmount });
        }
        return outstandingBalanceCalculation.get();
    }

    public void addPaidPrincipalAmount(Money paidPrincipal) {
        this.paidPrincipal = MathUtil.plus(this.getPaidPrincipal(), paidPrincipal, getMc());
    }

    public void addPaidInterestAmount(Money paidInterest) {
        this.paidInterest = MathUtil.plus(this.getPaidInterest(), paidInterest, getMc());
    }

    /**
     * Overwrites the paid amounts of the period instead of accumulating them, so that the period can be aligned with
     * the repayment schedule installment it belongs to. Idempotent, in contrast to the addPaid... methods.
     */
    public void setPaidAmounts(Money paidPrincipal, Money paidInterest) {
        this.paidPrincipal = paidPrincipal;
        this.paidInterest = paidInterest;
    }

    public Money getInitialBalanceForEmiRecalculation() {
        Money initialBalance;
        if (getPrevious().isPresent()) {
            initialBalance = getPrevious().get().getOutstandingLoanBalance();
        } else {
            initialBalance = getZero();
        }
        Money totalDisbursedAmount = getInterestPeriods().stream() //
                .map(InterestPeriod::getDisbursementAmount) //
                .reduce(getZero(), (m1, m2) -> m1.plus(m2, getMc())); //
        Money totalCapitalizedIncomeAmount = getInterestPeriods().stream() //
                .map(InterestPeriod::getCapitalizedIncomePrincipal) //
                .reduce(getZero(), (m1, m2) -> m1.plus(m2, getMc())); //
        return initialBalance.add(totalDisbursedAmount, getMc()).add(totalCapitalizedIncomeAmount, getMc());
    }

    public Money getInterestMovedToOtherPeriod() {
        return interestMovedToOtherPeriod == null ? getZero() : interestMovedToOtherPeriod;
    }

    public Money getZero() {
        return Money.zero(getCurrency(), getMc());
    }

    public InterestPeriod getFirstInterestPeriod() {
        return getInterestPeriods().getFirst();
    }

    public InterestPeriod getLastInterestPeriod() {
        List<InterestPeriod> interestPeriods = getInterestPeriods();
        return interestPeriods.getLast();
    }

    public Optional<InterestPeriod> findInterestPeriod(@NotNull LocalDate transactionDate) {
        return interestPeriods.stream() //
                .filter(interestPeriod -> isInPeriod(transactionDate, interestPeriod.getFromDate(), interestPeriod.getDueDate(),
                        isFirstRepaymentPeriod() && interestPeriod.isFirstInterestPeriod()))//
                .reduce((one, two) -> two);
    }

    public boolean isFirstRepaymentPeriod() {
        return previous == null;
    }

    /**
     * Gives back getDueInterest minus paid interest
     */
    public Money getOutstandingInterest() {
        return MathUtil.negativeToZero(getDueInterest().minus(getPaidInterest()), getMc());
    }

    public Money getOutstandingPrincipal() {
        return MathUtil.negativeToZero(getDuePrincipal().minus(getPaidPrincipal()), getMc());
    }

    public void resetDerivedComponents() {
        this.paidInterest = paidInterest.zero();
        this.paidPrincipal = paidPrincipal.zero();
    }

    /**
     * Calculates the total disbursed and capitalized income amount, up to the given interest period.
     *
     * @param tillPeriod
     *            can be null. if null it calculates total disbursement including last interest period.
     * @return disbursed and capitalized income amount till interest period.
     */
    public Money calculateTotalDisbursedAndCapitalizedIncomeAmountTillGivenPeriod(InterestPeriod tillPeriod) {
        Money res = MathUtil.plus(getMc(), getTotalDisbursedAmount(), getTotalCapitalizedIncomeAmount());
        for (InterestPeriod interestPeriod : this.getInterestPeriods()) {
            if (interestPeriod.equals(tillPeriod)) {
                break;
            }
            if (!interestPeriod.getDueDate().equals(getFromDate())) {
                if (interestPeriod.getDisbursementAmount() != null) {
                    res = res.plus(interestPeriod.getDisbursementAmount(), getMc());
                }
                if (interestPeriod.getCapitalizedIncomePrincipal() != null) {
                    res = res.plus(interestPeriod.getCapitalizedIncomePrincipal(), getMc());
                }
            }
        }
        return res;
    }

    public MonetaryCurrency getCurrency() {
        if (currency == null) {
            currency = MonetaryCurrency.fromCurrencyData(loanProductRelatedDetail.getCurrencyData());
        }
        return currency;
    }

    public Money getEmi() {
        return MathUtil.nullToZero(emi, getCurrency(), getMc());
    }

    public Money getOriginalEmi() {
        return MathUtil.nullToZero(originalEmi, getCurrency(), getMc());
    }

    public Money getPaidPrincipal() {
        return MathUtil.nullToZero(paidPrincipal, getCurrency(), getMc());
    }

    public Money getPaidInterest() {
        return MathUtil.nullToZero(paidInterest, getCurrency(), getMc());
    }

    public Money getFutureUnrecognizedInterest() {
        return MathUtil.nullToZero(futureUnrecognizedInterest, getCurrency(), getMc());
    }

    public Money getTotalDisbursedAmount() {
        return MathUtil.nullToZero(totalDisbursedAmount, getCurrency(), getMc());
    }

    public Money getTotalCapitalizedIncomeAmount() {
        return MathUtil.nullToZero(totalCapitalizedIncomeAmount, getCurrency(), getMc());
    }

    public Money getFixedInterest() {
        return MathUtil.nullToZero(fixedInterest, getCurrency(), getMc());
    }

    public void moveOutstandingDueToReAging() {
        setCreditedPrincipalMovedDueReAge(getCreditedPrincipal());
        setCreditedInterestMovedDueReAge(getCreditedInterest());
    }
}
