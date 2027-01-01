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
package org.apache.fineract.portfolio.loanproduct.calc;

import static java.math.BigDecimal.ZERO;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.isInPeriodFromInclusiveToExclusive;

import jakarta.annotation.Nonnull;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.LocalDateInterval;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearCustomStrategyType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.MonthEndDueDateStrategy;
import org.apache.fineract.portfolio.common.domain.MonthlyDueDateResolver;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.domain.reaging.LoanReAgeInterestHandlingType;
import org.apache.fineract.portfolio.loanaccount.exception.LoanTransactionProcessingException;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanApplicationTerms;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModelRepaymentPeriod;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleProcessingType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.ScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.SemiMonthlyScheduleDates;
import org.apache.fineract.portfolio.loanproduct.calc.data.EmiAdjustment;
import org.apache.fineract.portfolio.loanproduct.calc.data.EmiChangeOperation;
import org.apache.fineract.portfolio.loanproduct.calc.data.EqualAmortizationValues;
import org.apache.fineract.portfolio.loanproduct.calc.data.InterestPeriod;
import org.apache.fineract.portfolio.loanproduct.calc.data.LoanReAgeParameterData;
import org.apache.fineract.portfolio.loanproduct.calc.data.OutstandingDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.PeriodDueDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.PlannedRepaymentPeriodData;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProcessedTransactionData;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentScheduleInstallmentData;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
public final class ProgressiveEMICalculator implements EMICalculator {

    private static final BigDecimal DIVISOR_100 = new BigDecimal("100");
    private static final BigDecimal ONE_WEEK_IN_DAYS = BigDecimal.valueOf(7);
    private static final int SEMI_MONTHLY_PERIODS_IN_YEAR = 24;

    private final ScheduledDateGenerator scheduledDateGenerator;

    @Override
    @NotNull
    public ProgressiveLoanInterestScheduleModel generatePeriodInterestScheduleModel(@NotNull List<LoanScheduleModelRepaymentPeriod> periods,
            @NotNull ILoanConfigurationDetails loanProductRelatedDetail, final Integer installmentAmountInMultiplesOf,
            final MathContext mc) {
        return generateInterestScheduleModel(periods, LoanScheduleModelRepaymentPeriod::periodFromDate,
                LoanScheduleModelRepaymentPeriod::periodDueDate, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);
    }

    @Override
    @NotNull
    public ProgressiveLoanInterestScheduleModel generateInstallmentInterestScheduleModel(
            @NotNull List<RepaymentScheduleInstallmentData> installments, @NotNull ILoanConfigurationDetails loanProductRelatedDetail,
            final Integer installmentAmountInMultiplesOf, final MathContext mc) {
        installments = installments.stream().filter(installment -> !installment.isDownPayment() && !installment.isAdditional()).toList();
        return generateInterestScheduleModel(installments, RepaymentScheduleInstallmentData::getFromDate,
                RepaymentScheduleInstallmentData::getDueDate, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);
    }

    @NotNull
    private <T> ProgressiveLoanInterestScheduleModel generateInterestScheduleModel(@NotNull List<T> periods, Function<T, LocalDate> from,
            Function<T, LocalDate> to, @NotNull ILoanConfigurationDetails loanProductRelatedDetail,
            final Integer installmentAmountInMultiplesOf, final MathContext mc) {
        final Money zero = Money.zero(loanProductRelatedDetail.getCurrencyData(), mc);
        final AtomicReference<RepaymentPeriod> prev = new AtomicReference<>();
        List<RepaymentPeriod> repaymentPeriods = periods.stream().map(e -> {
            RepaymentPeriod rp = RepaymentPeriod.create(prev.get(), from.apply(e), to.apply(e), zero, mc, loanProductRelatedDetail);
            prev.set(rp);
            return rp;
        }).toList();
        return new ProgressiveLoanInterestScheduleModel(repaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);
    }

    @Override
    public Optional<RepaymentPeriod> findRepaymentPeriod(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LocalDate repaymentPeriodFromDate, final LocalDate repaymentPeriodDueDate) {
        if (scheduleModel == null) {
            return Optional.empty();
        }
        return scheduleModel.findRepaymentPeriodByFromAndDueDate(repaymentPeriodFromDate, repaymentPeriodDueDate);
    }

    @Override
    public void alignPeriodsWithPaidAmounts(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final List<RepaymentScheduleInstallmentData> installments, final LocalDate tillDate) {
        if (scheduleModel == null || installments == null || scheduleModel.repaymentPeriods().isEmpty()) {
            return;
        }
        final MathContext mc = scheduleModel.mc();
        final Map<RepaymentPeriod, PaidAmounts> paidAmountsByPeriod = collectPaidAmountsByPeriod(scheduleModel, installments);
        final boolean hasPeriodBelowPaidAmount = paidAmountsByPeriod.entrySet().stream().anyMatch(entry -> entry.getValue().total(mc)
                .isGreaterThan(entry.getKey().getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest()));
        if (!hasPeriodBelowPaidAmount) {
            return;
        }
        // Iterated on the model and not on the map, since setting the paid amounts changes the very periods which are
        // the keys of the map
        scheduleModel.repaymentPeriods().forEach(repaymentPeriod -> {
            final PaidAmounts paidAmounts = paidAmountsByPeriod.get(repaymentPeriod);
            if (paidAmounts != null) {
                repaymentPeriod.setPaidAmounts(paidAmounts.principal(), paidAmounts.interest());
            }
        });
        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, tillDate);
    }

    /**
     * Collects the paid amounts of the installments per the repayment period they belong to. Installments which resolve
     * to the same repayment period are summed up, since a repayment period can cover more than one installment once
     * intermediate stub periods got collapsed. Only the amounts which the model does not know about yet are collected,
     * so that the paid amounts the model tracks on its own are never contradicted.
     * <p>
     * The periods are kept apart by their identity, since the equality of a period is derived from its amounts, which
     * are exactly what the caller is about to change.
     */
    private Map<RepaymentPeriod, PaidAmounts> collectPaidAmountsByPeriod(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final List<RepaymentScheduleInstallmentData> installments) {
        final MathContext mc = scheduleModel.mc();
        final CurrencyData currency = scheduleModel.loanProductRelatedDetail().getCurrencyData();
        final IdentityHashMap<RepaymentPeriod, PaidAmounts> paidAmountsByPeriod = new IdentityHashMap<>();
        for (final RepaymentScheduleInstallmentData installment : installments) {
            if (installment.isDownPayment() || installment.isAdditional()) {
                continue;
            }
            scheduleModel.findRepaymentPeriodByFromAndDueDate(installment.getFromDate(), installment.getDueDate())
                    .ifPresent(repaymentPeriod -> paidAmountsByPeriod.merge(repaymentPeriod,
                            new PaidAmounts(Money.of(currency, installment.getPaidPrincipal(), mc),
                                    Money.of(currency, installment.getPaidInterest(), mc)),
                            (accumulated, actual) -> accumulated.add(actual, mc)));
        }
        paidAmountsByPeriod.replaceAll((repaymentPeriod, paidAmounts) -> paidAmounts.atLeast(repaymentPeriod.getPaidPrincipal(),
                repaymentPeriod.getPaidInterest()));
        return paidAmountsByPeriod;
    }

    /**
     * Add disbursement to Interest Period
     */
    @Override
    public void addDisbursement(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate disbursementDueDate,
            final Money disbursedAmount) {
        LocalDate effectiveDueDate = scheduleModel.loanProductRelatedDetail().getInterestCalculationPeriodMethod() != null
                && scheduleModel.loanProductRelatedDetail().getInterestCalculationPeriodMethod().isSameAsRepaymentPeriod()
                && !scheduleModel.loanProductRelatedDetail().isAllowPartialPeriodInterestCalculation()
                        ? scheduleModel.repaymentPeriods().stream().filter(rp -> rp.getDueDate().isAfter(disbursementDueDate)).findFirst()
                                .map(RepaymentPeriod::getFromDate).orElse(disbursementDueDate)
                        : disbursementDueDate;
        addDisbursement(scheduleModel, EmiChangeOperation.disburse(effectiveDueDate, disbursedAmount));
    }

    private void addDisbursement(final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation) {
        scheduleModel.repaymentPeriods().stream().filter(rp -> !operation.getSubmittedOnDate().isAfter(rp.getFromDate()))
                .forEach(rp -> rp.setTotalDisbursedAmount(rp.getTotalDisbursedAmount().add(operation.getAmount())));

        final int numberOfRepayments = scheduleModel.loanProductRelatedDetail().getNumberOfRepayments();
        if (scheduleModel.loanProductRelatedDetail().isAllowFullTermForTranche() && numberOfRepayments > 0
                && operation.getAction().equals(EmiChangeOperation.Action.DISBURSEMENT)) {
            addFullTermTrancheDisbursement(scheduleModel, operation);
        } else {
            scheduleModel
                    .changeOutstandingBalanceAndUpdateInterestPeriods(operation.getSubmittedOnDate(), operation.getAmount(),
                            scheduleModel.zero(), scheduleModel.zero())
                    .ifPresent((repaymentPeriod) -> calculateEMIValueAndRateFactors(
                            getEffectiveRepaymentDueDate(scheduleModel, repaymentPeriod, operation.getSubmittedOnDate()), scheduleModel,
                            operation));
        }
    }

    /**
     * Full-term tranche: reuse existing period dates from the first overlapping installment (merge by position), and
     * only append extras beyond maturity (see {@link #generateFullTermTrancheExtraPeriods}).
     */
    private void addFullTermTrancheDisbursement(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final EmiChangeOperation operation) {
        final MathContext mc = scheduleModel.mc();
        final LocalDate disbursementDate = operation.getSubmittedOnDate();
        final Money disbursedAmount = operation.getAmount();
        final ILoanConfigurationDetails loanProductRelatedDetail = scheduleModel.loanProductRelatedDetail();
        final List<RepaymentPeriod> existingRepaymentPeriods = scheduleModel.repaymentPeriods();
        final int numberOfRepayments = loanProductRelatedDetail.getNumberOfRepayments();

        int firstOverlapIndex = existingRepaymentPeriods.size();
        for (int i = 0; i < existingRepaymentPeriods.size(); i++) {
            final RepaymentPeriod period = existingRepaymentPeriods.get(i);
            if (isInPeriodFromInclusiveToExclusive(disbursementDate, period.getFromDate(), period.getDueDate())) {
                firstOverlapIndex = i;
                break;
            }
        }

        final int extrasToAdd = numberOfRepayments - (existingRepaymentPeriods.size() - firstOverlapIndex);
        if (extrasToAdd > 0) {
            updateModel(scheduleModel, generateFullTermTrancheExtraPeriods(scheduleModel, extrasToAdd), LocalDateInterval::startDate,
                    LocalDateInterval::endDate);
        }

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>(numberOfRepayments);
        for (int i = 0; i < numberOfRepayments; i++) {
            final RepaymentPeriod existingPeriod = existingRepaymentPeriods.get(firstOverlapIndex + i);
            expectedRepaymentPeriods.add(LoanScheduleModelRepaymentPeriod.repayment(i + 1, existingPeriod.getFromDate(),
                    existingPeriod.getDueDate(), null, null, null, null, null, null, false, mc));
        }

        final LoanApplicationTerms loanApplicationTerms = buildLoanApplicationTerms(loanProductRelatedDetail, disbursedAmount, mc);
        final ProgressiveLoanInterestScheduleModel temporaryScheduleModel = generateTemporaryScheduleModel(expectedRepaymentPeriods,
                loanApplicationTerms, mc, disbursementDate);
        mergeNewScheduleModelWithExistingOne(scheduleModel, temporaryScheduleModel, operation, firstOverlapIndex);
    }

    /**
     * Periods appended after maturity for a full-term tranche. Due dates are generated relative to the latest existing
     * due date that was not shortened to a month end (seed.plusMonths(k), like
     * {@link #generateAdditionalRepaymentPeriodDueDates}), so the schedule keeps its due day (e.g. 31st) whether it is
     * anchored on the start date, on repaymentsStartingFromDate or on a re-age start date.
     */
    private List<LocalDateInterval> generateFullTermTrancheExtraPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final int extrasToAdd) {
        final List<RepaymentPeriod> repaymentPeriods = scheduleModel.repaymentPeriods();
        int seedIndex = repaymentPeriods.size() - 1;
        while (seedIndex > 0 && isPossiblyShortenedToMonthEnd(repaymentPeriods.get(seedIndex).getDueDate())) {
            seedIndex--;
        }
        final Function<Long, LocalDate> dueDateFromSeed = scheduleModel
                .resolveRepaymentPeriodLengthGeneratorFunction(repaymentPeriods.get(seedIndex).getDueDate());
        final int repayEvery = scheduleModel.loanProductRelatedDetail().getRepayEvery();
        final int periodsAfterSeed = repaymentPeriods.size() - 1 - seedIndex;

        final List<LocalDateInterval> extraPeriods = new ArrayList<>(extrasToAdd);
        LocalDate fromDate = scheduleModel.getMaturityDate();
        for (int i = 1; i <= extrasToAdd; i++) {
            final LocalDate dueDate = dueDateFromSeed.apply((long) (periodsAfterSeed + i) * repayEvery);
            extraPeriods.add(LocalDateInterval.create(fromDate, dueDate));
            fromDate = dueDate;
        }
        return extraPeriods;
    }

    private static boolean isPossiblyShortenedToMonthEnd(final LocalDate date) {
        return date.getDayOfMonth() < 31 && date.getDayOfMonth() == date.lengthOfMonth();
    }

    private LoanApplicationTerms buildLoanApplicationTerms(final ILoanConfigurationDetails loanProductRelatedDetail,
            final Money disbursedAmount, final MathContext mc) {
        return new LoanApplicationTerms.Builder()
                // Loan basics
                .currency(loanProductRelatedDetail.getCurrencyData()).principal(disbursedAmount).downPaymentPercentage(ZERO)
                .inArrearsTolerance(Money.zero(loanProductRelatedDetail.getCurrencyData()))
                // Term & frequency
                .loanTermFrequency(loanProductRelatedDetail.getNumberOfRepayments())
                .loanTermPeriodFrequencyType(loanProductRelatedDetail.getRepaymentPeriodFrequencyType())
                .numberOfRepayments(loanProductRelatedDetail.getNumberOfRepayments())
                .repaymentEvery(loanProductRelatedDetail.getRepayEvery())
                .repaymentPeriodFrequencyType(loanProductRelatedDetail.getRepaymentPeriodFrequencyType())
                .firstRepaymentDayOfMonth(loanProductRelatedDetail.getFirstRepaymentDayOfMonth())
                .secondRepaymentDayOfMonth(loanProductRelatedDetail.getSecondRepaymentDayOfMonth())
                // Interest configuration
                .interestRatePerPeriod(loanProductRelatedDetail.getAnnualNominalInterestRate())
                .annualNominalInterestRate(loanProductRelatedDetail.getAnnualNominalInterestRate())
                .interestRatePeriodFrequencyType(loanProductRelatedDetail.getRepaymentPeriodFrequencyType())
                .interestMethod(loanProductRelatedDetail.getInterestMethod())
                .interestRecognitionOnDisbursementDate(loanProductRelatedDetail.isInterestRecognitionOnDisbursementDate())
                // Day count conventions
                .daysInMonthType(DaysInMonthType.fromInt(loanProductRelatedDetail.getDaysInMonthType()))
                .daysInYearType(DaysInYearType.fromInt(loanProductRelatedDetail.getDaysInYearType()))
                .daysInYearCustomStrategy(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                .monthEndDueDateStrategy(loanProductRelatedDetail.getMonthEndDueDateStrategy())
                // Flags & options
                .isDownPaymentEnabled(false)
                .allowPartialPeriodInterestCalculation(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation())
                // Technical
                .mc(mc).build();
    }

    private void mergeNewScheduleModelWithExistingOne(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final ProgressiveLoanInterestScheduleModel temporaryScheduleModel, final EmiChangeOperation operation,
            final int firstOverlapIndex) {
        final List<RepaymentPeriod> newPeriods = temporaryScheduleModel.repaymentPeriods();

        if (newPeriods.isEmpty()) {
            return;
        }

        final List<RepaymentPeriod> existingRepaymentPeriods = scheduleModel.repaymentPeriods();

        scheduleModel.changeOutstandingBalanceAndUpdateInterestPeriods(operation.getSubmittedOnDate(), operation.getAmount(),
                scheduleModel.zero(), scheduleModel.zero());

        for (int i = 0; i < newPeriods.size(); i++) {
            final RepaymentPeriod newPeriod = newPeriods.get(i);
            final Money newPrincipal = newPeriod.getDuePrincipal();
            final Money newInterest = newPeriod.getDueInterest();

            // Extras beyond maturity were already appended, so every new period has an existing counterpart.
            final RepaymentPeriod existingRepaymentPeriod = existingRepaymentPeriods.get(firstOverlapIndex + i);
            existingRepaymentPeriod.setEmi(existingRepaymentPeriod.getEmi().add(newPrincipal.add(newInterest)));
            existingRepaymentPeriod.setOriginalEmi(existingRepaymentPeriod.getEmi());
            calculateRateFactorForRepaymentPeriod(existingRepaymentPeriod, scheduleModel);
        }

        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, operation.getSubmittedOnDate());
    }

    private LocalDate getEffectiveRepaymentDueDate(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final RepaymentPeriod changedRepaymentPeriod, final LocalDate operationDueDate) {
        final boolean isRelatedToNextRepaymentPeriod = changedRepaymentPeriod.getDueDate().isEqual(operationDueDate);
        if (isRelatedToNextRepaymentPeriod) {
            final Optional<RepaymentPeriod> nextRepaymentPeriod = scheduleModel.repaymentPeriods().stream()
                    .filter(repaymentPeriod -> changedRepaymentPeriod.equals(repaymentPeriod.getPrevious().orElse(null))).findFirst();
            if (nextRepaymentPeriod.isPresent()) {
                return nextRepaymentPeriod.get().getDueDate();
            }
            // Currently N+1 scenario is not supported. Disbursement on Last Repayment due date affects the last
            // repayment period.
        }
        return changedRepaymentPeriod.getDueDate();
    }

    /**
     * Add capitalized income to Interest Period
     */
    @Override
    public void addCapitalizedIncome(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate transactionDueDate,
            final Money transactionAmount) {
        addCapitalizedIncome(scheduleModel, EmiChangeOperation.capitalizedIncome(transactionDueDate, transactionAmount));
    }

    private void addCapitalizedIncome(final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation) {
        scheduleModel.repaymentPeriods().stream().filter(rp -> !operation.getSubmittedOnDate().isAfter(rp.getFromDate()))
                .forEach(rp -> rp.setTotalCapitalizedIncomeAmount(rp.getTotalCapitalizedIncomeAmount().plus(operation.getAmount())));

        scheduleModel.changeOutstandingBalanceAndUpdateInterestPeriods(operation.getSubmittedOnDate(), scheduleModel.zero(),
                scheduleModel.zero(), operation.getAmount()).ifPresent((repaymentPeriod) -> {
                    calculateEMIValueAndRateFactors(
                            getEffectiveRepaymentDueDate(scheduleModel, repaymentPeriod, operation.getSubmittedOnDate()), scheduleModel,
                            operation);
                });
    }

    @Override
    public void changeInterestRate(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate newInterestSubmittedOnDate,
            final BigDecimal newInterestRate) {
        changeInterestRate(scheduleModel, EmiChangeOperation.changeInterestRate(newInterestSubmittedOnDate, newInterestRate));
    }

    @Override
    public void addRepaymentPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate submittedOnDate,
            final int numberOfRepaymentPeriodsToAdd, final List<ProcessedTransactionData> alreadyProcessedTransactions) {
        addRepaymentPeriods(scheduleModel,
                EmiChangeOperation.addRepaymentPeriods(submittedOnDate, scheduleModel.zero(), numberOfRepaymentPeriodsToAdd),
                alreadyProcessedTransactions);
    }

    private void addRepaymentPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation,
            final List<ProcessedTransactionData> alreadyProcessedTransactions) {
        final Optional<LoanReAgeParameterData> reAgeTransactionParameter = alreadyProcessedTransactions.stream()
                .filter(ProcessedTransactionData::isReAge).findFirst().flatMap(ProcessedTransactionData::getReAgeParameterOptional);
        final LocalDate seedDate = reAgeTransactionParameter.map(LoanReAgeParameterData::getStartDate).orElse(scheduleModel.getStartDate());
        final int repaymentPeriodCount = reAgeTransactionParameter.map(param -> param.getNumberOfInstallments() - 1)
                .orElse(scheduleModel.repaymentPeriods().size());

        final LocalDate interestRateChangeEffectiveDate = operation.getSubmittedOnDate().minusDays(1);

        final List<LocalDateInterval> periods2 = generateAdditionalRepaymentPeriodDueDates(scheduleModel, operation.getPeriodsToAdd(),
                repaymentPeriodCount, scheduleModel.resolveRepaymentPeriodLengthGeneratorFunction(seedDate));
        updateModel(scheduleModel, periods2, LocalDateInterval::startDate, LocalDateInterval::endDate);

        scheduleModel
                .changeOutstandingBalanceAndUpdateInterestPeriods(interestRateChangeEffectiveDate, scheduleModel.zero(),
                        scheduleModel.zero(), scheduleModel.zero())
                .ifPresent(repaymentPeriod -> calculateEMIValueAndRateFactors(
                        getEffectiveRepaymentDueDate(scheduleModel, repaymentPeriod, interestRateChangeEffectiveDate), scheduleModel,
                        operation));
    }

    public <T> void updateModel(ProgressiveLoanInterestScheduleModel scheduleModel, List<T> updateExpectedRepaymentPeriods,
            Function<T, LocalDate> from, Function<T, LocalDate> to) {
        final ILoanConfigurationDetails loanProductRelatedDetail = scheduleModel.loanProductRelatedDetail();
        MathContext mc = scheduleModel.mc();
        final Money zero = Money.zero(loanProductRelatedDetail.getCurrencyData(), mc);
        final AtomicReference<RepaymentPeriod> prev = new AtomicReference<>();
        RepaymentPeriod originalLAstRepaymentPeriod = scheduleModel.getLastRepaymentPeriod();
        prev.set(originalLAstRepaymentPeriod);
        List<RepaymentPeriod> repaymentPeriods = updateExpectedRepaymentPeriods.stream().map(e -> {
            RepaymentPeriod rp = RepaymentPeriod.create(prev.get(), from.apply(e), to.apply(e), zero, mc, loanProductRelatedDetail);
            rp.setTotalDisbursedAmount(originalLAstRepaymentPeriod.getTotalDisbursedAmount());
            rp.setTotalCapitalizedIncomeAmount(originalLAstRepaymentPeriod.getTotalCapitalizedIncomeAmount());
            prev.set(rp);
            return rp;
        }).toList();
        scheduleModel.repaymentPeriods().addAll(repaymentPeriods);
    }

    List<LocalDateInterval> generateAdditionalRepaymentPeriodDueDates(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final int periods, final int existingRepayments, Function<Long, LocalDate> repaymentPeriodLengthResolver) {
        final List<LocalDateInterval> expectedRepaymentPeriods = new ArrayList<>();
        Integer repayEvery = scheduleModel.loanProductRelatedDetail().getRepayEvery();
        IntStream.range(existingRepayments, existingRepayments + periods).forEach(
                i -> expectedRepaymentPeriods.add(LocalDateInterval.create(repaymentPeriodLengthResolver.apply((long) i * repayEvery),
                        repaymentPeriodLengthResolver.apply((long) (i + 1) * repayEvery))));
        return expectedRepaymentPeriods;
    }

    private void changeInterestRate(final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation) {
        final LocalDate interestRateChangeEffectiveDate = operation.getSubmittedOnDate().minusDays(1);
        scheduleModel.addInterestRate(interestRateChangeEffectiveDate, operation.getInterestRate());
        scheduleModel
                .changeOutstandingBalanceAndUpdateInterestPeriods(interestRateChangeEffectiveDate, scheduleModel.zero(),
                        scheduleModel.zero(), scheduleModel.zero())
                .ifPresent(repaymentPeriod -> calculateEMIValueAndRateFactors(
                        getEffectiveRepaymentDueDate(scheduleModel, repaymentPeriod, interestRateChangeEffectiveDate), scheduleModel,
                        operation));
    }

    @Override
    public void addBalanceCorrection(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate balanceCorrectionDate,
            Money balanceCorrectionAmount) {
        scheduleModel.changeOutstandingBalanceAndUpdateInterestPeriods(balanceCorrectionDate, scheduleModel.zero(), balanceCorrectionAmount,
                scheduleModel.zero()).ifPresent(repaymentPeriod -> {
                    calculateRateFactorForRepaymentPeriod(repaymentPeriod, scheduleModel);
                    calculateOutstandingBalance(scheduleModel);
                    calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, balanceCorrectionDate);
                });
    }

    public void addOverdueBalanceCorrection(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate correctionDate,
            final Money overdueAmount) {
        scheduleModel
                .changeOutstandingBalanceAndUpdateInterestPeriods(correctionDate, scheduleModel.zero(), overdueAmount, scheduleModel.zero())
                .ifPresent(repaymentPeriod -> {
                    scheduleModel.recordOverdueCorrection(correctionDate, overdueAmount, repaymentPeriod.getDueDate());
                    calculateRateFactorForRepaymentPeriod(repaymentPeriod, scheduleModel);
                    calculateOutstandingBalance(scheduleModel);
                    calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, correctionDate);
                });
    }

    @Override
    public void payInterest(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate repaymentPeriodFromDate,
            LocalDate repaymentPeriodDueDate, LocalDate transactionDate, Money interestAmount) {
        Optional<RepaymentPeriod> repaymentPeriod = findRepaymentPeriod(scheduleModel, repaymentPeriodFromDate, repaymentPeriodDueDate);

        Optional<RepaymentPeriod> latestNotLastOpenRepaymentPeriodBeforeDate = getLatestNotLastOpenRepaymentPeriodBeforeDate(scheduleModel,
                transactionDate);
        if (latestNotLastOpenRepaymentPeriodBeforeDate.isPresent() && repaymentPeriod.equals(latestNotLastOpenRepaymentPeriodBeforeDate)) {
            calculateUnrecognizedInterestTillDateOnScheduleModelCopyAndDefer(scheduleModel,
                    latestNotLastOpenRepaymentPeriodBeforeDate.get(), transactionDate);
        }
        // Amend payment amount if outstanding is lower
        Money amendedInterestAmount = null;
        if (scheduleModel.getTotalPaidInterest().plus(interestAmount).isGreaterThan(scheduleModel.getTotalDueInterest())) {
            amendedInterestAmount = scheduleModel.getTotalDueInterest().minus(scheduleModel.getTotalPaidInterest());
        }
        Money finalInterestAmount = amendedInterestAmount != null ? amendedInterestAmount : interestAmount;

        repaymentPeriod.ifPresent(rp -> rp.addPaidInterestAmount(finalInterestAmount));
        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, transactionDate);
    }

    @Override
    public void payPrincipal(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate repaymentPeriodFromDate,
            LocalDate repaymentPeriodDueDate, LocalDate transactionDate, Money principalAmount) {
        if (MathUtil.isEmpty(principalAmount)) {
            return;
        }
        Optional<RepaymentPeriod> repaymentPeriod = findRepaymentPeriod(scheduleModel, repaymentPeriodFromDate, repaymentPeriodDueDate);
        // Amend payment amount if outstanding is lower
        Money amendedPrincipalAmount = null;
        if (scheduleModel.getTotalPaidPrincipal().plus(principalAmount)
                .isGreaterThan(scheduleModel.getTotalDuePrincipal().plus(scheduleModel.getTotalCreditedPrincipal()))) {
            amendedPrincipalAmount = scheduleModel.getTotalDuePrincipal().minus(scheduleModel.getTotalPaidPrincipal());
        }
        Money finalPrincipalAmount = amendedPrincipalAmount != null ? amendedPrincipalAmount : principalAmount;
        repaymentPeriod.ifPresent(rp -> rp.addPaidPrincipalAmount(finalPrincipalAmount));
        // If it is paid late, we need to calculate with the period due date
        LocalDate balanceCorrectionDate = DateUtils.isBefore(repaymentPeriodDueDate, transactionDate) ? repaymentPeriodDueDate
                : transactionDate;
        addBalanceCorrection(scheduleModel, balanceCorrectionDate, principalAmount.negated());
        long notFullyRepaidRepaymentPeriodCount = scheduleModel.repaymentPeriods().stream().filter(rp -> !rp.isFullyPaid()).count();
        boolean multiplePeriodsAreUnpaid = notFullyRepaidRepaymentPeriodCount > 1L;
        if (scheduleModel.isEMIRecalculationEnabled()) {
            repaymentPeriod.ifPresent(rp -> {
                // If any period total paid > calculated EMI, then set EMI to total paid -> effectively it is marked as
                // fully paid
                if (multiplePeriodsAreUnpaid) {
                    boolean transactionDateIsBefore = transactionDate.isBefore(repaymentPeriod.get().getFromDate());
                    if (transactionDateIsBefore
                            && rp.getTotalPaidAmount().isGreaterThan(rp.getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest())) {
                        rp.setEmi(rp.getTotalPaidAmount().minus(rp.getTotalCreditedAmount()));
                    } else if (transactionDateIsBefore
                            && rp.getTotalPaidAmount().isEqualTo(rp.getOriginalEmi().add(rp.getTotalCreditedAmount()))) {
                        rp.setEmi(rp.getTotalPaidAmount().minus(rp.getTotalCreditedAmount()));
                    }
                }
                // Use the payment date, not the due date of the period. With the due date, a late payment removes the
                // late interest from the schedule.
                calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, transactionDate);
            });
        }
    }

    private Optional<RepaymentPeriod> getLatestNotLastOpenRepaymentPeriodBeforeDate(ProgressiveLoanInterestScheduleModel scheduleModel,
            LocalDate transactionDate) {
        List<RepaymentPeriod> unpaidRepaymentPeriods = scheduleModel.repaymentPeriods() //
                .stream() //
                .filter(rp -> !rp.isFullyPaid()) //
                .toList(); //

        if (CollectionUtils.isEmpty(unpaidRepaymentPeriods)
                || unpaidRepaymentPeriods.getLast().equals(scheduleModel.repaymentPeriods().getLast())) {
            return Optional.empty();
        }

        RepaymentPeriod latestNotLastOpenRepaymentPeriod = unpaidRepaymentPeriods.getLast();
        if (DateUtils.isBefore(transactionDate, latestNotLastOpenRepaymentPeriod.getDueDate())) {
            return Optional.empty();
        }

        return Optional.of(latestNotLastOpenRepaymentPeriod);
    }

    private void addCreditedAmountsToInterestPeriod(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate transactionDate,
            Money creditedPrincipalAmount, Money creditedInterestAmount) {
        scheduleModel.repaymentPeriods().stream().filter(checkRepaymentPeriodIsInCreditRange(scheduleModel, transactionDate)).findFirst()
                .flatMap(repaymentPeriod -> repaymentPeriod.getInterestPeriods().stream()
                        .filter(interestPeriod -> interestPeriod.getFromDate().equals(transactionDate)).reduce((v1, v2) -> v2))
                .ifPresent(interestPeriod -> {
                    interestPeriod.addCreditedPrincipalAmount(creditedPrincipalAmount);
                    interestPeriod.addCreditedInterestAmount(creditedInterestAmount);
                });
    }

    @Nonnull
    private static Predicate<RepaymentPeriod> checkRepaymentPeriodIsInCreditRange(ProgressiveLoanInterestScheduleModel scheduleModel,
            LocalDate transactionDate) {
        return repaymentPeriod -> scheduleModel.isLastRepaymentPeriod(repaymentPeriod)
                ? !transactionDate.isBefore(repaymentPeriod.getFromDate()) && !transactionDate.isAfter(repaymentPeriod.getDueDate())
                : !transactionDate.isBefore(repaymentPeriod.getFromDate()) && transactionDate.isBefore(repaymentPeriod.getDueDate());
    }

    @Override
    public void creditPrincipal(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate transactionDate,
            Money creditedPrincipalAmount) {
        addCredit(scheduleModel, transactionDate, creditedPrincipalAmount, scheduleModel.zero());
    }

    @Override
    public void creditInterest(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate transactionDate,
            Money creditedInterestAmount) {
        addCredit(scheduleModel, transactionDate, scheduleModel.zero(), creditedInterestAmount);
    }

    private void addCredit(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate transactionDate, Money creditedPrincipalAmount,
            Money creditedInterestAmount) {
        if (creditedPrincipalAmount.isGreaterThanZero() || creditedInterestAmount.isGreaterThanZero()) {
            keepPaidInterestOnLaterPeriods(scheduleModel, transactionDate);
        }
        scheduleModel.changeOutstandingBalanceAndUpdateInterestPeriods(transactionDate, scheduleModel.zero(), creditedPrincipalAmount,
                scheduleModel.zero()).ifPresent(repaymentPeriod -> {
                    addCreditedAmountsToInterestPeriod(scheduleModel, transactionDate, creditedPrincipalAmount, creditedInterestAmount);
                    calculateRateFactorForRepaymentPeriod(repaymentPeriod, scheduleModel);
                    calculateOutstandingBalance(scheduleModel);
                    calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, transactionDate);
                });
    }

    /**
     * A completed period gives its remaining interest to the next period. An early payment can pay this interest on a
     * later period. A credit, for example a chargeback, then opens the completed period again, and this period
     * calculates the same interest again.
     * <p>
     * The part that is already paid stays on the later periods, so that the borrower does not pay it two times. The
     * part that is not paid returns to the opened period.
     */
    private void keepPaidInterestOnLaterPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate creditDate) {
        final RepaymentPeriod openedPeriod = scheduleModel.findRepaymentPeriodForBalanceChange(creditDate).orElse(null);
        if (openedPeriod == null || openedPeriod.isInterestPaymentGrace() || openedPeriod.isInterestMovedUpward()
                || openedPeriod.isInterestMovedDownward()) {
            return;
        }
        final MathContext mc = scheduleModel.mc();
        Money remainingInterest = openedPeriod.getUnrecognizedInterest();
        for (RepaymentPeriod period : scheduleModel.repaymentPeriods()) {
            if (remainingInterest.isZero()) {
                return;
            }
            if (period.getFromDate().isBefore(openedPeriod.getDueDate())) {
                continue;
            }
            final Money alreadyReceived = MathUtil.negativeToZero(period.getInterestMovedToOtherPeriod().negated(), mc);
            final Money paidPart = MathUtil.min(remainingInterest,
                    MathUtil.negativeToZero(period.getPaidInterest().minus(alreadyReceived, mc), mc), false);
            openedPeriod.setInterestMovedToOtherPeriod(openedPeriod.getInterestMovedToOtherPeriod().plus(paidPart, mc));
            period.setInterestMovedToOtherPeriod(period.getInterestMovedToOtherPeriod().minus(paidPart, mc));
            remainingInterest = remainingInterest.minus(paidPart, mc);
        }
    }

    /**
     * This method gives back the maximum of the due principal and maximum of the due interest for a requested day.
     */
    @Override
    @NotNull
    public PeriodDueDetails getDueAmounts(@NotNull ProgressiveLoanInterestScheduleModel scheduleModel, @NotNull LocalDate periodFromDate,
            @NotNull LocalDate periodDueDate, @NotNull LocalDate targetDate) {

        ProgressiveLoanInterestScheduleModel recalculatedScheduleModelTillDate = recalculateScheduleModelTillDate(scheduleModel,
                targetDate);

        // Installments which are not represented in the interest schedule model - down payment and additional
        // installments - must never reach the EMI calculator. Fail with a domain error carrying the offending period
        // instead of letting a bare NoSuchElementException escape as an unmapped internal server error.
        RepaymentPeriod repaymentPeriod = recalculatedScheduleModelTillDate
                .findRepaymentPeriodByFromAndDueDate(periodFromDate, periodDueDate)
                .orElseThrow(() -> new LoanTransactionProcessingException(
                        String.format("No repayment period found in the interest schedule model for the period from %s to %s",
                                periodFromDate, periodDueDate),
                        periodFromDate, periodDueDate));

        long notFullyRepaidRepaymentPeriodCount = recalculatedScheduleModelTillDate.repaymentPeriods().stream()
                .filter(rp -> !rp.isFullyPaid()).count();

        boolean isVertical = scheduleModel.loanProductRelatedDetail()
                .getLoanScheduleProcessingType() == LoanScheduleProcessingType.VERTICAL;

        adjustEmiIfRequired(repaymentPeriod, recalculatedScheduleModelTillDate, targetDate, notFullyRepaidRepaymentPeriodCount,
                scheduleModel);

        Money duePrincipal = isVertical && notFullyRepaidRepaymentPeriodCount > 1
                ? repaymentPeriod.getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest()
                : repaymentPeriod.getDuePrincipal();

        Money dueInterest = repaymentPeriod.getDueInterest();

        if (!isVertical) {
            return new PeriodDueDetails(repaymentPeriod.getEmi(), duePrincipal, dueInterest);
        }

        Money calculatedDuePrincipal = capDueAmount(duePrincipal, recalculatedScheduleModelTillDate.getTotalDuePrincipal(),
                recalculatedScheduleModelTillDate.getTotalPaidPrincipal(), repaymentPeriod.getPaidPrincipal());

        Money calculatedDueInterest = capDueAmount(dueInterest, recalculatedScheduleModelTillDate.getTotalDueInterest(),
                recalculatedScheduleModelTillDate.getTotalPaidInterest(), repaymentPeriod.getPaidInterest());

        return new PeriodDueDetails(repaymentPeriod.getEmi(), calculatedDuePrincipal, calculatedDueInterest);
    }

    private void adjustEmiIfRequired(RepaymentPeriod repaymentPeriod,
            ProgressiveLoanInterestScheduleModel recalculatedScheduleModelTillDate, LocalDate targetDate,
            long notFullyRepaidRepaymentPeriodCount, ProgressiveLoanInterestScheduleModel sourceScheduleModel) {

        if (targetDate.isAfter(repaymentPeriod.getFromDate())) {
            return;
        }

        if (repaymentPeriod.isReAged()) {
            // A re-aged period carries a contractual EMI: its amortization and payable interest were frozen at
            // re-age time, and the last re-aged period may hold a remainder-cent adjustment on top of the original
            // EMI. Re-deriving it from originalEmi drops that cent and leaves the due amounts one cent below what
            // the repayment schedule installment expects, which starves the horizontal allocation loop (it pays the
            // recalculated amount, the model sync restores the outstanding cent, and the installment is re-selected
            // forever with nothing left to allocate). Restore the EMI from the source model instead.
            sourceScheduleModel.findRepaymentPeriodByFromAndDueDate(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate())
                    .ifPresent(sourcePeriod -> repaymentPeriod.setEmi(sourcePeriod.getEmi()));
            return;
        }

        if (notFullyRepaidRepaymentPeriodCount > 1L) {
            repaymentPeriod.setEmi(repaymentPeriod.getOriginalEmi());

            Money emiAdjustment = MathUtil.negativeToZero(
                    repaymentPeriod.getOutstandingPrincipal().minus(recalculatedScheduleModelTillDate.getTotalOutstandingPrincipal()));

            repaymentPeriod.setEmi(repaymentPeriod.getEmi().minus(emiAdjustment));
            return;
        }

        if (repaymentPeriod.isFullyPaid() && notFullyRepaidRepaymentPeriodCount == 1L) {
            repaymentPeriod.setEmi(MathUtil.min(repaymentPeriod.getOriginalEmi(),
                    recalculatedScheduleModelTillDate.getTotalDuePrincipal()
                            .minus(recalculatedScheduleModelTillDate.getTotalPaidPrincipal()).add(repaymentPeriod.getPaidPrincipal())
                            .add(repaymentPeriod.getDueInterest()),
                    false));
        }
    }

    private Money capDueAmount(Money dueAmount, Money totalDueAmount, Money totalPaidAmount, Money paidAmount) {
        Money maximumAmount = totalDueAmount.minus(totalPaidAmount);
        maximumAmount = maximumAmount.isLessThan(paidAmount) ? paidAmount : maximumAmount;

        return maximumAmount.isLessThan(dueAmount) ? maximumAmount : dueAmount;
    }

    @Override
    @NotNull
    public Money getPeriodInterestTillDate(@NotNull final ProgressiveLoanInterestScheduleModel scheduleModel,
            @NotNull final LocalDate periodFromDate, @NotNull final LocalDate periodDueDate, @NotNull final LocalDate targetDate,
            final boolean includeCreditedInterest, final boolean fixedInterestTillDate) {
        final ProgressiveLoanInterestScheduleModel recalculatedScheduleModelTillDate = recalculateScheduleModelTillDate(scheduleModel,
                targetDate);
        final MathContext mc = recalculatedScheduleModelTillDate.mc();
        // Additional installments have no matching repayment period in the model,
        // so throw a descriptive exception instead of a bare NoSuchElementException.
        final RepaymentPeriod repaymentPeriod = recalculatedScheduleModelTillDate
                .findRepaymentPeriodByFromAndDueDate(periodFromDate, periodDueDate)
                .orElseThrow(() -> new LoanTransactionProcessingException(
                        String.format("No repayment period found in the interest schedule model for the period from %s to %s",
                                periodFromDate, periodDueDate),
                        periodFromDate, periodDueDate));
        // A later period can contain a part of this interest, but the borrower owes it for the time before this date
        final Money movedToLaterPeriods = recalculatedScheduleModelTillDate.getInterestMovedToLaterPeriods(repaymentPeriod);
        final Money movedByEarlierPeriods = repaymentPeriod.getPrevious().map(previous -> MathUtil
                .min(recalculatedScheduleModelTillDate.getInterestMovedToLaterPeriods(previous), movedToLaterPeriods, false))
                .orElseGet(recalculatedScheduleModelTillDate::zero);
        repaymentPeriod.setInterestMovedToOtherPeriod(
                repaymentPeriod.getInterestMovedToOtherPeriod().minus(movedToLaterPeriods, mc).plus(movedByEarlierPeriods, mc));
        Money calculatedDueInterest = repaymentPeriod.getCalculatedDueInterest().plus(movedByEarlierPeriods, mc);
        if (fixedInterestTillDate) {
            calculatedDueInterest = MathUtil.negativeToZero(
                    calculatedDueInterest.minus(repaymentPeriod.getFixedInterest()).add(repaymentPeriod.calculateFixedInterestTillDate()),
                    mc);
        }
        return includeCreditedInterest ? calculatedDueInterest : calculatedDueInterest.minus(repaymentPeriod.getCreditedInterest(), mc);
    }

    @Override
    public Money getOutstandingLoanBalanceOfPeriod(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate targetDate) {
        ProgressiveLoanInterestScheduleModel recalculatedScheduleModelTillDate = recalculateScheduleModelTillDate(scheduleModel,
                targetDate);
        RepaymentPeriod repaymentPeriod = recalculatedScheduleModelTillDate.findRepaymentPeriod(targetDate).orElseGet(() -> {
            // If target date is after maturity date
            if (targetDate.isAfter(recalculatedScheduleModelTillDate.getLastRepaymentPeriod().getDueDate())) {
                return recalculatedScheduleModelTillDate.getLastRepaymentPeriod();
            } else {
                // if target date is before 1st disbursement date, we use 1st repayment period
                return recalculatedScheduleModelTillDate.repaymentPeriods().getFirst();
            }
        });

        return repaymentPeriod.getOutstandingLoanBalance();
    }

    @Override
    public OutstandingDetails getOutstandingAmountsTillDate(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate targetDate) {
        return getOutstandingAmountsTillDate(scheduleModel, targetDate, false);
    }

    @Override
    public OutstandingDetails getOutstandingAmountsTillDate(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate targetDate,
            boolean fixedInterestTillDate) {
        MathContext mc = scheduleModel.mc();
        ProgressiveLoanInterestScheduleModel scheduleModelCopy = scheduleModel.deepCopy(mc);
        calculateRateFactorForScheduleTillDateInclusive(scheduleModelCopy, targetDate);
        calculateOutstandingBalance(scheduleModelCopy);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModelCopy, targetDate);
        if (fixedInterestTillDate) {
            // Scaled last on purpose: the EMI pass uses fixed interest as a floor (paid principal + fixed interest),
            // so scaling before it would let a reporting-only adjustment lower that floor and with it the EMI cap on
            // the reported due interest.
            scaleFixedInterestTillDate(scheduleModelCopy, targetDate);
        }

        Money totalOutstandingPrincipal = MathUtil
                .negativeToZero(scheduleModelCopy.getTotalDuePrincipal().minus(scheduleModelCopy.getTotalPaidPrincipal()));
        Money totalOutstandingInterest = MathUtil
                .negativeToZero(scheduleModelCopy.getTotalDueInterest().minus(scheduleModelCopy.getTotalPaidInterest()));
        return new OutstandingDetails(totalOutstandingPrincipal, totalOutstandingInterest);
    }

    @Override
    public void calculateRateFactorForRepaymentPeriod(final RepaymentPeriod repaymentPeriod,
            final ProgressiveLoanInterestScheduleModel scheduleModel) {
        repaymentPeriod.getInterestPeriods().forEach(interestPeriod -> {
            interestPeriod.setRateFactor(calculateRateFactorPerPeriod(scheduleModel, repaymentPeriod, interestPeriod.getFromDate(),
                    interestPeriod.getDueDate()));
            interestPeriod.setRateFactorTillPeriodDueDate(calculateRateFactorPerPeriodForInterest(scheduleModel, repaymentPeriod,
                    interestPeriod.getFromDate(), repaymentPeriod.getDueDate()));
        });
    }

    @NotNull
    private ProgressiveLoanInterestScheduleModel recalculateScheduleModelTillDate(
            @NotNull ProgressiveLoanInterestScheduleModel scheduleModel, @NotNull LocalDate targetDate) {
        MathContext mc = scheduleModel.mc();
        ProgressiveLoanInterestScheduleModel scheduleModelCopy = scheduleModel.deepCopy(mc);
        boolean isBeforeFirstDisbursement = targetDate.isBefore(scheduleModelCopy.repaymentPeriods().getFirst().getFromDate());
        boolean isAfterMaturityDate = !targetDate.isBefore(scheduleModelCopy.getLastRepaymentPeriod().getDueDate());
        if (isBeforeFirstDisbursement) {
            scheduleModelCopy.repaymentPeriods().forEach(rp -> scheduleModelCopy.removeInterestPeriods(rp, 0));
            return scheduleModelCopy;
        } else if (isAfterMaturityDate) {
            return scheduleModelCopy;
        } else {
            // targetDate can fall inside an additional installment's range, which has no repayment period,
            // so throw a descriptive exception instead of a bare NoSuchElementException.
            RepaymentPeriod repaymentPeriod = scheduleModelCopy.findRepaymentPeriod(targetDate)
                    .orElseThrow(() -> new LoanTransactionProcessingException(
                            String.format("No repayment period found in the interest schedule model containing the date %s", targetDate),
                            targetDate));

            scheduleModelCopy.repaymentPeriods().forEach(rp -> {
                if (rp.getDueDate().isAfter(targetDate)) {
                    if (rp.equals(repaymentPeriod)) {
                        rp.findInterestPeriod(targetDate).ifPresent(ip -> {
                            scheduleModelCopy.truncateInterestPeriodDueDate(ip, targetDate);
                            int index = rp.getInterestPeriods().indexOf(ip);
                            int nextIdx = index + 1;
                            boolean thereIsInterestPeriodFromDateOnTargetDate = ip.getRepaymentPeriod().getInterestPeriods()
                                    .size() > nextIdx;
                            if (thereIsInterestPeriodFromDateOnTargetDate) {
                                // NOTE: If there is a next interest period with fromDate on the target date
                                // then the related credited amount comes from the next interest period too.
                                InterestPeriod nextInterestPeriod = ip.getRepaymentPeriod().getInterestPeriods().get(nextIdx);
                                ip.addCreditedPrincipalAmount(nextInterestPeriod.getCreditedPrincipal());
                                ip.addCreditedInterestAmount(nextInterestPeriod.getCreditedInterest());
                            }
                            scheduleModelCopy.removeInterestPeriods(ip.getRepaymentPeriod(), nextIdx);
                        });
                    } else if (rp.getPrevious().isPresent() && rp.getPrevious().get().equals(repaymentPeriod)
                            && (rp.getInterestPeriods().getFirst().getCreditedInterest().isGreaterThanZero()
                                    || rp.getInterestPeriods().getFirst().getCreditedPrincipal().isGreaterThanZero())) {
                        // NOTE: we need to check whether there is credited on the 1st interest period of the next
                        // period
                        // if so, we need to retain that interest period, but need to update due date to match with from
                        // date -> 0 interest
                        scheduleModelCopy.truncateInterestPeriodDueDate(rp.getInterestPeriods().getFirst(),
                                rp.getInterestPeriods().getFirst().getFromDate());
                        scheduleModelCopy.removeInterestPeriods(rp, 1);
                    } else {
                        scheduleModelCopy.removeInterestPeriods(rp, 0);
                    }
                }
            });
            calculateRateFactorForPeriods(scheduleModelCopy.repaymentPeriods(), scheduleModelCopy);
            calculateOutstandingBalance(scheduleModelCopy);
            calculateLastUnpaidRepaymentPeriodEMI(scheduleModelCopy, targetDate);
        }
        return scheduleModelCopy;
    }

    private void calculateEMIValueAndRateFactorsForFlatInterestMethod(final LocalDate calculateFromRepaymentPeriodDueDate,
            final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation) {
        final List<RepaymentPeriod> relatedRepaymentPeriods = scheduleModel.getRelatedRepaymentPeriods(calculateFromRepaymentPeriodDueDate);
        applyInterestMoratoriumIfRequired(scheduleModel);
        calculateRateFactorForPeriods(relatedRepaymentPeriods, scheduleModel);
        if (relatedRepaymentPeriods.isEmpty()) {
            return;
        }
        calculateEMIOnActualModelWithFlatInterestMethod(relatedRepaymentPeriods, scheduleModel);
        applyPrincipalMoratoriumIfRequired(relatedRepaymentPeriods, scheduleModel);
    }

    /**
     * Calculate Equal Monthly Installment value and Rate Factor -1 values for calculate Interest
     */
    private void calculateEMIValueAndRateFactors(final LocalDate calculateFromRepaymentPeriodDueDate,
            final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation) {
        switch (scheduleModel.loanProductRelatedDetail().getInterestMethod()) {
            case FLAT ->
                calculateEMIValueAndRateFactorsForFlatInterestMethod(calculateFromRepaymentPeriodDueDate, scheduleModel, operation);
            case DECLINING_BALANCE -> calculateEMIValueAndRateFactorsForDecliningBalanceInterestMethod(calculateFromRepaymentPeriodDueDate,
                    scheduleModel, operation);
            default -> throw new UnsupportedOperationException(
                    "Unsupported interest method: " + scheduleModel.loanProductRelatedDetail().getInterestMethod());
        }
    }

    private void calculateEMIValueAndRateFactorsForDecliningBalanceInterestMethod(final LocalDate calculateFromRepaymentPeriodDueDate,
            final ProgressiveLoanInterestScheduleModel scheduleModel, final EmiChangeOperation operation) {
        final List<RepaymentPeriod> relatedRepaymentPeriods = scheduleModel.getRelatedRepaymentPeriods(calculateFromRepaymentPeriodDueDate);
        final boolean onlyOnActualModelShouldApply = scheduleModel.isEmpty()
                || operation.getAction() == EmiChangeOperation.Action.INTEREST_RATE_CHANGE
                || operation.getAction() == EmiChangeOperation.Action.ADD_REPAYMENT_PERIODS || scheduleModel.isCopy();

        applyInterestMoratoriumIfRequired(scheduleModel);
        calculateRateFactorForPeriods(relatedRepaymentPeriods, scheduleModel);
        calculateOutstandingBalance(scheduleModel);
        if (onlyOnActualModelShouldApply) {
            calculateEMIOnActualModel(relatedRepaymentPeriods, scheduleModel);
        } else {
            calculateEMIOnNewModelAndMerge(relatedRepaymentPeriods, scheduleModel, operation);
        }
        applyPrincipalMoratoriumIfRequired(relatedRepaymentPeriods, scheduleModel);
        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, calculateFromRepaymentPeriodDueDate);
        if (onlyOnActualModelShouldApply) {
            // Evening-out compares neighboring EMIs. Interest-only grace periods must not be in that list.
            final List<RepaymentPeriod> amortizingRelatedPeriods = relatedRepaymentPeriods.stream()
                    .filter(rp -> !rp.isPrincipalPaymentGrace()).toList();
            if (!amortizingRelatedPeriods.isEmpty()) {
                checkAndAdjustEmiIfNeededOnRelatedRepaymentPeriods(scheduleModel, amortizingRelatedPeriods);
            }
        }
    }

    @Override
    public void updateModelRepaymentPeriodsDuringReAge(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LocalDate reAgePeriodStartDate, final LocalDate reAgeFirstDueDate, final LocalDate targetDate,
            final LoanApplicationTerms loanApplicationTerms, final OutstandingDetails amountsNotInModel, final MathContext mc) {
        liftPrincipalPaymentGrace(scheduleModel);
        final Money futureCreditedPrincipals = scheduleModel.repaymentPeriods().stream()
                .filter(rp -> !rp.getFromDate().isBefore(targetDate)).filter(rp -> rp.getDueDate().isAfter(targetDate))
                .map(RepaymentPeriod::getCreditedPrincipal).reduce(scheduleModel.zero(), Money::add);

        // calculate already paid balances from transaction date
        final OutstandingDetails paidBalancesFromTransactionDate = calculatePaidBalancesAfterDate(scheduleModel, targetDate);

        // A credit of the re-age date is already on the balance, take it off before it is booked again below
        final Money creditedPrincipalOnTargetDate = scheduleModel.repaymentPeriods().stream()
                .filter(rp -> rp.getFromDate().isEqual(targetDate)).flatMap(rp -> rp.getInterestPeriods().stream())
                .filter(ip -> ip.getFromDate().isEqual(targetDate)).map(InterestPeriod::getCreditedPrincipal)
                .reduce(scheduleModel.zero(), Money::add);
        if (creditedPrincipalOnTargetDate.isGreaterThanZero()) {
            scheduleModel.changeOutstandingBalanceAndUpdateInterestPeriods(targetDate, scheduleModel.zero(),
                    creditedPrincipalOnTargetDate.negated(), scheduleModel.zero());
        }

        accelerateMaturityDateTo(scheduleModel, targetDate);

        addCredit(scheduleModel, targetDate, futureCreditedPrincipals, scheduleModel.zero());

        moveOutstandingAmountsFromPeriodsBeforeTransactionDate(scheduleModel, targetDate, false);

        collapseIntermediateStubPeriods(scheduleModel);

        final ProgressiveLoanInterestScheduleModel temporaryReAgedScheduleModel = generateTemporaryScheduleModel(loanApplicationTerms, mc,
                reAgePeriodStartDate, reAgePeriodStartDate);

        attachTemporaryScheduleModelReAgedPeriodsToExistingModel(scheduleModel, temporaryReAgedScheduleModel, reAgeFirstDueDate, targetDate,
                paidBalancesFromTransactionDate, amountsNotInModel);
    }

    @Override
    public boolean recalculateModelOverdueAmountsTillDate(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LocalDate targetDate, boolean prepayAttempt) {
        boolean hasChange = false;
        LocalDate recalculatedTargetDate = DateUtils.isAfter(targetDate, scheduleModel.getLastRepaymentPeriod().getDueDate())
                ? scheduleModel.getLastRepaymentPeriod().getDueDate()
                : targetDate;
        final List<RepaymentPeriod> overdueInstallmentsSortedByInstallmentNumber = findPossiblyOverdueRepaymentPeriods(
                recalculatedTargetDate, scheduleModel);
        if (!overdueInstallmentsSortedByInstallmentNumber.isEmpty()) {
            final RepaymentPeriod lastPeriod = scheduleModel.getLastRepaymentPeriod();
            final RepaymentPeriod currentPeriod = scheduleModel.findRepaymentPeriod(recalculatedTargetDate).orElse(lastPeriod);
            Money overDuePrincipal = scheduleModel.zero();
            Money aggregatedOverDuePrincipal = scheduleModel.zero();
            for (RepaymentPeriod processingPeriod : overdueInstallmentsSortedByInstallmentNumber) {
                // add and subtract outstanding principal
                if (!overDuePrincipal.isZero()) {
                    final boolean currentChanges = adjustOverduePrincipal(recalculatedTargetDate, processingPeriod, overDuePrincipal,
                            aggregatedOverDuePrincipal, scheduleModel, prepayAttempt);

                    hasChange = hasChange || currentChanges;
                }

                overDuePrincipal = processingPeriod.getOutstandingPrincipal();
                aggregatedOverDuePrincipal = aggregatedOverDuePrincipal.add(overDuePrincipal);
            }

            if (!currentPeriod.equals(lastPeriod) || !recalculatedTargetDate.isAfter(lastPeriod.getDueDate())) {
                final boolean currentChanges = adjustOverduePrincipal(recalculatedTargetDate, currentPeriod, overDuePrincipal,
                        aggregatedOverDuePrincipal, scheduleModel, prepayAttempt);
                hasChange = hasChange || currentChanges;

            }
            if (aggregatedOverDuePrincipal.isGreaterThanZero() && (scheduleModel.lastOverdueBalanceChange() == null
                    || scheduleModel.lastOverdueBalanceChange().isBefore(recalculatedTargetDate))) {
                scheduleModel.lastOverdueBalanceChange(recalculatedTargetDate);
            }
        }

        return hasChange;
    }

    @Override
    public Money getOutstandingInterestTillDate(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate tillDate) {
        final ProgressiveLoanInterestScheduleModel recalculatedScheduleModelTillDate = recalculateScheduleModelTillDate(scheduleModel,
                tillDate);
        return recalculatedScheduleModelTillDate.repaymentPeriods().stream()
                .filter(repaymentPeriod -> repaymentPeriod.getFromDate().isBefore(tillDate)).map(RepaymentPeriod::getOutstandingInterest)
                .reduce(scheduleModel.zero(), Money::add);
    }

    @Override
    public void changeDueDate(final ProgressiveLoanInterestScheduleModel scheduleModel, final LoanApplicationTerms loanApplicationTerms,
            final LocalDate targetRepaymentPeriodDueDate, LocalDate newDueDate) {
        final RepaymentPeriod targetRepaymentPeriod = scheduleModel.findRepaymentPeriod(targetRepaymentPeriodDueDate).orElseThrow();
        targetRepaymentPeriod.setDueDate(newDueDate);

        if (!targetRepaymentPeriod.getInterestPeriods().isEmpty()) {
            final InterestPeriod lastInterestPeriod = targetRepaymentPeriod.getInterestPeriods().getLast();
            lastInterestPeriod.setDueDate(newDueDate);
        }

        final int targetRepaymentPeriodIndex = scheduleModel.repaymentPeriods().indexOf(targetRepaymentPeriod);
        final int lastRepaymentPeriodIndex = scheduleModel.repaymentPeriods().size() - 1;
        final LocalDate originalNewDueDate = newDueDate;
        for (int i = targetRepaymentPeriodIndex + 1; i < scheduleModel.repaymentPeriods().size(); ++i) {
            final RepaymentPeriod nextRepaymentPeriod = scheduleModel.repaymentPeriods().get(i);
            nextRepaymentPeriod.setFromDate(newDueDate);

            LocalDate nextRepaymentDate = scheduledDateGenerator.generateNextRepaymentDate(newDueDate, loanApplicationTerms, false);

            if (i == lastRepaymentPeriodIndex && loanApplicationTerms.getFixedLength() != null) {
                nextRepaymentDate = calculateDateForFixedLength(scheduleModel, loanApplicationTerms, targetRepaymentPeriodDueDate,
                        originalNewDueDate);
            }
            nextRepaymentPeriod.setDueDate(nextRepaymentDate);

            if (!nextRepaymentPeriod.getInterestPeriods().isEmpty()) {
                nextRepaymentPeriod.getInterestPeriods().getFirst().setFromDate(newDueDate);
                final InterestPeriod lastInterestPeriod = nextRepaymentPeriod.getInterestPeriods().getLast();
                lastInterestPeriod.setDueDate(nextRepaymentDate);
            }

            newDueDate = nextRepaymentDate;
        }

        final List<RepaymentPeriod> relatedRepaymentPeriods = scheduleModel.getRelatedRepaymentPeriods(targetRepaymentPeriodDueDate);
        calculateRateFactorForPeriods(relatedRepaymentPeriods, scheduleModel);
        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, targetRepaymentPeriodDueDate);
    }

    @Override
    public void updateModelRepaymentPeriodsDuringReAmortization(final ProgressiveLoanInterestScheduleModel model,
            final LocalDate transactionDate) {
        liftPrincipalPaymentGrace(model);
        restoreOverdueBalanceOnFullyPaidPeriod(model, transactionDate);
        returnMovedInterestToLaterPeriods(model);
        moveOutstandingAmountsFromPeriodsBeforeTransactionDate(model, transactionDate, true);
        final List<RepaymentPeriod> reAmortizedPeriods = model.repaymentPeriods().stream()
                .filter(rp -> rp.getDueDate().isAfter(transactionDate)).toList();
        calculateEMIOnActualModel(reAmortizedPeriods, model);
        openLastPeriodIfAllPeriodsAreFullyPaid(model);
        calculateOutstandingBalance(model);
        calculateLastUnpaidRepaymentPeriodEMI(model, transactionDate);
        checkAndAdjustEmiIfNeededOnRelatedRepaymentPeriods(model, reAmortizedPeriods);
    }

    /**
     * If all later periods are already prepaid, no period is unpaid after the overdue amounts move. The moved principal
     * and interest must stay in the schedule, so add them to the last period.
     */
    private void openLastPeriodIfAllPeriodsAreFullyPaid(final ProgressiveLoanInterestScheduleModel model) {
        if (!model.repaymentPeriods().stream().allMatch(RepaymentPeriod::isFullyPaid)) {
            return;
        }
        // The balances changed, so calculate them first. If not, the interest of the last period is not up to date.
        calculateOutstandingBalance(model);
        final MathContext mc = model.mc();
        final RepaymentPeriod lastPeriod = model.getLastRepaymentPeriod();
        final Money movedAmount = MathUtil.negativeToZero(model.getTotalDuePrincipal().minus(model.getTotalPaidPrincipal()), mc)
                .plus(lastPeriod.getUnrecognizedInterest(), mc);
        lastPeriod.setEmi(lastPeriod.getEmi().plus(movedAmount, mc));
    }

    /**
     * The overdue recalculation removes the overdue principal from the balance on the transaction date. The method that
     * moves the outstanding amounts reverses this, but it ignores a fully paid period. If the current period is fully
     * paid, add the overdue principal to the balance again. Without this, the moved principal has no interest after the
     * transaction date.
     */
    private void restoreOverdueBalanceOnFullyPaidPeriod(final ProgressiveLoanInterestScheduleModel model, final LocalDate transactionDate) {
        if (!transactionDate.equals(model.lastOverdueBalanceChange())
                || model.findRepaymentPeriod(transactionDate).filter(RepaymentPeriod::isFullyPaid).isEmpty()) {
            return;
        }
        final Money overduePrincipal = model.repaymentPeriods().stream().filter(rp -> rp.getDueDate().isBefore(transactionDate))
                .map(RepaymentPeriod::getOutstandingPrincipal).reduce(model.zero(), Money::add);
        if (overduePrincipal.isGreaterThanZero()) {
            addOverdueBalanceCorrection(model, transactionDate, overduePrincipal);
        }
    }

    @Override
    public void updateModelRepaymentPeriodsDuringReAmortizationWithEqualInterestSplit(final ProgressiveLoanInterestScheduleModel model,
            final LocalDate transactionDate) {
        liftPrincipalPaymentGrace(model);
        final MathContext mc = model.mc();
        final List<RepaymentPeriod> periodsBeforeTransactionDate = model.repaymentPeriods().stream()
                .filter(rp -> !rp.getDueDate().isAfter(transactionDate) && !rp.isFullyPaid()).toList();

        Money totalAmortizedInterest = model.zero();
        for (RepaymentPeriod rp : periodsBeforeTransactionDate) {
            totalAmortizedInterest = totalAmortizedInterest.add(rp.getDueInterest().minus(rp.getPaidInterest(), mc), mc);
        }

        final List<RepaymentPeriod> futurePeriods = model.repaymentPeriods().stream().filter(rp -> rp.getDueDate().isAfter(transactionDate))
                .toList();

        final int numberOfFuturePeriods = futurePeriods.size();

        Money interestPortionPerPeriod = model.zero();
        if (numberOfFuturePeriods > 0 && totalAmortizedInterest.isGreaterThanZero()) {
            interestPortionPerPeriod = totalAmortizedInterest.dividedBy(numberOfFuturePeriods, mc);
        }

        model.repaymentPeriods().forEach(rp -> rp.getInterestPeriods().forEach(ip -> {
            if (!ip.getBalanceCorrectionAmount().isZero()) {
                ip.addBalanceCorrectionAmount(ip.getBalanceCorrectionAmount().negated());
            }
        }));

        final List<RepaymentPeriod> allPeriods = model.repaymentPeriods();
        for (int i = 0; i < allPeriods.size(); i++) {
            final RepaymentPeriod rp = allPeriods.get(i);
            if (rp.isFullyPaid() && !rp.getDueDate().isAfter(transactionDate)) {
                Money nextPeriodCreditedPrincipal = model.zero();
                if (i + 1 < allPeriods.size()) {
                    nextPeriodCreditedPrincipal = allPeriods.get(i + 1).getCreditedPrincipal();
                }
                final Money effectivePaidPrincipal = rp.getPaidPrincipal().minus(nextPeriodCreditedPrincipal, mc);
                if (effectivePaidPrincipal.isGreaterThanZero()) {
                    final InterestPeriod lastInterestPeriod = rp.getInterestPeriods().getLast();
                    lastInterestPeriod.addBalanceCorrectionAmount(effectivePaidPrincipal.negated());
                }
            }
        }

        moveOutstandingAmountsFromPeriodsBeforeTransactionDateForEqualInterestSplit(periodsBeforeTransactionDate, transactionDate);

        calculateRateFactorForPeriods(futurePeriods, model);

        for (final RepaymentPeriod futurePeriod : futurePeriods) {
            futurePeriod.setFixedInterest(MathUtil.plus(futurePeriod.getFixedInterest(), interestPortionPerPeriod, mc));
        }

        calculateEMIOnActualModel(futurePeriods, model);
        calculateOutstandingBalance(model);
        calculateLastUnpaidRepaymentPeriodEMI(model, transactionDate);
        checkAndAdjustEmiIfNeededOnRelatedRepaymentPeriods(model, futurePeriods);
    }

    private void moveOutstandingAmountsFromPeriodsBeforeTransactionDateForEqualInterestSplit(
            final List<RepaymentPeriod> periodsBeforeTransactionDate, final LocalDate transactionDate) {
        periodsBeforeTransactionDate.forEach(rp -> {
            rp.getInterestPeriods().stream().filter(ip -> ip.getDueDate().isEqual(transactionDate)).forEach(ip -> {
                if (!ip.getBalanceCorrectionAmount().isZero()) {
                    ip.addBalanceCorrectionAmount(ip.getBalanceCorrectionAmount().negated());
                }
            });
            final InterestPeriod lastInterestPeriod = rp.getInterestPeriods().getLast();
            Money paidPrincipal = rp.getPaidPrincipal();
            if (paidPrincipal.isGreaterThanZero()) {
                lastInterestPeriod.addBalanceCorrectionAmount(paidPrincipal.negated());
            }
            rp.setEmi(rp.getTotalPaidAmount());
            rp.moveOutstandingDueToReAging();
            rp.setInterestMovedDownward(true);
        });
    }

    private LocalDate calculateDateForFixedLength(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LoanApplicationTerms loanApplicationTerms, final LocalDate targetRepaymentPeriodDueDate, final LocalDate newDueDate) {
        final long variationDays = DateUtils.getDifferenceInDays(targetRepaymentPeriodDueDate, newDueDate);
        final LocalDate repaymentStartDate = scheduleModel.repaymentPeriods().getFirst().getFromDate();

        return switch (loanApplicationTerms.getRepaymentPeriodFrequencyType()) {
            case DAYS -> repaymentStartDate.plusDays(loanApplicationTerms.getFixedLength() + variationDays);
            case WEEKS -> repaymentStartDate.plusWeeks(loanApplicationTerms.getFixedLength() + variationDays);
            case MONTHS -> MonthlyDueDateResolver.plusMonths(repaymentStartDate, loanApplicationTerms.getFixedLength() + variationDays,
                    loanApplicationTerms.getMonthEndDueDateStrategy());
            case YEARS -> repaymentStartDate.plusYears(loanApplicationTerms.getFixedLength() + variationDays);
            // The periods are of unequal length, so the fixed length is walked one due date at a time.
            case SEMI_MONTHLY -> SemiMonthlyScheduleDates.plusPeriods(repaymentStartDate, loanApplicationTerms.getFixedLength(),
                    scheduleModel.loanProductRelatedDetail().semiMonthlyDueDays()).plusDays(variationDays);
            case INVALID, WHOLE_TERM -> throw new IllegalArgumentException(
                    "Unsupported period frequency type for fixed length: " + loanApplicationTerms.getRepaymentPeriodFrequencyType());
        };
    }

    private List<RepaymentPeriod> findPossiblyOverdueRepaymentPeriods(final LocalDate targetDate,
            final ProgressiveLoanInterestScheduleModel model) {
        return model.repaymentPeriods().stream() //
                .filter(repaymentPeriod -> !repaymentPeriod.isReAgedEarlyRepaymentHolder()
                        && DateUtils.isAfter(targetDate, repaymentPeriod.getDueDate()))
                .toList();
    }

    private boolean adjustOverduePrincipal(final LocalDate currentDate, final RepaymentPeriod currentInstallment,
            final Money overduePrincipal, final Money aggregatedOverDuePrincipal, final ProgressiveLoanInterestScheduleModel model,
            boolean prepayAttempt) {
        final LocalDate fromDate = currentInstallment.getFromDate();
        final LocalDate toDate = currentInstallment.getDueDate();

        if (!currentDate.equals(model.lastOverdueBalanceChange())) {
            if (model.lastOverdueBalanceChange() == null || currentInstallment.getFromDate().isAfter(model.lastOverdueBalanceChange())) {
                addOverdueBalanceCorrection(model, fromDate, overduePrincipal);
            } else {
                addOverdueBalanceCorrection(model, model.lastOverdueBalanceChange(), overduePrincipal);
            }

            if (currentDate.isAfter(fromDate) && !currentDate.isAfter(toDate)) {
                LocalDate lastOverdueBalanceChange;
                if (shouldRecalculateTillInstallmentDueDate(model.loanProductRelatedDetail(), prepayAttempt)) {
                    lastOverdueBalanceChange = toDate;
                } else {
                    lastOverdueBalanceChange = currentDate;
                }
                addOverdueBalanceCorrection(model, lastOverdueBalanceChange, aggregatedOverDuePrincipal.negated());
                model.lastOverdueBalanceChange(lastOverdueBalanceChange);
            }
            return true;
        }
        return false;
    }

    private boolean shouldRecalculateTillInstallmentDueDate(final ILoanConfigurationDetails loanProductRelatedDetails,
            final boolean isPrepayAttempt) {
        // Rest frequency type and pre close interest calculation strategy can be controversial
        // if restFrequencyType == DAILY and preCloseInterestCalculationStrategy == TILL_PRE_CLOSURE_DATE
        // no problem. Calculate till transaction date
        // if restFrequencyType == SAME_AS_REPAYMENT_PERIOD and preCloseInterestCalculationStrategy ==
        // TILL_REST_FREQUENCY_DATE
        // again, no problem. Calculate till due date of current installment
        // if restFrequencyType == DAILY and preCloseInterestCalculationStrategy == TILL_REST_FREQUENCY_DATE
        // or restFrequencyType == SAME_AS_REPAYMENT_PERIOD and preCloseInterestCalculationStrategy ==
        // TILL_PRE_CLOSURE_DATE
        // we cannot harmonize the two configs. Behaviour should mimic prepay api.
        return switch (loanProductRelatedDetails.getRestFrequencyType()) {
            case DAILY ->
                isPrepayAttempt && loanProductRelatedDetails.getPreCloseInterestCalculationStrategy().calculateTillRestFrequencyEnabled();
            case SAME_AS_REPAYMENT_PERIOD ->
                loanProductRelatedDetails.getPreCloseInterestCalculationStrategy().calculateTillRestFrequencyEnabled();
            case WEEKLY -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: WEEKLY");
            case MONTHLY -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: MONTHLY");
            case INVALID -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: INVALID");
        };
    }

    /**
     * * Attaching re-aged repayment periods of the new temporary model to existing model repayment periods. After that
     * recalculate the balances of the updated model and also recalculate the EMI if the EMI of the last repayment
     * period differs significantly from other periods.
     */
    private void attachTemporaryScheduleModelReAgedPeriodsToExistingModel(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final ProgressiveLoanInterestScheduleModel temporaryReAgedScheduleModel, final LocalDate reAgeFirstDueDate,
            final LocalDate targetDate, final OutstandingDetails paidBalancesFromTransactionDate,
            final OutstandingDetails amountsNotInModel) {
        final List<RepaymentPeriod> newPeriods = temporaryReAgedScheduleModel.repaymentPeriods();

        if (newPeriods.isEmpty()) {
            return;
        }

        final List<RepaymentPeriod> existingRepaymentPeriods = scheduleModel.repaymentPeriods();
        final RepaymentPeriod firstRepaymentPeriod = existingRepaymentPeriods.getFirst();
        final Money disbursedAmount = firstRepaymentPeriod.getTotalDisbursedAmount();

        if (!paidBalancesFromTransactionDate.getOutstandingInterest().isZero()
                || !paidBalancesFromTransactionDate.getOutstandingPrincipal().isZero()) {
            createRepaymentPeriodForEarlyRepaidAmountsDuringReAgeing(scheduleModel,
                    paidBalancesFromTransactionDate.getOutstandingPrincipal(), paidBalancesFromTransactionDate.getOutstandingInterest(),
                    false);
        }

        // Collected while attaching rather than re-derived from dates afterwards: after maturity the first re-aged
        // period starts on the maturity date, not on the transaction date, and a date based filter would leave it
        // out of the EMI adjustment.
        final List<RepaymentPeriod> reAgedRepaymentPeriods = new ArrayList<>();
        for (final RepaymentPeriod newPeriod : newPeriods) {
            final Money newPrincipal = newPeriod.getDuePrincipal();
            final Money newInterest = newPeriod.getDueInterest();

            if (reAgeFirstDueDate.isEqual(scheduleModel.getStartDate()) && newPeriod.equals(newPeriods.getFirst())) {
                final RepaymentPeriod firstPeriod = existingRepaymentPeriods.getFirst();
                firstPeriod.setDueDate(newPeriod.getDueDate());
                firstPeriod.getInterestPeriods().getLast().setDueDate(newPeriod.getDueDate());
                firstPeriod.setEmi(newPrincipal.add(newInterest));
                calculateRateFactorForRepaymentPeriod(firstRepaymentPeriod, scheduleModel);
                reAgedRepaymentPeriods.add(firstPeriod);
            } else {
                final RepaymentPeriod rp = RepaymentPeriod.create(
                        !existingRepaymentPeriods.isEmpty() ? existingRepaymentPeriods.getLast() : null,
                        (newPeriod.equals(newPeriods.getFirst()) && !existingRepaymentPeriods.isEmpty())
                                ? existingRepaymentPeriods.getLast().getDueDate()
                                : newPeriod.getFromDate(),
                        newPeriod.getDueDate(), newPrincipal.add(newInterest), scheduleModel.mc(),
                        scheduleModel.loanProductRelatedDetail());
                rp.setTotalDisbursedAmount(disbursedAmount);

                existingRepaymentPeriods.add(rp);
                calculateRateFactorForRepaymentPeriod(rp, scheduleModel);
                reAgedRepaymentPeriods.add(rp);
            }
        }

        // Re-aged periods with an EMI of zero count as paid, so interest can only be amortized by a positive EMI
        final boolean amortizeInterest = newPeriods.getFirst().getDuePrincipal().add(newPeriods.getFirst().getDueInterest())
                .isGreaterThanZero();
        addAmountsNotInModelToReAgedPeriods(scheduleModel, targetDate, amountsNotInModel, amortizeInterest);

        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, targetDate);
        checkAndAdjustEmiIfNeededOnRelatedRepaymentPeriods(scheduleModel, reAgedRepaymentPeriods);
    }

    /**
     * Adds outstanding amounts that the model does not hold yet (a chargeback posted after maturity is booked only on
     * an additional installment) to the re-aged periods. They are credited on the re-age date, so the principal bears
     * interest from then on, and marked as moved by the re-age, so they are amortized by the re-aged EMIs instead of
     * falling due on top of the EMI of the period they are credited to. Interest that the EMIs cannot amortize falls
     * due on top of it. The periods closed by the re-age keep their amounts.
     */
    private void addAmountsNotInModelToReAgedPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate reAgeDate,
            final OutstandingDetails amountsNotInModel, final boolean amortizeInterest) {
        final Money principal = amountsNotInModel == null ? null : amountsNotInModel.getOutstandingPrincipal();
        final Money interest = amountsNotInModel == null ? null : amountsNotInModel.getOutstandingInterest();
        final boolean hasPrincipal = principal != null && principal.isGreaterThanZero();
        final boolean hasInterest = interest != null && interest.isGreaterThanZero();
        if (!hasPrincipal && !hasInterest) {
            return;
        }
        final Money creditedPrincipal = hasPrincipal ? principal : scheduleModel.zero();
        final Money creditedInterest = hasInterest ? interest : scheduleModel.zero();
        final RepaymentPeriod creditedPeriod = scheduleModel.repaymentPeriods().stream()
                .filter(checkRepaymentPeriodIsInCreditRange(scheduleModel, reAgeDate)).findFirst()
                .orElseThrow(() -> new IllegalStateException("No re-aged repayment period found for " + reAgeDate));
        // Marked before the credit is booked: the memoized due interest of the period does not depend on these markers,
        // only on its interest periods, which the credit changes afterwards.
        creditedPeriod
                .setCreditedPrincipalMovedDueReAge(MathUtil.plus(creditedPeriod.getCreditedPrincipalMovedDueReAge(), creditedPrincipal));
        if (amortizeInterest) {
            creditedPeriod
                    .setCreditedInterestMovedDueReAge(MathUtil.plus(creditedPeriod.getCreditedInterestMovedDueReAge(), creditedInterest));
        }
        scheduleModel.changeOutstandingBalanceAndUpdateInterestPeriods(reAgeDate, scheduleModel.zero(), creditedPrincipal,
                scheduleModel.zero());
        addCreditedAmountsToInterestPeriod(scheduleModel, reAgeDate, creditedPrincipal, creditedInterest);
        calculateRateFactorForRepaymentPeriod(creditedPeriod, scheduleModel);
    }

    /**
     * Generates temporary interestScheduleModel with particular disbursement date (re-age path: dates from
     * scheduledDateGenerator).
     */
    @NotNull
    private ProgressiveLoanInterestScheduleModel generateTemporaryScheduleModel(final LoanApplicationTerms loanApplicationTerms,
            final MathContext mc, final LocalDate periodStartDate, final LocalDate disbursementDate) {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = scheduledDateGenerator.generateRepaymentPeriods(mc,
                periodStartDate, loanApplicationTerms, null);
        return generateTemporaryScheduleModel(expectedRepaymentPeriods, loanApplicationTerms, mc, disbursementDate);
    }

    /**
     * Generates temporary interestScheduleModel for a full-term tranche using pre-built period dates (existing schedule
     * dates + extras from {@link #generateFullTermTrancheExtraPeriods}) so merge can align by position.
     */
    @NotNull
    private ProgressiveLoanInterestScheduleModel generateTemporaryScheduleModel(
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods, final LoanApplicationTerms loanApplicationTerms,
            final MathContext mc, final LocalDate disbursementDate) {
        final ProgressiveLoanInterestScheduleModel temporaryScheduleModel = generatePeriodInterestScheduleModel(expectedRepaymentPeriods,
                loanApplicationTerms.toLoanConfigurationDetails(), loanApplicationTerms.getInstallmentAmountInMultiplesOf(), mc);

        addDisbursement(temporaryScheduleModel, EmiChangeOperation.disburse(disbursementDate, loanApplicationTerms.getPrincipal()));
        return temporaryScheduleModel;
    }

    /**
     * * Zeroing out the EMI of the repayment periods, that are before the transaction date and not been fully paid. And
     * decreases the balance correction amount (added during interest recalculation for the business date) by the amount
     * of the principal that was moved.
     * <p>
     * Each step moves the unpaid interest to the next period, and this decreases the outstanding principal of that
     * period.
     *
     * @param useInitialPrincipal
     *            true: reverse the balance corrections with the outstanding principal from before the first step
     */
    private void moveOutstandingAmountsFromPeriodsBeforeTransactionDate(final ProgressiveLoanInterestScheduleModel model,
            final LocalDate transactionDate, final boolean useInitialPrincipal) {
        final List<RepaymentPeriod> existingRepaymentPeriods = model.repaymentPeriods();
        final List<RepaymentPeriod> periodsBeforeTransactionDate = existingRepaymentPeriods.stream()
                .filter(rp -> !rp.getFromDate().isAfter(transactionDate) && !rp.isFullyPaid()).toList();

        // The overdue recalculation places the aggregated negative balance correction on the transaction date, except
        // when the transaction is after maturity: the recalculation is clamped to the maturity date and the correction
        // sits on the interest period ending there. Reverse it wherever it was placed, otherwise the re-aged periods
        // start from the balance net of that correction instead of the full outstanding principal.
        final LocalDate maturityDate = existingRepaymentPeriods.getLast().getDueDate();
        final LocalDate overdueCorrectionDate = transactionDate.isAfter(maturityDate) ? maturityDate : transactionDate;
        reverseAggregatedOverdueCorrection(model, periodsBeforeTransactionDate, overdueCorrectionDate, maturityDate);

        final List<Money> initialPrincipals = useInitialPrincipal
                ? periodsBeforeTransactionDate.stream().map(RepaymentPeriod::getOutstandingPrincipal).toList()
                : List.of();
        for (int i = 0; i < periodsBeforeTransactionDate.size(); i++) {
            final RepaymentPeriod rp = periodsBeforeTransactionDate.get(i);
            final InterestPeriod lastInterestPeriod = rp.getInterestPeriods().getLast();
            // The correction of a period's own overdue principal is on its due date. A period that ends on the
            // correction date is not overdue yet, so it has none.
            // Without overdue recalculation there is none at all, a correction there is a late repayment.
            if (model.hasOverdueCorrections() && !lastInterestPeriod.getDueDate().isEqual(overdueCorrectionDate)
                    && !lastInterestPeriod.getBalanceCorrectionAmount().isZero()) {
                lastInterestPeriod.addBalanceCorrectionAmount(
                        (useInitialPrincipal ? initialPrincipals.get(i) : rp.getOutstandingPrincipal()).negated());
            }
            // The paid part of the moved interest is added to the EMI, so the EMI must not contain it
            rp.setEmi(useInitialPrincipal ? MathUtil.negativeToZero(rp.getTotalPaidAmount().minus(rp.getFutureUnrecognizedInterest()))
                    : rp.getTotalPaidAmount());
            rp.moveOutstandingDueToReAging();
        }
    }

    /**
     * Adds back the principal that is still overdue. Repayments and chargebacks of the same date have their balance
     * corrections on the same interest period, those must stay.
     */
    private void reverseAggregatedOverdueCorrection(final ProgressiveLoanInterestScheduleModel model,
            final List<RepaymentPeriod> periodsBeforeTransactionDate, final LocalDate overdueCorrectionDate, final LocalDate maturityDate) {
        final LocalDate lastOverdueBalanceChange = model.lastOverdueBalanceChange();
        // With interest recalculated till the installment due date, the re-age may have shortened that installment
        if (lastOverdueBalanceChange == null || !overdueCorrectionDate
                .isEqual(lastOverdueBalanceChange.isAfter(maturityDate) ? maturityDate : lastOverdueBalanceChange)) {
            return;
        }
        periodsBeforeTransactionDate.stream().flatMap(rp -> rp.getInterestPeriods().stream())
                .filter(ip -> ip.getDueDate().isEqual(overdueCorrectionDate)).findFirst()
                .ifPresent(ip -> ip.addBalanceCorrectionAmount(findPossiblyOverdueRepaymentPeriods(overdueCorrectionDate, model).stream()
                        .map(RepaymentPeriod::getOutstandingPrincipal).reduce(model.zero(), Money::add)));
    }

    boolean isPeriodCollapsableStubPeriod(RepaymentPeriod rp) {
        return rp.isReAgedEarlyRepaymentHolder() && rp.getEmi().isZero() && rp.getDuePrincipal().isZero() && rp.getDueInterest().isZero();
    }

    private void collapseIntermediateStubPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel) {
        final List<RepaymentPeriod> periods = scheduleModel.repaymentPeriods();
        if (periods.size() <= 1) {
            return;
        }
        for (int i = 0; i < periods.size(); i++) {
            RepaymentPeriod currentPeriod = periods.get(i);
            if (isPeriodCollapsableStubPeriod(currentPeriod)) {
                // look Ahead
                int lookAheadIndex = i + 1;
                while (lookAheadIndex < periods.size() && isPeriodCollapsableStubPeriod(periods.get(lookAheadIndex))) {
                    RepaymentPeriod removedPeriod = periods.remove(lookAheadIndex);
                    currentPeriod.setDueDate(removedPeriod.getDueDate());
                    currentPeriod.getInterestPeriods().getLast().setDueDate(removedPeriod.getDueDate());
                    calculateRateFactorForRepaymentPeriod(currentPeriod, scheduleModel);
                }
            }
        }
    }

    private void calculateLastUnpaidRepaymentPeriodEMI(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate tillDate) {

        Money totalDuePaidDiff = scheduleModel.getTotalDuePrincipal().minus(scheduleModel.getTotalPaidPrincipal());
        // Remove outstanding principal from EMI in case outstanding principal is greater than total due minus paid
        // diff. We need this extra step in case excessive principal was paid with LAST_INSTALLMENT strategy
        scheduleModel.repaymentPeriods().forEach(rp -> {
            if (rp.getOutstandingPrincipal().isGreaterThan(totalDuePaidDiff)) {
                Money delta = rp.getOutstandingPrincipal().minus(totalDuePaidDiff);
                rp.setEmi(rp.getEmi().minus(delta));
                // The EMI never contains the credited amounts (a chargeback is carried as creditedPrincipal on the
                // period and added on top of the EMI by getDuePrincipal), so the floor must be the paid amount net of
                // them. Flooring at the gross paid amount bakes an already paid chargeback into the EMI and then
                // getDuePrincipal adds it a second time, leaving the installment short by the charged back amount.
                Money minimumEMI = MathUtil.negativeToZero(
                        MathUtil.plus(rp.getPaidInterest(), rp.getPaidPrincipal()).minus(rp.getTotalCreditedAmount(), scheduleModel.mc()));
                if (rp.getEmi().isLessThan(minimumEMI)) {
                    rp.setEmi(minimumEMI);
                }
            }
        });

        Optional<RepaymentPeriod> findLastUnpaidRepaymentPeriod = scheduleModel.repaymentPeriods().stream().filter(rp -> !rp.isFullyPaid())
                .reduce((first, second) -> second);
        if (findLastUnpaidRepaymentPeriod.isEmpty() && scheduleModel.getTotalPaidPrincipal().isZero()) {
            findLastUnpaidRepaymentPeriod = scheduleModel.repaymentPeriods().stream().reduce((first, second) -> second)
                    .filter(rp -> !rp.getInterestPeriods().isEmpty()).filter(rp -> rp.getOutstandingLoanBalance().isGreaterThanZero());
        }

        findLastUnpaidRepaymentPeriod.ifPresent(repaymentPeriod -> {
            if (repaymentPeriod.isInterestMovedUpward()) {
                keepPaidInterestOnEarlierPeriod(scheduleModel);
            }
            repaymentPeriod.setFutureUnrecognizedInterest(scheduleModel.zero());
            scheduleModel.repaymentPeriods().forEach(rp -> {
                rp.setInterestMovedUpward(false);
            });

            MathContext mc = scheduleModel.mc();
            // Late interest on an installment with prepaid principal must stay interest. If the EMI is too low,
            // getDueInterest() ignores the calculated interest, and this interest later becomes principal. The
            // balance calculation below then corrects the principal.
            raiseEmiToKeepCalculatedInterest(repaymentPeriod, mc);
            Money totalDueInterest = scheduleModel.repaymentPeriods().stream().map(RepaymentPeriod::getDueInterest)
                    .reduce(scheduleModel.zero(), (m1, m2) -> m1.plus(m2, mc)); // 1.46
            Money totalEMI = scheduleModel.repaymentPeriods().stream()
                    .map(RepaymentPeriod::getEmiPlusCreditedAmountsPlusFutureUnrecognizedInterest)
                    .reduce(scheduleModel.zero(), (m1, m2) -> m1.plus(m2, mc)); // 101.48
            Money totalDisbursedAmount = scheduleModel.repaymentPeriods().stream()
                    .flatMap(rp -> rp.getInterestPeriods().stream().map(InterestPeriod::getDisbursementAmount))
                    .reduce(scheduleModel.zero(), (m1, m2) -> m1.plus(m2, mc)); // 100
            Money totalCapitalizedIncome = scheduleModel.repaymentPeriods().stream()
                    .flatMap(rp -> rp.getInterestPeriods().stream().map(InterestPeriod::getCapitalizedIncomePrincipal))
                    .reduce(scheduleModel.zero(), (m1, m2) -> m1.plus(m2, mc)); // 100

            Money diff = totalDisbursedAmount.plus(totalCapitalizedIncome, mc).plus(scheduleModel.getTotalCreditedPrincipal(), mc)
                    .plus(totalDueInterest, mc).minus(totalEMI, mc);

            Money adjustedEmi = repaymentPeriod.getEmi().add(diff, mc);
            if (repaymentPeriod.getFixedInterest().isGreaterThanZero()
                    && adjustedEmi.isLessThan(repaymentPeriod.getPaidPrincipal().add(repaymentPeriod.getFixedInterest()))) {
                adjustedEmi = repaymentPeriod.getPaidPrincipal().add(repaymentPeriod.getFixedInterest());
            }
            repaymentPeriod.setEmi(adjustedEmi);
            if (repaymentPeriod.getEmi()
                    .isLessThan(repaymentPeriod.getTotalPaidAmount().minus(repaymentPeriod.getTotalCreditedAmount(), mc))) {
                repaymentPeriod.setEmi(repaymentPeriod.getTotalPaidAmount().minus(repaymentPeriod.getTotalCreditedAmount(), mc));
                calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, tillDate);
                // The recursive call already did the steps below. A second run removes the overlap from the EMI again.
                return;
            }

            calculateUnrecognizedInterestTillDateOnScheduleModelCopyAndDefer(scheduleModel, repaymentPeriod, tillDate);
            // The EMI already contains the late interest that is paid, because the due interest is not less than the
            // paid interest. The unrecognized interest contains the same late interest and is added to the EMI. Remove
            // this overlap from the EMI. If not, the late interest is counted two times and becomes principal.
            final Money unrecognizedInterest = repaymentPeriod.getFutureUnrecognizedInterest();
            if (unrecognizedInterest.isGreaterThanZero()) {
                final Money calculatedInterestWithoutUnrecognized = repaymentPeriod.calculateCalculatedDueInterest()
                        .minus(unrecognizedInterest, mc);
                final Money paidInterestAboveCalculated = MathUtil
                        .negativeToZero(repaymentPeriod.getPaidInterest().minus(calculatedInterestWithoutUnrecognized, mc), mc);
                final Money overlap = MathUtil.min(unrecognizedInterest, paidInterestAboveCalculated, false);
                if (overlap.isGreaterThanZero()) {
                    final Money reducedEmi = repaymentPeriod.getEmi().minus(overlap, mc);
                    // A lower EMI moves the remaining interest into the principal
                    repaymentPeriod.setEmi(MathUtil.max(reducedEmi, minimumEmiKeepingCalculatedInterest(repaymentPeriod, mc), false));
                }
            }
        });
    }

    /**
     * The later periods calculate their interest again. The part that is already paid stays on the earlier period. Do
     * this before a balance calculation, because the balance calculation deducts the moved interest as principal if the
     * earlier period has no outstanding amount.
     */
    private void returnMovedInterestToLaterPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel) {
        if (scheduleModel.repaymentPeriods().stream().anyMatch(RepaymentPeriod::isInterestMovedUpward)) {
            keepPaidInterestOnEarlierPeriod(scheduleModel);
            scheduleModel.repaymentPeriods().forEach(rp -> rp.setInterestMovedUpward(false));
        }
    }

    /**
     * The interest of the later periods is on an earlier period, because the earlier period was the last unpaid period.
     * A credit, for example a chargeback, then opened one of these later periods again, and the later periods calculate
     * their interest again.
     * <p>
     * The part that is already paid stays on the earlier period, and the later periods record it, so that the borrower
     * does not pay it two times. The part that is not paid returns to the later periods.
     */
    private void keepPaidInterestOnEarlierPeriod(final ProgressiveLoanInterestScheduleModel scheduleModel) {
        final MathContext mc = scheduleModel.mc();
        // The interest is on the last period before the periods with the flag
        final Optional<RepaymentPeriod> earlierPeriod = scheduleModel.repaymentPeriods().stream()
                .takeWhile(period -> !period.isInterestMovedUpward()).reduce((first, second) -> second);
        if (earlierPeriod.isEmpty()) {
            return;
        }
        final Money movedInterest = earlierPeriod.get().getFutureUnrecognizedInterest();
        final Money interestWithoutMoved = earlierPeriod.get().getCalculatedDueInterest().minus(movedInterest, mc);
        final Money paidMovedInterest = MathUtil.min(movedInterest,
                MathUtil.negativeToZero(earlierPeriod.get().getPaidInterest().minus(interestWithoutMoved, mc), mc), false);
        earlierPeriod.get().setFutureUnrecognizedInterest(paidMovedInterest);

        Money remainingInterest = paidMovedInterest;
        for (RepaymentPeriod period : scheduleModel.repaymentPeriods()) {
            if (period.isInterestMovedUpward()) {
                final Money notYetRecognized = MathUtil
                        .negativeToZero(period.getInterestOfInterestPeriods().minus(period.getInterestMovedToOtherPeriod(), mc), mc);
                final Money recognizedPart = MathUtil.min(remainingInterest, notYetRecognized, false);
                period.setInterestMovedToOtherPeriod(period.getInterestMovedToOtherPeriod().plus(recognizedPart, mc));
                remainingInterest = remainingInterest.minus(recognizedPart, mc);
            }
        }
    }

    /**
     * The EMI for which the calculated due principal is equal to the paid principal. With a lower EMI,
     * {@link RepaymentPeriod#getDueInterest()} returns the paid interest, not the calculated interest.
     */
    private Money minimumEmiKeepingCalculatedInterest(final RepaymentPeriod repaymentPeriod, final MathContext mc) {
        return repaymentPeriod.getPaidPrincipal().plus(repaymentPeriod.getCalculatedDueInterest(), mc)
                .minus(repaymentPeriod.getTotalCreditedAmount(), mc).minus(repaymentPeriod.getFutureUnrecognizedInterest(), mc);
    }

    private void raiseEmiToKeepCalculatedInterest(final RepaymentPeriod repaymentPeriod, final MathContext mc) {
        if (repaymentPeriod.isInterestPaymentGrace()) {
            // The due interest does not depend on the EMI during this grace, so a higher EMI only adds principal
            return;
        }
        final Money minimumEmi = minimumEmiKeepingCalculatedInterest(repaymentPeriod, mc);
        if (repaymentPeriod.getEmi().isLessThan(minimumEmi)) {
            repaymentPeriod.setEmi(minimumEmi);
        }
    }

    private void calculateUnrecognizedInterestTillDateOnScheduleModelCopyAndDefer(ProgressiveLoanInterestScheduleModel scheduleModel,
            RepaymentPeriod repaymentPeriod, LocalDate tillDate) {
        MathContext mc = scheduleModel.mc();
        ProgressiveLoanInterestScheduleModel scheduleModelCopy = scheduleModel.deepCopy(mc);

        // Reverse overdue corrections on the copy when they exist ON the target period
        // but NOT beyond it. Beyond-target corrections provide legitimate cascading interest.
        // Without reversal, overdue-inflated IPs create phantom futureUnrecognizedInterest.
        final boolean hasOverdueCorrectionsBeyondTarget = scheduleModelCopy.hasOverdueCorrectionsBeyondDate(repaymentPeriod.getDueDate());
        final boolean hasOverdueCorrectionsOnTarget = scheduleModelCopy.hasOverdueCorrectionsOnDate(repaymentPeriod.getDueDate());
        final boolean shouldResetOverdue = !hasOverdueCorrectionsBeyondTarget && hasOverdueCorrectionsOnTarget;

        if (shouldResetOverdue) {
            scheduleModelCopy.reverseOverdueCorrections();
        }

        calculateRateFactorForScheduleTillDateInclusive(scheduleModelCopy, tillDate);

        if (shouldResetOverdue) {
            calculateOutstandingBalance(scheduleModelCopy);
        }

        Optional<RepaymentPeriod> futureUnrecognizedInterestPeriod = getPeriodWithUnrecognizedInterest(repaymentPeriod, scheduleModelCopy);

        futureUnrecognizedInterestPeriod.ifPresent(period -> {
            repaymentPeriod.setFutureUnrecognizedInterest(period.getUnrecognizedInterest());
            // The unrecognized interest is added to the EMI and must stay interest
            raiseEmiToKeepCalculatedInterest(repaymentPeriod, mc);
            scheduleModel.repaymentPeriods().stream().filter(rp -> rp.getDueDate().isAfter(repaymentPeriod.getDueDate())) //
                    .forEach(rp -> {
                        rp.setInterestMovedUpward(true);
                    });
        });
    }

    private void calculateOutstandingBalance(ProgressiveLoanInterestScheduleModel scheduleModel) {
        scheduleModel.repaymentPeriods().forEach(rp -> rp.getInterestPeriods().forEach(InterestPeriod::updateOutstandingLoanBalance));
    }

    private void checkAndAdjustEmiIfNeededOnRelatedRepaymentPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final List<RepaymentPeriod> relatedRepaymentPeriods) {
        MathContext mc = scheduleModel.mc();
        ProgressiveLoanInterestScheduleModel newScheduleModel = null;
        int adjustCounter = 1;
        EmiAdjustment emiAdjustment;

        do {
            emiAdjustment = getEmiAdjustment(relatedRepaymentPeriods);
            if (!emiAdjustment.shouldBeAdjusted()) {
                break;
            }
            Money adjustedEqualMonthlyInstallmentValue = applyInstallmentAmountInMultiplesOf(scheduleModel, emiAdjustment.adjustedEmi());
            if (adjustedEqualMonthlyInstallmentValue.isEqualTo(emiAdjustment.originalEmi())) {
                break;
            }
            if (newScheduleModel == null) {
                newScheduleModel = scheduleModel.deepCopy(mc);
            }
            final LocalDate relatedPeriodsFirstFromDate = relatedRepaymentPeriods.getFirst().getFromDate();
            final LocalDate relatedPeriodsFirstDueDate = relatedRepaymentPeriods.getFirst().getDueDate();
            newScheduleModel.repaymentPeriods().forEach(period -> {
                if (!period.getFromDate().isBefore(relatedPeriodsFirstFromDate) && !period.getDueDate().isBefore(relatedPeriodsFirstDueDate)
                        && !adjustedEqualMonthlyInstallmentValue.isLessThan(period.getTotalPaidAmount())
                        && !period.isReAgedEarlyRepaymentHolder() && !period.isPrincipalPaymentGrace()) {
                    period.setEmi(adjustedEqualMonthlyInstallmentValue);
                    period.setOriginalEmi(adjustedEqualMonthlyInstallmentValue);
                }
            });
            calculateOutstandingBalance(newScheduleModel);
            calculateLastUnpaidRepaymentPeriodEMI(newScheduleModel, relatedPeriodsFirstDueDate);
            if (!getEmiAdjustment(newScheduleModel.repaymentPeriods()).hasLessEmiDifference(emiAdjustment)) {
                break;
            }

            final Iterator<RepaymentPeriod> relatedPeriodFromNewModelIterator = newScheduleModel.repaymentPeriods().stream()//
                    .filter(period -> !period.getFromDate().isBefore(relatedPeriodsFirstFromDate)
                            && !period.getDueDate().isBefore(relatedPeriodsFirstDueDate) && !period.isReAgedEarlyRepaymentHolder()
                            && !period.isPrincipalPaymentGrace())//
                    .toList().iterator();//

            relatedRepaymentPeriods.forEach(relatedRepaymentPeriod -> {
                if (!relatedPeriodFromNewModelIterator.hasNext()) {
                    return;
                }
                final RepaymentPeriod newRepaymentPeriod = relatedPeriodFromNewModelIterator.next();
                relatedRepaymentPeriod.setEmi(newRepaymentPeriod.getEmi());
                relatedRepaymentPeriod.setOriginalEmi(newRepaymentPeriod.getEmi());
            });
            calculateOutstandingBalance(scheduleModel);
            adjustCounter++;
        } while (adjustCounter <= 3);
    }

    /**
     * Convert Interest Percentage to fraction of 1
     *
     * @param interestRate
     *            Interest Rate in Percentage
     * @return Rate Interest Rate in fraction format
     */
    private BigDecimal calcNominalInterestRatePercentage(final BigDecimal interestRate, MathContext mc) {
        return MathUtil.nullToZero(interestRate).divide(DIVISOR_100, mc);
    }

    /**
     * * Calculate rate factors from ONLY repayment periods
     */
    private void calculateRateFactorForPeriods(final List<RepaymentPeriod> repaymentPeriods,
            final ProgressiveLoanInterestScheduleModel scheduleModel) {
        repaymentPeriods.forEach(repaymentPeriod -> calculateRateFactorForRepaymentPeriod(repaymentPeriod, scheduleModel));
    }

    private boolean isPeriodContainsFeb29(final LocalDate repaymentPeriodFromDate, final LocalDate repaymentPeriodDueDate) {
        for (int year = repaymentPeriodFromDate.getYear(); year <= repaymentPeriodDueDate.getYear(); year++) {
            if (Year.isLeap(year)) {
                final LocalDate leapDay = LocalDate.of(year, 2, 29);
                if (DateUtils.isDateInRangeFromExclusiveToInclusive(leapDay, repaymentPeriodFromDate, repaymentPeriodDueDate)) {
                    return true;
                }
            }
        }
        return false;
    }

    private Integer numberOfDaysFeb29PeriodOnly(final LocalDate repaymentPeriodFromDate, final LocalDate repaymentPeriodDueDate) {
        return isPeriodContainsFeb29(repaymentPeriodFromDate, repaymentPeriodDueDate) ? 366 : 365;
    }

    private BigDecimal getNumberOfDays(DaysInYearType daysInYearType, DaysInYearCustomStrategyType customStrategy,
            LocalDate interestPeriodFromDate, LocalDate repaymentPeriodFromDate, LocalDate repaymentPeriodDueDate) {
        Integer numberOfDays = daysInYearType.getNumberOfDays(interestPeriodFromDate);
        if (numberOfDays == 366 && DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY.equals(customStrategy)) {
            numberOfDays = numberOfDaysFeb29PeriodOnly(repaymentPeriodFromDate, repaymentPeriodDueDate);
        }
        return BigDecimal.valueOf(numberOfDays);
    }

    @Override
    public BigDecimal calculateYearFraction(@NotNull final ProgressiveLoanInterestScheduleModel scheduleModel,
            @NotNull final LocalDate fromDate, @NotNull final LocalDate toDate) {
        if (!fromDate.isBefore(toDate)) {
            return BigDecimal.ZERO;
        }
        // Installment due dates belong to the period that ends on that date, but the next period starts on the same
        // day. Year fraction of [fromDate, toDate) must use the period that starts on fromDate.
        final RepaymentPeriod repaymentPeriod = scheduleModel.repaymentPeriods().stream()
                .filter(period -> isInPeriodFromInclusiveToExclusive(fromDate, period.getFromDate(), period.getDueDate())).findFirst()
                .or(() -> scheduleModel.findRepaymentPeriod(toDate.minusDays(1)))
                .orElseGet(() -> scheduleModel.repaymentPeriods().getFirst());
        return calculateRateFactorPerPeriodForInterest(scheduleModel, repaymentPeriod, fromDate, toDate, BigDecimal.ONE);
    }

    @Override
    public BigDecimal calculateYearFraction(@NotNull final ProgressiveLoanInterestScheduleModel scheduleModel,
            @NotNull final RepaymentPeriod repaymentPeriod, @NotNull final LocalDate fromDate, @NotNull final LocalDate toDate) {
        if (!fromDate.isBefore(toDate)) {
            return BigDecimal.ZERO;
        }
        return calculateRateFactorPerPeriodForInterest(scheduleModel, repaymentPeriod, fromDate, toDate, BigDecimal.ONE);
    }

    @Override
    public List<PlannedRepaymentPeriodData> getPlannedRepaymentPeriods(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LocalDate fromDate) {
        final ProgressiveLoanInterestScheduleModel plannedModel = scheduleModel.deepCopy(scheduleModel.mc());
        if (!plannedModel.overdueCorrections().isEmpty()) {
            plannedModel.reverseOverdueCorrections();
            calculateRateFactorForPeriods(plannedModel.repaymentPeriods(), plannedModel);
            calculateOutstandingBalance(plannedModel);
            calculateLastUnpaidRepaymentPeriodEMI(plannedModel, fromDate);
        }
        return plannedModel.repaymentPeriods().stream().filter(repaymentPeriod -> DateUtils.isAfter(repaymentPeriod.getDueDate(), fromDate)
                && DateUtils.isBefore(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate())).map(repaymentPeriod -> {
                    final LocalDate periodStart = DateUtils.isAfter(fromDate, repaymentPeriod.getFromDate()) ? fromDate
                            : repaymentPeriod.getFromDate();
                    return new PlannedRepaymentPeriodData(periodStart, repaymentPeriod.getDueDate(),
                            calculateYearFraction(plannedModel, repaymentPeriod, periodStart, repaymentPeriod.getDueDate()),
                            repaymentPeriod.getDuePrincipal().add(repaymentPeriod.getDueInterest()).getAmount(),
                            repaymentPeriod.getTotalPaidAmount().getAmount(), calculateInterestEarnedFrom(repaymentPeriod, periodStart));
                }).toList();
    }

    private BigDecimal calculateInterestEarnedFrom(final RepaymentPeriod repaymentPeriod, final LocalDate fromDate) {
        final MathContext mc = repaymentPeriod.getMc();
        final Money fixedInterest = repaymentPeriod.getFixedInterest();
        final BigDecimal fixedInterestFromDate = fixedInterest.minus(repaymentPeriod.calculateFixedInterestTillDate(fromDate)).getAmount();
        if (repaymentPeriod.isReAged() || repaymentPeriod.isInterestMovedUpward() || repaymentPeriod.isInterestMovedDownward()) {
            return fixedInterestFromDate;
        }
        BigDecimal periodInterest = BigDecimal.ZERO;
        BigDecimal interestBeforeDate = BigDecimal.ZERO;
        for (final InterestPeriod interestPeriod : repaymentPeriod.getInterestPeriods()) {
            final long length = interestPeriod.getLength();
            if (interestPeriod.isPaused() || length == 0) {
                continue;
            }
            final BigDecimal interest = interestPeriod.getCalculatedDueInterest(
                    repaymentPeriod.getLoanProductRelatedDetail().getInterestMethod(), interestPeriod.getLengthTillPeriodDueDate());
            final long daysBeforeDate = Math.clamp(DateUtils.getDifferenceInDays(interestPeriod.getFromDate(), fromDate), 0, length);
            periodInterest = periodInterest.add(interest, mc);
            interestBeforeDate = interestBeforeDate
                    .add(interest.multiply(BigDecimal.valueOf(daysBeforeDate), mc).divide(BigDecimal.valueOf(length), mc), mc);
        }
        return fixedInterestFromDate.add(Money.of(fixedInterest.getCurrencyData(), periodInterest, mc).getAmount(), mc)
                .subtract(interestBeforeDate, mc);
    }

    BigDecimal calculateRateFactorPerPeriodForInterest(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final RepaymentPeriod repaymentPeriod, final LocalDate interestPeriodFromDate, final LocalDate interestPeriodDueDate) {
        final BigDecimal interestRate = calcNominalInterestRatePercentage(scheduleModel.getInterestRate(interestPeriodFromDate),
                scheduleModel.mc());
        return calculateRateFactorPerPeriodForInterest(scheduleModel, repaymentPeriod, interestPeriodFromDate, interestPeriodDueDate,
                interestRate);
    }

    private BigDecimal calculateRateFactorPerPeriodForInterest(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final RepaymentPeriod repaymentPeriod, final LocalDate interestPeriodFromDate, final LocalDate interestPeriodDueDate,
            final BigDecimal interestRate) {
        final MathContext mc = scheduleModel.mc();
        final ILoanConfigurationDetails loanProductRelatedDetail = scheduleModel.loanProductRelatedDetail();
        final DaysInYearType daysInYearType = DaysInYearType.fromInt(loanProductRelatedDetail.getDaysInYearType());
        final DaysInMonthType daysInMonthType = DaysInMonthType.fromInt(loanProductRelatedDetail.getDaysInMonthType());
        final PeriodFrequencyType repaymentFrequency = loanProductRelatedDetail.getRepaymentPeriodFrequencyType();
        DaysInYearCustomStrategyType daysInYearCustomStrategy = loanProductRelatedDetail.getDaysInYearCustomStrategy();
        BigDecimal daysInYear = getNumberOfDays(daysInYearType, daysInYearCustomStrategy, interestPeriodFromDate,
                repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate());
        final BigDecimal actualDaysInPeriod = BigDecimal
                .valueOf(DateUtils.getDifferenceInDays(interestPeriodFromDate, interestPeriodDueDate));
        final BigDecimal calculatedDaysInPeriod = BigDecimal
                .valueOf(DateUtils.getDifferenceInDays(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate()));
        final int numberOfYearsDifferenceInPeriod = interestPeriodDueDate.getYear() - interestPeriodFromDate.getYear();
        final boolean partialPeriodCalculationNeeded = daysInYearType == DaysInYearType.ACTUAL && numberOfYearsDifferenceInPeriod > 0
                && (!DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY.equals(daysInYearCustomStrategy)
                        || isPeriodContainsFeb29(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate()));
        final BigDecimal repaymentEvery = BigDecimal.valueOf(loanProductRelatedDetail.getRepayEvery());

        if (loanProductRelatedDetail.getInterestCalculationPeriodMethod() != null
                && loanProductRelatedDetail.getInterestCalculationPeriodMethod().isSameAsRepaymentPeriod()) {

            if (loanProductRelatedDetail.getRepaymentPeriodFrequencyType().isMonthly()) {
                return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery, BigDecimal.valueOf(12), actualDaysInPeriod,
                        calculatedDaysInPeriod, mc);
            }
            if (loanProductRelatedDetail.getRepaymentPeriodFrequencyType().isWeekly()) {
                return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery, BigDecimal.valueOf(52), actualDaysInPeriod,
                        calculatedDaysInPeriod, mc);
            }
            if (loanProductRelatedDetail.getRepaymentPeriodFrequencyType().isSemiMonthly()) {
                // Every semi-monthly period carries the same rate, 1/24 of the annual one, whatever its length in days.
                // With partial periods allowed an irregular interval, such as a first period that is shorter than a
                // regular one, is charged the share of the regular semi-monthly periods it covers.
                if (loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()) {
                    return rateFactorBySemiMonthlyPeriodsCovered(interestRate, interestPeriodFromDate, interestPeriodDueDate,
                            loanProductRelatedDetail, mc);
                }
                return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery,
                        BigDecimal.valueOf(SEMI_MONTHLY_PERIODS_IN_YEAR), actualDaysInPeriod, calculatedDaysInPeriod, mc);
            }
        }

        // TODO check: loanApplicationTerms.calculatePeriodsBetweenDates(startDate, endDate); // calculate period data
        // TODO review: (repayment frequency: days, weeks, years; validation day is month fix 30)
        // TODO refactor this logic to represent in interest period
        if (partialPeriodCalculationNeeded) {
            final BigDecimal cumulatedPeriodFractions = calculatePeriodFractions(scheduleModel, interestPeriodFromDate,
                    interestPeriodDueDate, mc);
            return rateFactorByRepaymentPartialPeriod(interestRate, BigDecimal.ONE, cumulatedPeriodFractions, BigDecimal.ONE,
                    BigDecimal.ONE, mc);
        }

        if (daysInMonthType.equals(DaysInMonthType.ACTUAL)) {
            return rateFactorByRepaymentPeriod(interestRate, actualDaysInPeriod, BigDecimal.ONE, daysInYear, BigDecimal.ONE, BigDecimal.ONE,
                    mc);
        } else if (daysInMonthType.isDaysInMonth_30()) {
            BigDecimal periodRatio = switch (repaymentFrequency) {
                case YEARS -> calculatePeriodRatio(scheduleModel, repaymentPeriod, ChronoUnit.YEARS, mc);
                case MONTHS -> calculatePeriodRatio(scheduleModel, repaymentPeriod, ChronoUnit.MONTHS, mc);
                case WEEKS -> calculatePeriodRatio(scheduleModel, repaymentPeriod, ChronoUnit.WEEKS, mc);
                case DAYS -> calculatePeriodRatio(scheduleModel, repaymentPeriod, ChronoUnit.DAYS, mc);
                // Consecutive due dates are one period apart; only an irregular period gets a fraction.
                case SEMI_MONTHLY -> SemiMonthlyScheduleDates.periodsBetween(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate(),
                        loanProductRelatedDetail.semiMonthlyDueDays(), mc);
                default -> throw new UnsupportedOperationException("Unsupported repayment frequency: " + repaymentFrequency);
            };

            return calculateRateFactorPerPeriodBasedOnRepaymentFrequency(interestRate, repaymentFrequency, periodRatio,
                    BigDecimal.valueOf(30), daysInYear, actualDaysInPeriod, calculatedDaysInPeriod, mc);
        }
        throw new UnsupportedOperationException(
                "Unsupported combination: Days in year: " + daysInYearType + ", days in month: " + daysInMonthType);
    }

    private static BigDecimal calculatePeriodRatio(ProgressiveLoanInterestScheduleModel scheduleModel, RepaymentPeriod repaymentPeriod,
            ChronoUnit chronoUnit, MathContext mc) {

        LocalDate seedDate = calculateSeedDate(scheduleModel, repaymentPeriod);
        final MonthEndDueDateStrategy monthEndDueDateStrategy = scheduleModel.loanProductRelatedDetail().getMonthEndDueDateStrategy();
        int numberOfPeriodBetweenSeedDateAndActualRepaymentPeriod = switch (chronoUnit) {
            case DAYS, WEEKS, YEARS -> DateUtils.getExactDifference(seedDate, repaymentPeriod.getFromDate(), chronoUnit);
            case MONTHS -> {
                int seedDateDay = seedDate.getDayOfMonth();
                int targetDateDay = repaymentPeriod.getFromDate().getDayOfMonth();
                int targetDateLastDay = ((LocalDate) TemporalAdjusters.lastDayOfMonth().adjustInto(repaymentPeriod.getFromDate()))
                        .getDayOfMonth();
                // In case target date is the last day of the month and the seed date day is later than the target date
                // day, we need to move it by 1 days
                if (targetDateLastDay == targetDateDay && seedDateDay > targetDateDay) {
                    yield DateUtils.getExactDifference(seedDate, repaymentPeriod.getFromDate().plusDays(1), chronoUnit);
                } else {
                    yield DateUtils.getExactDifference(seedDate, repaymentPeriod.getFromDate(), chronoUnit);
                }
            }
            default -> throw new UnsupportedOperationException("Unsupported chrono unit: " + chronoUnit);
        };

        int multiplicator = numberOfPeriodBetweenSeedDateAndActualRepaymentPeriod + 1;
        LocalDate fromDate = repaymentPeriod.getFromDate();
        while (fromDate.isBefore(repaymentPeriod.getDueDate())) {
            fromDate = MonthlyDueDateResolver.plusPeriods(seedDate, multiplicator, chronoUnit, monthEndDueDateStrategy);
            if (!fromDate.isAfter(repaymentPeriod.getDueDate())) {
                multiplicator++;
            } else {
                LocalDate fullPeriodDate = fromDate;
                multiplicator = multiplicator - numberOfPeriodBetweenSeedDateAndActualRepaymentPeriod - 1;
                fromDate = MonthlyDueDateResolver.plusPeriods(seedDate, multiplicator, chronoUnit, monthEndDueDateStrategy);
                final long differenceInDays = DateUtils.getDifferenceInDays(fromDate, repaymentPeriod.getDueDate());
                final long fullPeriodDifferenceInDays = DateUtils.getDifferenceInDays(fromDate, fullPeriodDate);
                return BigDecimal.valueOf(differenceInDays).divide(BigDecimal.valueOf(fullPeriodDifferenceInDays), mc)
                        .add(BigDecimal.valueOf(multiplicator));
            }
        }
        multiplicator = multiplicator - numberOfPeriodBetweenSeedDateAndActualRepaymentPeriod - 1;
        return BigDecimal.valueOf(multiplicator);
    }

    private static LocalDate calculateSeedDate(ProgressiveLoanInterestScheduleModel scheduleModel, RepaymentPeriod repaymentPeriod) {
        LocalDate seedDate = scheduleModel.getStartDate();
        final MonthEndDueDateStrategy monthEndDueDateStrategy = scheduleModel.loanProductRelatedDetail().getMonthEndDueDateStrategy();
        LocalDate calculatedDate;
        int multiplicator = 1;
        ChronoUnit chronoUnit = switch (scheduleModel.loanProductRelatedDetail().getRepaymentPeriodFrequencyType()) {
            case YEARS -> ChronoUnit.YEARS;
            case MONTHS -> ChronoUnit.MONTHS;
            case WEEKS -> ChronoUnit.WEEKS;
            case DAYS -> ChronoUnit.DAYS;
            default -> throw new UnsupportedOperationException(
                    "Unsupported repayment frequency: " + scheduleModel.loanProductRelatedDetail().getRepaymentPeriodFrequencyType());
        };
        do {
            calculatedDate = MonthlyDueDateResolver.plusPeriods(seedDate, multiplicator, chronoUnit, monthEndDueDateStrategy);
            multiplicator++;
        } while (calculatedDate.isBefore(repaymentPeriod.getDueDate()));
        final int repayEvery = scheduleModel.loanProductRelatedDetail().getRepayEvery();
        // a date rolled forward to the 1st cannot be stepped back from: 1 March minus one month is 1 February
        final LocalDate previousCalculatedDate = MonthEndDueDateStrategy.rollsForward(monthEndDueDateStrategy)
                ? MonthlyDueDateResolver.plusPeriods(seedDate, multiplicator - 1 - repayEvery, chronoUnit, monthEndDueDateStrategy)
                : calculatedDate.minus(repayEvery, chronoUnit);
        return calculatedDate.equals(repaymentPeriod.getDueDate()) && previousCalculatedDate.isEqual(repaymentPeriod.getFromDate())
                ? seedDate
                : repaymentPeriod.getFromDate();
    }

    /**
     * Calculate Rate Factor for an exact Period
     */
    private BigDecimal calculateRateFactorPerPeriod(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final RepaymentPeriod repaymentPeriod, final LocalDate interestPeriodFromDate, final LocalDate interestPeriodDueDate) {
        final MathContext mc = scheduleModel.mc();
        final ILoanConfigurationDetails loanProductRelatedDetail = scheduleModel.loanProductRelatedDetail();
        final BigDecimal interestRate = calcNominalInterestRatePercentage(scheduleModel.getInterestRate(interestPeriodFromDate),
                scheduleModel.mc());
        final DaysInYearType daysInYearType = DaysInYearType.fromInt(loanProductRelatedDetail.getDaysInYearType());
        final DaysInMonthType daysInMonthType = DaysInMonthType.fromInt(loanProductRelatedDetail.getDaysInMonthType());
        final PeriodFrequencyType repaymentFrequency = loanProductRelatedDetail.getRepaymentPeriodFrequencyType();
        final BigDecimal repaymentEvery = BigDecimal.valueOf(loanProductRelatedDetail.getRepayEvery());

        DaysInYearCustomStrategyType daysInYearCustomStrategy = loanProductRelatedDetail.getDaysInYearCustomStrategy();
        BigDecimal daysInYear = getNumberOfDays(daysInYearType, daysInYearCustomStrategy, interestPeriodFromDate,
                repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate());
        final BigDecimal actualDaysInPeriod = BigDecimal
                .valueOf(DateUtils.getDifferenceInDays(interestPeriodFromDate, interestPeriodDueDate));
        final BigDecimal calculatedDaysInRepaymentPeriod = BigDecimal
                .valueOf(DateUtils.getDifferenceInDays(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate()));
        final int numberOfYearsDifferenceInPeriod = interestPeriodDueDate.getYear() - interestPeriodFromDate.getYear();
        final boolean partialPeriodCalculationNeeded = daysInYearType == DaysInYearType.ACTUAL && numberOfYearsDifferenceInPeriod > 0
                && (!DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY.equals(daysInYearCustomStrategy)
                        || isPeriodContainsFeb29(repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate()));
        final BigDecimal daysInMonth = daysInMonthType.isDaysInMonth_30() ? BigDecimal.valueOf(30) : calculatedDaysInRepaymentPeriod;

        if (loanProductRelatedDetail.getInterestCalculationPeriodMethod() != null
                && loanProductRelatedDetail.getInterestCalculationPeriodMethod().isSameAsRepaymentPeriod()) {

            if (loanProductRelatedDetail.getRepaymentPeriodFrequencyType().isMonthly()) {
                return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery, BigDecimal.valueOf(12), actualDaysInPeriod,
                        calculatedDaysInRepaymentPeriod, mc);
            }
            if (loanProductRelatedDetail.getRepaymentPeriodFrequencyType().isWeekly()) {
                return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery, BigDecimal.valueOf(52), actualDaysInPeriod,
                        calculatedDaysInRepaymentPeriod, mc);
            }
            if (loanProductRelatedDetail.getRepaymentPeriodFrequencyType().isSemiMonthly()) {
                // Same 1/24 rate the interest is charged with, so the EMI amortises the loan exactly; with partial
                // periods allowed, the same prorated share of it.
                if (loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()) {
                    return rateFactorBySemiMonthlyPeriodsCovered(interestRate, interestPeriodFromDate, interestPeriodDueDate,
                            loanProductRelatedDetail, mc);
                }
                return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery,
                        BigDecimal.valueOf(SEMI_MONTHLY_PERIODS_IN_YEAR), actualDaysInPeriod, calculatedDaysInRepaymentPeriod, mc);
            }
        }

        // TODO check: loanApplicationTerms.calculatePeriodsBetweenDates(startDate, endDate); // calculate period data
        // TODO review: (repayment frequency: days, weeks, years; validation day is month fix 30)
        // TODO refactor this logic to represent in interest period
        if (partialPeriodCalculationNeeded) {
            final BigDecimal cumulatedPeriodFractions = calculatePeriodFractions(scheduleModel, interestPeriodFromDate,
                    interestPeriodDueDate, mc);
            return rateFactorByRepaymentPartialPeriod(interestRate, BigDecimal.ONE, cumulatedPeriodFractions, BigDecimal.ONE,
                    BigDecimal.ONE, mc);
        }

        return switch (daysInMonthType) {
            case ACTUAL -> rateFactorByRepaymentPeriod(interestRate, actualDaysInPeriod, BigDecimal.ONE, daysInYear, BigDecimal.ONE,
                    BigDecimal.ONE, mc);
            case DAYS_30 -> calculateRateFactorPerPeriodBasedOnRepaymentFrequency(interestRate, repaymentFrequency, repaymentEvery,
                    daysInMonth, daysInYear, actualDaysInPeriod, calculatedDaysInRepaymentPeriod, mc);
            default -> throw new UnsupportedOperationException("Unsupported combination: Days in month: " + daysInMonthType);
        };
    }

    /**
     * Calculate Period fractions part based on how much year has in the period
     */
    public BigDecimal calculatePeriodFractions(ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate interestPeriodFromDate,
            final LocalDate interestPeriodDueDate, MathContext mc) {
        BigDecimal cumulatedRateFactor = BigDecimal.ZERO;
        int actualYear = interestPeriodFromDate.getYear();
        int endYear = interestPeriodDueDate.getYear();
        LocalDate actualDate = interestPeriodFromDate;
        LocalDate fractionPeriodDueDate;

        while (actualYear <= endYear) {
            fractionPeriodDueDate = actualYear == endYear ? interestPeriodDueDate
                    : getFractionPeriodDueDateForEndOfYear(scheduleModel, actualYear);
            BigDecimal numberOfDaysInYear = BigDecimal.valueOf(Year.of(actualYear).length());
            BigDecimal calculatedDaysInActualYear = BigDecimal.valueOf(DateUtils.getDifferenceInDays(actualDate, fractionPeriodDueDate));
            cumulatedRateFactor = cumulatedRateFactor.add(calculatedDaysInActualYear.divide(numberOfDaysInYear, mc), mc);
            actualDate = fractionPeriodDueDate;
            actualYear++;
        }
        return cumulatedRateFactor;
    }

    /**
     * Determines the last date of the year for interest calculation depending on the
     * isInterestRecognitionOnDisbursementDate flag.
     */
    private LocalDate getFractionPeriodDueDateForEndOfYear(ProgressiveLoanInterestScheduleModel scheduleModel, int year) {
        if (scheduleModel.loanProductRelatedDetail().isInterestRecognitionOnDisbursementDate()) {
            return LocalDate.of(year + 1, 1, 1);
        } else {
            return LocalDate.of(year, 12, 31);
        }
    }

    /**
     * Calculate Rate Factor based on Repayment Frequency Type
     */
    private BigDecimal calculateRateFactorPerPeriodBasedOnRepaymentFrequency(final BigDecimal interestRate,
            final PeriodFrequencyType repaymentFrequency, final BigDecimal repaymentEvery, final BigDecimal daysInMonth,
            final BigDecimal daysInYear, final BigDecimal actualDaysInPeriod, final BigDecimal calculatedDaysInPeriod,
            final MathContext mc) {
        return switch (repaymentFrequency) {
            case DAYS ->
                rateFactorByRepaymentEveryDay(interestRate, repaymentEvery, daysInYear, actualDaysInPeriod, calculatedDaysInPeriod, mc);
            case WEEKS ->
                rateFactorByRepaymentEveryWeek(interestRate, repaymentEvery, daysInYear, actualDaysInPeriod, calculatedDaysInPeriod, mc);
            case MONTHS -> rateFactorByRepaymentEveryMonth(interestRate, repaymentEvery, daysInMonth, daysInYear, actualDaysInPeriod,
                    calculatedDaysInPeriod, mc);
            // With 30-day months each semi-monthly period counts as half a month, i.e. 15 days.
            case SEMI_MONTHLY -> rateFactorByRepaymentPeriod(interestRate, daysInMonth.divide(BigDecimal.valueOf(2), mc), repaymentEvery,
                    daysInYear, actualDaysInPeriod, calculatedDaysInPeriod, mc);
            default -> throw new UnsupportedOperationException("Invalid repayment frequency"); // not supported yet
        };
    }

    private void calculateEMIOnActualModelWithFlatInterestMethod(List<RepaymentPeriod> repaymentPeriods,
            ProgressiveLoanInterestScheduleModel scheduleModel) {

        final MathContext mc = scheduleModel.mc();
        final CurrencyData currency = scheduleModel.loanProductRelatedDetail().getCurrencyData();
        RepaymentPeriod firstRepaymentPeriod = repaymentPeriods.getFirst();
        RepaymentPeriod lastRepaymentPeriod = repaymentPeriods.getLast();
        Money sumOfInterest = Money.of(currency, calculateEMIValueForFixedInterest(repaymentPeriods, mc), mc);
        for (RepaymentPeriod rp : repaymentPeriods) {
            Money interest = rp.calculateCalculatedDueInterest();
            sumOfInterest = sumOfInterest.add(interest);
            rp.setEmi(interest);
        }

        // already repaid principals should be subtracted from total disbursed amount to calculate correct EMI.
        Money alreadyRepaidPrincipals = firstRepaymentPeriod.getPrevious()
                .map(rp -> rp.calculateTotalDisbursedAndCapitalizedIncomeAmountTillGivenPeriod(null).minus(rp.getOutstandingLoanBalance()))
                .orElse(Money.zero(currency));
        Money total = firstRepaymentPeriod
                .calculateTotalDisbursedAndCapitalizedIncomeAmountTillGivenPeriod(firstRepaymentPeriod.getLastInterestPeriod())
                .plus(sumOfInterest).minus(alreadyRepaidPrincipals);

        Money periodEmi = total.dividedBy(repaymentPeriods.size(), mc);
        Money periodEmiInMultiplesOf = applyInstallmentAmountInMultiplesOf(scheduleModel, periodEmi);
        Money remainder = total.minus(periodEmiInMultiplesOf.multipliedBy(repaymentPeriods.size(), mc));
        AtomicReference<Money> reallocationAmount = new AtomicReference<>(Money.zero(currency));

        repaymentPeriods.forEach(rp -> {
            Money emi = rp.equals(lastRepaymentPeriod) ? periodEmiInMultiplesOf.add(remainder) : periodEmiInMultiplesOf;

            if (emi.plus(rp.getTotalCreditedAmount(), mc).plus(rp.getFutureUnrecognizedInterest(), mc)
                    .isGreaterThanOrEqualTo(rp.getTotalPaidAmount())) {
                rp.setEmi(emi);
                rp.setOriginalEmi(emi);
                rp.getInterestPeriods().forEach(InterestPeriod::updateOutstandingLoanBalance);
            } else {
                Money adjustment = rp.getTotalPaidAmount()
                        .minus(emi.plus(rp.getTotalCreditedAmount(), mc).plus(rp.getFutureUnrecognizedInterest(), mc));
                reallocationAmount.set(reallocationAmount.get().add(adjustment));
                rp.setEmi(rp.getTotalPaidAmount());
                rp.setOriginalEmi(rp.getTotalPaidAmount());
                rp.getInterestPeriods().forEach(InterestPeriod::updateOutstandingLoanBalance);
            }
        });

        if (reallocationAmount.get().isGreaterThanZero()) {
            repaymentPeriods.reversed().forEach(rp -> {
                if (reallocationAmount.get().isGreaterThanZero() && !rp.isFullyPaid()) {
                    Money minimumNewEmi = MathUtil.max(rp.getEmi().minus(reallocationAmount.get()), Money.zero(currency), true);
                    Money alreadyPaidEmi = rp.getTotalPaidAmount().minus(rp.getTotalCreditedAmount(), mc)
                            .minus(rp.getFutureUnrecognizedInterest(), mc);
                    Money newEmi = MathUtil.max(rp.getCalculatedDueInterest(), MathUtil.max(minimumNewEmi, alreadyPaidEmi, true), true);
                    reallocationAmount.set(reallocationAmount.get().minus(rp.getEmi().minus(newEmi)));
                    rp.setEmi(newEmi);
                    rp.getInterestPeriods().forEach(InterestPeriod::updateOutstandingLoanBalance);
                }
            });
        }

    }

    private void calculateEMIOnActualModel(List<RepaymentPeriod> repaymentPeriods, ProgressiveLoanInterestScheduleModel scheduleModel) {
        if (repaymentPeriods.isEmpty()) {
            return;
        }
        switch (scheduleModel.loanProductRelatedDetail().getInterestMethod()) {
            case FLAT -> calculateEMIOnActualModelWithFlatInterestMethod(repaymentPeriods, scheduleModel);
            case DECLINING_BALANCE -> calculateEMIOnActualModelWithDecliningBalanceInterestMethod(repaymentPeriods, scheduleModel);
            default -> throw new UnsupportedOperationException("Unsupported interest method");
        }
    }

    private void liftPrincipalPaymentGrace(final ProgressiveLoanInterestScheduleModel scheduleModel) {
        scheduleModel.repaymentPeriods().forEach(rp -> rp.setPrincipalPaymentGrace(false));
        scheduleModel.liftPrincipalGrace();
    }

    private void applyPrincipalMoratoriumIfRequired(List<RepaymentPeriod> repaymentPeriods,
            ProgressiveLoanInterestScheduleModel scheduleModel) {
        if (repaymentPeriods.isEmpty()) {
            return;
        }
        final List<RepaymentPeriod> allPeriods = scheduleModel.repaymentPeriods();
        allPeriods.forEach(rp -> rp.setPrincipalPaymentGrace(false));
        if (scheduleModel.isPrincipalGraceLifted()) {
            return;
        }
        final Integer graceOnPrincipalPayment = scheduleModel.loanProductRelatedDetail().getGraceOnPrincipalPayment();
        if (graceOnPrincipalPayment == null || graceOnPrincipalPayment <= 0) {
            return;
        }
        final int gracePeriods = Math.min(graceOnPrincipalPayment, allPeriods.size());
        final LocalDate sliceFirstDueDate = repaymentPeriods.getFirst().getDueDate();
        allPeriods.subList(0, gracePeriods).forEach(period -> {
            // Only rewrite EMI for periods inside the slice being recalculated. Periods before the slice keep
            // whatever principal they already have (e.g. after re-amortization); the grace sticker follows that.
            if (!period.getDueDate().isBefore(sliceFirstDueDate)) {
                // Due interest is already limited by the installment just solved. A grace row has to bill the
                // interest this period accrued, including when that is more than the solved installment, or the
                // difference is unrecognized and pushed onto a later repayment. The solved installment may still
                // be charging principal on earlier rows in this slice, so refresh this row's balance from the
                // previous row after that row's installment has been raised, then bill the uncapped interest.
                period.getInterestPeriods().forEach(InterestPeriod::updateOutstandingLoanBalance);
                if (period.isInterestPaymentGrace()) {
                    // Interest-payment grace defers this row's accrual to the next row as unrecognized interest.
                    // getDueInterest() is the interest already paid, which is zero at origination. Billing the
                    // calculated accrual would make principal due equal that accrual, and the next row would bill
                    // the same interest again.
                    final Money deferredInstallment = period.getDueInterest();
                    period.setEmi(deferredInstallment);
                    period.setOriginalEmi(deferredInstallment);
                    period.setPrincipalPaymentGrace(true);
                    return;
                }
                final MathContext mc = scheduleModel.mc();
                // A row is fully paid when emi + credited + future unrecognized interest == total paid, so the
                // installment cannot fall below total paid − credited − future unrecognized interest. Leaving the
                // last term out holds the installment too high by exactly that leftover. getTotalPaidAmount() is
                // paid principal + paid interest. negativeToZero covers a leftover larger than the net paid amount.
                final Money paidFloor = MathUtil.negativeToZero(period.getTotalPaidAmount().minus(period.getTotalCreditedAmount(), mc)
                        .minus(period.getFutureUnrecognizedInterest(), mc));
                // Calculated due interest already includes future unrecognized interest, and the effective
                // installment (emi + credited + future unrecognized interest) adds that leftover again. Putting
                // the whole calculated figure into the installment makes the difference principal due. Keep the
                // leftover beside the installment. The floor still subtracts it, so money paid toward the leftover
                // does not hold the installment up. Due interest is left as it is: a row is fully paid only when
                // emi + credited + the full leftover equals total paid.
                final Money interestInsideInstallment = MathUtil
                        .negativeToZero(period.getCalculatedDueInterest().minus(period.getFutureUnrecognizedInterest(), mc));
                final Money interestOnlyEmi = MathUtil.max(interestInsideInstallment, paidFloor, true);
                period.setEmi(interestOnlyEmi);
                period.setOriginalEmi(interestOnlyEmi);
                period.setPrincipalPaymentGrace(true);
            } else if (period.getDuePrincipal().isZero()) {
                period.setPrincipalPaymentGrace(true);
            }
        });
        final List<RepaymentPeriod> amortizingPeriods = repaymentPeriods.stream().filter(rp -> !rp.isPrincipalPaymentGrace()).toList();
        if (amortizingPeriods.isEmpty()) {
            return;
        }
        calculateOutstandingBalance(scheduleModel);
        calculateEMIOnActualModel(amortizingPeriods, scheduleModel);
    }

    private void applyInterestMoratoriumIfRequired(final ProgressiveLoanInterestScheduleModel scheduleModel) {
        if (!scheduleModel.isInterestPauseForEmiCalculationEnabled() || scheduleModel.repaymentPeriods().isEmpty()) {
            return;
        }
        final Integer graceOnInterestPayment = scheduleModel.loanProductRelatedDetail().getGraceOnInterestPayment();
        if (graceOnInterestPayment == null || graceOnInterestPayment <= 0) {
            return;
        }
        scheduleModel.repaymentPeriods().forEach(repaymentPeriod -> repaymentPeriod.setInterestPaymentGrace(false));
        final int gracePeriods = Math.min(graceOnInterestPayment, scheduleModel.repaymentPeriods().size());
        final List<RepaymentPeriod> gracePeriodsList = scheduleModel.repaymentPeriods().subList(0, gracePeriods);
        gracePeriodsList.forEach(repaymentPeriod -> repaymentPeriod.setInterestPaymentGrace(true));
    }

    private void calculateEMIOnActualModelWithDecliningBalanceInterestMethod(List<RepaymentPeriod> repaymentPeriods,
            ProgressiveLoanInterestScheduleModel scheduleModel) {
        final MathContext mc = scheduleModel.mc();
        final BigDecimal rateFactorN = MathUtil.stripTrailingZeros(calculateRateFactorPlus1NForEmi(repaymentPeriods, scheduleModel, mc));
        final BigDecimal fnResult = MathUtil.stripTrailingZeros(calculateFnResultForEmi(repaymentPeriods, scheduleModel, mc));
        final RepaymentPeriod startPeriod = repaymentPeriods.getFirst();

        final Money outstandingBalance = startPeriod.getInitialBalanceForEmiRecalculation();

        final Money equalMonthlyInstallment = Money
                .of(outstandingBalance.getCurrencyData(), calculateEMIValue(rateFactorN, outstandingBalance.getAmount(), fnResult, mc), mc)
                .add(calculateEMIValueForFixedInterest(repaymentPeriods, mc));
        final Money finalEqualMonthlyInstallment = applyInstallmentAmountInMultiplesOf(scheduleModel, equalMonthlyInstallment);

        repaymentPeriods.forEach(period -> {
            if (!finalEqualMonthlyInstallment.isLessThan(period.getTotalPaidAmount())) {
                period.setEmi(finalEqualMonthlyInstallment);
                period.setOriginalEmi(finalEqualMonthlyInstallment);
            }
        });
    }

    private void calculateEMIOnNewModelAndMerge(List<RepaymentPeriod> repaymentPeriods, ProgressiveLoanInterestScheduleModel scheduleModel,
            final EmiChangeOperation operation) {
        if (repaymentPeriods.isEmpty()) {
            return;
        }
        final ProgressiveLoanInterestScheduleModel scheduleModelCopy = scheduleModel.copyWithoutPaidAmounts();

        addDisbursement(scheduleModelCopy, operation.withZeroAmount());
        addCapitalizedIncome(scheduleModelCopy, operation.withZeroAmount());

        final LocalDate firstDueDate = repaymentPeriods.getFirst().getDueDate();
        scheduleModel.copyPeriodsFrom(firstDueDate, scheduleModelCopy.repaymentPeriods(), (newRepaymentPeriod, actualRepaymentPeriod) -> {
            actualRepaymentPeriod.setEmi(newRepaymentPeriod.getEmi());
            actualRepaymentPeriod.setOriginalEmi(newRepaymentPeriod.getOriginalEmi());
        });
    }

    private Money applyInstallmentAmountInMultiplesOf(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final Money equalMonthlyInstallment) {
        return scheduleModel.installmentAmountInMultiplesOf() != null && scheduleModel.installmentAmountInMultiplesOf() > 0
                ? safeRoundingForEMI(equalMonthlyInstallment, scheduleModel.installmentAmountInMultiplesOf())
                : equalMonthlyInstallment;
    }

    // Rounds EMI to multiplesOf; falls back to currency precision when that would zero a positive EMI,
    // so a small principal stays spread across installments instead of piling onto a single one.
    private Money safeRoundingForEMI(final Money unRoundedEMI, final Integer multiplesOf) {
        final Money roundedEMI = Money.roundToMultiplesOf(unRoundedEMI, multiplesOf);
        if (roundedEMI.isZero() && unRoundedEMI.isGreaterThanZero()) {
            return unRoundedEMI;
        }
        return roundedEMI;
    }

    public EmiAdjustment getEmiAdjustment(final List<RepaymentPeriod> repaymentPeriods) {
        for (int idx = repaymentPeriods.size() - 1; idx > 0; --idx) {
            RepaymentPeriod lastPeriod = repaymentPeriods.get(idx);
            RepaymentPeriod penultimatePeriod = repaymentPeriods.get(idx - 1);
            if (lastPeriod.isPrincipalPaymentGrace() || penultimatePeriod.isPrincipalPaymentGrace()) {
                continue;
            }
            if (!lastPeriod.isFullyPaid() && !penultimatePeriod.isFullyPaid()) {
                Money emiDifference = lastPeriod.getEmi().minus(penultimatePeriod.getEmi());
                return new EmiAdjustment(penultimatePeriod.getEmi(), emiDifference, repaymentPeriods,
                        getUncountablePeriods(repaymentPeriods, penultimatePeriod.getEmi()));
            }
        }
        return new EmiAdjustment(repaymentPeriods.getFirst().getEmi(), repaymentPeriods.getFirst().getEmi().copy(0.0), repaymentPeriods, 0);
    }

    private void calculateRateFactorForScheduleTillDateInclusive(final ProgressiveLoanInterestScheduleModel scheduleModelCopy,
            final LocalDate targetDate) {
        scheduleModelCopy.findRepaymentPeriod(targetDate).flatMap(rp -> rp.findInterestPeriod(targetDate))
                .ifPresent(ip -> scheduleModelCopy.truncateInterestPeriodDueDate(ip, targetDate));

        calculateRateFactorForPeriods(scheduleModelCopy.repaymentPeriods(), scheduleModelCopy);

        scheduleModelCopy.repaymentPeriods()
                .forEach(rp -> rp.getInterestPeriods().stream().filter(ip -> targetDate.isBefore(ip.getDueDate())).forEach(ip -> {
                    ip.setRateFactor(BigDecimal.ZERO);
                    ip.setRateFactorTillPeriodDueDate(BigDecimal.ZERO);
                }));
    }

    /**
     * Fixed interest (e.g. equal-amortization re-aged periods) bypasses rate factors entirely, so unlike
     * rate-factor-based interest it counts as fully due from day one of its period regardless of the target date. An
     * "as of target date" view of accrued interest has to scale it the same way rate factors are truncated: nothing for
     * periods that have not started yet, and the day-prorated amount for the period the target date falls in, so it
     * grows day by day instead of jumping to the period's full amount immediately. Periods already past their due date
     * keep their full fixed interest, since that is genuinely due.
     * <p>
     * This is only valid for a "how much has accrued so far" view. Figures that must reflect everything ultimately
     * payable - payoff and closure amounts, re-aging amounts - need the untruncated fixed interest, which is why this
     * is applied selectively by the callers that want the accrued-to-date view rather than inside the shared rate
     * factor calculation.
     */
    private void scaleFixedInterestTillDate(ProgressiveLoanInterestScheduleModel scheduleModelCopy, LocalDate targetDate) {
        scheduleModelCopy.repaymentPeriods().stream() //
                .filter(rp -> rp.getFixedInterest().isGreaterThanZero()) //
                .forEach(rp -> rp.setFixedInterest(rp.calculateFixedInterestTillDate(targetDate)));
    }

    private Optional<RepaymentPeriod> getPeriodWithUnrecognizedInterest(RepaymentPeriod lastUnpaidRepaymentPeriod,
            ProgressiveLoanInterestScheduleModel scheduleModelCopy) {
        // Scanned forward for the last match: the interest of a period builds on the previous one, so evaluating the
        // not yet calculated copy from its end would recurse once per period and overflow the stack on long schedules.
        Optional<RepaymentPeriod> periodWithUnrecognizedInterest = Optional.empty();
        for (RepaymentPeriod period : scheduleModelCopy.repaymentPeriods()) {
            if (MathUtil.isGreaterThanZero(period.getUnrecognizedInterest())
                    && period.getDueDate().isAfter(lastUnpaidRepaymentPeriod.getDueDate())) {
                periodWithUnrecognizedInterest = Optional.of(period);
            }
        }
        return periodWithUnrecognizedInterest;
    }

    private BigDecimal calculateRateFactorPlus1NForEmi(final List<RepaymentPeriod> periods,
            final ProgressiveLoanInterestScheduleModel scheduleModel, MathContext mc) {
        return periods.stream().map(period -> getRateFactorPlus1ForEmi(period, scheduleModel)).reduce(BigDecimal.ONE,
                (BigDecimal acc, BigDecimal value) -> acc.multiply(value, mc));
    }

    private BigDecimal calculateFnResultForEmi(final List<RepaymentPeriod> periods,
            final ProgressiveLoanInterestScheduleModel scheduleModel, final MathContext mc) {
        return periods.stream()//
                .skip(1)//
                .map(period -> getRateFactorPlus1ForEmi(period, scheduleModel))//
                .reduce(BigDecimal.ONE, (previousFnValue, currentRateFactor) -> fnValue(previousFnValue, currentRateFactor, mc));//
    }

    private BigDecimal getRateFactorPlus1ForEmi(final RepaymentPeriod period, final ProgressiveLoanInterestScheduleModel scheduleModel) {
        return scheduleModel.isInterestPauseForEmiCalculationEnabled() && period.isInterestPaymentGrace() ? BigDecimal.ONE
                : period.getRateFactorPlus1();
    }

    /**
     * Calculate the EMI (Equal Monthly Installment) value
     */
    private BigDecimal calculateEMIValue(final BigDecimal rateFactorPlus1N, final BigDecimal outstandingBalanceForRest,
            final BigDecimal fnResult, MathContext mc) {
        return rateFactorPlus1N.multiply(outstandingBalanceForRest, mc).divide(fnResult, mc);
    }

    /**
     * Calculate the EMI (Equal Monthly Installment) value for fixed interest portion
     */
    private BigDecimal calculateEMIValueForFixedInterest(final List<RepaymentPeriod> repaymentPeriods, MathContext mc) {
        return repaymentPeriods.stream().map(RepaymentPeriod::getFixedInterest).map(Money::getAmount).reduce(ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(repaymentPeriods.isEmpty() ? 1 : repaymentPeriods.size()), mc);
    }

    /**
     * To calculate the daily payment, we first need to calculate something called the Rate Factor. We're going to be
     * using simple interest. The Rate Factor for simple interest is calculated by the following formula:
     *
     * Rate factor = 1 + (rate of interest * (repaid every / days in year) * actual days in period / calculated days in
     * period ) Where
     *
     * @param interestRate
     *            Rate of Interest
     * @param repaymentEvery
     *            Repaid Every
     * @param daysInYear
     *            Days is Year based on DaysInYear enum
     * @param actualDaysInPeriod
     *            Always the actual number of days in the actual period
     * @param calculatedDaysInPeriod
     *            Calculated days in Period (It has importance related to Reschedule)
     * @return Rate Factor for period
     */
    private BigDecimal rateFactorByRepaymentEveryDay(final BigDecimal interestRate, final BigDecimal repaymentEvery,
            final BigDecimal daysInYear, final BigDecimal actualDaysInPeriod, final BigDecimal calculatedDaysInPeriod, MathContext mc) {
        return rateFactorByRepaymentPeriod(interestRate, BigDecimal.ONE, repaymentEvery, daysInYear, actualDaysInPeriod,
                calculatedDaysInPeriod, mc);
    }

    /**
     * To calculate the weekly payment, we first need to calculate something called the Rate Factor. We're going to be
     * using simple interest. The Rate Factor for simple interest is calculated by the following formula:
     *
     * Rate factor = 1 + (rate of interest * (7 * repaid every / days in year) * actual days in period / calculated days
     * in period ) Where
     *
     * @param interestRate
     *            Rate of Interest
     * @param repaymentEvery
     *            Repaid Every
     * @param daysInYear
     *            Days is Year based on DaysInYear enum
     * @param actualDaysInPeriod
     *            Always the actual number of days in the actual period
     * @param calculatedDaysInPeriod
     *            Calculated days in Period (It has importance related to Reschedule)
     * @return Rate Factor for period
     */
    private BigDecimal rateFactorByRepaymentEveryWeek(final BigDecimal interestRate, final BigDecimal repaymentEvery,
            final BigDecimal daysInYear, final BigDecimal actualDaysInPeriod, final BigDecimal calculatedDaysInPeriod, MathContext mc) {
        return rateFactorByRepaymentPeriod(interestRate, ONE_WEEK_IN_DAYS, repaymentEvery, daysInYear, actualDaysInPeriod,
                calculatedDaysInPeriod, mc);
    }

    /**
     * To calculate the monthly payment, we first need to calculate something called the Rate Factor. We're going to be
     * using simple interest. The Rate Factor for simple interest is calculated by the following formula:
     *
     * Rate factor = 1 + (rate of interest * (days in month * repaid every / days in year) * actual days in period /
     * calculated days in period ) Where
     *
     * @param interestRate
     *            Rate of Interest
     * @param repaymentEvery
     *            Repaid Every
     * @param daysInMonth
     *            Days in Month based on DaysInMonth enum
     * @param daysInYear
     *            Days is Year based on DaysInYear enum
     * @param actualDaysInPeriod
     *            Always the actual number of days in the actual period
     * @param calculatedDaysInPeriod
     *            Calculated days in Period (It has importance related to Reschedule)
     * @return Rate Factor for period
     */
    BigDecimal rateFactorByRepaymentEveryMonth(final BigDecimal interestRate, final BigDecimal repaymentEvery, final BigDecimal daysInMonth,
            final BigDecimal daysInYear, final BigDecimal actualDaysInPeriod, final BigDecimal calculatedDaysInPeriod,
            final MathContext mc) {
        return rateFactorByRepaymentPeriod(interestRate, daysInMonth, repaymentEvery, daysInYear, actualDaysInPeriod,
                calculatedDaysInPeriod, mc);
    }

    /**
     * Rate factor of an interval of a semi-monthly loan that allows partial periods: 1/24 of the annual rate for each
     * regular semi-monthly period the interval covers, a fraction of it for the part of a period it overlaps. Two
     * consecutive due dates are exactly one period apart, so a regular period keeps the 1/24 rate.
     */
    private BigDecimal rateFactorBySemiMonthlyPeriodsCovered(final BigDecimal interestRate, final LocalDate fromDate,
            final LocalDate dueDate, final ILoanConfigurationDetails loanProductRelatedDetail, final MathContext mc) {
        final BigDecimal semiMonthlyPeriodsCovered = SemiMonthlyScheduleDates.periodsBetween(fromDate, dueDate,
                loanProductRelatedDetail.semiMonthlyDueDays(), mc);
        return rateFactorByRepaymentPeriod(interestRate, semiMonthlyPeriodsCovered, BigDecimal.ONE,
                BigDecimal.valueOf(SEMI_MONTHLY_PERIODS_IN_YEAR), BigDecimal.ONE, BigDecimal.ONE, mc);
    }

    /**
     * To calculate installment period payment. We're going to be using simple interest. The Rate Factor for simple
     * interest is calculated by the following formula:
     *
     * Rate factor = 1 + (rate of interest * ( repayment period multiplier in days * repaid every * days in month / days
     * in year) * actual days in period / calculated days in period ) Where
     *
     * @param interestRate
     *            Rate of Interest
     * @param repaymentPeriodMultiplierInDays
     *            Multiplier number in days of the repayment every parameter
     * @param repaymentEvery
     *            Repaid Every
     * @param daysInYear
     *            Days is Year based on DaysInYear enum
     * @param actualDaysInPeriod
     *            Always the actual number of days in the actual period
     * @param calculatedDaysInPeriod
     *            Calculated days in Period (It has importance related to Reschedule)
     * @return Rate Factor for period
     */
    private BigDecimal rateFactorByRepaymentPeriod(final BigDecimal interestRate, final BigDecimal repaymentPeriodMultiplierInDays,
            final BigDecimal repaymentEvery, final BigDecimal daysInYear, final BigDecimal actualDaysInPeriod,
            final BigDecimal calculatedDaysInPeriod, final MathContext mc) {
        if (MathUtil.isZero(calculatedDaysInPeriod)) {
            return BigDecimal.ZERO;
        }
        final BigDecimal interestFractionPerPeriod = repaymentPeriodMultiplierInDays//
                .multiply(repaymentEvery, mc)//
                .divide(daysInYear, mc);//
        return interestRate//
                .multiply(interestFractionPerPeriod, mc)//
                .multiply(actualDaysInPeriod, mc)//
                .divide(calculatedDaysInPeriod, mc).setScale(mc.getPrecision(), mc.getRoundingMode());//
    }

    /**
     * Calculate Rate Factor based on Partial Period
     *
     */
    private BigDecimal rateFactorByRepaymentPartialPeriod(final BigDecimal interestRate, final BigDecimal repaymentEvery,
            final BigDecimal cumulatedPeriodRatio, final BigDecimal actualDaysInPeriod, final BigDecimal calculatedDaysInPeriod,
            final MathContext mc) {
        if (MathUtil.isZero(calculatedDaysInPeriod)) {
            return BigDecimal.ZERO;
        }
        final BigDecimal interestFractionPerPeriod = repaymentEvery.multiply(cumulatedPeriodRatio);
        return interestRate//
                .multiply(interestFractionPerPeriod, mc)//
                .multiply(actualDaysInPeriod, mc)//
                .divide(calculatedDaysInPeriod, mc).setScale(mc.getPrecision(), mc.getRoundingMode());//
    }

    /**
     * To calculate the function value for each period, we are going to use the next formula:
     *
     * fn = 1 + fnValueFrom * rateFactorEnd
     *
     */
    BigDecimal fnValue(final BigDecimal previousFnValue, final BigDecimal currentRateFactor, final MathContext mc) {
        return BigDecimal.ONE.add(previousFnValue.multiply(currentRateFactor, mc), mc);
    }

    /**
     * Calculates the sum of due interests on interest periods.
     *
     * @param scheduleModel
     *            schedule model
     * @param subjectDate
     *            the date to calculate the interest for.
     * @return sum of due interests
     */
    @Override
    public Money getSumOfDueInterestsOnDate(ProgressiveLoanInterestScheduleModel scheduleModel, LocalDate subjectDate) {
        return scheduleModel.repaymentPeriods().stream() //
                .map(repaymentPeriod -> getDueAmounts(scheduleModel, repaymentPeriod.getFromDate(), repaymentPeriod.getDueDate(),
                        subjectDate) //
                        .getDueInterest()) //
                .reduce(scheduleModel.zero(), Money::add); //
    }

    @Override
    public void applyInterestPause(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate fromDate,
            final LocalDate endDate) {
        scheduleModel.updateInterestPeriodsForInterestPause(fromDate, endDate)
                .ifPresent(repaymentPeriod -> calculateRateFactorsForInterestPause(scheduleModel, repaymentPeriod.getFromDate()));
    }

    private void calculateRateFactorsForInterestPause(final ProgressiveLoanInterestScheduleModel scheduleModel, final LocalDate startDate) {
        final List<RepaymentPeriod> relatedRepaymentPeriods = scheduleModel.getRelatedRepaymentPeriods(startDate);
        calculateRateFactorForPeriods(relatedRepaymentPeriods, scheduleModel);
        calculateOutstandingBalance(scheduleModel);
        calculateLastUnpaidRepaymentPeriodEMI(scheduleModel, startDate);
    }

    private long getUncountablePeriods(final List<RepaymentPeriod> relatedRepaymentPeriods, final Money originalEmi) {
        return relatedRepaymentPeriods.stream() //
                .filter(repaymentPeriod -> originalEmi.isLessThan(repaymentPeriod.getTotalPaidAmount())) //
                .count(); //
    }

    private void accelerateRepaymentDueDateTo(ProgressiveLoanInterestScheduleModel interestSchedule, RepaymentPeriod repaymentPeriod,
            LocalDate transactionDate) {
        repaymentPeriod.setDueDate(transactionDate);
        repaymentPeriod.getInterestPeriods().getLast().setDueDate(transactionDate);
        calculateRateFactorForRepaymentPeriod(repaymentPeriod, interestSchedule);
    }

    private void accelerateMaturityDateTo(ProgressiveLoanInterestScheduleModel interestSchedule, LocalDate transactionDate) {
        Optional<RepaymentPeriod> repaymentPeriod = interestSchedule.findRepaymentPeriod(transactionDate);
        if (repaymentPeriod.isPresent()) {
            repaymentPeriod.get().setReAgedEarlyRepaymentHolder(true);
            if (!repaymentPeriod.get().getDueDate().isEqual(transactionDate)) {
                accelerateRepaymentDueDateTo(interestSchedule, repaymentPeriod.get(), transactionDate);
            }
            if (!interestSchedule.isLastRepaymentPeriod(repaymentPeriod.get())) {
                interestSchedule.removeRepaymentPeriodsAfter(repaymentPeriod.get());
            }
        }
    }

    /**
     * Shares the principal and interest equally between the re-aged periods. The credited interest is part of the
     * interest, but it is credited to the periods instead of being fixed interest: it was already recognized (for
     * example the interest part of a chargeback), so it must not be accrued again.
     */
    private void updateEMIForReAgeEqualAmortization(List<RepaymentPeriod> repaymentPeriods, Money principal, Money interest,
            Money creditedInterest, Money feesPenaltiesOutstanding, EqualAmortizationValues feesPenaltiesEqualAmortizationValues,
            MonetaryCurrency currency) {
        final Money totalInterest = interest.add(creditedInterest);
        EqualAmortizationValues interestEAV = calculateEqualAmortizationValues(totalInterest, repaymentPeriods.size(), null, currency);
        EqualAmortizationValues creditedInterestEAV = calculateEqualAmortizationValues(creditedInterest, repaymentPeriods.size(), null,
                currency);
        EqualAmortizationValues principalEAV = calculateAdjustedEqualAmortizationValues(principal,
                principal.add(totalInterest).add(feesPenaltiesOutstanding),
                interestEAV.value().add(feesPenaltiesEqualAmortizationValues.value()), repaymentPeriods.size(), null, currency);
        EqualAmortizationValues emiAEV = principalEAV.add(interestEAV);
        for (int i = 0; i < repaymentPeriods.size(); i++) {
            RepaymentPeriod rp = repaymentPeriods.get(i);
            Money credited = creditedInterestEAV.calculateValue(i);
            if (credited.isGreaterThanZero()) {
                // credited amounts are due on top of the EMI
                rp.getInterestPeriods().getLast().addCreditedInterestAmount(credited);
            }
            rp.setFixedInterest(MathUtil.negativeToZero(interestEAV.calculateValue(i).minus(credited)));
            Money emi = emiAEV.calculateValue(i).minus(credited);
            rp.setEmi(emi);
            rp.setOriginalEmi(emi);
        }
    }

    @Override
    public OutstandingDetails precalculateReAgeEqualAmortizationAmount(ProgressiveLoanInterestScheduleModel interestSchedule,
            LocalDate transactionDate, LoanReAgeParameterData reageParameter) {
        return getOutstandingAmountsTillDate(interestSchedule,
                reageParameter.getInterestHandlingType().equals(LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST)
                        ? transactionDate
                        : interestSchedule.getMaturityDate());
    }

    @Override
    public void reAgeEqualAmortization(ProgressiveLoanInterestScheduleModel interestSchedule, LocalDate transactionDate,
            LoanReAgeParameterData reageParameter, Money feesPenaltiesOutstanding,
            EqualAmortizationValues feesPenaltiesEqualAmortizationValues, OutstandingDetails amountsNotInModel) {
        LocalDate originalMaturityDate = interestSchedule.getMaturityDate();
        List<RepaymentPeriod> reAgedRepaymentPeriods = new ArrayList<>(reageParameter.getNumberOfInstallments());
        OutstandingDetails reAgeingAmounts = precalculateReAgeEqualAmortizationAmount(interestSchedule, transactionDate, reageParameter);
        Money zero = interestSchedule.zero();

        // calculate already paid balances from transaction date
        OutstandingDetails paidBalancesFromTransactionDate = calculatePaidBalancesAfterDate(interestSchedule, transactionDate);

        // find future chargebacks.
        // find future balance corrections
        Money futureCreditedPrincipals = interestSchedule.repaymentPeriods().stream()
                .filter(rp -> !rp.getFromDate().isBefore(transactionDate)).filter(rp -> rp.getDueDate().isAfter(transactionDate))
                .map(RepaymentPeriod::getCreditedPrincipal).reduce(zero, Money::add);

        // set maturity date to transaction date and remove all repayment periods after it.
        accelerateMaturityDateTo(interestSchedule, transactionDate);

        addCredit(interestSchedule, transactionDate, futureCreditedPrincipals, zero);

        // close all open repayment period while keep paid amounts
        interestSchedule.repaymentPeriods().forEach(rp -> {
            // Interest deferred here from a paid in advance period is already part of the re-aged amounts
            rp.setFutureUnrecognizedInterest(zero);
            rp.getInterestPeriods().getLast()
                    .addCreditedInterestAmount(MathUtil.min(rp.getOutstandingInterest(), rp.getCreditedInterest(), false).negated());
            rp.setEmi(rp.getTotalPaidAmount());
            rp.moveOutstandingDueToReAging();
            rp.setInterestMovedDownward(true);
        });

        if (!originalMaturityDate.isBefore(transactionDate)) {
            createRepaymentPeriodForEarlyRepaidAmountsDuringReAgeing(interestSchedule,
                    paidBalancesFromTransactionDate.getOutstandingPrincipal(), paidBalancesFromTransactionDate.getOutstandingInterest(),
                    true);
        }

        collapseIntermediateStubPeriods(interestSchedule);

        updateModelForReageEqualAmortization(interestSchedule, reageParameter, reAgedRepaymentPeriods);

        // The interest not in the model is shared by the re-aged periods together with the interest of the model
        final Money principalNotInModel = amountsNotInModel == null ? zero : amountsNotInModel.getOutstandingPrincipal();
        final Money interestNotInModel = amountsNotInModel == null ? zero : amountsNotInModel.getOutstandingInterest();
        addAmountsNotInModelToReAgedPeriods(interestSchedule, transactionDate, new OutstandingDetails(principalNotInModel, zero), false);

        updateEMIForReAgeEqualAmortization(reAgedRepaymentPeriods,
                MathUtil.plus(reAgeingAmounts.getOutstandingPrincipal(), principalNotInModel), reAgeingAmounts.getOutstandingInterest(),
                interestNotInModel, feesPenaltiesOutstanding, feesPenaltiesEqualAmortizationValues, zero.getCurrency());

        calculateOutstandingBalance(interestSchedule);

        LocalDate zeroInterestFrom = DateUtils.min(transactionDate, originalMaturityDate);
        interestSchedule.addInterestRate(zeroInterestFrom, BigDecimal.ZERO);

        calculateLastUnpaidRepaymentPeriodEMI(interestSchedule, transactionDate);

    }

    private void updateModelForReageEqualAmortization(ProgressiveLoanInterestScheduleModel interestSchedule,
            LoanReAgeParameterData reageParameter, List<RepaymentPeriod> reAgedRepaymentPeriods) {
        final int numberOfInstallmentsToAdd = reageParameter.getNumberOfInstallments();
        final LocalDate startDate = reageParameter.getStartDate();
        RepaymentPeriod previous = interestSchedule.getLastRepaymentPeriod();
        final int frequency = reageParameter.getFrequencyNumber();
        final PeriodFrequencyType frequencyType = reageParameter.getFrequencyType();

        // insert new reaged repayment periods
        for (int i = 0; i < numberOfInstallmentsToAdd; i++) {
            final LocalDate dueDate = scheduledDateGenerator.getRepaymentPeriodDate(frequencyType, frequency * i, startDate,
                    interestSchedule.loanProductRelatedDetail().getMonthEndDueDateStrategy());
            final RepaymentPeriod repaymentPeriod = RepaymentPeriod.create(previous, previous.getDueDate(), dueDate,
                    interestSchedule.zero(), interestSchedule.mc(), previous.getLoanProductRelatedDetail());
            repaymentPeriod.setTotalCapitalizedIncomeAmount(previous.getTotalCapitalizedIncomeAmount());
            repaymentPeriod.setTotalDisbursedAmount(previous.getTotalDisbursedAmount());
            repaymentPeriod.setReAged(true);
            interestSchedule.repaymentPeriods().add(repaymentPeriod);
            reAgedRepaymentPeriods.add(repaymentPeriod);
            previous = repaymentPeriod;
        }
    }

    private void createRepaymentPeriodForEarlyRepaidAmountsDuringReAgeing(final ProgressiveLoanInterestScheduleModel interestSchedule,
            final Money totalPaidPrincipal, final Money totalPaidInterest, final boolean isReAged) {
        final RepaymentPeriod targetPeriod = interestSchedule.getLastRepaymentPeriod();

        final Money paidInterestToAdd = totalPaidInterest.minus(targetPeriod.getPaidInterest());
        final Money paidPrincipalToAdd = totalPaidPrincipal.minus(targetPeriod.getPaidPrincipal());
        targetPeriod.addPaidInterestAmount(paidInterestToAdd);
        targetPeriod.addPaidPrincipalAmount(paidPrincipalToAdd);
        targetPeriod.setEmi(targetPeriod.getTotalPaidAmount());
        if (isReAged) {
            targetPeriod.setReAged(true);
        }
        targetPeriod.setReAgedEarlyRepaymentHolder(true);
        calculateRateFactorForRepaymentPeriod(targetPeriod, interestSchedule);
    }

    private OutstandingDetails calculatePaidBalancesAfterDate(ProgressiveLoanInterestScheduleModel interestSchedule,
            LocalDate transactionDate) {
        Money principal = interestSchedule.repaymentPeriods().stream().filter(rp -> !rp.getDueDate().isBefore(transactionDate))
                .map(RepaymentPeriod::getPaidPrincipal).reduce(interestSchedule.zero(), Money::add);
        Money interest = interestSchedule.repaymentPeriods().stream().filter(rp -> !rp.getDueDate().isBefore(transactionDate))
                .map(RepaymentPeriod::getPaidInterest).reduce(interestSchedule.zero(), Money::add);
        return new OutstandingDetails(principal, interest);
    }

    @Override
    public EqualAmortizationValues calculateEqualAmortizationValues(Money totalOutstanding, Integer numberOfInstallments,
            Integer installmentAmountInMultiplesOf, MonetaryCurrency currency) {
        if (totalOutstanding.isGreaterThanZero()) {
            Money equalMonthlyValue = totalOutstanding.dividedBy(numberOfInstallments, totalOutstanding.getMc());
            if (installmentAmountInMultiplesOf != null) {
                equalMonthlyValue = Money.roundToMultiplesOf(equalMonthlyValue, installmentAmountInMultiplesOf);
            }
            Money adjustmentForLastInstallment = totalOutstanding.minus(equalMonthlyValue.multipliedBy(numberOfInstallments));
            return new EqualAmortizationValues(totalOutstanding, numberOfInstallments, equalMonthlyValue, adjustmentForLastInstallment);
        }
        return new EqualAmortizationValues(totalOutstanding, numberOfInstallments, Money.zero(currency), Money.zero(currency));
    }

    @Override
    public EqualAmortizationValues calculateAdjustedEqualAmortizationValues(Money outstanding, Money total,
            Money sumOfOtherEqualAmortizationValues, Integer numberOfInstallments, Integer installmentAmountInMultiplesOf,
            MonetaryCurrency currency) {
        EqualAmortizationValues calculatedEMI = calculateEqualAmortizationValues(total, numberOfInstallments,
                installmentAmountInMultiplesOf, currency);
        Money value = calculatedEMI.value().minus(sumOfOtherEqualAmortizationValues);
        Money adjust = outstanding.minus(value.multipliedBy(numberOfInstallments));
        return new EqualAmortizationValues(outstanding, numberOfInstallments, value, adjust);
    }

    private record PaidAmounts(Money principal, Money interest) {

        PaidAmounts add(final PaidAmounts other, final MathContext mc) {
            return new PaidAmounts(principal.plus(other.principal(), mc), interest.plus(other.interest(), mc));
        }

        PaidAmounts atLeast(final Money minimumPrincipal, final Money minimumInterest) {
            return new PaidAmounts(MathUtil.max(principal, minimumPrincipal, false), MathUtil.max(interest, minimumInterest, false));
        }

        Money total(final MathContext mc) {
            return principal.plus(interest, mc);
        }
    }
}
