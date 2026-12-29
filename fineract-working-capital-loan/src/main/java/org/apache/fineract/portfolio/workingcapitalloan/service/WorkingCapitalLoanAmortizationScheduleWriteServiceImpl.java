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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.Validate;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.data.ProjectedAmortizationScheduleGenerateRequest;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDisbursementDetails;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateChange;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanEirNotCalculableException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanPaymentAmountNotCalculableException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanPeriodPaymentRateChangeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetail;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// TODO: This is a temporary testing implementation. In the real flow, the amortization schedule
// will be generated and saved as part of the loan lifecycle (approve/disburse) — not via a
// standalone endpoint. The parameters will come from the loan entity + product, not from the
// request body. Replace this once the full WCL lifecycle is implemented.
@Service
@RequiredArgsConstructor
@Transactional
public class WorkingCapitalLoanAmortizationScheduleWriteServiceImpl implements WorkingCapitalLoanAmortizationScheduleWriteService {

    private final WorkingCapitalLoanRepository loanRepository;
    private final ProjectedAmortizationScheduleRepositoryWrapper scheduleRepositoryWrapper;
    private final WorkingCapitalLoanPeriodPaymentRateChangeRepository rateChangeRepository;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;

    // Deliberately a different tie-break from the allocation replay's (which leads with the submitted-on date, matching
    // the core loan module). This stream mixes payments with rate changes, and creation time is the only key both carry
    // - a rate change has no submitted-on date.
    //
    // The leading tie-break is the event type, not creation time, so that a rate change effective on a date is in force
    // for the payments made on it: a backdated change is created long after the payments it governs, and ranking by
    // creation time would make the schedule depend on when the change happened to be entered. Creation time then orders
    // events of the same type, where two payments sharing a date are aggregated by date before the projection anyway,
    // so their relative order is immaterial.
    private static final Comparator<ScheduleEvent> REPLAY_ORDER = Comparator.comparing(ScheduleEvent::date)
            .thenComparingInt(event -> event instanceof RateChangeEvent ? 0 : 1)
            .thenComparing(ScheduleEvent::createdDate, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(ScheduleEvent::sourceId, Comparator.nullsFirst(Comparator.naturalOrder()));

    @Override
    public void generateAndSaveAmortizationSchedule(final Long loanId, final ProjectedAmortizationScheduleGenerateRequest request) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));

        final MathContext mc = MoneyHelper.getMathContext();
        final ScheduleFrequency frequency = loanFrequency(loan);

        final ProjectedAmortizationScheduleModel model = ProjectedAmortizationScheduleModel.generate(//
                amortizationTypeOf(loan), //
                request.getDiscountFeeAmount(), //
                request.getNetDisbursementAmount(), //
                request.getTotalPaymentVolume(), //
                request.getPeriodPaymentRate(), //
                request.getNpvDayCount(), //
                frequency.type(), //
                frequency.every(), //
                request.getExpectedDisbursementDate(), //
                mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan), DateUtils.getBusinessLocalDate());

        scheduleRepositoryWrapper.writeModel(loan, model);
    }

    @Override
    public void generateAndSaveAmortizationScheduleOnDisbursement(final WorkingCapitalLoan loan, final BigDecimal disbursedAmount,
            final LocalDate disbursementDate) {
        final ProjectedAmortizationScheduleModel model = generateProjectedAmortizationScheduleModel(loan, disbursedAmount,
                disbursementDate);
        scheduleRepositoryWrapper.writeModel(loan, model);
    }

    @NonNull
    private ProjectedAmortizationScheduleModel generateProjectedAmortizationScheduleModel(final WorkingCapitalLoan loan,
            final BigDecimal disbursedAmount, final LocalDate disbursementDate) {
        final BigDecimal periodPaymentRate = loan.getLoanProductRelatedDetails() != null
                ? loan.getLoanProductRelatedDetails().getPeriodPaymentRate()
                : null;
        return generateBaseModel(loan, disbursedAmount, disbursementDate, periodPaymentRate, scheduledFrequency(loan));
    }

    @NonNull
    private ProjectedAmortizationScheduleModel generateBaseModel(final WorkingCapitalLoan loan, final BigDecimal disbursedAmount,
            final LocalDate disbursementDate, final BigDecimal periodPaymentRate, final ScheduleFrequency frequency) {
        // The pre-checks solve the term without dating it, so a term whose due dates run past the calendar is only
        // caught here.
        try {
            return buildBaseModel(loan, disbursedAmount, disbursementDate, periodPaymentRate, frequency);
        } catch (final ArithmeticException e) {
            throw notCalculable(loan, e);
        }
    }

    @NonNull
    private ProjectedAmortizationScheduleModel buildBaseModel(final WorkingCapitalLoan loan, final BigDecimal disbursedAmount,
            final LocalDate disbursementDate, final BigDecimal periodPaymentRate, final ScheduleFrequency frequency) {
        Validate.notNull(loan, "loan must not be null");
        Validate.notNull(disbursedAmount, "disbursedAmount must not be null");
        Validate.notNull(disbursementDate, "disbursementDate must not be null");

        final MathContext mc = MoneyHelper.getMathContext();
        final BigDecimal discount = getWorkingCapitalLoanDiscountAmount(loan);
        final int npvDayCount = Objects.requireNonNull(
                loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getNpvDayCount() : null,
                "npvDayCount must not be null");
        final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType = frequency.type();
        final Integer repaymentEvery = frequency.every();

        final WorkingCapitalPaymentAmountCalculationStrategy strategy = resolvePaymentAmountCalculationStrategy(loan);
        if (strategy.isPaymentAmount()) {
            final BigDecimal paymentAmount = requireStrategyInput(resolvePaymentAmount(loan),
                    WorkingCapitalLoanProductConstants.paymentAmountParamName);
            final WorkingCapitalAmortizationType amortizationType = amortizationTypeOf(loan);
            assertPaymentAmountCalculable(amortizationType, discount, disbursedAmount, paymentAmount, npvDayCount, repaymentFrequencyType,
                    repaymentEvery, loan.getLoanProduct().getCurrency(), mc);
            return ProjectedAmortizationScheduleModel.generateFromPaymentAmount(amortizationType, discount, disbursedAmount, paymentAmount,
                    npvDayCount, repaymentFrequencyType, repaymentEvery, disbursementDate, mc,
                    WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan), DateUtils.getBusinessLocalDate());
        }
        if (strategy.isAnnualEir()) {
            final BigDecimal annualEir = requireStrategyInput(resolveAnnualEir(loan), WorkingCapitalLoanConstants.annualEirParamName);
            final WorkingCapitalAmortizationType amortizationType = amortizationTypeOf(loan);
            assertAnnualEirCalculable(amortizationType, discount, disbursedAmount, annualEir, npvDayCount, repaymentFrequencyType,
                    repaymentEvery, loan.getLoanProduct().getCurrency(), mc);
            return ProjectedAmortizationScheduleModel.generateFromAnnualEir(amortizationType, discount, disbursedAmount, annualEir,
                    npvDayCount, repaymentFrequencyType, repaymentEvery, disbursementDate, mc,
                    WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan), DateUtils.getBusinessLocalDate());
        }

        // A non-positive volume or rate is left to assertScheduleCalculable, which rejects it as not calculable.
        final BigDecimal totalPaymentVolume = requireStrategyInput(loan.getTotalPaymentVolume(),
                WorkingCapitalLoanConstants.totalPaymentVolumeParamName);
        requireStrategyInput(periodPaymentRate, WorkingCapitalLoanConstants.periodPaymentRateParamName);

        final WorkingCapitalAmortizationType amortizationType = amortizationTypeOf(loan);
        assertScheduleCalculable(amortizationType, discount, disbursedAmount, totalPaymentVolume, periodPaymentRate, npvDayCount,
                repaymentFrequencyType, repaymentEvery, loan.getLoanProduct().getCurrency(), mc);

        return ProjectedAmortizationScheduleModel.generate(amortizationType, discount, disbursedAmount, totalPaymentVolume,
                periodPaymentRate, npvDayCount, repaymentFrequencyType, repaymentEvery, disbursementDate, mc,
                WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan), DateUtils.getBusinessLocalDate());
    }

    private static WorkingCapitalAmortizationType amortizationTypeOf(final WorkingCapitalLoan loan) {
        return loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getAmortizationType() : null;
    }

    private static WorkingCapitalPaymentAmountCalculationStrategy resolvePaymentAmountCalculationStrategy(final WorkingCapitalLoan loan) {
        if (loan.getLoanProductRelatedDetails() != null
                && loan.getLoanProductRelatedDetails().getPaymentAmountCalculationStrategy() != null) {
            return loan.getLoanProductRelatedDetails().getPaymentAmountCalculationStrategy();
        }
        if (loan.getLoanProduct() != null && loan.getLoanProduct().getRelatedDetail() != null
                && loan.getLoanProduct().getRelatedDetail().getPaymentAmountCalculationStrategy() != null) {
            return loan.getLoanProduct().getRelatedDetail().getPaymentAmountCalculationStrategy();
        }
        return WorkingCapitalPaymentAmountCalculationStrategy.TPV;
    }

    /**
     * The strategy's input, or a 400 naming it when it cannot be resolved - a missing input is a configuration problem
     * the caller can fix, not a server error. Every strategy goes through here so all three fail the same way.
     */
    private static BigDecimal requireStrategyInput(final BigDecimal input, final String paramName) {
        if (input == null) {
            final List<ApiParameterError> errors = new ArrayList<>();
            new DataValidatorBuilder(errors).resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME).reset().parameter(paramName)
                    .value(null).notNull();
            throw new PlatformApiDataValidationException(errors);
        }
        return input;
    }

    /**
     * A stored frequency the engine cannot schedule (YEARS, accepted before) is a 400 on the frequency, not the rate.
     */
    private static WorkingCapitalLoanPeriodFrequencyType requireSchedulableFrequency(
            final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType) {
        if (repaymentFrequencyType != null && !repaymentFrequencyType.isRepaymentFrequency()) {
            final List<ApiParameterError> errors = new ArrayList<>();
            new DataValidatorBuilder(errors).resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME).reset()
                    .parameter(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName)
                    .failWithCode(WorkingCapitalLoanProductConstants.INVALID_PERIOD_FREQUENCY_TYPE_CODE);
            throw new PlatformApiDataValidationException(errors);
        }
        return repaymentFrequencyType;
    }

    /**
     * The frequency a schedule that already exists was dated with, which is what every rebuild of it keeps. A schedule
     * stored before the frequency was honoured reads as daily, whatever the loan still records.
     */
    private ScheduleFrequency scheduledFrequency(final WorkingCapitalLoan loan) {
        return scheduleRepositoryWrapper
                .readModel(loan.getId(), MoneyHelper.getMathContext(), WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .map(ScheduleFrequency::of).orElseGet(() -> loanFrequency(loan));
    }

    private static ScheduleFrequency loanFrequency(final WorkingCapitalLoan loan) {
        return new ScheduleFrequency(requireSchedulableFrequency(resolveRepaymentFrequencyType(loan)), resolveRepaymentEvery(loan));
    }

    private record ScheduleFrequency(WorkingCapitalLoanPeriodFrequencyType type, Integer every) {

        static ScheduleFrequency of(final ProjectedAmortizationScheduleModel model) {
            return new ScheduleFrequency(model.repaymentFrequencyType(), model.repaymentEvery());
        }
    }

    private static BigDecimal resolveAnnualEir(final WorkingCapitalLoan loan) {
        return resolveLoanOverrideOrProductDefault(loan, WorkingCapitalLoanProductRelatedDetails::getAnnualEir,
                WorkingCapitalLoanProductRelatedDetail::getAnnualEir);
    }

    private static BigDecimal resolvePaymentAmount(final WorkingCapitalLoan loan) {
        return resolveLoanOverrideOrProductDefault(loan, WorkingCapitalLoanProductRelatedDetails::getPaymentAmount,
                WorkingCapitalLoanProductRelatedDetail::getPaymentAmount);
    }

    private static WorkingCapitalLoanPeriodFrequencyType resolveRepaymentFrequencyType(final WorkingCapitalLoan loan) {
        return resolveLoanOverrideOrProductDefault(loan, WorkingCapitalLoanProductRelatedDetails::getRepaymentFrequencyType,
                WorkingCapitalLoanProductRelatedDetail::getRepaymentFrequencyType);
    }

    private static Integer resolveRepaymentEvery(final WorkingCapitalLoan loan) {
        return resolveLoanOverrideOrProductDefault(loan, WorkingCapitalLoanProductRelatedDetails::getRepaymentEvery,
                WorkingCapitalLoanProductRelatedDetail::getRepaymentEvery);
    }

    private static <T> T resolveLoanOverrideOrProductDefault(final WorkingCapitalLoan loan,
            final Function<WorkingCapitalLoanProductRelatedDetails, T> fromLoan,
            final Function<WorkingCapitalLoanProductRelatedDetail, T> fromProduct) {
        if (loan.getLoanProductRelatedDetails() != null && fromLoan.apply(loan.getLoanProductRelatedDetails()) != null) {
            return fromLoan.apply(loan.getLoanProductRelatedDetails());
        }
        if (loan.getLoanProduct() != null && loan.getLoanProduct().getRelatedDetail() != null) {
            return fromProduct.apply(loan.getLoanProduct().getRelatedDetail());
        }
        return null;
    }

    private void assertPaymentAmountCalculable(final WorkingCapitalAmortizationType amortizationType, final BigDecimal discount,
            final BigDecimal netDisbursementAmount, final BigDecimal paymentAmount, final int npvDayCount,
            final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final MonetaryCurrency currency, final MathContext mc) {
        if (!ProjectedAmortizationScheduleModel.isPaymentAmountCalculable(amortizationType, discount, netDisbursementAmount, paymentAmount,
                npvDayCount, repaymentFrequencyType, repaymentEvery, currency, mc)) {
            throw new WorkingCapitalLoanPaymentAmountNotCalculableException();
        }
    }

    private void assertAnnualEirCalculable(final WorkingCapitalAmortizationType amortizationType, final BigDecimal discount,
            final BigDecimal netDisbursementAmount, final BigDecimal annualEir, final int npvDayCount,
            final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final MonetaryCurrency currency, final MathContext mc) {
        if (!ProjectedAmortizationScheduleModel.isAnnualEirCalculable(amortizationType, discount, netDisbursementAmount, annualEir,
                npvDayCount, repaymentFrequencyType, repaymentEvery, currency, mc)) {
            throw WorkingCapitalLoanEirNotCalculableException.forType(amortizationType);
        }
    }

    /**
     * Rebuilds a schedule model from scratch preserving the loan's rate-change history: bases the model on the
     * <strong>original</strong> period payment rate (the rate the schedule was first generated at) and replays the
     * non-reversed rate changes and the given principal payments <strong>merged in date order</strong>. The merge
     * matters because {@link ProjectedAmortizationScheduleModel#applyRateChange} derives a segment's balance/discount
     * at the split from the payments received before it, so each rate change must see the payments that precede its
     * effective date. With no rate changes this is identical to a plain generate-and-replay at the current rate.
     */
    @NonNull
    private ProjectedAmortizationScheduleModel reconstructScheduleModel(final WorkingCapitalLoan loan,
            final List<PrincipalPayment> payments, final List<PrincipalAdjustment> adjustments, final List<PrincipalChargeback> chargebacks,
            final ScheduleFrequency frequency) {
        final BigDecimal disbursedAmount = loan.getFirstActualDisbursementAmount();
        final LocalDate disbursementDate = loan.getFirstActualDisbursementDate();
        final List<WorkingCapitalLoanPeriodPaymentRateChange> rateChanges = rateChangeRepository
                .findByWorkingCapitalLoanIdAndReversedFalse(loan.getId());
        final ProjectedAmortizationScheduleModel model = generateBaseModel(loan, disbursedAmount, disbursementDate,
                resolveOriginalPeriodPaymentRate(loan), frequency);
        replayRateChangesAndPayments(model, rateChanges, payments, chargebacks);
        // Principal re-injected by an over-refunding credit balance refund is overlaid after the payment/rate-change
        // replay: it is not a payment competing for replay order, but a correction restoring principal the refund
        // handed back, so it lands on the schedule the replayed payments already produced.
        adjustments.stream().filter(adjustment -> adjustment.amount() != null && adjustment.amount().signum() > 0)
                .sorted(Comparator.comparing(PrincipalAdjustment::date))
                .forEach(adjustment -> model.applyPrincipalAdjustment(adjustment.date(), adjustment.amount()));
        return model;
    }

    /**
     * The rate the schedule was originally generated at, which is the rate the loan was created with and which nothing
     * moves afterwards.
     *
     * <p>
     * Read straight off the loan rather than out of the rate-change chain. The earliest change's {@code previousRate}
     * would normally answer the same, but only for a history that has been restated, so a loan carrying rows written
     * before restating existed would rebuild its base schedule at whatever rate that stale link happens to name.
     */
    private BigDecimal resolveOriginalPeriodPaymentRate(final WorkingCapitalLoan loan) {
        // Left null when the product details are missing, matching how generateBaseModel treats its other
        // product-detail reads.
        return loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getPeriodPaymentRate() : null;
    }

    private void replayRateChangesAndPayments(final ProjectedAmortizationScheduleModel model,
            final List<WorkingCapitalLoanPeriodPaymentRateChange> rateChanges, final List<PrincipalPayment> payments,
            final List<PrincipalChargeback> chargebacks) {
        final Stream<ScheduleEvent> paymentEvents = Stream.concat(
                payments.stream().filter(p -> p.amount() != null && p.amount().signum() > 0)
                        .map(p -> new PaymentEvent(p.date(), p.amount(), p.createdDate(), p.transactionId())),
                chargebacks.stream().filter(c -> c.amount() != null && c.amount().signum() > 0)
                        .map(c -> new ChargebackEvent(c.date(), c.amount(), c.createdDate(), c.transactionId())));
        final Stream<ScheduleEvent> rateChangeEvents = rateChanges.stream().map(change -> new RateChangeEvent(change.getEffectiveDate(),
                change.getNewRate(), change.getCreatedDate().orElse(null), change.getId()));

        // Replay every dated action in date-then-creation order, so each rate change sees the payments that precede its
        // split exactly as they were booked.
        Stream.concat(paymentEvents, rateChangeEvents).sorted(REPLAY_ORDER).forEach(event -> {
            switch (event) {
                case PaymentEvent p -> model.applyPayment(p.date(), p.amount());
                case ChargebackEvent c -> model.applyChargeback(c.date(), c.amount());
                case RateChangeEvent r -> model.applyRateChange(r.newRate(), r.date(), DateUtils.getBusinessLocalDate());
            }
        });
    }

    /**
     * A dated schedule modifier replayed during reconstruction. Sealed so the dispatch in
     * {@link #replayRateChangesAndPayments} stays exhaustive: adding a new modifier type forces it to be handled there.
     */
    private sealed interface ScheduleEvent permits PaymentEvent, ChargebackEvent, RateChangeEvent {

        LocalDate date();

        /** The source record's audit creation timestamp; the primary same-date tie-break. {@code null} when unknown. */
        OffsetDateTime createdDate();

        /** The source record's id; the final tie-break (mirrors core). {@code null} when unknown. */
        Long sourceId();
    }

    private record PaymentEvent(LocalDate date, BigDecimal amount, OffsetDateTime createdDate, Long sourceId) implements ScheduleEvent {
    }

    private record ChargebackEvent(LocalDate date, BigDecimal amount, OffsetDateTime createdDate, Long sourceId) implements ScheduleEvent {
    }

    private record RateChangeEvent(LocalDate date, BigDecimal newRate, OffsetDateTime createdDate, Long sourceId) implements ScheduleEvent {
    }

    @Override
    public void generateAndSaveAmortizationScheduleOnApproval(final WorkingCapitalLoan loan) {
        generateAndSaveForApprovedLoanState(loan, loanFrequency(loan));
    }

    @Override
    public void regenerateAmortizationScheduleOnUndoDisbursal(final WorkingCapitalLoan loan) {
        generateAndSaveForApprovedLoanState(loan, scheduledFrequency(loan));
    }

    @Override
    public void restoreScheduledFrequencyOnUndoApproval(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        if (details == null) {
            return;
        }
        scheduleRepositoryWrapper
                .readModel(loan.getId(), MoneyHelper.getMathContext(), WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .map(ScheduleFrequency::of).filter(scheduled -> scheduled.type() != resolveRepaymentFrequencyType(loan)
                        || !scheduled.every().equals(resolveRepaymentEvery(loan)))
                .ifPresent(scheduled -> {
                    details.setRepaymentFrequencyType(scheduled.type());
                    details.setRepaymentEvery(scheduled.every());
                });
    }

    @Override
    public void deleteAmortizationScheduleOnUndoApproval(final WorkingCapitalLoan loan) {
        Validate.notNull(loan, "loan must not be null");
        scheduleRepositoryWrapper.deleteModel(loan);
    }

    private BigDecimal getWorkingCapitalLoanDiscountAmount(WorkingCapitalLoan loan) {
        BigDecimal discount = BigDecimal.ZERO;
        if (loan.getLoanProductRelatedDetails() != null) {
            if (loan.isSubmittedAndPendingApproval() && loan.getLoanProductRelatedDetails().getDiscountProposed() != null) {
                discount = loan.getLoanProductRelatedDetails().getDiscountProposed();
            } else if (loan.isApproved() && loan.getLoanProductRelatedDetails().getDiscountApproved() != null) {
                discount = loan.getLoanProductRelatedDetails().getDiscountApproved();
            } else if (loan.getLoanProductRelatedDetails().getDiscount() != null) {
                discount = loan.getLoanProductRelatedDetails().getDiscount();
            }
        }
        return discount;
    }

    private void generateAndSaveForApprovedLoanState(final WorkingCapitalLoan loan, final ScheduleFrequency frequency) {
        Validate.notNull(loan, "loan must not be null");

        final WorkingCapitalLoanDisbursementDetails detail = loan.getDisbursementDetails() != null
                && !loan.getDisbursementDetails().isEmpty() ? loan.getDisbursementDetails().getFirst() : null;
        final LocalDate expectedDisbursementDate = detail != null ? detail.getExpectedDisbursementDate() : null;
        Validate.notNull(expectedDisbursementDate, "expectedDisbursementDate must not be null");

        final BigDecimal netDisbursementAmount;
        if (loan.getApprovedPrincipal() != null && loan.getApprovedPrincipal().compareTo(BigDecimal.ZERO) > 0) {
            netDisbursementAmount = loan.getApprovedPrincipal();
        } else {
            netDisbursementAmount = detail != null && detail.getExpectedAmount() != null ? detail.getExpectedAmount() : BigDecimal.ZERO;
        }
        Validate.isTrue(netDisbursementAmount.signum() > 0, "net disbursement amount for schedule must be positive");

        final BigDecimal periodPaymentRate = loan.getLoanProductRelatedDetails() != null
                ? loan.getLoanProductRelatedDetails().getPeriodPaymentRate()
                : null;
        scheduleRepositoryWrapper.writeModel(loan,
                generateBaseModel(loan, netDisbursementAmount, expectedDisbursementDate, periodPaymentRate, frequency));
    }

    /** Guards paths that bypass request validation, before {@code generate()} materialises the full schedule. */
    private void assertScheduleCalculable(final WorkingCapitalAmortizationType amortizationType, final BigDecimal discount,
            final BigDecimal netDisbursementAmount, final BigDecimal totalPaymentVolume, final BigDecimal periodPaymentRate,
            final int npvDayCount, final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType, final Integer repaymentEvery,
            final MonetaryCurrency currency, final MathContext mc) {
        if (!ProjectedAmortizationScheduleModel.isScheduleCalculable(amortizationType, discount, netDisbursementAmount, totalPaymentVolume,
                periodPaymentRate, npvDayCount, repaymentFrequencyType, repaymentEvery, currency, mc)) {
            throw WorkingCapitalLoanEirNotCalculableException.forType(amortizationType);
        }
    }

    @Override
    public void applyRepayment(final WorkingCapitalLoan loan, final LocalDate transactionDate, final BigDecimal repaymentAmount) {
        Validate.notNull(loan, "loan must not be null");
        Validate.notNull(transactionDate, "transactionDate must not be null");
        Validate.notNull(repaymentAmount, "repaymentAmount must not be null");

        final MathContext mc = MoneyHelper.getMathContext();
        final ProjectedAmortizationScheduleModel model = scheduleRepositoryWrapper
                .readModel(loan.getId(), mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .orElseThrow(() -> new IllegalStateException("Projected amortization schedule is not found for loan " + loan.getId()));

        model.applyPayment(transactionDate, repaymentAmount);

        scheduleRepositoryWrapper.writeModel(loan, model);
    }

    @Override
    public void applyChargeback(final WorkingCapitalLoan loan, final LocalDate date, final BigDecimal amount) {
        updateStoredModel(loan, date, amount, model -> model.applyChargeback(date, amount));
    }

    @Override
    public void undoChargeback(final WorkingCapitalLoan loan, final LocalDate date, final BigDecimal amount) {
        updateStoredModel(loan, date, amount, model -> model.undoChargeback(date, amount));
    }

    private void updateStoredModel(final WorkingCapitalLoan loan, final LocalDate date, final BigDecimal amount,
            final Consumer<ProjectedAmortizationScheduleModel> change) {
        Validate.notNull(loan, "loan must not be null");
        Validate.notNull(date, "date must not be null");
        Validate.notNull(amount, "amount must not be null");
        if (amount.signum() == 0) {
            return;
        }
        final MathContext mc = MoneyHelper.getMathContext();
        final ProjectedAmortizationScheduleModel model = scheduleRepositoryWrapper
                .readModel(loan.getId(), mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .orElseThrow(() -> new IllegalStateException("Projected amortization schedule is not found for loan " + loan.getId()));
        change.accept(model);
        scheduleRepositoryWrapper.writeModel(loan, model);
    }

    @Override
    public void acknowledgeElapsedPeriods(final WorkingCapitalLoan loan, final LocalDate businessDate) {
        Validate.notNull(loan, "loan must not be null");
        Validate.notNull(businessDate, "businessDate must not be null");

        final MathContext mc = MoneyHelper.getMathContext();
        // Unlike the payment paths this runs for every loan the batch touches, including ones that never reached
        // disbursement, so a missing schedule is an ordinary outcome rather than a broken state.
        scheduleRepositoryWrapper.readModel(loan.getId(), mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .filter(model -> model.acknowledgeElapsedPeriods(businessDate))
                .ifPresent(model -> scheduleRepositoryWrapper.writeModel(loan, model));
    }

    @Override
    public ProjectedAmortizationScheduleModel regenerateAmortizationScheduleOnRateChange(final WorkingCapitalLoan loan) {
        Validate.notNull(loan, "loan must not be null");

        final MathContext mc = MoneyHelper.getMathContext();
        final CurrencyData currency = WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan);
        final ProjectedAmortizationScheduleModel currentModel = scheduleRepositoryWrapper.readModel(loan.getId(), mc, currency)
                .orElseThrow(() -> new IllegalStateException("Projected amortization schedule is not found for loan " + loan.getId()));

        // Rebuilt from scratch rather than split in place: rate changes are effective-dated, so a backdated one has to
        // land ahead of the changes that follow it, and applyRateChange can only append - it rejects a date that
        // precedes a change already recorded, because each change is sized against the balance and unearned fee reached
        // on its own day. Reconstruction replays them all in effective-date order instead, which is the only order that
        // method accepts. The source transactions are not retained by the model, so payments and adjustments are
        // carried over from the model being replaced.
        final List<PrincipalPayment> preservedPayments = currentModel.snapshotActualPayments().stream()
                .map(payment -> new PrincipalPayment(payment.effectiveDate(), payment.amount().getAmount(), null, null)).toList();
        final List<PrincipalAdjustment> preservedAdjustments = currentModel.snapshotPrincipalAdjustments().stream()
                .map(adjustment -> new PrincipalAdjustment(adjustment.effectiveDate(), adjustment.amount().getAmount())).toList();

        return writeReconstructed(loan, preservedPayments, preservedAdjustments, preservedChargebacks(currentModel),
                ScheduleFrequency.of(currentModel));
    }

    @Override
    public void rebuildScheduleModelFromRecordedHistory(final WorkingCapitalLoan loan) {
        Validate.notNull(loan, "loan must not be null");

        final List<PrincipalPayment> payments = new ArrayList<>();
        final List<PrincipalAdjustment> adjustments = new ArrayList<>();
        final List<PrincipalChargeback> chargebacks = new ArrayList<>();
        collectPrincipalHistory(loan, payments, adjustments, chargebacks);

        writeReconstructed(loan, payments, adjustments, chargebacks, scheduledFrequency(loan));
    }

    /** The chargebacks recorded on {@code model}, each on the day it was posted. */
    private static List<PrincipalChargeback> preservedChargebacks(final ProjectedAmortizationScheduleModel model) {
        return model.snapshotChargebacks().stream()
                .map(chargeback -> new PrincipalChargeback(chargeback.effectiveDate(), chargeback.amount().getAmount(), null, null))
                .toList();
    }

    /**
     * The principal the loan has really taken in, read from its transactions and their stored allocations.
     *
     * <p>
     * Deliberately not read back out of the model, unlike every other rebuild here. The model is the thing being
     * replaced, and it is being replaced because an older version of the calculation wrote it - so whatever it says
     * about itself is exactly what cannot be trusted. The transactions and the allocation rows against them are the
     * record of what actually happened, and they are what a rebuild has to start from if a future version is to be free
     * to change the model's shape however it likes. This is what the progressive term-loan rebuild does, for the same
     * reason.
     *
     * <p>
     * Which transactions contribute, and as what, follows the transaction replay in
     * {@code WorkingCapitalLoanTransactionReprocessingServiceImpl}: a charge-off moves no principal and contributes
     * nothing; a credit balance refund contributes the part of itself no overpayment was backing, as a principal
     * adjustment on its own date; a chargeback contributes the principal it charged back, as a negative payment on its
     * own date; every other repayment-like transaction contributes the principal its allocation records. The repayment
     * a chargeback took back keeps its own payment. A transaction never allocated has nothing to say about principal
     * and is skipped.
     */
    private void collectPrincipalHistory(final WorkingCapitalLoan loan, final List<PrincipalPayment> payments,
            final List<PrincipalAdjustment> adjustments, final List<PrincipalChargeback> chargebacks) {
        for (final WorkingCapitalLoanTransaction transaction : transactionRepository
                .findByWcLoan_IdOrderByTransactionDateAscIdAsc(loan.getId())) {
            if (transaction.isReversed() || transaction.getTypeOf() == LoanTransactionType.CHARGE_OFF) {
                continue;
            }
            final WorkingCapitalLoanTransactionAllocation allocation = transaction.getAllocation();
            if (allocation == null) {
                continue;
            }
            final BigDecimal principalPortion = MathUtil.nullToZero(allocation.getPrincipalPortion());
            if (transaction.getTypeOf() == LoanTransactionType.CREDIT_BALANCE_REFUND) {
                adjustments.add(new PrincipalAdjustment(transaction.getTransactionDate(), principalPortion));
            } else if (transaction.getTypeOf() == LoanTransactionType.CHARGEBACK) {
                chargebacks.add(new PrincipalChargeback(transaction.getTransactionDate(), principalPortion,
                        transaction.getCreatedDate().orElse(null), transaction.getId()));
            } else if (transaction.getTransactionType().isRepaymentType()) {
                payments.add(new PrincipalPayment(transaction.getTransactionDate(), principalPortion,
                        transaction.getCreatedDate().orElse(null), transaction.getId()));
            }
        }
    }

    private ProjectedAmortizationScheduleModel writeReconstructed(final WorkingCapitalLoan loan, final List<PrincipalPayment> payments,
            final List<PrincipalAdjustment> adjustments, final List<PrincipalChargeback> chargebacks, final ScheduleFrequency frequency) {
        // A pathological rate can make a re-solved segment non-computable (zero daily payment, over-cap term,
        // non-convergent EIR); surface those as a domain-rule error.
        final ProjectedAmortizationScheduleModel model;
        try {
            model = reconstructScheduleModel(loan, payments, adjustments, chargebacks, frequency);
        } catch (final IllegalStateException | IllegalArgumentException | ArithmeticException e) {
            throw notCalculable(loan, e);
        }

        scheduleRepositoryWrapper.writeModel(loan, model);
        return model;
    }

    private AbstractPlatformDomainRuleException notCalculable(final WorkingCapitalLoan loan, final RuntimeException cause) {
        if (resolvePaymentAmountCalculationStrategy(loan).isPaymentAmount()) {
            return new WorkingCapitalLoanPaymentAmountNotCalculableException(cause);
        }
        return WorkingCapitalLoanEirNotCalculableException.forType(amortizationTypeOf(loan), cause);
    }

    @Override
    public void applyDiscountFeeAdjustment(final WorkingCapitalLoan loan) {
        Validate.notNull(loan, "loan must not be null");

        final MathContext mc = MoneyHelper.getMathContext();
        final CurrencyData currency = WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan);
        final ProjectedAmortizationScheduleModel currentModel = scheduleRepositoryWrapper.readModel(loan.getId(), mc, currency)
                .orElseThrow(() -> new IllegalStateException("Projected amortization schedule is not found for loan " + loan.getId()));

        // Reconstructed from the schedule model, which does not retain the source transactions.
        final List<PrincipalPayment> preservedPayments = currentModel.snapshotActualPayments().stream()
                .map(payment -> new PrincipalPayment(payment.effectiveDate(), payment.amount().getAmount(), null, null)).toList();
        // Preserve principal re-injected by an over-refund CBR: restating from a fresh model would otherwise drop the
        // CBR-date overlay, leaving the schedule out of step with the loan balance that still owns the adjustment.
        final List<PrincipalAdjustment> preservedAdjustments = currentModel.snapshotPrincipalAdjustments().stream()
                .map(adjustment -> new PrincipalAdjustment(adjustment.effectiveDate(), adjustment.amount().getAmount())).toList();

        writeReconstructed(loan, preservedPayments, preservedAdjustments, preservedChargebacks(currentModel),
                ScheduleFrequency.of(currentModel));
    }

    @Override
    public void rebuildScheduleFromPrincipalPayments(final WorkingCapitalLoan loan, final List<PrincipalPayment> principalPayments,
            final List<PrincipalAdjustment> principalAdjustments, final List<PrincipalChargeback> principalChargebacks) {
        Validate.notNull(loan, "loan must not be null");
        Validate.notNull(principalPayments, "principalPayments must not be null");
        Validate.notNull(principalAdjustments, "principalAdjustments must not be null");
        Validate.notNull(principalChargebacks, "principalChargebacks must not be null");

        writeReconstructed(loan, principalPayments, principalAdjustments, principalChargebacks, scheduledFrequency(loan));
    }

    @Override
    public void applyRepaymentUndo(final WorkingCapitalLoan loan, final LocalDate transactionDate, final BigDecimal repaymentAmount) {
        Validate.notNull(loan, "loan must not be null");
        Validate.notNull(transactionDate, "transactionDate must not be null");
        Validate.notNull(repaymentAmount, "repaymentAmount must not be null");

        final MathContext mc = MoneyHelper.getMathContext();
        final ProjectedAmortizationScheduleModel model = scheduleRepositoryWrapper
                .readModel(loan.getId(), mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .orElseThrow(() -> new IllegalStateException("Projected amortization schedule is not found for loan " + loan.getId()));

        model.undoPayment(transactionDate, repaymentAmount);

        scheduleRepositoryWrapper.writeModel(loan, model);
    }
}
