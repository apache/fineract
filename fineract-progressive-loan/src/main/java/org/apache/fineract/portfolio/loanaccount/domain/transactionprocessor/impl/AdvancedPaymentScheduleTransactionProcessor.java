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
package org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl;

import static java.math.BigDecimal.ZERO;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.isInPeriod;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction.accrualAdjustment;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction.accrueTransaction;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum.CHARGEBACK;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.FEE;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.INTEREST;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.PENALTY;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.PRINCIPAL;

import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.NotImplementedException;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.common.domain.MonthEndDueDateStrategy;
import org.apache.fineract.portfolio.common.domain.MonthlyDueDateResolver;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.data.OutstandingAmountsDTO;
import org.apache.fineract.portfolio.loanaccount.data.TransactionChangeData;
import org.apache.fineract.portfolio.loanaccount.domain.ChangedTransactionDetail;
import org.apache.fineract.portfolio.loanaccount.domain.DownPaymentFees;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeOffBehaviour;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCreditAllocationRule;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInterestRecalculationDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanPaymentAllocationRule;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionComparator;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionToRepaymentScheduleMapping;
import org.apache.fineract.portfolio.loanaccount.domain.SingleLoanChargeRepaymentScheduleProcessingWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.reaging.LoanReAgeInterestHandlingType;
import org.apache.fineract.portfolio.loanaccount.domain.reaging.LoanReAgeParameter;
import org.apache.fineract.portfolio.loanaccount.domain.reamortization.LoanReAmortizationParameter;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.AbstractLoanRepaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.MoneyHolder;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.TransactionCtx;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanApplicationTerms;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleProcessingType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.ScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.SemiMonthlyDueDays;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.SemiMonthlyScheduleDates;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanConfigurationDetailsMapper;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.service.InterestRefundService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanMeetingCalendarService;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculator;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculatorDataMapper;
import org.apache.fineract.portfolio.loanproduct.calc.data.EqualAmortizationValues;
import org.apache.fineract.portfolio.loanproduct.calc.data.OutstandingDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.PeriodDueDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.DueType;
import org.apache.fineract.portfolio.loanproduct.domain.FutureInstallmentAllocationRule;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationType;
import org.apache.fineract.portfolio.util.InstallmentProcessingHelper;
import org.apache.fineract.util.LoopContext;
import org.apache.fineract.util.LoopGuard;

@Slf4j
public class AdvancedPaymentScheduleTransactionProcessor extends AbstractLoanRepaymentScheduleTransactionProcessor {

    public static final String ADVANCED_PAYMENT_ALLOCATION_STRATEGY = "advanced-payment-allocation-strategy";
    public static final String ADVANCED_PAYMENT_ALLOCATION_STRATEGY_NAME = "Advanced payment allocation strategy";

    private final EMICalculator emiCalculator;
    private final InterestRefundService interestRefundService;
    private final LoanScheduleComponent loanSchedule;
    private final LoanChargeService loanChargeService;
    private final SingleLoanChargeRepaymentScheduleProcessingWrapper loanChargeRepaymentScheduleProcessing;
    private final ScheduledDateGenerator scheduledDateGenerator;
    private final ConfigurationDomainService configurationDomainService;
    private final LoanMeetingCalendarService loanMeetingCalendarService;

    public AdvancedPaymentScheduleTransactionProcessor(final EMICalculator emiCalculator, final InterestRefundService interestRefundService,
            final ExternalIdFactory externalIdFactory, final LoanScheduleComponent loanSchedule,
            final LoanChargeValidator loanChargeValidator, final LoanBalanceService loanBalanceService,
            final LoanChargeService loanChargeService, ScheduledDateGenerator scheduledDateGenerator,
            ConfigurationDomainService configurationDomainService, LoanMeetingCalendarService loanMeetingCalendarService) {
        super(externalIdFactory, loanChargeValidator, loanBalanceService);
        this.emiCalculator = emiCalculator;
        this.interestRefundService = interestRefundService;
        this.loanSchedule = loanSchedule;
        this.loanChargeService = loanChargeService;
        this.loanChargeRepaymentScheduleProcessing = new SingleLoanChargeRepaymentScheduleProcessingWrapper();
        this.scheduledDateGenerator = scheduledDateGenerator;
        this.configurationDomainService = configurationDomainService;
        this.loanMeetingCalendarService = loanMeetingCalendarService;
    }

    @Override
    public String getCode() {
        return ADVANCED_PAYMENT_ALLOCATION_STRATEGY;
    }

    @Override
    public String getName() {
        return ADVANCED_PAYMENT_ALLOCATION_STRATEGY_NAME;
    }

    @Override
    protected Money handleTransactionThatIsALateRepaymentOfInstallment(LoanRepaymentScheduleInstallment currentInstallment,
            List<LoanRepaymentScheduleInstallment> installments, LoanTransaction loanTransaction, Money transactionAmountUnprocessed,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Set<LoanCharge> charges) {
        throw new UnsupportedOperationException();
    }

    @Override
    protected Money handleTransactionThatIsPaymentInAdvanceOfInstallment(LoanRepaymentScheduleInstallment currentInstallment,
            List<LoanRepaymentScheduleInstallment> installments, LoanTransaction loanTransaction, Money paymentInAdvance,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Set<LoanCharge> charges) {
        throw new UnsupportedOperationException();
    }

    @Override
    protected Money handleTransactionThatIsOnTimePaymentOfInstallment(LoanRepaymentScheduleInstallment currentInstallment,
            LoanTransaction loanTransaction, Money transactionAmountUnprocessed,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Set<LoanCharge> charges) {
        throw new UnsupportedOperationException();
    }

    @Override
    protected Money handleRefundTransactionPaymentOfInstallment(LoanRepaymentScheduleInstallment currentInstallment,
            LoanTransaction loanTransaction, Money transactionAmountUnprocessed,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Money handleRepaymentSchedule(List<LoanTransaction> transactionsPostDisbursement, MonetaryCurrency currency,
            List<LoanRepaymentScheduleInstallment> installments, Set<LoanCharge> loanCharges) {
        throw new UnsupportedOperationException();
    }

    // only for progressive loans
    public Pair<ChangedTransactionDetail, ProgressiveLoanInterestScheduleModel> reprocessProgressiveLoanTransactions(
            LocalDate disbursementDate, LocalDate targetDate, List<LoanTransaction> loanTransactions, MonetaryCurrency currency,
            List<LoanRepaymentScheduleInstallment> installments, Set<LoanCharge> charges) {
        return reprocessProgressiveLoanTransactions(disbursementDate, targetDate, loanTransactions, currency, installments, charges,
                Money.zero(currency));
    }

    // only for progressive loans
    public Pair<ChangedTransactionDetail, ProgressiveLoanInterestScheduleModel> reprocessProgressiveLoanTransactions(
            LocalDate disbursementDate, LocalDate targetDate, List<LoanTransaction> loanTransactions, MonetaryCurrency currency,
            List<LoanRepaymentScheduleInstallment> installments, Set<LoanCharge> charges, Money amortizablePrincipalReduction) {
        final ChangedTransactionDetail changedTransactionDetail = new ChangedTransactionDetail();
        if (loanTransactions.isEmpty()) {
            return Pair.of(changedTransactionDetail, null);
        }
        if (charges != null) {
            for (final LoanCharge loanCharge : charges) {
                if (!loanCharge.isDueAtDisbursement()) {
                    loanCharge.resetPaidAmount(currency);
                }
            }
        }
        // Remove re-aged and additional (N+1) installments (if applicable), those will be recreated during the
        // reprocessing
        InstallmentProcessingHelper.removeInstallmentsIf(installments, LoanRepaymentScheduleInstallment::isReAged);
        InstallmentProcessingHelper.removeInstallmentsIf(installments, LoanRepaymentScheduleInstallment::isAdditional);

        for (final LoanRepaymentScheduleInstallment currentInstallment : installments) {
            currentInstallment.resetBalances();
            currentInstallment.updateObligationsMet(currency, disbursementDate);
        }

        MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(currency));
        final Loan loan = loanTransactions.getFirst().getLoan();
        List<LoanTermVariationsData> loanTermVariations = loan.getActiveLoanTermVariations().stream().map(LoanTermVariations::toData)
                .collect(Collectors.toCollection(ArrayList::new));
        final Integer installmentAmountInMultiplesOf = loan.getLoanProductRelatedDetail().getInstallmentAmountInMultiplesOf();
        ProgressiveLoanInterestScheduleModel scheduleModel = emiCalculator.generateInstallmentInterestScheduleModel(
                EMICalculatorDataMapper.toRepaymentScheduleInstallmentDataList(installments),
                LoanConfigurationDetailsMapper.map(loan, loanMeetingCalendarService), installmentAmountInMultiplesOf,
                overpaymentHolder.getMoneyObject().getMc());
        List<Long> loanChargeIdProcessed = new ArrayList<>();

        ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, charges, overpaymentHolder,
                changedTransactionDetail, scheduleModel, Money.zero(currency), loan.getActiveLoanTermVariations(), loanChargeIdProcessed);
        ctx.setAmortizablePrincipalReduction(amortizablePrincipalReduction);

        List<ChangeOperation> changeOperations = createSortedChangeList(loanTermVariations, loanTransactions, charges);

        List<LoanTransaction> overpaidTransactions = new ArrayList<>();
        for (final ChangeOperation changeOperation : changeOperations) {
            if (changeOperation.isLoanTermVariationsData()) {
                final LoanTermVariationsData termVariationsData = changeOperation.getLoanTermVariationsData().get();
                processLoanTermVariation(termVariationsData, ctx);
            } else if (changeOperation.isTransaction()) {
                LoanTransaction transaction = changeOperation.getLoanTransaction().get();
                if (loan.getStatus().isOverpaid() && transaction.isAccrualActivity()) {
                    for (LoanCharge loanCharge : ctx.getCharges()) {
                        if (loanCharge.isDueDateCharge() && !loanChargeIdProcessed.contains(loanCharge.getId())
                                && !DateUtils.isAfter(loan.getClosedOnDate(), loanCharge.getDueLocalDate())) {
                            loanChargeRepaymentScheduleProcessing.reprocess(transaction.getLoan().getCurrency(),
                                    transaction.getLoan().getDisbursementDate(), ctx.getInstallments(), loanCharge);
                            loanChargeIdProcessed.add(loanCharge.getId());
                        }
                    }
                }
                processSingleTransaction(transaction, ctx);
                transaction = getProcessedTransaction(changedTransactionDetail, transaction);
                ctx.getAlreadyProcessedTransactions().add(transaction);
                if (transaction.isOverPaid() && transaction.isRepaymentLikeType()) { // TODO CREDIT, DEBIT
                    overpaidTransactions.add(transaction);
                }
            } else {
                LoanCharge loanCharge = changeOperation.getLoanCharge().get();
                if (!loanChargeIdProcessed.contains(loanCharge.getId())) {
                    processSingleCharge(loanCharge, currency, installments, disbursementDate);
                    loanChargeIdProcessed.add(loanCharge.getId());
                }
                if (!loanCharge.isFullyPaid() && !overpaidTransactions.isEmpty()) {
                    overpaidTransactions = processOverpaidTransactions(overpaidTransactions, ctx);
                }
            }
        }
        applyTransactionChanges(ctx);
        recalculateInterestForDate(targetDate, ctx);
        List<LoanTransaction> txs = changeOperations.stream() //
                .filter(ChangeOperation::isTransaction) //
                .map(e -> e.getLoanTransaction().get()).toList();
        reprocessInstallments(disbursementDate, txs, installments, currency);
        return Pair.of(changedTransactionDetail, scheduleModel);
    }

    @Override
    public ChangedTransactionDetail reprocessLoanTransactions(LocalDate disbursementDate, List<LoanTransaction> loanTransactions,
            MonetaryCurrency currency, List<LoanRepaymentScheduleInstallment> installments, Set<LoanCharge> charges) {
        LocalDate currentDate = DateUtils.getBusinessLocalDate();
        Pair<ChangedTransactionDetail, ProgressiveLoanInterestScheduleModel> result = reprocessProgressiveLoanTransactions(disbursementDate,
                currentDate, loanTransactions, currency, installments, charges);
        return result.getLeft();
    }

    /**
     * Reverses each replaced transaction and links its replacement to it. The replay does this at its end; a single
     * processed transaction whose processing replaced others (accelerate maturity) needs it too.
     */
    public void applyTransactionChanges(final TransactionCtx ctx) {
        if (ctx.getChangedTransactionDetail() == null) {
            return;
        }
        for (TransactionChangeData change : ctx.getChangedTransactionDetail().getTransactionChanges()) {
            LoanTransaction oldTransaction = change.getOldTransaction();
            LoanTransaction newTransaction = change.getNewTransaction();

            if (oldTransaction != null) {
                createNewTransaction(oldTransaction, newTransaction, ctx);
            }
        }
    }

    @NotNull
    private static LoanTransaction getProcessedTransaction(final ChangedTransactionDetail changedTransactionDetail,
            final LoanTransaction transaction) {
        return changedTransactionDetail.getTransactionChanges().stream()
                .filter(change -> change.getOldTransaction() != null && change.getOldTransaction().getId() != null
                        && change.getOldTransaction().getId().equals(transaction.getId()))
                .map(TransactionChangeData::getNewTransaction).findFirst().orElse(transaction);
    }

    private void processLoanTermVariation(final LoanTermVariationsData termVariationsData, final ProgressiveTransactionCtx ctx) {
        final List<LoanRepaymentScheduleInstallment> installments = ctx.getInstallments();
        final ProgressiveLoanInterestScheduleModel scheduleModel = ctx.getModel();
        switch (termVariationsData.getTermVariationType()) {
            case INTEREST_PAUSE -> handleInterestPause(installments, termVariationsData, scheduleModel);
            case INTEREST_RATE_FROM_INSTALLMENT -> handleChangeInterestRate(installments, termVariationsData, scheduleModel);
            case EXTEND_REPAYMENT_PERIOD ->
                handleExtraRepaymentPeriod(installments, termVariationsData, scheduleModel, ctx.getAlreadyProcessedTransactions());
            case DUE_DATE -> handleDueDateChangeOnRepaymentPeriod(installments, termVariationsData, scheduleModel,
                    ctx.getAlreadyProcessedTransactions());
            default -> throw new IllegalStateException("Unhandled LoanTermVariationType.");
        }
    }

    private void handleDueDateChangeOnRepaymentPeriod(final List<LoanRepaymentScheduleInstallment> installments,
            final LoanTermVariationsData termVariationsData, final ProgressiveLoanInterestScheduleModel scheduleModel,
            final List<LoanTransaction> alreadyProcessedTransactions) {
        final LocalDate targetRepaymentPeriodDueDate = termVariationsData.getTermVariationApplicableFrom();
        final LocalDate newDueDate = termVariationsData.getDateValue();
        final Loan loan = installments.getFirst().getLoan();

        // Check if the target due date exists in the scheduleModel.
        final boolean targetExistsInScheduleModel = scheduleModel.repaymentPeriods().stream()
                .anyMatch(rp -> rp.getDueDate().equals(targetRepaymentPeriodDueDate));

        // Determine if the target installment is re-aged. After a ReAge, base installments were zeroed
        // by liftOutstandingBalances and re-aged installments carry the redistributed principal.
        // A due-date variation that targets a non-re-aged base installment AFTER a ReAge was processed
        // is stale — applying the scheduleModel's principal/interest would restore zeroed amounts.
        final Optional<LoanRepaymentScheduleInstallment> targetInstallment = installments.stream()
                .filter(inst -> inst.getDueDate().equals(targetRepaymentPeriodDueDate)).findFirst();
        final boolean targetIsReAged = targetInstallment.map(LoanRepaymentScheduleInstallment::isReAged).orElse(false);
        final boolean reAgeAlreadyProcessed = alreadyProcessedTransactions.stream().anyMatch(t -> t.isReAge() && t.isNotReversed());
        final boolean isStalePreReAgeVariation = !targetIsReAged && reAgeAlreadyProcessed;

        Optional<LoanTransaction> lastActiveReAgeTransaction = findLastActiveReAgeTransactionIn(alreadyProcessedTransactions);
        if ((termVariationsData.getCreatedDate() != null && lastActiveReAgeTransaction.isPresent() && lastActiveReAgeTransaction.get()
                .getCreatedDate().orElse(DateUtils.getOffsetDateTimeOfTenant()).isAfter(termVariationsData.getCreatedDate()))
                || targetInstallment.isEmpty()) {
            return;
        }
        final Integer repayEvery = lastActiveReAgeTransaction.map(t -> t.getLoanReAgeParameter().getFrequencyNumber())
                .orElse(loan.getLoanProductRelatedDetail().getRepayEvery());
        final PeriodFrequencyType repaymentFrequency = lastActiveReAgeTransaction.map(t -> t.getLoanReAgeParameter().getFrequencyType())
                .orElse(loan.getLoanProductRelatedDetail().getRepaymentPeriodFrequencyType());
        final MonthEndDueDateStrategy monthEndDueDateStrategy = LoanConfigurationDetailsMapper.monthEndDueDateStrategy(loan,
                loanMeetingCalendarService);
        final BiFunction<LocalDate, Long, LocalDate> shiftByPeriods = resolvePeriodShifter(repaymentFrequency,
                loan.getLoanProductRelatedDetail().getFirstRepaymentDayOfMonth(),
                loan.getLoanProductRelatedDetail().getSecondRepaymentDayOfMonth(), monthEndDueDateStrategy);
        boolean canUseEmiCalculator = !reAgeAlreadyProcessed || loan.isInterestBearingAndInterestRecalculationEnabled();

        if (canUseEmiCalculator && targetExistsInScheduleModel && !isStalePreReAgeVariation) {
            final LoanApplicationTerms loanApplicationTerms = new LoanApplicationTerms.Builder() //
                    .currency(loan.getCurrency().toData()) //
                    .repaymentEvery(repayEvery) //
                    .repaymentPeriodFrequencyType(repaymentFrequency) //
                    .firstRepaymentDayOfMonth(loan.getLoanProductRelatedDetail().getFirstRepaymentDayOfMonth()) //
                    .secondRepaymentDayOfMonth(loan.getLoanProductRelatedDetail().getSecondRepaymentDayOfMonth()) //
                    .fixedLength(loan.getLoanProductRelatedDetail().getFixedLength()) //
                    .seedDate(newDueDate) //
                    .monthEndDueDateStrategy(monthEndDueDateStrategy) //
                    .build();
            emiCalculator.changeDueDate(scheduleModel, loanApplicationTerms, targetRepaymentPeriodDueDate, newDueDate);
        }

        final boolean dateShiftOnly = !canUseEmiCalculator || isStalePreReAgeVariation || !targetExistsInScheduleModel;

        IntStream.range(0, installments.size()).filter(i -> installments.get(i).getDueDate().equals(targetRepaymentPeriodDueDate))
                .findFirst().ifPresent(targetInstallmentIndex -> {
                    long scheduleModelStartIndex = installments.subList(0, targetInstallmentIndex).stream()
                            .filter(inst -> !inst.isDownPayment() && !inst.isAdditional()).count();

                    for (int i = targetInstallmentIndex; i < installments.size(); i++) {
                        final LoanRepaymentScheduleInstallment installment = installments.get(i);
                        if (installment.isDownPayment() || installment.isAdditional()) {
                            continue;
                        }
                        if (dateShiftOnly || scheduleModelStartIndex >= scheduleModel.repaymentPeriods().size()) {
                            int offsetFrom = i - targetInstallmentIndex - 1;
                            int offsetDue = i - targetInstallmentIndex;
                            if (offsetDue != 0) {
                                installment.updateFromDate(shiftByPeriods.apply(newDueDate, (long) offsetFrom * repayEvery));
                            }
                            installment.updateDueDate(shiftByPeriods.apply(newDueDate, (long) offsetDue * repayEvery));
                            continue;
                        }

                        final RepaymentPeriod repaymentPeriod = scheduleModel.repaymentPeriods().get((int) scheduleModelStartIndex);

                        installment.updateFromDate(repaymentPeriod.getFromDate());
                        installment.updateDueDate(repaymentPeriod.getDueDate());
                        if (isNotObligationsMet(installment)) {
                            installment.updatePrincipal(repaymentPeriod.getDuePrincipal().getAmount());
                            installment.updateInterestCharged(repaymentPeriod.getDueInterest().getAmount());
                        }

                        scheduleModelStartIndex++;
                    }
                });

        // When the target date was already consumed by generate() and a ReAge was processed,
        // the re-aged installments still carry their original dates. Shift them to apply the reschedule.
        if (targetInstallment.isEmpty() && reAgeAlreadyProcessed) {
            shiftReAgedInstallmentsAfterReschedule(installments, newDueDate, repayEvery, shiftByPeriods);
        }

        if (!dateShiftOnly) {
            mergeAdditionalInstallmentsBeforeMaturityDate(installments, scheduleModel, loan);
        }

        // The dates of the repayment periods come from the model, which does not hold the additional installments: one
        // kept within the schedule ends after the next period starts, and one moved to the new maturity date still
        // starts at the old one
        reprocessInstallments(installments);
    }

    private Optional<LoanTransaction> findLastActiveReAgeTransactionIn(List<LoanTransaction> transactions) {
        return transactions.stream().filter(t -> t.isReAge() && t.isNotReversed())
                .max(Comparator.comparing(LoanTransaction::getTransactionDate));
    }

    private void shiftReAgedInstallmentsAfterReschedule(List<LoanRepaymentScheduleInstallment> installments, LocalDate newDueDate,
            Integer repayEvery, BiFunction<LocalDate, Long, LocalDate> shiftByPeriods) {
        final Optional<LoanRepaymentScheduleInstallment> firstUnmetReAged = installments.stream()
                .filter(inst -> inst.isReAged() && isNotObligationsMet(inst))
                .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate));

        if (firstUnmetReAged.isEmpty() || !newDueDate.isAfter(firstUnmetReAged.get().getDueDate())) {
            return;
        }

        final long targetInstallmentIndex = firstUnmetReAged.get().getInstallmentNumber();

        for (final LoanRepaymentScheduleInstallment installment : installments) {
            if (!installment.isReAged() || !isNotObligationsMet(installment)) {
                continue;
            }
            long offsetDue = installment.getInstallmentNumber() - targetInstallmentIndex;
            final LocalDate shiftedDueDate = shiftByPeriods.apply(newDueDate, offsetDue * repayEvery);

            installment.updateDueDate(shiftedDueDate);
        }
        reprocessInstallments(installments);
    }

    /**
     * Moves a date by a number of repayment periods. A semi-monthly period has no fixed length, so it is walked one due
     * date at a time instead of being added as a {@link ChronoUnit}; monthly periods are placed by the month end due
     * date strategy.
     */
    private BiFunction<LocalDate, Long, LocalDate> resolvePeriodShifter(final PeriodFrequencyType frequencyType,
            final Integer firstRepaymentDayOfMonth, final Integer secondRepaymentDayOfMonth,
            final MonthEndDueDateStrategy monthEndDueDateStrategy) {
        if (frequencyType.isSemiMonthly()) {
            final SemiMonthlyDueDays dueDays = SemiMonthlyScheduleDates.requireDueDays(firstRepaymentDayOfMonth, secondRepaymentDayOfMonth);
            return (date, periods) -> SemiMonthlyScheduleDates.plusPeriods(date, periods, dueDays);
        }
        final ChronoUnit chronoUnit = resolveChronoUnit(frequencyType);
        return (date, periods) -> MonthlyDueDateResolver.plusPeriods(date, periods, chronoUnit, monthEndDueDateStrategy);
    }

    private ChronoUnit resolveChronoUnit(final PeriodFrequencyType frequencyType) {
        return switch (frequencyType) {
            case DAYS -> ChronoUnit.DAYS;
            case WEEKS -> ChronoUnit.WEEKS;
            case MONTHS -> ChronoUnit.MONTHS;
            case YEARS -> ChronoUnit.YEARS;
            default -> throw new UnsupportedOperationException();
        };
    }

    private void mergeAdditionalInstallmentsBeforeMaturityDate(final List<LoanRepaymentScheduleInstallment> installments,
            final ProgressiveLoanInterestScheduleModel scheduleModel, final Loan loan) {
        final LocalDate newMaturityDate = scheduleModel.repaymentPeriods().getLast().getDueDate();

        final Optional<LoanRepaymentScheduleInstallment> lastRegularInstallmentOptional = installments.stream() //
                .filter(i -> !i.isDownPayment() && !i.isAdditional() && !i.isReAged()) //
                .reduce((first, second) -> second);

        lastRegularInstallmentOptional.ifPresent(lastRegularInstallment -> {
            final MonetaryCurrency currency = loan.getCurrency();
            // Only the charged amounts are merged, so an additional installment that something was paid, waived or
            // written off on is kept: merging it would drop what settled it (a re-age keeps such an installment)
            final Predicate<LoanRepaymentScheduleInstallment> isMerged = i -> i.isAdditional() && i.getDueDate() != null
                    && i.getDueDate().isBefore(newMaturityDate) && !hasSettledAmounts(i, currency);
            installments.stream() //
                    .filter(isMerged) //
                    .forEach(additionalInstallment -> {
                        final Money mergedFees = lastRegularInstallment.getFeeChargesCharged(currency)
                                .plus(additionalInstallment.getFeeChargesCharged(currency));
                        lastRegularInstallment.setFeeChargesCharged(mergedFees.getAmount());

                        final Money mergedPenalties = lastRegularInstallment.getPenaltyChargesCharged(currency)
                                .plus(additionalInstallment.getPenaltyChargesCharged(currency));
                        lastRegularInstallment.setPenaltyCharges(mergedPenalties.getAmount());

                        additionalInstallment.getInstallmentCharges().forEach(charge -> {
                            lastRegularInstallment.getInstallmentCharges().add(charge);
                            charge.setInstallment(lastRegularInstallment);
                        });
                    });

            installments.removeIf(isMerged);
        });
    }

    private void handleExtraRepaymentPeriod(final List<LoanRepaymentScheduleInstallment> installments,
            final LoanTermVariationsData termVariationsData, final ProgressiveLoanInterestScheduleModel scheduleModel,
            final List<LoanTransaction> alreadyProcessedTransactions) {
        final LocalDate interestRateChangeSubmittedOnDate = termVariationsData.getTermVariationApplicableFrom();
        final int repaymentPeriodsToAdd = termVariationsData.getDecimalValue().intValue();
        final Loan loan = installments.getFirst().getLoan();
        final boolean reAgeAlreadyProcessed = alreadyProcessedTransactions.stream().anyMatch(t -> t.isReAge() && t.isNotReversed());
        final boolean canUseEmiCalculator = !reAgeAlreadyProcessed || loan.isInterestBearingAndInterestRecalculationEnabled();

        if (!canUseEmiCalculator) {
            handleExtraRepaymentPeriodWithoutEmiCalculator(installments, interestRateChangeSubmittedOnDate, repaymentPeriodsToAdd,
                    alreadyProcessedTransactions, loan);
            return;
        }

        emiCalculator.addRepaymentPeriods(scheduleModel, interestRateChangeSubmittedOnDate, repaymentPeriodsToAdd,
                EMICalculatorDataMapper.toProcessedTransactionDataList(alreadyProcessedTransactions));

        int nextInstallmentNumber = installments.stream().mapToInt(LoanRepaymentScheduleInstallment::getInstallmentNumber).max().orElse(0)
                + 1;

        for (int i = 0; i < scheduleModel.repaymentPeriods().size(); i++) {
            final RepaymentPeriod rp = scheduleModel.repaymentPeriods().get(i);
            // Check if this period already exists in installments
            if (findInstallmentOfRepaymentPeriod(installments, rp.getFromDate(), rp.getDueDate()).isEmpty()) {

                final LoanRepaymentScheduleInstallment newInstallment = new LoanRepaymentScheduleInstallment(loan, nextInstallmentNumber,
                        rp.getFromDate(), rp.getDueDate(), rp.getDuePrincipal().getAmount(), rp.getDueInterest().getAmount(), ZERO, ZERO,
                        false, null, ZERO);
                installments.add(newInstallment);
                nextInstallmentNumber++;
            }
        }
        processInterestRateChangeOnInstallments(scheduleModel, interestRateChangeSubmittedOnDate, installments);
        reprocessInstallments(installments);
    }

    private void handleExtraRepaymentPeriodWithoutEmiCalculator(final List<LoanRepaymentScheduleInstallment> installments,
            final LocalDate rescheduleFromDate, final int repaymentPeriodsToAdd, final List<LoanTransaction> alreadyProcessedTransactions,
            final Loan loan) {
        if (repaymentPeriodsToAdd <= 0) {
            return;
        }
        final Optional<LoanRepaymentScheduleInstallment> lastRegularInstallmentOpt = installments.stream()
                .filter(i -> !i.isDownPayment() && !i.isAdditional())
                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate));
        if (lastRegularInstallmentOpt.isEmpty()) {
            return;
        }

        final Optional<LoanTransaction> lastActiveReAgeTransaction = findLastActiveReAgeTransactionIn(alreadyProcessedTransactions);
        final Integer repayEvery = lastActiveReAgeTransaction.map(t -> t.getLoanReAgeParameter().getFrequencyNumber())
                .orElse(loan.getLoanProductRelatedDetail().getRepayEvery());
        final PeriodFrequencyType repaymentFrequency = lastActiveReAgeTransaction.map(t -> t.getLoanReAgeParameter().getFrequencyType())
                .orElse(loan.getLoanProductRelatedDetail().getRepaymentPeriodFrequencyType());
        final MonthEndDueDateStrategy monthEndDueDateStrategy = LoanConfigurationDetailsMapper.monthEndDueDateStrategy(loan,
                loanMeetingCalendarService);
        final BiFunction<LocalDate, Long, LocalDate> shiftByPeriods = resolvePeriodShifter(repaymentFrequency,
                loan.getLoanProductRelatedDetail().getFirstRepaymentDayOfMonth(),
                loan.getLoanProductRelatedDetail().getSecondRepaymentDayOfMonth(), monthEndDueDateStrategy);

        final MonetaryCurrency currency = loan.getCurrency();
        final List<LoanRepaymentScheduleInstallment> existingTargetInstallments = installments.stream().filter(
                i -> !i.isDownPayment() && !i.isAdditional() && isNotObligationsMet(i) && !rescheduleFromDate.isAfter(i.getDueDate()))
                .sorted(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate)).toList();

        Money remainingPrincipal = Money.zero(currency);
        for (final LoanRepaymentScheduleInstallment installment : existingTargetInstallments) {
            remainingPrincipal = remainingPrincipal.plus(installment.getPrincipalOutstanding(currency));
        }

        final LocalDate lastDueDate = lastRegularInstallmentOpt.get().getDueDate();
        int nextInstallmentNumber = installments.stream().mapToInt(LoanRepaymentScheduleInstallment::getInstallmentNumber).max().orElse(0)
                + 1;
        final List<LoanRepaymentScheduleInstallment> newInstallments = new ArrayList<>(repaymentPeriodsToAdd);
        LocalDate fromDate = lastDueDate;
        for (int i = 1; i <= repaymentPeriodsToAdd; i++) {
            final LocalDate dueDate = shiftByPeriods.apply(lastDueDate, (long) i * repayEvery);
            final LoanRepaymentScheduleInstallment newInstallment = new LoanRepaymentScheduleInstallment(loan, nextInstallmentNumber++,
                    fromDate, dueDate, ZERO, ZERO, ZERO, ZERO, false, null, ZERO);
            installments.add(newInstallment);
            newInstallments.add(newInstallment);
            fromDate = dueDate;
        }

        final List<LoanRepaymentScheduleInstallment> allTargetInstallments = new ArrayList<>(
                existingTargetInstallments.size() + newInstallments.size());
        allTargetInstallments.addAll(existingTargetInstallments);
        allTargetInstallments.addAll(newInstallments);

        if (!allTargetInstallments.isEmpty() && remainingPrincipal.isGreaterThanZero()) {
            final EqualAmortizationValues principalShares = emiCalculator.calculateEqualAmortizationValues(remainingPrincipal,
                    allTargetInstallments.size(), loan.getLoanProductRelatedDetail().getInstallmentAmountInMultiplesOf(), currency);
            for (int i = 0; i < allTargetInstallments.size(); i++) {
                final LoanRepaymentScheduleInstallment installment = allTargetInstallments.get(i);
                final Money share = principalShares.calculateValue(i);
                final BigDecimal newPrincipal = installment.getPrincipalCompleted(currency).plus(share).getAmount();
                installment.updatePrincipal(newPrincipal);
                installment.updateObligationsMet(currency, rescheduleFromDate);
            }
        }

        reprocessInstallments(installments);
    }

    private void handleChangeInterestRate(final List<LoanRepaymentScheduleInstallment> installments,
            final LoanTermVariationsData termVariationsData, final ProgressiveLoanInterestScheduleModel scheduleModel) {
        final LocalDate interestRateChangeSubmittedOnDate = termVariationsData.getTermVariationApplicableFrom();
        final BigDecimal newInterestRate = termVariationsData.getDecimalValue();
        emiCalculator.changeInterestRate(scheduleModel, interestRateChangeSubmittedOnDate, newInterestRate);
        processInterestRateChangeOnInstallments(scheduleModel, interestRateChangeSubmittedOnDate, installments);
    }

    private void handleInterestPause(final List<LoanRepaymentScheduleInstallment> installments,
            final LoanTermVariationsData termVariationsData, final ProgressiveLoanInterestScheduleModel scheduleModel) {
        final LocalDate interestRateChangeSubmittedOnDate = termVariationsData.getTermVariationApplicableFrom();
        final LocalDate pauseEndDate = termVariationsData.getDateValue();
        emiCalculator.applyInterestPause(scheduleModel, interestRateChangeSubmittedOnDate, pauseEndDate);
        processInterestRateChangeOnInstallments(scheduleModel, interestRateChangeSubmittedOnDate, installments);
    }

    private void processInterestRateChangeOnInstallments(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LocalDate interestRateChangeSubmittedOnDate, final List<LoanRepaymentScheduleInstallment> installments) {
        installments.stream() //
                .filter(installment -> isNotObligationsMet(installment)
                        && !interestRateChangeSubmittedOnDate.isAfter(installment.getDueDate()))
                .forEach(installment -> updateInstallmentIfInterestPeriodPresent(scheduleModel, installment)); //
    }

    private void updateInstallmentIfInterestPeriodPresent(final ProgressiveLoanInterestScheduleModel scheduleModel,
            final LoanRepaymentScheduleInstallment installment) {
        emiCalculator.findRepaymentPeriod(scheduleModel, installment.getFromDate(), installment.getDueDate())
                .ifPresent(interestRepaymentPeriod -> {
                    installment.updateInterestCharged(interestRepaymentPeriod.getDueInterest().getAmount());
                    installment.updatePrincipal(interestRepaymentPeriod.getDuePrincipal().getAmount());
                });
    }

    @Override
    public ChangedTransactionDetail processLatestTransaction(LoanTransaction loanTransaction, TransactionCtx ctx) {
        prepareForTransaction(loanTransaction, ctx);
        switch (loanTransaction.getTypeOf()) {
            case DISBURSEMENT -> handleDisbursement(loanTransaction, ctx);
            case WRITEOFF -> handleWriteOff(loanTransaction, ctx);
            case REFUND_FOR_ACTIVE_LOAN -> handleRefund(loanTransaction, ctx);
            case CHARGEBACK -> handleChargeback(loanTransaction, ctx);
            case CREDIT_BALANCE_REFUND -> handleCreditBalanceRefund(loanTransaction, ctx);
            case REPAYMENT, MERCHANT_ISSUED_REFUND, PAYOUT_REFUND, GOODWILL_CREDIT, CHARGE_REFUND, CHARGE_ADJUSTMENT, DOWN_PAYMENT,
                    WAIVE_INTEREST, RECOVERY_REPAYMENT, INTEREST_PAYMENT_WAIVER, CAPITALIZED_INCOME_ADJUSTMENT -> {
                if (loanTransaction.isForeclosure() && loanTransaction.isNotReversed()) {
                    // A foreclosure ends the loan on its date like a contract termination, then pays off what is due.
                    // Foreclosure is only allowed without interest recalculation.
                    handleAccelerateMaturityDate(loanTransaction, ctx);
                    recalculateInstallmentFeeCharges(loanTransaction, true);
                }
                handleRepayment(loanTransaction, ctx);
            }
            case INTEREST_REFUND -> handleInterestRefund(loanTransaction, ctx);
            case FEE_REFUND -> handleFeeRefund(loanTransaction, ctx);
            case CHARGE_OFF -> handleChargeOff(loanTransaction, ctx);
            case CHARGE_PAYMENT -> handleChargePayment(loanTransaction, ctx);
            case WAIVE_CHARGES -> log.debug("WAIVE_CHARGES transaction will not be processed.");
            case REAMORTIZE -> handleReAmortization(loanTransaction, ctx);
            case REAGE -> handleReAge(loanTransaction, ctx);
            case CAPITALIZED_INCOME -> handleCapitalizedIncome(loanTransaction, ctx);
            case CONTRACT_TERMINATION, LOAN_WITHDRAWAL -> handleContractTermination(loanTransaction, ctx);
            // TODO: Cover rest of the transaction types
            default -> log.warn("Unhandled transaction processing for transaction type: {}", loanTransaction.getTypeOf());
        }
        return ctx.getChangedTransactionDetail();
    }

    private void prepareForTransaction(final LoanTransaction loanTransaction, final TransactionCtx ctx) {
        // If we are behind, we might need to first recalculate interest
        if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            if (loanTransaction.isRepaymentLikeType() && loanTransaction.isNotReversed()) {
                progressiveTransactionCtx.setPrepayAttempt(calculateIsPrepayAttempt(loanTransaction, progressiveTransactionCtx));
            }
            recalculateInterestForDate(loanTransaction.getTransactionDate(), progressiveTransactionCtx);
        }
    }

    private void handleContractTermination(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx) {
        Money principalPortion = Money.zero(transactionCtx.getCurrency());
        Money interestPortion = Money.zero(transactionCtx.getCurrency());
        Money feeChargesPortion = Money.zero(transactionCtx.getCurrency());
        Money penaltyChargesPortion = Money.zero(transactionCtx.getCurrency());

        if (transactionCtx.getInstallments().stream().anyMatch(this::isNotObligationsMet)) {
            handleAccelerateMaturityDate(loanTransaction, transactionCtx);

            // A pending termination accrues through the regular daily accruals until its date
            if (!DateUtils.isAfterBusinessDate(loanTransaction.getTransactionDate())) {
                final BigDecimal newInterest = getInterestTillChargeOffForPeriod(loanTransaction.getLoan(),
                        loanTransaction.getTransactionDate(), transactionCtx);
                createMissingAccrualTransactionDuringChargeOffIfNeeded(newInterest, loanTransaction, loanTransaction.getTransactionDate(),
                        transactionCtx);
            }

            if (!loanTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
                recalculateInstallmentFeeCharges(loanTransaction, true);
            }

            loanTransaction.resetDerivedComponents();
            // determine how much is outstanding total and breakdown for principal, interest and charges
            for (final LoanRepaymentScheduleInstallment currentInstallment : transactionCtx.getInstallments()) {
                principalPortion = principalPortion.plus(currentInstallment.getPrincipalOutstanding(transactionCtx.getCurrency()));
                interestPortion = interestPortion.plus(currentInstallment.getInterestOutstanding(transactionCtx.getCurrency()));
                feeChargesPortion = feeChargesPortion.plus(currentInstallment.getFeeChargesOutstanding(transactionCtx.getCurrency()));
                penaltyChargesPortion = penaltyChargesPortion
                        .plus(currentInstallment.getPenaltyChargesOutstanding(transactionCtx.getCurrency()));
            }

            loanTransaction.updateComponentsAndTotal(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion);
        } else {
            loanTransaction.resetDerivedComponents();
            loanTransaction.updateComponentsAndTotal(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion);
        }

        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            progressiveTransactionCtx.setContractTerminated(true);
        }

        // A pending termination survives an early payoff, so reversing that payoff brings the termination amount back
        if (isAllComponentsZero(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion)
                && loanTransaction.isNotReversed() && !DateUtils.isAfterBusinessDate(loanTransaction.getTransactionDate())) {
            loanTransaction.reverse();
            loanTransaction.getLoan().liftEarlyTerminationSubStatus();

            if (transactionCtx instanceof ProgressiveTransactionCtx progressiveCtx) {
                progressiveCtx.setContractTerminated(false);
            }
        }
    }

    private void handleInterestRefund(final LoanTransaction loanTransaction, final TransactionCtx ctx) {
        final Loan loan = loanTransaction.getLoan();
        final LoanTransaction chargeOffTransaction = loan.getLoanTransactions().stream().filter(t -> t.isChargeOff() && t.isNotReversed())
                .findFirst().orElse(null);
        boolean chargeOffInEffect = chargeOffIsInEffect(ctx, chargeOffTransaction, loanTransaction);
        if (chargeOffInEffect) {
            final LoanChargeOffBehaviour chargeOffBehaviour = loanTransaction.getLoan().getLoanProductRelatedDetail()
                    .getChargeOffBehaviour();
            if (loan.isProgressiveSchedule() && !LoanChargeOffBehaviour.REGULAR.equals(chargeOffBehaviour)) {
                loanTransaction.updateAmount(getInterestTillChargeOffForPeriod(loan, chargeOffTransaction.getTransactionDate(), ctx));
            } else {
                Money interestPortion = Money.zero(ctx.getCurrency());
                for (final LoanRepaymentScheduleInstallment currentInstallment : ctx.getInstallments()) {
                    interestPortion = interestPortion.plus(currentInstallment.getInterestCharged(ctx.getCurrency()));
                }
                loanTransaction.updateAmount(interestPortion.getAmount());
            }
            if (ctx instanceof ProgressiveTransactionCtx progCtx) {
                progCtx.setSumOfInterestRefundAmount(progCtx.getSumOfInterestRefundAmount().add(loanTransaction.getAmount()));
            }
        } else {
            if (ctx instanceof ProgressiveTransactionCtx progCtx) {
                LocalDate targetDate = loanTransaction.getDateOf();
                final Money interestBeforeRefund = emiCalculator.getSumOfDueInterestsOnDate(progCtx.getModel(), targetDate);
                final List<Long> unmodifiedTransactionIds = progCtx.getAlreadyProcessedTransactions().stream()
                        .filter(LoanTransaction::isNotReversed).map(AbstractPersistableCustom::getId).toList();
                final List<LoanTransaction> modifiedTransactions = new ArrayList<>(progCtx.getAlreadyProcessedTransactions().stream()
                        .filter(LoanTransaction::isNotReversed).filter(tr -> tr.getId() == null).toList());
                if (validateInterestRefundTransactionRelation(loanTransaction)) {
                    final Money interestAfterRefund = interestRefundService.totalInterestByTransactions(this, loan.getId(), targetDate,
                            modifiedTransactions, unmodifiedTransactionIds, ctx.getActiveLoanTermVariations());
                    final Money newAmount = interestBeforeRefund.minus(progCtx.getSumOfInterestRefundAmount()).minus(interestAfterRefund);
                    loanTransaction.updateAmount(newAmount.getAmount());
                    if (MathUtil.isZero(loanTransaction.getAmount())) {
                        loanTransaction.reverse();
                        return;
                    }
                }
                progCtx.setSumOfInterestRefundAmount(progCtx.getSumOfInterestRefundAmount().add(loanTransaction.getAmount()));
            }
        }
        handleRepayment(loanTransaction, ctx);
    }

    // As for Interest refund, the amount is recalculated on replay and a refund that ends at zero is reversed.
    private void handleFeeRefund(final LoanTransaction loanTransaction, final TransactionCtx ctx) {
        if (ctx instanceof ProgressiveTransactionCtx progCtx) {
            final LoanTransaction refund = findRelatedRefundOfFeeRefund(loanTransaction, progCtx);
            if (refund != null) {
                loanTransaction.updateAmount(DownPaymentFees.refundAmount(loanTransaction.getLoan(), refund));
                if (MathUtil.isZero(loanTransaction.getAmount())) {
                    loanTransaction.reverse();
                    return;
                }
            }
        }
        handleRepayment(loanTransaction, ctx);
    }

    private LoanTransaction findRelatedRefundOfFeeRefund(final LoanTransaction feeRefund, final ProgressiveTransactionCtx ctx) {
        final LoanTransaction original = ctx.getChangedTransactionDetail().getTransactionChanges().stream()
                .filter(change -> feeRefund.equals(change.getNewTransaction())).map(TransactionChangeData::getOldTransaction)
                .filter(Objects::nonNull).findFirst().orElse(feeRefund);
        return original.getLoanTransactionRelations(relation -> LoanTransactionRelationTypeEnum.RELATED.equals(relation.getRelationType()))
                .stream().map(LoanTransactionRelation::getToTransaction).findFirst().orElse(null);
    }

    private boolean validateInterestRefundTransactionRelation(final LoanTransaction interestRefundTransaction) {
        return interestRefundTransaction.getLoanTransactionRelations(tr -> tr.getToTransaction().getId() != null).isEmpty();
    }

    private boolean chargeOffIsInEffect(TransactionCtx ctx, LoanTransaction chargeOffTransaction, LoanTransaction loanTransaction) {
        if (ctx instanceof ProgressiveTransactionCtx progressiveCtx && progressiveCtx.isChargedOff()) {
            return true;
        }
        if (chargeOffTransaction == null) {
            return false;
        }
        List<LoanTransaction> orderedTransactions = new ArrayList<>();
        orderedTransactions.add(chargeOffTransaction);
        orderedTransactions.add(loanTransaction);
        orderedTransactions.sort(LoanTransactionComparator.INSTANCE);

        return orderedTransactions.getFirst().isChargeOff();
    }

    private void handleReAmortization(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        final Loan loan = loanTransaction.getLoan();
        final LoanReAmortizationParameter loanReAmortizationParameter = loanTransaction.getLoanReAmortizationParameter();
        if (loan.isInterestBearing()) {
            switch (loanReAmortizationParameter.getInterestHandlingType()) {
                case DEFAULT -> handleReamortizationWithDefaultInterestHandlingType(loanTransaction, transactionCtx);
                case WAIVE_INTEREST -> handleReamortizationWithWaiveInterestHandlingType(loanTransaction, transactionCtx);
                case EQUAL_AMORTIZATION_INTEREST_SPLIT ->
                    handleReamortizationWithEqualAmortizationInterestSplitHandlingType(loanTransaction, transactionCtx);
            }
        } else {
            reamortizationOnNonInterestBearingLoan(loanTransaction, transactionCtx);
        }
    }

    private void handleReamortizationWithEqualAmortizationInterestSplitHandlingType(final LoanTransaction loanTransaction,
            final TransactionCtx transactionCtx) {
        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                && loanTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
            final LocalDate transactionDate = loanTransaction.getTransactionDate();
            final MonetaryCurrency currency = progressiveTransactionCtx.getCurrency();

            final List<LoanRepaymentScheduleInstallment> previousInstallments = progressiveTransactionCtx.getInstallments().stream()
                    .filter(installment -> !installment.getDueDate().isAfter(transactionDate)).toList();

            final List<LoanRepaymentScheduleInstallment> futureInstallments = progressiveTransactionCtx.getInstallments().stream()
                    .filter(installment -> installment.getDueDate().isAfter(transactionDate))
                    .filter(installment -> !installment.isAdditional() && !installment.isDownPayment() && !installment.isReAged()).toList();

            Money totalOverDuePrincipal = Money.zero(currency);
            Money totalOverDueFee = Money.zero(currency);
            for (LoanRepaymentScheduleInstallment installment : previousInstallments) {
                final Money outstandingPrincipal = emiCalculator
                        .findRepaymentPeriod(progressiveTransactionCtx.getModel(), installment.getFromDate(), installment.getDueDate())
                        .map(RepaymentPeriod::getOutstandingPrincipal).map(amount -> Money.of(currency, amount.getAmount()))
                        .orElse(Money.zero(currency));
                totalOverDuePrincipal = totalOverDuePrincipal.add(outstandingPrincipal);
                totalOverDueFee = totalOverDueFee.add(installment.getFeeChargesOutstanding(currency));
                installment.setFeeChargesCharged(installment.getFeeChargesPaid(currency).getAmount());
            }

            final Money totalOverDueInterest = emiCalculator.getOutstandingInterestTillDate(progressiveTransactionCtx.getModel(),
                    previousInstallments.getLast().getDueDate());

            loanTransaction.resetDerivedComponents();
            loanTransaction.updateComponentsAndTotal(totalOverDuePrincipal, totalOverDueInterest, Money.zero(currency),
                    Money.zero(currency));

            if (totalOverDuePrincipal.isZero() && totalOverDueInterest.isZero() && loanTransaction.isNotReversed()) {
                loanTransaction.reverse();
                return;
            }

            emiCalculator.updateModelRepaymentPeriodsDuringReAmortizationWithEqualInterestSplit(progressiveTransactionCtx.getModel(),
                    transactionDate);
            updateInstallmentsByRepaymentPeriods(loanTransaction, progressiveTransactionCtx);

            distributeFeeAmongFutureInstallments(totalOverDueFee, futureInstallments);
        } else {
            // TODO: implement interestRecalculation = false logic
            throw new UnsupportedOperationException(
                    "Logic for re-amortization when interest bearing loan has interestRecalculation disabled is not implemented");
        }
    }

    private void distributeFeeAmongFutureInstallments(final Money totalOverDueFee,
            final List<LoanRepaymentScheduleInstallment> futureInstallments) {
        if (totalOverDueFee.isZero() || futureInstallments.isEmpty()) {
            return;
        }

        final int numberOfFutureInstallments = futureInstallments.size();
        final MonetaryCurrency currency = totalOverDueFee.getCurrency();
        BigDecimal feePortionPerInstallment = totalOverDueFee.getAmount().divide(BigDecimal.valueOf(numberOfFutureInstallments),
                MoneyHelper.getMathContext());

        final LoanRepaymentScheduleInstallment lastFutureInstallment = futureInstallments.stream()
                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate)).get();

        BigDecimal remainingFee = totalOverDueFee.getAmount();
        for (final LoanRepaymentScheduleInstallment installment : futureInstallments) {
            if (lastFutureInstallment.equals(installment)) {
                installment.addToFeeCharges(Money.of(currency, remainingFee));
            } else {
                installment.addToFeeCharges(Money.of(currency, feePortionPerInstallment));
                remainingFee = remainingFee.subtract(feePortionPerInstallment);
            }
        }
    }

    private void handleReamortizationWithWaiveInterestHandlingType(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        throw new UnsupportedOperationException("WAIVE_INTEREST interest handling strategy for re-amortization is not implemented");
    }

    private void handleReamortizationWithDefaultInterestHandlingType(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        // re-amortization logic for interest-bearing loans
        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                && loanTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
            handleReAmortizationWithInterestRecalculationEnabled(loanTransaction, progressiveTransactionCtx);
        } else {
            // TODO: implement interestRecalculation = false logic
            throw new UnsupportedOperationException(
                    "Logic for re-amortization when interest bearing loan has interestRecalculation disabled is not implemented");
        }
    }

    private static void reamortizationOnNonInterestBearingLoan(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        LocalDate transactionDate = loanTransaction.getTransactionDate();
        List<LoanRepaymentScheduleInstallment> previousInstallments = transactionCtx.getInstallments().stream() //
                .filter(installment -> !installment.getDueDate().isAfter(transactionDate)) //
                .toList();
        List<LoanRepaymentScheduleInstallment> futureInstallments = transactionCtx.getInstallments().stream() //
                .filter(installment -> installment.getDueDate().isAfter(transactionDate)) //
                .filter(installment -> !installment.isAdditional() && !installment.isDownPayment() && !installment.isReAged()) //
                .toList();

        BigDecimal overallOverDuePrincipal = ZERO;
        for (LoanRepaymentScheduleInstallment installment : previousInstallments) {
            Money principalCompleted = installment.getPrincipalCompleted(transactionCtx.getCurrency());
            overallOverDuePrincipal = overallOverDuePrincipal
                    .add(installment.getPrincipal(transactionCtx.getCurrency()).minus(principalCompleted).getAmount());
            installment.updatePrincipal(installment.getPrincipalCompleted(transactionCtx.getCurrency()).getAmount());
            installment.updateObligationsMet(transactionCtx.getCurrency(), transactionDate);
        }

        loanTransaction.resetDerivedComponents();
        loanTransaction.updateComponentsAndTotal(Money.of(transactionCtx.getCurrency(), overallOverDuePrincipal),
                Money.zero(transactionCtx.getCurrency()), Money.zero(transactionCtx.getCurrency()),
                Money.zero(transactionCtx.getCurrency()));

        if (MathUtil.isEqualTo(overallOverDuePrincipal, ZERO) && loanTransaction.isNotReversed()) {
            loanTransaction.reverse();
            return;
        }

        LoanRepaymentScheduleInstallment lastFutureInstallment = futureInstallments.stream()
                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate)).get();
        BigDecimal reAmortizationAmountPerInstallment = overallOverDuePrincipal.divide(BigDecimal.valueOf(futureInstallments.size()),
                MoneyHelper.getRoundingMode());
        Integer installmentAmountInMultiplesOf = loanTransaction.getLoan().getLoanProductRelatedDetail()
                .getInstallmentAmountInMultiplesOf();

        for (LoanRepaymentScheduleInstallment installment : futureInstallments) {
            if (lastFutureInstallment.equals(installment)) {
                installment.addToPrincipal(transactionDate, Money.of(transactionCtx.getCurrency(), overallOverDuePrincipal));
            } else {
                if (installmentAmountInMultiplesOf != null) {
                    reAmortizationAmountPerInstallment = Money.roundToMultiplesOf(reAmortizationAmountPerInstallment,
                            installmentAmountInMultiplesOf);
                }
                installment.addToPrincipal(transactionDate, Money.of(transactionCtx.getCurrency(), reAmortizationAmountPerInstallment));
                overallOverDuePrincipal = overallOverDuePrincipal.subtract(reAmortizationAmountPerInstallment);
            }
        }
    }

    private void handleReAmortizationWithInterestRecalculationEnabled(final LoanTransaction loanTransaction,
            final ProgressiveTransactionCtx ctx) {
        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        final MonetaryCurrency currency = ctx.getCurrency();

        final List<LoanRepaymentScheduleInstallment> previousInstallments = ctx.getInstallments().stream() //
                .filter(installment -> !installment.getDueDate().isAfter(transactionDate)) //
                .toList();

        Money totalOverDuePrincipal = Money.zero(currency);
        for (LoanRepaymentScheduleInstallment installment : previousInstallments) {
            final Money principalCompleted = installment.getPrincipalCompleted(currency);
            totalOverDuePrincipal = totalOverDuePrincipal.add(installment.getPrincipal(currency).minus(principalCompleted));
        }

        final Money totalOverDueInterest = emiCalculator.getOutstandingInterestTillDate(ctx.getModel(),
                previousInstallments.getLast().getDueDate());

        loanTransaction.resetDerivedComponents();
        loanTransaction.updateComponentsAndTotal(totalOverDuePrincipal, totalOverDueInterest, Money.zero(currency), Money.zero(currency));

        if (totalOverDuePrincipal.isZero() && totalOverDueInterest.isZero() && loanTransaction.isNotReversed()) {
            loanTransaction.reverse();
            return;
        }

        // Update the existing model with re-amortized periods
        emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(ctx.getModel(), transactionDate);
        updateInstallmentsByRepaymentPeriods(loanTransaction, ctx);
    }

    @Override
    protected void handleChargeback(LoanTransaction loanTransaction, TransactionCtx ctx) {
        processCreditTransaction(loanTransaction, ctx);
    }

    protected void handleCreditBalanceRefund(LoanTransaction loanTransaction, TransactionCtx ctx) {
        MonetaryCurrency currency = ctx.getCurrency();
        List<LoanRepaymentScheduleInstallment> installments = ctx.getInstallments();
        MoneyHolder overpaymentHolder = ctx.getOverpaymentHolder();

        if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            var model = progressiveTransactionCtx.getModel();

            // Copy and paste Logic from super.handleCreditBalanceRefund
            loanTransaction.resetDerivedComponents();
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings = new ArrayList<>();
            final Comparator<LoanRepaymentScheduleInstallment> byDate = Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate);
            List<LoanRepaymentScheduleInstallment> installmentToBeProcessed = installments.stream().filter(i -> !i.isDownPayment())
                    .sorted(byDate).toList();
            final Money zeroMoney = Money.zero(currency);
            Money transactionAmount = loanTransaction.getAmount(currency);
            Money principalPortion = MathUtil.negativeToZero(loanTransaction.getAmount(currency).minus(overpaymentHolder.getMoneyObject()));
            Money repaidAmount = MathUtil.negativeToZero(transactionAmount.minus(principalPortion));
            loanTransaction.setOverPayments(repaidAmount);
            overpaymentHolder.setMoneyObject(overpaymentHolder.getMoneyObject().minus(repaidAmount));
            loanTransaction.updateComponents(principalPortion, zeroMoney, zeroMoney, zeroMoney);

            if (principalPortion.isGreaterThanZero()) {
                final LocalDate transactionDate = loanTransaction.getTransactionDate();
                boolean loanTransactionMapped = false;
                LocalDate pastDueDate = null;
                for (final LoanRepaymentScheduleInstallment currentInstallment : installmentToBeProcessed) {
                    pastDueDate = currentInstallment.getDueDate();
                    if (!currentInstallment.isAdditional() && DateUtils.isAfter(currentInstallment.getDueDate(), transactionDate)) {

                        emiCalculator.creditPrincipal(model, transactionDate, transactionAmount);
                        updateInstallmentsByRepaymentPeriods(loanTransaction, progressiveTransactionCtx);

                        if (repaidAmount.isGreaterThanZero()) {
                            emiCalculator.payPrincipal(model, currentInstallment.getFromDate(), currentInstallment.getDueDate(),
                                    transactionDate, repaidAmount);
                            updateInstallmentsByRepaymentPeriods(loanTransaction, progressiveTransactionCtx);
                            currentInstallment.payPrincipalComponent(transactionDate, repaidAmount);
                            transactionMappings.add(LoanTransactionToRepaymentScheduleMapping.createFrom(loanTransaction,
                                    currentInstallment, repaidAmount, zeroMoney, zeroMoney, zeroMoney));
                        }
                        loanTransactionMapped = true;
                        break;

                        // If already exists an additional installment just update the due date and
                        // principal from the Loan chargeback / CBR transaction
                    } else if (isTrailingAdditionalInstallment(currentInstallment, installmentToBeProcessed)) {
                        if (DateUtils.isAfter(transactionDate, currentInstallment.getDueDate())) {
                            currentInstallment.updateDueDate(transactionDate);
                        }

                        currentInstallment.updateCredits(transactionDate, transactionAmount);
                        if (repaidAmount.isGreaterThanZero()) {
                            currentInstallment.payPrincipalComponent(loanTransaction.getTransactionDate(), repaidAmount);
                            transactionMappings.add(LoanTransactionToRepaymentScheduleMapping.createFrom(loanTransaction,
                                    currentInstallment, repaidAmount, zeroMoney, zeroMoney, zeroMoney));
                        }
                        loanTransactionMapped = true;
                        break;
                    }
                }

                // New installment will be added (N+1 scenario)
                if (!loanTransactionMapped) {
                    if (transactionDate.equals(pastDueDate)) {
                        // Transaction is on Maturity date, no additional installment is needed
                        LoanRepaymentScheduleInstallment currentInstallment = installmentToBeProcessed.getLast();

                        emiCalculator.creditPrincipal(model, transactionDate, transactionAmount);
                        updateInstallmentsByRepaymentPeriods(loanTransaction, progressiveTransactionCtx);

                        if (repaidAmount.isGreaterThanZero()) {
                            emiCalculator.payPrincipal(model, currentInstallment.getFromDate(), currentInstallment.getDueDate(),
                                    transactionDate, repaidAmount);
                            updateInstallmentsByRepaymentPeriods(loanTransaction, progressiveTransactionCtx);
                            currentInstallment.payPrincipalComponent(transactionDate, repaidAmount);
                            transactionMappings.add(LoanTransactionToRepaymentScheduleMapping.createFrom(loanTransaction,
                                    currentInstallment, repaidAmount, zeroMoney, zeroMoney, zeroMoney));
                        }
                    } else {
                        // transaction is after maturity date, create an additional installment
                        Loan loan = loanTransaction.getLoan();
                        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, (installments.size() + 1),
                                pastDueDate, transactionDate, transactionAmount.getAmount(), zeroMoney.getAmount(), zeroMoney.getAmount(),
                                zeroMoney.getAmount(), false, null);
                        installment.markAsAdditional();
                        installment.addToCreditedPrincipal(transactionAmount.getAmount());
                        loan.addLoanRepaymentScheduleInstallment(installment);

                        if (repaidAmount.isGreaterThanZero()) {
                            installment.payPrincipalComponent(loanTransaction.getTransactionDate(), repaidAmount);
                            transactionMappings.add(LoanTransactionToRepaymentScheduleMapping.createFrom(loanTransaction, installment,
                                    repaidAmount, zeroMoney, zeroMoney, zeroMoney));
                        }
                    }
                }

                loanTransaction.updateLoanTransactionToRepaymentScheduleMappings(transactionMappings);
            }
        } else {
            super.handleCreditBalanceRefund(loanTransaction, currency, installments, overpaymentHolder);
        }
    }

    private CreditAllocationStrategy resolveCreditAllocationStrategy(LoanTransaction loanTransaction) {
        return LoanCreditAllocationRule.resolveAllocationStrategy(loanTransaction.getLoan().getCreditAllocationRules(),
                loanTransaction.getTypeOf());
    }

    protected LoanTransaction findChargebackOriginalTransaction(LoanTransaction chargebackTransaction, TransactionCtx ctx) {
        ChangedTransactionDetail changedTransactionDetail = ctx.getChangedTransactionDetail();
        Long chargebackId = chargebackTransaction.getId(); // this the normal case without reverse-replay
        if (changedTransactionDetail != null) {
            final List<TransactionChangeData> transactionChanges = changedTransactionDetail.getTransactionChanges();
            if (chargebackId == null) {
                // the chargeback transaction was changed, so we need to look it up from the ctx.
                chargebackId = transactionChanges.stream().filter(change -> change.getNewTransaction().equals(chargebackTransaction))
                        .flatMap(change -> Optional.ofNullable(change.getOldTransaction()).map(AbstractPersistableCustom::getId).stream())
                        .findFirst().orElse(null);
            }

            Long toId = chargebackId;
            Optional<LoanTransaction> fromTransaction = changedTransactionDetail.getTransactionChanges().stream()
                    .map(TransactionChangeData::getNewTransaction)
                    .filter(tr -> tr.getLoanTransactionRelations().stream().anyMatch(hasMatchingToLoanTransaction(toId, CHARGEBACK))
                            || tr.getLoanTransactionRelations().stream()
                                    .anyMatch(this.hasMatchingToLoanTransaction(chargebackTransaction, CHARGEBACK)))
                    .findFirst();
            if (fromTransaction.isPresent()) {
                return fromTransaction.get();
            }
        }
        Long toId = chargebackId;
        // if the original transaction is not in the ctx, then it means that it has not changed during reverse replay
        Optional<LoanTransaction> fromTransaction = chargebackTransaction.getLoan().getLoanTransactions().stream()
                .filter(tr -> tr.getLoanTransactionRelations().stream().anyMatch(this.hasMatchingToLoanTransaction(toId, CHARGEBACK))
                        || tr.getLoanTransactionRelations().stream()
                                .anyMatch(this.hasMatchingToLoanTransaction(chargebackTransaction, CHARGEBACK)))
                .findFirst();
        if (fromTransaction.isEmpty()) {
            throw new RuntimeException("Chargeback transaction must have an original transaction");
        }
        return fromTransaction.get();
    }

    private Map<AllocationType, Money> calculateChargebackAllocationMapPrincipalOnly(Money transactionAmount, MonetaryCurrency currency) {
        Map<AllocationType, Money> chargebackAllocation = new HashMap<>();
        chargebackAllocation.put(PRINCIPAL, transactionAmount);
        chargebackAllocation.put(INTEREST, Money.zero(currency));
        chargebackAllocation.put(PENALTY, Money.zero(currency));
        chargebackAllocation.put(FEE, Money.zero(currency));
        return chargebackAllocation;
    }

    /**
     * Finds and returns installment from the provided context which has the given due date.
     *
     * @param ctx
     *            Progressive transaction context
     * @param dueDate
     *            installment's due date
     * @return found installment or null if there is no matching installment.
     */
    private LoanRepaymentScheduleInstallment getInstallmentWithDueDate(@NotNull final ProgressiveTransactionCtx ctx,
            @NotNull final LocalDate dueDate) {
        return ctx.getInstallments().stream().filter(i -> i.getDueDate().isEqual(dueDate)).findAny().orElse(null);
    }

    /**
     * Finds and returns installment from the provided context which has from date <= given date < due date.
     *
     * @param ctx
     *            Progressive transaction context
     * @param date
     *            the given date
     * @return found installment or null if there is no matching installment.
     */
    private LoanRepaymentScheduleInstallment getRelatedInstallmentByFromDateInclusiveAndToDateExclusive(
            @NotNull final ProgressiveTransactionCtx ctx, @NotNull final LocalDate date) {
        if (ctx.getInstallments() == null) {
            return null;
        }
        return ctx.getInstallments().stream().filter(i -> !date.isBefore(i.getFromDate()) && date.isBefore(i.getDueDate())).findAny()
                .orElse(null);
    }

    protected void processCreditTransactionWithEmiCalculator(LoanTransaction loanTransaction, ProgressiveTransactionCtx ctx) {

        ProgressiveLoanInterestScheduleModel model = ctx.getModel();
        MonetaryCurrency currency = ctx.getCurrency();
        loanTransaction.resetDerivedComponents();
        Money transactionAmount = loanTransaction.getAmount(currency);
        Money totalOverpaid = ctx.getOverpaymentHolder().getMoneyObject();
        loanTransaction.setOverPayments(totalOverpaid);
        if (!transactionAmount.isGreaterThanZero()) {
            return;
        }
        if (!loanTransaction.isChargeback()) {
            throw new RuntimeException("Unsupported transaction " + loanTransaction.getTypeOf().name());
        }
        final CreditAllocationStrategy creditAllocationStrategy = resolveCreditAllocationStrategy(loanTransaction);
        final Map<AllocationType, Money> chargebackAllocation = switch (creditAllocationStrategy) {
            // whole amount should allocate as principal no need to check previous chargebacks.
            case PRINCIPAL_ONLY -> calculateChargebackAllocationMapPrincipalOnly(transactionAmount, currency);
            case RULE_BASED -> calculateChargebackAllocationMapByCreditAllocationRule(loanTransaction, ctx);
        };

        loanTransaction.updateComponents(chargebackAllocation.get(PRINCIPAL), chargebackAllocation.get(INTEREST),
                chargebackAllocation.get(FEE), chargebackAllocation.get(PENALTY));

        LocalDate lastInstallmentDueDate = model.getMaturityDate();
        if (!loanTransaction.getTransactionDate().isAfter(lastInstallmentDueDate)) {
            // handle charge back before or on last installments due date

            if (chargebackAllocation.get(PRINCIPAL).isGreaterThanZero()) {
                emiCalculator.creditPrincipal(model, loanTransaction.getTransactionDate(), chargebackAllocation.get(PRINCIPAL));
            }

            if (chargebackAllocation.get(INTEREST).isGreaterThanZero()) {
                emiCalculator.creditInterest(model, loanTransaction.getTransactionDate(), chargebackAllocation.get(INTEREST));
            }

            // update repayment periods until maturity date, for principal and interest portions
            updateInstallmentsByRepaymentPeriods(loanTransaction, ctx);

            // search last instalment if transaction is posted on last installment's due date
            // otherwise search installment where transaction date is in from date (inclusive) to due date (exclusive)
            // interval
            LoanRepaymentScheduleInstallment instalment = lastInstallmentDueDate.isEqual(loanTransaction.getTransactionDate())
                    ? getInstallmentWithDueDate(ctx, loanTransaction.getTransactionDate())
                    : getRelatedInstallmentByFromDateInclusiveAndToDateExclusive(ctx, loanTransaction.getTransactionDate());
            // recognize fees and penalties only because principal and interest portions are already updated.
            recognizeFeePenaltiesAmountsAfterChargeback(ctx, instalment, chargebackAllocation);
        } else {
            // (N+1)th installment case for post maturity date charge back
            LoanRepaymentScheduleInstallment instalment = ctx.getInstallments().stream()
                    .filter(i -> isTrailingAdditionalInstallment(i, ctx.getInstallments())).findAny()
                    .orElseGet(() -> createAdditionalInstalment(loanTransaction, ctx));
            // recognize principal, interest, fees and penalties portions
            recognizeAmountsAfterChargeback(ctx, loanTransaction.getTransactionDate(), instalment, chargebackAllocation);
            if (instalment.getDueDate().isBefore(loanTransaction.getTransactionDate())) {
                instalment.updateDueDate(loanTransaction.getTransactionDate());
            }
        }

        allocateOverpayment(loanTransaction, ctx);
    }

    private LoanRepaymentScheduleInstallment createAdditionalInstalment(LoanTransaction loanTransaction, ProgressiveTransactionCtx ctx) {
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loanTransaction.getLoan(),
                (ctx.getInstallments().size() + 1), ctx.getModel().getMaturityDate(), loanTransaction.getTransactionDate(), ZERO, ZERO,
                ZERO, ZERO, false, null);
        installment.markAsAdditional();
        loanTransaction.getLoan().addLoanRepaymentScheduleInstallment(installment);
        return installment;
    }

    private Map<AllocationType, Money> calculateChargebackAllocationMapByCreditAllocationRule(LoanTransaction loanTransaction,
            TransactionCtx ctx) {
        MonetaryCurrency currency = ctx.getCurrency();
        LoanTransaction originalTransaction = findChargebackOriginalTransaction(loanTransaction, ctx);
        // get the original allocation from the original transaction
        Map<AllocationType, Money> originalAllocationNotAdjusted = getOriginalAllocation(originalTransaction, currency);
        LoanCreditAllocationRule chargebackAllocationRule = getChargebackAllocationRules(loanTransaction);

        // if there were earlier chargebacks then let's calculate the remaining amounts for each portion
        Map<AllocationType, Money> originalAllocation = adjustOriginalAllocationWithFormerChargebacks(originalTransaction,
                originalAllocationNotAdjusted, loanTransaction, ctx, chargebackAllocationRule);

        // calculate the current chargeback allocation
        return calculateChargebackAllocationMap(originalAllocation, loanTransaction.getAmount(currency).getAmount(),
                chargebackAllocationRule.getAllocationTypes(), currency);
    }

    protected void processCreditTransaction(LoanTransaction loanTransaction, TransactionCtx ctx) {
        if (loanTransaction.getLoan().isInterestRecalculationEnabled()) {
            processCreditTransactionWithEmiCalculator(loanTransaction, (ProgressiveTransactionCtx) ctx);
            return;
        }
        final CreditAllocationStrategy creditAllocationStrategy = resolveCreditAllocationStrategy(loanTransaction);
        switch (creditAllocationStrategy) {
            case PRINCIPAL_ONLY ->
                super.processCreditTransaction(loanTransaction, ctx.getOverpaymentHolder(), ctx.getCurrency(), ctx.getInstallments());
            case RULE_BASED -> processCreditTransactionByCreditAllocationRule(loanTransaction, ctx);
        }
    }

    private void processCreditTransactionByCreditAllocationRule(LoanTransaction loanTransaction, TransactionCtx ctx) {
        loanTransaction.resetDerivedComponents();
        MonetaryCurrency currency = ctx.getCurrency();
        final Comparator<LoanRepaymentScheduleInstallment> byDate = Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate);
        ctx.getInstallments().sort(byDate);
        final Money zeroMoney = Money.zero(currency);
        Money transactionAmount = loanTransaction.getAmount(currency);
        Money totalOverpaid = ctx.getOverpaymentHolder().getMoneyObject();
        Money amountToDistribute = MathUtil.negativeToZero(transactionAmount).minus(totalOverpaid);
        Money overpaymentAmount = MathUtil.negativeToZero(transactionAmount.minus(amountToDistribute));
        loanTransaction.setOverPayments(overpaymentAmount);
        if (!transactionAmount.isGreaterThanZero()) {
            return;
        }
        if (!loanTransaction.isChargeback()) {
            throw new RuntimeException("Unsupported transaction " + loanTransaction.getTypeOf().name());
        }

        LoanTransaction originalTransaction = findChargebackOriginalTransaction(loanTransaction, ctx);
        // get the original allocation from the original transaction
        Map<AllocationType, Money> originalAllocationNotAdjusted = getOriginalAllocation(originalTransaction, currency);
        LoanCreditAllocationRule chargebackAllocationRule = getChargebackAllocationRules(loanTransaction);

        // if there were earlier chargebacks then let's calculate the remaining amounts for each portion
        Map<AllocationType, Money> originalAllocation = adjustOriginalAllocationWithFormerChargebacks(originalTransaction,
                originalAllocationNotAdjusted, loanTransaction, ctx, chargebackAllocationRule);

        // calculate the current chargeback allocation
        Map<AllocationType, Money> chargebackAllocation = calculateChargebackAllocationMap(originalAllocation,
                transactionAmount.getAmount(), chargebackAllocationRule.getAllocationTypes(), currency);

        loanTransaction.updateComponents(chargebackAllocation.get(PRINCIPAL), chargebackAllocation.get(INTEREST),
                chargebackAllocation.get(FEE), chargebackAllocation.get(PENALTY));

        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        boolean loanTransactionMapped = false;
        LocalDate pastDueDate = null;
        for (final LoanRepaymentScheduleInstallment currentInstallment : ctx.getInstallments()) {
            pastDueDate = currentInstallment.getDueDate();
            if (!currentInstallment.isAdditional() && DateUtils.isAfter(currentInstallment.getDueDate(), transactionDate)) {
                recognizeAmountsAfterChargeback(ctx, transactionDate, currentInstallment, chargebackAllocation);
                loanTransactionMapped = true;
                break;

                // If already exists an additional installment just update the due date and
                // principal from the Loan chargeback / CBR transaction
            } else if (isTrailingAdditionalInstallment(currentInstallment, ctx.getInstallments())) {
                if (DateUtils.isAfter(transactionDate, currentInstallment.getDueDate())) {
                    currentInstallment.updateDueDate(transactionDate);
                }
                recognizeAmountsAfterChargeback(ctx, transactionDate, currentInstallment, chargebackAllocation);
                loanTransactionMapped = true;
                break;
            }
        }

        // New installment will be added (N+1 scenario)
        if (!loanTransactionMapped) {
            if (loanTransaction.getTransactionDate().equals(pastDueDate)) {
                LoanRepaymentScheduleInstallment currentInstallment = ctx.getInstallments().getLast();
                recognizeAmountsAfterChargeback(ctx, transactionDate, currentInstallment, chargebackAllocation);
            } else {
                Loan loan = loanTransaction.getLoan();
                LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan,
                        (ctx.getInstallments().size() + 1), pastDueDate, transactionDate, zeroMoney.getAmount(), zeroMoney.getAmount(),
                        zeroMoney.getAmount(), zeroMoney.getAmount(), false, null);
                recognizeAmountsAfterChargeback(ctx, transactionDate, installment, chargebackAllocation);
                installment.markAsAdditional();
                loan.addLoanRepaymentScheduleInstallment(installment);
            }
        }
        allocateOverpayment(loanTransaction, ctx);
    }

    private Map<AllocationType, Money> adjustOriginalAllocationWithFormerChargebacks(LoanTransaction originalTransaction,
            Map<AllocationType, Money> originalAllocation, LoanTransaction chargebackTransaction, TransactionCtx ctx,
            LoanCreditAllocationRule chargebackAllocationRule) {
        // these are the list of existing transactions
        List<LoanTransaction> allTransactions = new ArrayList<>(chargebackTransaction.getLoan().getLoanTransactions());

        // Remove the current chargeback from the list
        allTransactions.remove(chargebackTransaction);
        final ChangedTransactionDetail changedTransactionDetail = ctx.getChangedTransactionDetail();
        if (changedTransactionDetail != null) {
            final List<TransactionChangeData> transactionChanges = changedTransactionDetail.getTransactionChanges();

            transactionChanges.stream().filter(change -> change.getNewTransaction().equals(chargebackTransaction))
                    .map(TransactionChangeData::getOldTransaction).filter(Objects::nonNull).findFirst().ifPresent(allTransactions::remove);

            // Add the replayed transactions and remove their old version before the replay
            for (TransactionChangeData change : transactionChanges) {
                LoanTransaction oldTransaction = change.getOldTransaction();
                LoanTransaction newTransaction = change.getNewTransaction();

                if (oldTransaction != null) {
                    allTransactions.removeIf(tr -> Objects.equals(tr.getId(), oldTransaction.getId()));
                }
                allTransactions.add(newTransaction);
            }
        }

        // keep only the chargeback transactions
        List<LoanTransaction> chargebacks = allTransactions.stream().filter(LoanTransaction::isChargeback).toList();

        // let's figure out the original transaction for these chargebacks, and order them by ascending order
        Comparator<LoanTransaction> comparator = LoanTransactionComparator.INSTANCE;
        List<LoanTransaction> chargebacksForTheSameOriginal = chargebacks.stream()
                .filter(tr -> Objects.equals(findChargebackOriginalTransaction(tr, ctx), originalTransaction)
                        && comparator.compare(tr, chargebackTransaction) < 0)
                .sorted(comparator).toList();

        Map<AllocationType, Money> allocation = new HashMap<>(originalAllocation);
        for (LoanTransaction loanTransaction : chargebacksForTheSameOriginal) {
            Map<AllocationType, Money> temp = calculateChargebackAllocationMap(allocation, loanTransaction.getAmount(),
                    chargebackAllocationRule.getAllocationTypes(), ctx.getCurrency());
            allocation.keySet().forEach(k -> allocation.put(k, allocation.get(k).minus(temp.get(k))));
        }
        return allocation;
    }

    private void recognizeFeePenaltiesAmountsAfterChargeback(TransactionCtx ctx, LoanRepaymentScheduleInstallment installment,
            Map<AllocationType, Money> chargebackAllocation) {
        MonetaryCurrency currency = ctx.getCurrency();
        Money fee = chargebackAllocation.get(FEE);
        if (fee.isGreaterThanZero()) {
            installment.addToCreditedFee(fee.getAmount());
            installment.addToChargePortion(fee, Money.zero(currency), Money.zero(currency), Money.zero(currency), Money.zero(currency),
                    Money.zero(currency));
        }

        Money penalty = chargebackAllocation.get(PENALTY);
        if (penalty.isGreaterThanZero()) {
            installment.addToCreditedPenalty(penalty.getAmount());
            installment.addToChargePortion(Money.zero(currency), Money.zero(currency), Money.zero(currency), penalty, Money.zero(currency),
                    Money.zero(currency));
        }
    }

    private void recognizeAmountsAfterChargeback(final TransactionCtx ctx, final LocalDate transactionDate,
            final LoanRepaymentScheduleInstallment installment, final Map<AllocationType, Money> chargebackAllocation) {
        final Money principal = chargebackAllocation.get(PRINCIPAL);
        if (principal != null && principal.isGreaterThanZero()) {
            installment.addToCreditedPrincipal(principal.getAmount());
            installment.addToPrincipal(transactionDate, principal);
        }

        final Money interest = chargebackAllocation.get(INTEREST);
        if (interest != null && interest.isGreaterThanZero()) {
            installment.addToCreditedInterest(interest.getAmount());
            installment.addToInterest(transactionDate, interest);
        }
        recognizeFeePenaltiesAmountsAfterChargeback(ctx, installment, chargebackAllocation);
    }

    @NotNull
    private LoanCreditAllocationRule getChargebackAllocationRules(LoanTransaction loanTransaction) {
        return loanTransaction.getLoan().getCreditAllocationRules().stream()
                .filter(tr -> tr.getTransactionType().equals(CreditAllocationTransactionType.CHARGEBACK)).findFirst().orElseThrow();
    }

    @NotNull
    private Map<AllocationType, Money> getOriginalAllocation(LoanTransaction originalLoanTransaction, MonetaryCurrency currency) {
        Map<AllocationType, Money> originalAllocation = new HashMap<>();
        originalAllocation.put(PRINCIPAL, Money.of(currency, originalLoanTransaction.getPrincipalPortion()));
        originalAllocation.put(INTEREST, Money.of(currency, originalLoanTransaction.getInterestPortion()));
        originalAllocation.put(PENALTY, Money.of(currency, originalLoanTransaction.getPenaltyChargesPortion()));
        originalAllocation.put(FEE, Money.of(currency, originalLoanTransaction.getFeeChargesPortion()));
        return originalAllocation;
    }

    protected Map<AllocationType, Money> calculateChargebackAllocationMap(Map<AllocationType, Money> originalAllocation,
            BigDecimal amountToDistribute, List<AllocationType> allocationTypes, MonetaryCurrency currency) {
        BigDecimal remainingAmount = amountToDistribute;
        Map<AllocationType, Money> result = new HashMap<>();
        Arrays.stream(AllocationType.values()).forEach(allocationType -> result.put(allocationType, Money.of(currency, ZERO)));
        for (AllocationType allocationType : allocationTypes) {
            if (remainingAmount.compareTo(ZERO) > 0) {
                BigDecimal originalAmount = originalAllocation.get(allocationType).getAmount();
                if (originalAmount != null && remainingAmount.compareTo(originalAmount) > 0 && originalAmount.compareTo(ZERO) > 0) {
                    result.put(allocationType, Money.of(currency, originalAmount));
                    remainingAmount = remainingAmount.subtract(originalAmount);
                } else if (originalAmount != null && remainingAmount.compareTo(originalAmount) <= 0 && originalAmount.compareTo(ZERO) > 0) {
                    result.put(allocationType, Money.of(currency, remainingAmount));
                    remainingAmount = ZERO;
                }
            }
        }
        return result;
    }

    private Predicate<LoanTransactionRelation> hasMatchingToLoanTransaction(Long id, LoanTransactionRelationTypeEnum typeEnum) {
        return relation -> relation.getRelationType().equals(typeEnum) && Objects.equals(relation.getToTransaction().getId(), id);
    }

    private Predicate<LoanTransactionRelation> hasMatchingToLoanTransaction(LoanTransaction loanTransaction,
            LoanTransactionRelationTypeEnum typeEnum) {
        return relation -> relation.getRelationType().equals(typeEnum) && Objects.equals(relation.getToTransaction(), loanTransaction);
    }

    protected void handleRefund(LoanTransaction loanTransaction, TransactionCtx ctx) {
        MonetaryCurrency currency = ctx.getCurrency();
        Money zero = Money.zero(currency);
        List<LoanTransactionToRepaymentScheduleMapping> transactionMappings = new ArrayList<>();
        Money transactionAmountUnprocessed = loanTransaction.getAmount(currency);

        LoanPaymentAllocationRule paymentAllocationRule = getAllocationRule(loanTransaction);
        Balances balances = new Balances(zero, zero, zero, zero);
        List<PaymentAllocationType> paymentAllocationTypes;
        FutureInstallmentAllocationRule futureInstallmentAllocationRule;
        if (paymentAllocationRule.getTransactionType().isDefault()) {
            // if the allocation rule is not defined then the reverse order of the default allocation rule will be used
            paymentAllocationTypes = new ArrayList<>(paymentAllocationRule.getAllocationTypes());
            Collections.reverse(paymentAllocationTypes);
            futureInstallmentAllocationRule = FutureInstallmentAllocationRule.LAST_INSTALLMENT;
        } else {
            paymentAllocationTypes = paymentAllocationRule.getAllocationTypes();
            futureInstallmentAllocationRule = paymentAllocationRule.getFutureInstallmentAllocationRule();
        }
        Loan loan = loanTransaction.getLoan();
        LoanScheduleProcessingType scheduleProcessingType = loan.getLoanProductRelatedDetail().getLoanScheduleProcessingType();
        if (scheduleProcessingType.isHorizontal()) {
            LinkedHashMap<DueType, List<PaymentAllocationType>> paymentAllocationsMap = paymentAllocationTypes.stream().collect(
                    Collectors.groupingBy(PaymentAllocationType::getDueType, LinkedHashMap::new, mapping(Function.identity(), toList())));

            for (Map.Entry<DueType, List<PaymentAllocationType>> paymentAllocationsEntry : paymentAllocationsMap.entrySet()) {
                transactionAmountUnprocessed = refundTransactionHorizontally(loanTransaction, ctx, transactionAmountUnprocessed,
                        paymentAllocationsEntry.getValue(), futureInstallmentAllocationRule, transactionMappings, balances);
                if (!transactionAmountUnprocessed.isGreaterThanZero()) {
                    break;
                }
            }
        } else if (scheduleProcessingType.isVertical()) {
            for (PaymentAllocationType paymentAllocationType : paymentAllocationTypes) {
                transactionAmountUnprocessed = refundTransactionVertically(loanTransaction, ctx, transactionMappings,
                        transactionAmountUnprocessed, futureInstallmentAllocationRule, balances, paymentAllocationType);
                if (!transactionAmountUnprocessed.isGreaterThanZero()) {
                    break;
                }
            }
        }

        loanTransaction.updateComponents(balances.getAggregatedPrincipalPortion(), balances.getAggregatedInterestPortion(),
                balances.getAggregatedFeeChargesPortion(), balances.getAggregatedPenaltyChargesPortion());
        loanTransaction.updateLoanTransactionToRepaymentScheduleMappings(transactionMappings);
    }

    private void processSingleTransaction(LoanTransaction loanTransaction, final TransactionCtx ctx) {
        boolean isNew = loanTransaction.getId() == null;
        LoanTransaction processTransaction = loanTransaction;
        if (!isNew) {
            // For existing transactions, check if the re-payment breakup (principal, interest, fees, penalties) has
            // changed.
            processTransaction = LoanTransaction.copyTransactionProperties(loanTransaction);
            ctx.getChangedTransactionDetail().addTransactionChange(new TransactionChangeData(loanTransaction, processTransaction));
        }
        // Reset derived component of new loan transaction and re-process transaction
        processLatestTransaction(processTransaction, ctx);
        if (loanTransaction.isInterestWaiver()) {
            processTransaction.adjustInterestComponent();
        }
        if (isNew) {
            checkRegisteredNewTransaction(loanTransaction, ctx);
        } else {
            updateOrRegisterNewTransaction(loanTransaction, processTransaction, ctx);
        }
    }

    private List<LoanTransaction> processOverpaidTransactions(List<LoanTransaction> overpaidTransactions, ProgressiveTransactionCtx ctx) {
        List<LoanTransaction> remainingTransactions = new ArrayList<>(overpaidTransactions);
        MonetaryCurrency currency = ctx.getCurrency();
        MoneyHolder overpaymentHolder = ctx.getOverpaymentHolder();
        Money zero = Money.zero(currency);
        for (LoanTransaction transaction : overpaidTransactions) {
            Money overpayment = transaction.getOverPaymentPortion(currency);
            Money ctxOverpayment = overpaymentHolder.getMoneyObject();
            Money processAmount = MathUtil.min(ctxOverpayment, overpayment, false);
            if (MathUtil.isEmpty(processAmount)) {
                continue;
            }

            LoanTransaction processTransaction = transaction;
            boolean isNew = transaction.getId() == null;
            if (!isNew) {
                processTransaction = transaction.copyTransactionPropertiesAndMappings();
                ctx.getChangedTransactionDetail().addTransactionChange(new TransactionChangeData(transaction, processTransaction));
            }
            overpayment = MathUtil.minus(overpayment, processAmount);
            processTransaction.setOverPayments(overpayment);
            ctxOverpayment = MathUtil.minus(ctxOverpayment, processAmount);
            overpaymentHolder.setMoneyObject(ctxOverpayment);

            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings = new ArrayList<>();
            Balances balances = new Balances(zero, zero, zero, zero);

            Money unprocessed = processPeriods(processTransaction, processAmount, transactionMappings, balances, ctx);

            processTransaction.setOverPayments(MathUtil.plus(overpayment, unprocessed));
            overpaymentHolder.setMoneyObject(MathUtil.plus(ctxOverpayment, unprocessed));

            processTransaction.updateComponents(balances.getAggregatedPrincipalPortion(), balances.getAggregatedInterestPortion(),
                    balances.getAggregatedFeeChargesPortion(), balances.getAggregatedPenaltyChargesPortion());
            processTransaction.addLoanTransactionToRepaymentScheduleMappings(transactionMappings);

            if (processTransaction.isInterestWaiver()) {
                processTransaction.adjustInterestComponent();
            }
            if (isNew) {
                processTransaction = checkRegisteredNewTransaction(transaction, ctx);
            } else {
                processTransaction = updateOrRegisterNewTransaction(transaction, processTransaction, ctx);
            }
            remainingTransactions.remove(transaction);
            if (processTransaction.isOverPaid()) {
                remainingTransactions.add(processTransaction);
            }
        }
        return remainingTransactions;
    }

    private LoanTransaction checkRegisteredNewTransaction(LoanTransaction newTransaction, TransactionCtx ctx) {
        ChangedTransactionDetail changedTransactionDetail = ctx.getChangedTransactionDetail();
        Optional<TransactionChangeData> transactionChange = changedTransactionDetail.getTransactionChanges().stream()
                .filter(change -> change.getNewTransaction().equals(newTransaction)).findFirst();

        if (transactionChange.isPresent()) {
            LoanTransaction oldTransaction = transactionChange.get().getOldTransaction();
            LoanTransaction applicableTransaction = useOldTransactionIfApplicable(oldTransaction, newTransaction, ctx);
            if (applicableTransaction != null) {
                return applicableTransaction;
            }
        }
        return newTransaction;
    }

    private LoanTransaction updateOrRegisterNewTransaction(LoanTransaction oldTransaction, LoanTransaction newTransaction,
            TransactionCtx ctx) {
        LoanTransaction applicableTransaction = useOldTransactionIfApplicable(oldTransaction, newTransaction, ctx);
        if (applicableTransaction != null) {
            return applicableTransaction;
        }

        newTransaction.copyLoanTransactionRelations(oldTransaction.getLoanTransactionRelations());

        ctx.getChangedTransactionDetail().addTransactionChange(new TransactionChangeData(oldTransaction, newTransaction));
        return newTransaction;
    }

    @Nullable
    static LoanTransaction useOldTransactionIfApplicable(LoanTransaction oldTransaction, LoanTransaction newTransaction,
            TransactionCtx ctx) {
        MonetaryCurrency currency = ctx.getCurrency();
        ChangedTransactionDetail changedTransactionDetail = ctx.getChangedTransactionDetail();
        if (oldTransaction.getTypeOf().isWaiveCharges()) {
            // WAIVE_CHARGES is not reprocessed, so there is nothing to replace it with. A replacement would lose the
            // charge paid-by mappings, and with them the ability to undo the waiver.
            changedTransactionDetail.removeTransactionChange(newTransaction);
            return oldTransaction;
        }
        /*
         * Check if the transaction amounts have changed or was there any transaction for the same date which was
         * reverse-replayed. If so, reverse the original transaction and update changedTransactionDetail accordingly to
         * keep the original order of the transactions.
         */
        boolean alreadyProcessed = changedTransactionDetail.getTransactionChanges().stream().map(TransactionChangeData::getNewTransaction)
                .anyMatch(lt -> !lt.equals(newTransaction) && lt.getTransactionDate().equals(oldTransaction.getTransactionDate()));
        boolean amountMatch = LoanTransaction.transactionAmountsMatch(currency, oldTransaction, newTransaction);
        if ((!alreadyProcessed && amountMatch) || newTransaction.isAccrualActivity()) {
            oldTransaction.updateLoanTransactionToRepaymentScheduleMappings(newTransaction.getLoanTransactionToRepaymentScheduleMappings());
            oldTransaction.updateLoanChargePaidMappings(newTransaction.getLoanChargesPaid());
            changedTransactionDetail.removeTransactionChange(newTransaction);
            return oldTransaction;
        }
        return null;
    }

    protected void createNewTransaction(final LoanTransaction oldTransaction, final LoanTransaction newTransaction,
            final TransactionCtx ctx) {
        if (newTransaction.isNotReversed()) {
            oldTransaction.updateExternalId(null);
        }
        oldTransaction.getLoanChargesPaid().clear();

        if (newTransaction.getTypeOf().isInterestRefund() || newTransaction.getTypeOf().isFeeRefund()) {
            newTransaction.getLoanTransactionRelations().stream().filter(
                    r -> r.getToTransaction().getTypeOf().isMerchantIssuedRefund() || r.getToTransaction().getTypeOf().isPayoutRefund())
                    .filter(r -> r.getToTransaction().isReversed())
                    .forEach(newRelation -> oldTransaction.getLoanTransactionRelations().stream()
                            .filter(oldRelation -> LoanTransactionRelationTypeEnum.RELATED.equals(oldRelation.getRelationType()))
                            .findFirst().map(oldRelation -> oldRelation.getToTransaction().getId())
                            .flatMap(oldToTransactionId -> ctx.getChangedTransactionDetail().getTransactionChanges().stream()
                                    .filter(change -> change.getOldTransaction() != null && change.getOldTransaction().getId() != null
                                            && change.getOldTransaction().getId().equals(oldToTransactionId))
                                    .map(TransactionChangeData::getNewTransaction).findFirst())
                            .ifPresent(newRelation::setToTransaction));
        }

        // Adding Replayed relation from newly created transaction to reversed transaction
        newTransaction.getLoanTransactionRelations()
                .add(LoanTransactionRelation.linkToTransaction(newTransaction, oldTransaction, LoanTransactionRelationTypeEnum.REPLAYED));

        // if chargeback is getting reverse-replayed, find the original transaction with CHARGEBACK relation and point
        // the relation to the new chargeback transaction
        if (oldTransaction.getTypeOf().isChargeback()) {
            LoanTransaction originalTransaction = findChargebackOriginalTransaction(newTransaction, ctx);
            Set<LoanTransactionRelation> relations = originalTransaction.getLoanTransactionRelations();
            List<LoanTransactionRelation> oldChargebackRelations = originalTransaction.getLoanTransactionRelations(
                    e -> CHARGEBACK.equals(e.getRelationType()) && e.getToTransaction().equals(oldTransaction));
            oldChargebackRelations.forEach(relations::remove);
            relations.add(LoanTransactionRelation.linkToTransaction(originalTransaction, newTransaction, CHARGEBACK));
        }
        loanChargeValidator.validateRepaymentTypeTransactionNotBeforeAChargeRefund(oldTransaction.getLoan(), oldTransaction, "reversed");
        oldTransaction.reverse();
    }

    private void processSingleCharge(LoanCharge loanCharge, MonetaryCurrency currency, List<LoanRepaymentScheduleInstallment> installments,
            LocalDate disbursementDate) {
        loanChargeProcessor.reprocess(currency, disbursementDate, installments, loanCharge);
    }

    @NotNull
    private List<ChangeOperation> createSortedChangeList(final List<LoanTermVariationsData> loanTermVariations,
            final List<LoanTransaction> loanTransactions, final Set<LoanCharge> charges) {
        List<ChangeOperation> changeOperations = new ArrayList<>();
        Map<LoanTermVariationType, List<LoanTermVariationsData>> loanTermVariationsMap = loanTermVariations.stream()
                .collect(Collectors.groupingBy(ltvd -> LoanTermVariationType.fromInt(ltvd.getTermType().getId().intValue())));

        Stream.of(LoanTermVariationType.INTEREST_RATE_FROM_INSTALLMENT, LoanTermVariationType.INTEREST_PAUSE,
                LoanTermVariationType.EXTEND_REPAYMENT_PERIOD, LoanTermVariationType.DUE_DATE).forEach(key -> {
                    if (loanTermVariationsMap.get(key) != null) {
                        changeOperations.addAll(loanTermVariationsMap.get(key).stream().map(ChangeOperation::new).toList());
                    }
                });

        if (charges != null) {
            changeOperations.addAll(charges.stream().map(ChangeOperation::new).toList());
        }
        if (loanTransactions != null) {
            changeOperations.addAll(loanTransactions.stream().map(ChangeOperation::new).toList());
        }
        Collections.sort(changeOperations);
        return fixPercentageDueDAteChargesSortOrderBeforeFirstDisbursement(changeOperations);
    }

    /**
     * the percentage due date charges before the first disbursement should be processed right after the first
     * disbursement because they can't resolve the effective base amount to calculate amount to charge.
     *
     * @param changeOperations
     *            the list of operations sorted by comparator of ChangeOperation
     * @return updated list of change operations, if there is any percentage due date charges before the first
     *         disbursement unmodified list otherwise
     */
    private List<ChangeOperation> fixPercentageDueDAteChargesSortOrderBeforeFirstDisbursement(
            final List<ChangeOperation> changeOperations) {
        List<ChangeOperation> result = new ArrayList<>(changeOperations.size());
        List<ChangeOperation> percentageDueDateCharges = new ArrayList<>();
        boolean firstDisbursementReached = false;
        for (ChangeOperation changeOperation : changeOperations) {
            if (firstDisbursementReached) {
                result.add(changeOperation);
            } else {
                if (changeOperation.isDueDatePercentageCharge()) {
                    percentageDueDateCharges.add(changeOperation);
                } else {
                    result.add(changeOperation);
                }
                if (changeOperation.isTransaction()
                        && changeOperation.getLoanTransaction().map(LoanTransaction::isDisbursement).orElse(false)) {
                    if (percentageDueDateCharges.isEmpty()) {
                        return changeOperations;
                    }
                    result.addAll(percentageDueDateCharges);
                    firstDisbursementReached = true;
                }
            }
        }
        return firstDisbursementReached ? result : changeOperations;
    }

    private void handleDisbursement(LoanTransaction disbursementTransaction, TransactionCtx transactionCtx) {
        if (shouldUseEmiCalculation(transactionCtx, disbursementTransaction.getTransactionDate())) {
            handleDisbursementWithEMICalculator(disbursementTransaction, transactionCtx);
        } else {
            handleDisbursementWithoutEMICalculator(disbursementTransaction, transactionCtx);
        }
        if (!disbursementTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
            recalculateInstallmentFeeCharges(disbursementTransaction);
        }
    }

    // LoanTransactionProcessingService.fetchEarlyTerminationDetail computes the result of this for the contract
    // termination and foreclosure templates without running it: keep the two in sync
    private void recalculateInstallmentFeeCharges(final LoanTransaction loanTransaction) {
        recalculateInstallmentFeeCharges(loanTransaction, false);
    }

    /**
     * @param keepOtherFees
     *            whether the installments already hold their other fees, such as a charge due within them, as they do
     *            after an acceleration: only the installment fees are replaced then
     */
    private void recalculateInstallmentFeeCharges(final LoanTransaction loanTransaction, final boolean keepOtherFees) {
        final Loan loan = loanTransaction.getLoan();
        final List<LoanCharge> loanInstallmentFeeCharges = loan.getActiveCharges().stream()
                .filter(c -> c.isInstalmentFee() && c.getSubmittedOnDate().isBefore(loanTransaction.getTransactionDate())).toList();
        final Map<Integer, BigDecimal> otherFees = new HashMap<>();
        if (keepOtherFees) {
            loan.getRepaymentScheduleInstallments().forEach(installment -> otherFees.put(installment.getInstallmentNumber(),
                    MathUtil.nullToZero(installment.getFeeChargesCharged()).subtract(installmentChargesOf(installment))));
        }
        loanChargeService.recalculateParticularChargesAfterTransactionOccurs(loan, loanInstallmentFeeCharges,
                loanTransaction.getTransactionDate());
        if (!loanInstallmentFeeCharges.isEmpty()) {
            final List<LoanRepaymentScheduleInstallment> installmentsToUpdate = loan.getRepaymentScheduleInstallments().stream()
                    .filter(i -> i.isNotFullyPaidOff() && !i.isAdditional()).toList();
            for (LoanRepaymentScheduleInstallment installment : installmentsToUpdate) {
                if (installment.isDownPayment()) {
                    continue;
                }
                final BigDecimal newFee = installmentChargesOf(installment)
                        .add(otherFees.getOrDefault(installment.getInstallmentNumber(), ZERO));
                if (newFee.compareTo(ZERO) != 0) {
                    installment.setFeeChargesCharged(newFee);
                }
            }
        }
    }

    private void handleDisbursementWithEMICalculator(LoanTransaction disbursementTransaction, TransactionCtx transactionCtx) {
        ProgressiveLoanInterestScheduleModel model;
        if (!(transactionCtx instanceof ProgressiveTransactionCtx)
                || (model = ((ProgressiveTransactionCtx) transactionCtx).getModel()) == null) {
            throw new IllegalStateException("TransactionCtx has no model");
        }
        final MathContext mc = MoneyHelper.getMathContext();
        Loan loan = disbursementTransaction.getLoan();
        LoanProductRelatedDetail loanProductRelatedDetail = loan.getLoanRepaymentScheduleDetail();
        Integer installmentAmountInMultiplesOf = loanProductRelatedDetail.getInstallmentAmountInMultiplesOf();
        List<LoanRepaymentScheduleInstallment> installments = transactionCtx.getInstallments();
        LocalDate transactionDate = disbursementTransaction.getTransactionDate();
        MonetaryCurrency currency = transactionCtx.getCurrency();
        Money downPaymentAmount = Money.zero(currency);
        if (loanProductRelatedDetail.isEnableDownPayment()) {
            BigDecimal downPaymentAmt = MathUtil.percentageOf(disbursementTransaction.getAmount(),
                    loanProductRelatedDetail.getDisbursedAmountPercentageForDownPayment(), mc);
            if (installmentAmountInMultiplesOf != null) {
                downPaymentAmt = Money.roundToMultiplesOf(downPaymentAmt, installmentAmountInMultiplesOf);
            }
            downPaymentAmount = Money.of(currency, downPaymentAmt);
            LoanRepaymentScheduleInstallment downPaymentInstallment = installments.stream()
                    .filter(i -> i.isDownPayment() && i.getPrincipal(currency).isZero()).findFirst().orElseThrow();
            downPaymentInstallment.addToPrincipal(transactionDate, downPaymentAmount);
        }

        Money amortizableAmount = disbursementTransaction.getAmount(currency).minus(downPaymentAmount);
        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            // Interest Refund simulation: shrink only the amortizable part, keeping the down-payment installment
            // matched to the real DOWN_PAYMENT transaction amount (see FINERACT-3014).
            amortizableAmount = amortizableAmount.minus(progressiveTransactionCtx.consumeAmortizablePrincipalReduction(amortizableAmount));
        }
        emiCalculator.addDisbursement(model, transactionDate, amortizableAmount);
        alignModelWithPaidAmounts(transactionCtx, loan, model, installments, transactionDate);

        boolean needsNPlusOneInstallment = installments.stream()
                .filter(i -> i.getDueDate().isAfter(transactionDate) || i.getDueDate().isEqual(transactionDate))
                .filter(i -> !i.isDownPayment() && !i.isAdditional()).findAny().isEmpty();

        if (needsNPlusOneInstallment) {
            // CREATE N+1 installment like the non-EMI version does
            LoanRepaymentScheduleInstallment newInstallment = new LoanRepaymentScheduleInstallment(disbursementTransaction.getLoan(),
                    installments.size() + 1, disbursementTransaction.getTransactionDate(), disbursementTransaction.getTransactionDate(),
                    Money.zero(currency).getAmount(), Money.zero(currency).getAmount(), Money.zero(currency).getAmount(),
                    Money.zero(currency).getAmount(), true, null);
            newInstallment.updatePrincipal(amortizableAmount.getAmount());
            newInstallment.markAsAdditional();
            disbursementTransaction.getLoan().addLoanRepaymentScheduleInstallment(newInstallment);
            installments.add(newInstallment);
        }

        disbursementTransaction.resetDerivedComponents();
        recalculateRepaymentPeriodsWithEMICalculation(amortizableAmount, model, installments, disbursementTransaction, currency,
                ((ProgressiveTransactionCtx) transactionCtx).getProcessedLoanCharges());
        allocateOverpayment(disbursementTransaction, transactionCtx);
    }

    private void handleDisbursementWithoutEMICalculator(LoanTransaction disbursementTransaction, TransactionCtx transactionCtx) {
        disbursementTransaction.resetDerivedComponents();
        final MathContext mc = MoneyHelper.getMathContext();
        MonetaryCurrency currency = transactionCtx.getCurrency();
        List<LoanRepaymentScheduleInstallment> installments = transactionCtx.getInstallments();
        List<LoanRepaymentScheduleInstallment> candidateRepaymentInstallments = installments.stream().filter(
                i -> i.getDueDate().isAfter(disbursementTransaction.getTransactionDate()) && !i.isDownPayment() && !i.isAdditional())
                .toList();
        if (candidateRepaymentInstallments.isEmpty()) {
            LoanRepaymentScheduleInstallment newInstallment;
            final Optional<LoanRepaymentScheduleInstallment> trailingAdditionalInstallment = installments.stream()
                    .filter(i -> isTrailingAdditionalInstallment(i, installments)).findFirst();
            if (trailingAdditionalInstallment.isEmpty()) {
                newInstallment = new LoanRepaymentScheduleInstallment(disbursementTransaction.getLoan(), installments.size() + 1,
                        disbursementTransaction.getTransactionDate(), disbursementTransaction.getTransactionDate(),
                        Money.zero(currency).getAmount(), Money.zero(currency).getAmount(), Money.zero(currency).getAmount(),
                        Money.zero(currency).getAmount(), false, null);
                newInstallment.markAsAdditional();
                disbursementTransaction.getLoan().addLoanRepaymentScheduleInstallment(newInstallment);
                installments.add(newInstallment);
            } else {
                newInstallment = trailingAdditionalInstallment.get();
                newInstallment.updateDueDate(disbursementTransaction.getTransactionDate());
            }
            candidateRepaymentInstallments = Collections.singletonList(newInstallment);
        }

        LoanProductRelatedDetail loanProductRelatedDetail = disbursementTransaction.getLoan().getLoanRepaymentScheduleDetail();
        Integer installmentAmountInMultiplesOf = disbursementTransaction.getLoan().getLoanProductRelatedDetail()
                .getInstallmentAmountInMultiplesOf();
        Money downPaymentAmount = Money.zero(currency);
        if (loanProductRelatedDetail.isEnableDownPayment()) {
            LoanRepaymentScheduleInstallment downPaymentInstallment = installments.stream()
                    .filter(i -> i.isDownPayment() && i.getPrincipal(currency).isZero()).findFirst().orElseThrow();
            BigDecimal downPaymentAmt = MathUtil.percentageOf(disbursementTransaction.getAmount(),
                    loanProductRelatedDetail.getDisbursedAmountPercentageForDownPayment(), mc);
            if (installmentAmountInMultiplesOf != null) {
                downPaymentAmt = Money.roundToMultiplesOf(downPaymentAmt, installmentAmountInMultiplesOf);
            }
            downPaymentAmount = Money.of(currency, downPaymentAmt);
            downPaymentInstallment.addToPrincipal(disbursementTransaction.getTransactionDate(), downPaymentAmount);
        }

        Money amortizableAmount = disbursementTransaction.getAmount(currency).minus(downPaymentAmount);
        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            // Interest Refund simulation: shrink only the amortizable part, keeping the down-payment installment
            // matched to the real DOWN_PAYMENT transaction amount (see FINERACT-3014).
            amortizableAmount = amortizableAmount.minus(progressiveTransactionCtx.consumeAmortizablePrincipalReduction(amortizableAmount));
        }

        recalculateRepaymentInstallmentsWithoutEMICalculation(disbursementTransaction, amortizableAmount, candidateRepaymentInstallments,
                currency, installmentAmountInMultiplesOf);
        allocateOverpayment(disbursementTransaction, transactionCtx);
    }

    private void handleCapitalizedIncome(LoanTransaction capitalizedIncomeTransaction, TransactionCtx transactionCtx) {
        if (shouldUseEmiCalculation(transactionCtx, capitalizedIncomeTransaction.getTransactionDate())) {
            handleCapitalizedIncomeWithEMICalculator(capitalizedIncomeTransaction, transactionCtx);
        } else {
            handleCapitalizedIncomeWithoutEMICalculator(capitalizedIncomeTransaction, transactionCtx);
        }
    }

    private void handleCapitalizedIncomeWithEMICalculator(LoanTransaction capitalizedIncomeTransaction, TransactionCtx transactionCtx) {
        ProgressiveLoanInterestScheduleModel model;
        if (!(transactionCtx instanceof ProgressiveTransactionCtx)
                || (model = ((ProgressiveTransactionCtx) transactionCtx).getModel()) == null) {
            throw new IllegalStateException("TransactionCtx has no model");
        }
        List<LoanRepaymentScheduleInstallment> installments = transactionCtx.getInstallments();
        LocalDate transactionDate = capitalizedIncomeTransaction.getTransactionDate();
        MonetaryCurrency currency = transactionCtx.getCurrency();

        Money amortizableAmount = capitalizedIncomeTransaction.getAmount(currency);
        emiCalculator.addCapitalizedIncome(model, transactionDate, amortizableAmount);
        alignModelWithPaidAmounts(transactionCtx, capitalizedIncomeTransaction.getLoan(), model, installments, transactionDate);

        recalculateRepaymentPeriodsWithEMICalculation(amortizableAmount, model, installments, capitalizedIncomeTransaction, currency,
                ((ProgressiveTransactionCtx) transactionCtx).getProcessedLoanCharges());
        allocateOverpayment(capitalizedIncomeTransaction, transactionCtx);
    }

    private void handleCapitalizedIncomeWithoutEMICalculator(LoanTransaction capitalizedIncomeTransaction, TransactionCtx transactionCtx) {
        MonetaryCurrency currency = transactionCtx.getCurrency();
        List<LoanRepaymentScheduleInstallment> installments = transactionCtx.getInstallments();
        List<LoanRepaymentScheduleInstallment> candidateRepaymentInstallments = installments.stream().filter(
                i -> i.getDueDate().isAfter(capitalizedIncomeTransaction.getTransactionDate()) && !i.isDownPayment() && !i.isAdditional())
                .toList();
        Integer installmentAmountInMultiplesOf = capitalizedIncomeTransaction.getLoan().getLoanProduct().getLoanProductRelatedDetail()
                .getInstallmentAmountInMultiplesOf();

        Money amortizableAmount = capitalizedIncomeTransaction.getAmount(currency);

        recalculateRepaymentInstallmentsWithoutEMICalculation(capitalizedIncomeTransaction, amortizableAmount,
                candidateRepaymentInstallments, currency, installmentAmountInMultiplesOf);
        allocateOverpayment(capitalizedIncomeTransaction, transactionCtx);
    }

    private void recalculateRepaymentPeriodsWithEMICalculation(final Money amortizableAmount,
            final ProgressiveLoanInterestScheduleModel model, final List<LoanRepaymentScheduleInstallment> installments,
            final LoanTransaction loanTransaction, final MonetaryCurrency currency, final Set<LoanCharge> processedLoanCharges) {
        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        final boolean isPostMaturityDisbursement = installments.stream().filter(i -> !i.isDownPayment() && !i.isAdditional())
                .allMatch(i -> i.getDueDate().isBefore(transactionDate));

        if (amortizableAmount.isGreaterThanZero()) {
            if (isPostMaturityDisbursement) {
                LoanRepaymentScheduleInstallment additionalInstallment = installments.stream()
                        .filter(LoanRepaymentScheduleInstallment::isAdditional).findFirst().orElse(null);
                if (additionalInstallment != null && additionalInstallment.getPrincipal(currency).isZero()) {
                    additionalInstallment.updatePrincipal(amortizableAmount.getAmount());
                }
            }

            final ListIterator<LoanRepaymentScheduleInstallment> iterator = installments.listIterator();
            final AtomicInteger installmentCounter = new AtomicInteger();
            final ILoanConfigurationDetails loanProductRelatedDetail = model.loanProductRelatedDetail();

            List<LoanRepaymentScheduleInstallment> newInstallments = new ArrayList<>();

            model.repaymentPeriods().forEach(rm -> {
                LoanRepaymentScheduleInstallment installment = null;
                while (iterator.hasNext() && (installment == null || installment.isAdditional() || installment.isDownPayment())) {
                    installment = iterator.next();
                    installmentCounter.getAndIncrement();
                }

                if (installment != null && installment.getDueDate().equals(rm.getDueDate())
                        && !installment.getDueDate().isBefore(transactionDate)) {
                    installment.updatePrincipal(rm.getDuePrincipal().getAmount());
                    installment.updateInterestCharged(rm.getDueInterest().getAmount());
                    installment.updateObligationsMet(currency, transactionDate);
                } else {
                    if (loanProductRelatedDetail != null && loanProductRelatedDetail.isAllowFullTermForTranche()
                            && loanProductRelatedDetail.getNumberOfRepayments() > 0 && !rm.getDueDate().isBefore(transactionDate)) {
                        if (installment == null || !installment.isAdditional()) {
                            installmentCounter.getAndIncrement();
                        }
                        final LoanRepaymentScheduleInstallment newInstallment = new LoanRepaymentScheduleInstallment(
                                loanTransaction.getLoan(), installmentCounter.get(), rm.getFromDate(), rm.getDueDate(),
                                rm.getDuePrincipal().getAmount(), rm.getDueInterest().getAmount(), null, null, null, null, null, null,
                                false, false, false);

                        newInstallment.updateObligationsMet(currency, transactionDate);
                        iterator.add(newInstallment);
                        newInstallments.add(newInstallment);
                    }
                }
            });
            // fix additional installment
            Optional<LoanRepaymentScheduleInstallment> additionalInstallmentOptional = installments.stream()
                    .filter(LoanRepaymentScheduleInstallment::isAdditional).findFirst();
            if (additionalInstallmentOptional.isPresent() && !newInstallments.isEmpty()) {
                LoanRepaymentScheduleInstallment additional = additionalInstallmentOptional.get();
                // iterate trough new installments to fix charges
                for (LoanRepaymentScheduleInstallment installment : newInstallments) {
                    moveRelatedChargesToInstallment(processedLoanCharges, installment, List.of(additional), currency);
                    additional.setFromDate(installment.getDueDate());
                    additional.setInstallmentNumber(installment.getInstallmentNumber() + 1);
                }
                installments.remove(additional);
                if (additional.getDueDate().isAfter(model.getMaturityDate())) {
                    // step is needed to move the additional installment to the end of the list.
                    installments.add(additional);
                }
            }
        }
    }

    private void recalculateRepaymentInstallmentsWithoutEMICalculation(LoanTransaction loanTransaction, Money amortizableAmount,
            List<LoanRepaymentScheduleInstallment> candidateRepaymentInstallments, MonetaryCurrency currency,
            Integer installmentAmountInMultiplesOf) {
        if (amortizableAmount.isGreaterThanZero()) {
            int noCandidateRepaymentInstallments = candidateRepaymentInstallments.size();

            // Handle the case where no future installments exist (e.g., second disbursement after loan closure)
            if (noCandidateRepaymentInstallments == 0) {
                log.debug("No candidate repayment installments found for disbursement on {}. Creating new installments.",
                        loanTransaction.getTransactionDate());
                return;
            }

            // Original logic for when candidate installments exist
            Money increasePrincipalBy = amortizableAmount.dividedBy(noCandidateRepaymentInstallments, MoneyHelper.getMathContext());
            MoneyHolder moneyHolder = new MoneyHolder(amortizableAmount);

            candidateRepaymentInstallments.forEach(i -> {
                Money previousPrincipal = i.getPrincipal(currency);
                Money newPrincipal = previousPrincipal.add(increasePrincipalBy);
                if (installmentAmountInMultiplesOf != null) {
                    newPrincipal = Money.roundToMultiplesOf(newPrincipal, installmentAmountInMultiplesOf);
                }
                i.updatePrincipal(newPrincipal.getAmount());
                moneyHolder.setMoneyObject(moneyHolder.getMoneyObject().minus(newPrincipal).plus(previousPrincipal));
                i.updateObligationsMet(currency, loanTransaction.getTransactionDate());
            });
            // Hence the rounding, we might need to amend the last installment amount
            candidateRepaymentInstallments.get(noCandidateRepaymentInstallments - 1).addToPrincipal(loanTransaction.getTransactionDate(),
                    moneyHolder.getMoneyObject());
        }
    }

    private void allocateOverpayment(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        MoneyHolder overpaymentHolder = transactionCtx.getOverpaymentHolder();
        Money overpayment = overpaymentHolder.getMoneyObject();
        if (overpayment.isGreaterThanZero()) {
            MonetaryCurrency currency = transactionCtx.getCurrency();
            Money transactionAmount = loanTransaction.getAmount(currency);
            loanTransaction.setOverPayments(MathUtil.min(transactionAmount, overpayment, false));

            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings = new ArrayList<>();
            Money zero = Money.zero(currency);
            Balances balances = new Balances(zero, zero, zero, zero);
            LoanPaymentAllocationRule defaultAllocationRule = getDefaultAllocationRule(loanTransaction.getLoan());
            Money transactionAmountUnprocessed = processPeriods(loanTransaction, overpayment, defaultAllocationRule, transactionMappings,
                    balances, transactionCtx);

            overpaymentHolder.setMoneyObject(transactionAmountUnprocessed);
            loanTransaction.updateLoanTransactionToRepaymentScheduleMappings(transactionMappings);
        }
    }

    private boolean shouldUseEmiCalculation(TransactionCtx transactionCtx, LocalDate transactionDate) {
        if (!(transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx)) {
            return true;
        }

        final Loan loan = progressiveTransactionCtx.getInstallments().getFirst().getLoan();
        final boolean hasActiveReAmortizeOrReAge = progressiveTransactionCtx.getAlreadyProcessedTransactions().stream()
                .anyMatch(t -> (t.getTypeOf().isReAmortize() || t.getTypeOf().isReAge()) && t.isNotReversed());

        if (!loan.isInterestBearing() && hasActiveReAmortizeOrReAge) {
            return false;
        }

        return !DateUtils.isAfter(transactionDate, progressiveTransactionCtx.getModel().getMaturityDate());
    }

    protected void handleWriteOff(final LoanTransaction transaction, TransactionCtx ctx) {
        if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            updateInstallmentsPrincipalAndInterestByModel(progressiveTransactionCtx, transaction.getTransactionDate());
            progressiveTransactionCtx.setChargedOff(true);
        }
        super.handleWriteOff(transaction, ctx.getCurrency(), ctx.getInstallments());
    }

    public void recalculateInterestForDate(LocalDate targetDate, ProgressiveTransactionCtx ctx) {
        recalculateInterestForDate(targetDate, ctx, true);
    }

    public void recalculateInterestForDate(LocalDate targetDate, ProgressiveTransactionCtx ctx, boolean updateInstallments) {
        if (isOverdueInterestRecalculated(ctx)) {
            boolean modelHasUpdates = emiCalculator.recalculateModelOverdueAmountsTillDate(ctx.getModel(), targetDate,
                    ctx.isPrepayAttempt());
            if (modelHasUpdates && updateInstallments) {
                updateInstallmentsPrincipalAndInterestByModel(ctx, targetDate);
            }
        }
    }

    /**
     * Updates the installments of an unpaid loan with the amounts of the model when the target date is on or after the
     * maturity date. From the maturity date, the recalculation of a current model finds no change. Installments that
     * are behind the model would keep too little interest.
     */
    public void updateOverdueInstallmentsAtMaturity(LocalDate targetDate, ProgressiveTransactionCtx ctx) {
        if (!DateUtils.isBefore(targetDate, ctx.getModel().getMaturityDate()) && isOverdueInterestRecalculated(ctx)
                && ctx.getInstallments().stream().anyMatch(this::isNotObligationsMet)) {
            updateInstallmentsPrincipalAndInterestByModel(ctx, targetDate);
        }
    }

    private boolean isOverdueInterestRecalculated(ProgressiveTransactionCtx ctx) {
        if (ctx.getInstallments() == null || ctx.getInstallments().isEmpty()) {
            return false;
        }
        Loan loan = ctx.getInstallments().getFirst().getLoan();
        return isInterestRecalculationSupported(ctx, loan) && !loan.isNpa()
                && !loan.getLoanInterestRecalculationDetails().disallowInterestCalculationOnPastDue();
    }

    private void updateInstallmentsPrincipalAndInterestByModel(ProgressiveTransactionCtx ctx, LocalDate calculationDate) {
        // A prepayment calculation can use a future date
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final LocalDate completionDate = DateUtils.isAfter(calculationDate, businessDate) ? businessDate : calculationDate;
        ctx.getModel().repaymentPeriods().forEach(repayment -> {
            LoanRepaymentScheduleInstallment installment = ctx.getInstallments().stream()
                    .filter(ri -> !ri.isDownPayment() && Objects.equals(ri.getFromDate(), repayment.getFromDate()) //
                            && Objects.equals(ri.getDueDate(), repayment.getDueDate()))
                    .findFirst().orElse(null);
            if (installment != null) {
                installment.updatePrincipal(repayment.getDuePrincipal().getAmount());
                installment.updateInterestCharged(repayment.getDueInterest().getAmount());
                installment.setRecalculatedInterestComponent(true);
                // The model can lower the due amount to the amount that is already paid. Then no payment completes the
                // installment.
                if (!installment.isObligationsMet() && installment.getTotalOutstanding(ctx.getCurrency()).isZero()) {
                    installment.checkIfRepaymentPeriodObligationsAreMet(completionDate, ctx.getCurrency());
                }
            }
        });
    }

    private void handleRepayment(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        if (loanTransaction.isRepaymentLikeType() || loanTransaction.isInterestWaiver() || loanTransaction.isRecoveryRepayment()) {
            loanTransaction.resetDerivedComponents();
        }
        calculateUnrecognizedInterestForClosedPeriodByInterestRecalculationStrategy(loanTransaction, transactionCtx);
        // Like Interest Refund: set amount on the (replay) copy before allocation
        adjustAutoDownPaymentAmountForFees(loanTransaction, transactionCtx);

        Money transactionAmountUnprocessed = loanTransaction.getAmount(transactionCtx.getCurrency());
        processTransaction(loanTransaction, transactionCtx, transactionAmountUnprocessed);
    }

    /**
     * An automatic down payment covers the down payment principal and the fees of its down payment period, so a fee
     * added after the down payment raises its amount on replay. A down payment below the period principal (reduced by
     * an overpayment, or a partial manual one) is left untouched.
     */
    private void adjustAutoDownPaymentAmountForFees(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx) {
        if (!loanTransaction.isDownPayment()) {
            return;
        }
        final Loan loan = loanTransaction.getLoan();
        if (loan == null || !loan.isAutoRepaymentForDownPaymentEnabled()) {
            return;
        }
        final MonetaryCurrency currency = transactionCtx.getCurrency();
        final LocalDate date = loanTransaction.getTransactionDate();
        final List<LoanRepaymentScheduleInstallment> downPaymentPeriodsOnDate = DownPaymentFees
                .downPaymentPeriodsOn(transactionCtx.getInstallments(), date);
        final int periodIndex = downPaymentOrdinalForFeePairing(loanTransaction, transactionCtx, date);
        if (periodIndex >= downPaymentPeriodsOnDate.size()) {
            return;
        }
        final Money principalPart = downPaymentPeriodsOnDate.get(periodIndex).getPrincipal(currency);
        final Money transactionAmount = loanTransaction.getAmount(currency);
        if (!principalPart.isGreaterThanZero() || transactionAmount.isLessThan(principalPart)) {
            return;
        }
        final Money target = principalPart.plus(
                DownPaymentFees.amountToCollect(transactionCtx.getCharges(), currency, date, periodIndex, downPaymentPeriodsOnDate.size()));
        if (target.isGreaterThan(transactionAmount)) {
            loanTransaction.updateAmount(target.getAmount());
        }
    }

    private int downPaymentOrdinalForFeePairing(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx,
            final LocalDate date) {
        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveCtx) {
            return (int) progressiveCtx.getAlreadyProcessedTransactions().stream()
                    .filter(t -> t.isDownPayment() && DateUtils.isEqual(date, t.getTransactionDate())).count();
        }
        return (int) loanTransaction.getLoan().getLoanTransactions().stream().filter(
                t -> !t.isReversed() && t.isDownPayment() && !t.equals(loanTransaction) && DateUtils.isEqual(date, t.getTransactionDate()))
                .count();
    }

    private void calculateUnrecognizedInterestForClosedPeriodByInterestRecalculationStrategy(LoanTransaction loanTransaction,
            TransactionCtx transactionCtx) {
        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx && progressiveTransactionCtx.isPrepayAttempt()
                && loanTransaction.isRepaymentLikeType() && loanTransaction.getLoan().getLoanInterestRecalculationDetails()
                        .getPreCloseInterestCalculationStrategy().calculateTillRestFrequencyEnabled()) {
            Optional<RepaymentPeriod> oCurrentRepaymentPeriod = progressiveTransactionCtx.getModel().repaymentPeriods().stream()
                    .filter(rm -> DateUtils.isDateInRangeFromInclusiveToExclusive(rm.getFromDate(), rm.getDueDate(),
                            loanTransaction.getTransactionDate()))
                    .findFirst();
            if (oCurrentRepaymentPeriod.isPresent() && oCurrentRepaymentPeriod.get().isFullyPaid()) {
                RepaymentPeriod currentRepaymentPeriod = oCurrentRepaymentPeriod.get();
                OutstandingDetails outstandingAmountsTillDate = emiCalculator
                        .getOutstandingAmountsTillDate(progressiveTransactionCtx.getModel(), currentRepaymentPeriod.getDueDate());
                if (outstandingAmountsTillDate.getOutstandingInterest().isGreaterThanZero()) {
                    currentRepaymentPeriod.setFutureUnrecognizedInterest(outstandingAmountsTillDate.getOutstandingInterest());
                }
            }
        }
    }

    private LoanTransactionToRepaymentScheduleMapping getTransactionMapping(
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, LoanTransaction loanTransaction,
            LoanRepaymentScheduleInstallment currentInstallment, MonetaryCurrency currency) {
        Money zero = Money.zero(currency);
        LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = transactionMappings.stream()
                .filter(e -> loanTransaction.equals(e.getLoanTransaction()))
                .filter(e -> currentInstallment.equals(e.getLoanRepaymentScheduleInstallment())).findFirst().orElse(null);
        if (loanTransactionToRepaymentScheduleMapping == null) {
            loanTransactionToRepaymentScheduleMapping = LoanTransactionToRepaymentScheduleMapping.createFrom(loanTransaction,
                    currentInstallment, zero, zero, zero, zero);
            transactionMappings.add(loanTransactionToRepaymentScheduleMapping);
        }
        return loanTransactionToRepaymentScheduleMapping;
    }

    protected Money processPaymentAllocation(PaymentAllocationType paymentAllocationType,
            LoanRepaymentScheduleInstallment currentInstallment, LoanTransaction loanTransaction, Money transactionAmountUnprocessed,
            LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping, Set<LoanCharge> chargesOfInstallment,
            Balances balances, LoanRepaymentScheduleInstallment.PaymentAction action) {
        AllocationType allocationType = paymentAllocationType.getAllocationType();
        MonetaryCurrency currency = loanTransaction.getLoan().getCurrency();
        Money zero = Money.zero(currency);
        LocalDate transactionDate = loanTransaction.getTransactionDate();
        LoanRepaymentScheduleInstallment.PaymentFunction paymentFunction = currentInstallment.getPaymentFunction(allocationType, action);
        ChargesPaidByFunction chargesPaidByFunction = getChargesPaymentFunction(action);
        Money portion = paymentFunction.accept(transactionDate, transactionAmountUnprocessed);

        switch (allocationType) {
            case PENALTY -> {
                balances.setAggregatedPenaltyChargesPortion(balances.getAggregatedPenaltyChargesPortion().add(portion));
                addToTransactionMapping(loanTransactionToRepaymentScheduleMapping, zero, zero, zero, portion);
                Set<LoanCharge> penalties = chargesOfInstallment.stream().filter(LoanCharge::isPenaltyCharge).collect(Collectors.toSet());
                chargesPaidByFunction.accept(loanTransaction, portion, penalties, currentInstallment.getInstallmentNumber());
            }
            case FEE -> {
                balances.setAggregatedFeeChargesPortion(balances.getAggregatedFeeChargesPortion().add(portion));
                addToTransactionMapping(loanTransactionToRepaymentScheduleMapping, zero, zero, portion, zero);
                Set<LoanCharge> fees = chargesOfInstallment.stream().filter(LoanCharge::isFeeCharge).collect(Collectors.toSet());
                chargesPaidByFunction.accept(loanTransaction, portion, fees, currentInstallment.getInstallmentNumber());
            }
            case INTEREST -> {
                balances.setAggregatedInterestPortion(balances.getAggregatedInterestPortion().add(portion));
                addToTransactionMapping(loanTransactionToRepaymentScheduleMapping, zero, portion, zero, zero);
            }
            case PRINCIPAL -> {
                balances.setAggregatedPrincipalPortion(balances.getAggregatedPrincipalPortion().add(portion));
                addToTransactionMapping(loanTransactionToRepaymentScheduleMapping, portion, zero, zero, zero);
            }
        }

        currentInstallment.checkIfRepaymentPeriodObligationsAreMet(transactionDate, currency);
        return portion;
    }

    private void addToTransactionMapping(LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping,
            Money principalPortion, Money interestPortion, Money feePortion, Money penaltyPortion) {
        BigDecimal aggregatedPenalty = Objects
                .requireNonNullElse(loanTransactionToRepaymentScheduleMapping.getPenaltyChargesPortion(), ZERO)
                .add(penaltyPortion.getAmount());
        BigDecimal aggregatedFee = Objects.requireNonNullElse(loanTransactionToRepaymentScheduleMapping.getFeeChargesPortion(), ZERO)
                .add(feePortion.getAmount());
        BigDecimal aggregatedInterest = Objects.requireNonNullElse(loanTransactionToRepaymentScheduleMapping.getInterestPortion(), ZERO)
                .add(interestPortion.getAmount());
        BigDecimal aggregatedPrincipal = Objects.requireNonNullElse(loanTransactionToRepaymentScheduleMapping.getPrincipalPortion(), ZERO)
                .add(principalPortion.getAmount());
        loanTransactionToRepaymentScheduleMapping.setComponents(aggregatedPrincipal, aggregatedInterest, aggregatedFee, aggregatedPenalty);
    }

    private void handleOverpayment(Money overpaymentPortion, LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        MoneyHolder overpaymentHolder = transactionCtx.getOverpaymentHolder();
        if (loanTransaction != null && MathUtil.isZero(loanTransaction.getAmount())) {
            return;
        }
        if (MathUtil.isGreaterThanZero(overpaymentPortion)) {
            onLoanOverpayment(loanTransaction, overpaymentPortion);
            overpaymentHolder.setMoneyObject(overpaymentHolder.getMoneyObject().add(overpaymentPortion));
            if (loanTransaction != null) {
                loanTransaction.setOverPayments(overpaymentPortion);
            }
        } else {
            overpaymentHolder.setMoneyObject(Money.zero(transactionCtx.getCurrency()));
        }
    }

    private void handleChargeOff(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx) {
        Money principalPortion = Money.zero(transactionCtx.getCurrency());
        Money interestPortion = Money.zero(transactionCtx.getCurrency());
        Money feeChargesPortion = Money.zero(transactionCtx.getCurrency());
        Money penaltyChargesPortion = Money.zero(transactionCtx.getCurrency());

        if (transactionCtx.getInstallments().stream().anyMatch(this::isNotObligationsMet)) {
            if (LoanChargeOffBehaviour.ZERO_INTEREST
                    .equals(loanTransaction.getLoan().getLoanProductRelatedDetail().getChargeOffBehaviour())) {
                handleZeroInterestChargeOff(loanTransaction, transactionCtx);
            } else if (LoanChargeOffBehaviour.ACCELERATE_MATURITY
                    .equals(loanTransaction.getLoan().getLoanProductRelatedDetail().getChargeOffBehaviour())) {
                handleAccelerateMaturityDate(loanTransaction, transactionCtx);
            }

            final BigDecimal newInterest = getInterestTillChargeOffForPeriod(loanTransaction.getLoan(),
                    loanTransaction.getTransactionDate(), transactionCtx);
            createMissingAccrualTransactionDuringChargeOffIfNeeded(newInterest, loanTransaction, loanTransaction.getTransactionDate(),
                    transactionCtx);

            if (!loanTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
                recalculateInstallmentFeeCharges(loanTransaction);
            }

            loanTransaction.resetDerivedComponents();
            // determine how much is outstanding total and breakdown for principal, interest and charges
            for (final LoanRepaymentScheduleInstallment currentInstallment : transactionCtx.getInstallments()) {
                principalPortion = principalPortion.plus(currentInstallment.getPrincipalOutstanding(transactionCtx.getCurrency()));
                interestPortion = interestPortion.plus(currentInstallment.getInterestOutstanding(transactionCtx.getCurrency()));
                feeChargesPortion = feeChargesPortion.plus(currentInstallment.getFeeChargesOutstanding(transactionCtx.getCurrency()));
                penaltyChargesPortion = penaltyChargesPortion
                        .plus(currentInstallment.getPenaltyChargesOutstanding(transactionCtx.getCurrency()));
            }

            loanTransaction.updateComponentsAndTotal(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion);
        } else {
            loanTransaction.resetDerivedComponents();
            loanTransaction.updateComponentsAndTotal(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion);
        }

        if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            progressiveTransactionCtx.setChargedOff(true);
        }

        if (isAllComponentsZero(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion)
                && loanTransaction.isNotReversed()) {
            loanTransaction.reverse();
            loanTransaction.getLoan().liftChargeOff();

            if (transactionCtx instanceof ProgressiveTransactionCtx progressiveCtx) {
                progressiveCtx.setChargedOff(false);
            }
        }
    }

    private boolean isAllComponentsZero(final Money... components) {
        return Arrays.stream(components).allMatch(Money::isZero);
    }

    private static BigDecimal installmentChargesOf(final LoanRepaymentScheduleInstallment installment) {
        return installment.getInstallmentCharges().stream().map(LoanInstallmentCharge::getAmount).filter(Objects::nonNull).reduce(ZERO,
                BigDecimal::add);
    }

    /**
     * Installment charges that end with the installment when the maturity is accelerated: installment fees and every
     * penalty installment charge. Re-aged specified-due-date fee slices are not counted: they are carried over.
     */
    private static BigDecimal activeInstallmentChargesOf(final LoanRepaymentScheduleInstallment installment, final boolean penalty) {
        return installment.getInstallmentCharges().stream()
                .filter(charge -> charge.getLoanCharge().isActive() && charge.getLoanCharge().isPenaltyCharge() == penalty
                        && (penalty || charge.getLoanCharge().isInstalmentFee()))
                .map(LoanInstallmentCharge::getAmount).filter(Objects::nonNull).reduce(ZERO, BigDecimal::add);
    }

    // LoanTransactionProcessingService.fetchEarlyTerminationDetail computes the result of this for the contract
    // termination and foreclosure templates without running it: keep the two in sync
    private void handleAccelerateMaturityDate(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx) {
        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        final List<LoanRepaymentScheduleInstallment> installments = transactionCtx.getInstallments();
        final Loan loan = loanTransaction.getLoan();
        final LoanRepaymentScheduleInstallment currentInstallment = loan.getRelatedRepaymentScheduleInstallment(transactionDate);

        if (!installments.isEmpty() && transactionDate.isBefore(loan.getMaturityDate()) && currentInstallment != null) {
            // Additional installments are excluded from repaymentPeriods(), so skip them here.
            if ((currentInstallment.isNotFullyPaidOff() || currentInstallment.isReAged()) && !currentInstallment.isAdditional()) {
                if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                        && loan.isInterestBearingAndInterestRecalculationEnabled()) {
                    final BigDecimal interestOutstanding = currentInstallment.getInterestOutstanding(loan.getCurrency()).getAmount();
                    final BigDecimal newInterest = emiCalculator.getPeriodInterestTillDate(progressiveTransactionCtx.getModel(),
                            currentInstallment.getFromDate(), currentInstallment.getDueDate(), transactionDate, true, false).getAmount();
                    // Collect fixed interest from future re-aged periods that will be removed
                    final BigDecimal futureFixedInterest = progressiveTransactionCtx.getModel().repaymentPeriods().stream()
                            .filter(rp -> DateUtils.isAfterInclusive(rp.getFromDate(), transactionDate)).filter(RepaymentPeriod::isReAged)
                            .filter(rp -> !rp.getFixedInterest().isZero()).map(rp -> rp.getFixedInterest().getAmount())
                            .reduce(ZERO, BigDecimal::add);
                    final BigDecimal totalInterest = newInterest.add(futureFixedInterest);
                    if (interestOutstanding.compareTo(ZERO) > 0 || totalInterest.compareTo(ZERO) > 0) {
                        currentInstallment.updateInterestCharged(totalInterest);
                    }
                } else if (currentInstallment.getInterestOutstanding(transactionCtx.getCurrency()).isGreaterThanZero()) {
                    currentInstallment.updateInterestCharged(
                            currentInstallment.getInterestChargedProratedTill(transactionDate, transactionCtx.getCurrency()).getAmount());
                }
            }

            currentInstallment.updateDueDate(transactionDate);

            final List<LoanRepaymentScheduleInstallment> futureInstallments = installments.stream()
                    .filter(installment -> transactionDate.isBefore(installment.getDueDate())).toList();

            final BigDecimal futurePrincipal = futureInstallments.stream().map(LoanRepaymentScheduleInstallment::getPrincipal)
                    .filter(Objects::nonNull).reduce(ZERO, BigDecimal::add);

            // The installment fees and penalties of the removed installments end with them. Specified-due-date fees
            // (including equal-amortization re-age slices that sit in installmentCharges) are carried over.
            final BigDecimal futureFee = futureInstallments.stream().map(installment -> MathUtil
                    .nullToZero(installment.getFeeChargesCharged()).subtract(activeInstallmentChargesOf(installment, false)).max(ZERO))
                    .reduce(ZERO, BigDecimal::add);

            final BigDecimal futurePenalty = futureInstallments.stream().map(installment -> MathUtil
                    .nullToZero(installment.getPenaltyCharges()).subtract(activeInstallmentChargesOf(installment, true)).max(ZERO))
                    .reduce(ZERO, BigDecimal::add);

            currentInstallment.updatePrincipal(MathUtil.nullToZero(currentInstallment.getPrincipal()).add(futurePrincipal));

            if (currentInstallment.isObligationsMet()) {
                final BigDecimal futureOutstandingPrincipal = futureInstallments.stream()
                        .map(installment -> installment.getPrincipalOutstanding(transactionCtx.getCurrency()).getAmount())
                        .filter(Objects::nonNull).reduce(ZERO, BigDecimal::add);

                final BigDecimal futureTotalPaidInAdvance = futureInstallments.stream()
                        .map(LoanRepaymentScheduleInstallment::getTotalPaidInAdvance).filter(Objects::nonNull)
                        .reduce(ZERO, BigDecimal::add);

                currentInstallment
                        .setPrincipalCompleted(MathUtil.nullToZero(currentInstallment.getPrincipal()).subtract(futureOutstandingPrincipal));
                currentInstallment.setTotalPaidInAdvance(
                        MathUtil.nullToZero(currentInstallment.getTotalPaidInAdvance()).add(futureTotalPaidInAdvance));
            }

            final List<LoanRepaymentScheduleInstallment> installmentsUpToTransactionDate = loan
                    .getInstallmentsUpToTransactionDate(transactionDate);
            keepInstallmentsStartingOnTransactionDate(installments, installmentsUpToTransactionDate, transactionDate);

            // Every transaction processed before this one, also on the same date. A transaction already replaced in
            // this replay is taken as its replacement: that one has the current allocation
            final LoanTransaction originalTransaction = findOriginalTransaction(loanTransaction, transactionCtx);
            final List<LoanTransaction> transactionsToBeReprocessed = loan.getLoanTransactions().stream()
                    .filter(transaction -> LoanTransactionComparator.INSTANCE.compare(transaction, originalTransaction) < 0)
                    .map(transaction -> getProcessedTransaction(transactionCtx.getChangedTransactionDetail(), transaction))
                    .filter(transaction -> transaction.getLoanTransactionToRepaymentScheduleMappings().stream().anyMatch(mapping -> {
                        final LoanRepaymentScheduleInstallment installment = mapping.getInstallment();
                        return transactionDate.isBefore(installment.getFromDate())
                                && installments.stream().anyMatch(i -> i.getInstallmentNumber().equals(installment.getInstallmentNumber()));
                    })).collect(Collectors.toCollection(ArrayList::new));

            if (futureFee.compareTo(ZERO) > 0 || futurePenalty.compareTo(ZERO) > 0) {
                final Optional<LocalDate> latestDueDate = loan.getCharges().stream()
                        .filter(loanCharge -> loanCharge.isActive() && loanCharge.isNotFullyPaid() && loanCharge.getDueDate() != null)
                        .map(LoanCharge::getDueDate).max(LocalDate::compareTo);
                final LoanRepaymentScheduleInstallment lastInstallment = installmentsUpToTransactionDate.getLast();
                if (latestDueDate.isPresent() && DateUtils.isAfter(latestDueDate.get(), currentInstallment.getDueDate())) {
                    // Future-dated charges keep a trailing additional installment after acceleration.
                    final LoanRepaymentScheduleInstallment installmentForCharges = new LoanRepaymentScheduleInstallment(loan,
                            lastInstallment.getInstallmentNumber() + 1, currentInstallment.getDueDate(), latestDueDate.get(), ZERO, ZERO,
                            futureFee, futurePenalty, null, null, null, null, true, false, false);
                    installmentsUpToTransactionDate.add(installmentForCharges);
                } else {
                    // Re-aged specified-due-date slices often keep their original (already past) due date. Carry them
                    // onto the accelerated installment instead of creating an additional period that ends before it
                    // starts. Re-link the installment charges so Accrual Activity can still tell amortized from
                    // non-amortized by explicit charge→installment links (not only by schedule fee totals).
                    for (final LoanRepaymentScheduleInstallment futureInstallment : futureInstallments) {
                        for (final LoanInstallmentCharge installmentCharge : List.copyOf(futureInstallment.getInstallmentCharges())) {
                            final LoanCharge loanCharge = installmentCharge.getLoanCharge();
                            if (loanCharge == null || loanCharge.isInstalmentFee() || loanCharge.isPenaltyCharge()) {
                                continue;
                            }
                            futureInstallment.getInstallmentCharges().remove(installmentCharge);
                            installmentCharge.setInstallment(lastInstallment);
                            lastInstallment.getInstallmentCharges().add(installmentCharge);
                        }
                    }
                    lastInstallment.setFeeChargesCharged(MathUtil.nullToZero(lastInstallment.getFeeChargesCharged()).add(futureFee));
                    lastInstallment.setPenaltyCharges(MathUtil.nullToZero(lastInstallment.getPenaltyCharges()).add(futurePenalty));
                }
            }

            final boolean currentInstallmentClosed = currentInstallment.isObligationsMet();
            final List<LoanRepaymentScheduleInstallment> installmentsToReset;
            if (currentInstallmentClosed) {
                // The paid amounts of the removed installments are already moved to the current one, so replaying the
                // transactions would count them twice
                installmentsToReset = List.of();
                moveMappingsToCurrentInstallment(transactionsToBeReprocessed, futureInstallments, currentInstallment,
                        transactionCtx.getCurrency());
                transactionsToBeReprocessed.clear();
            } else {
                installmentsToReset = addTransactionsOfInstallmentsToReset(loanTransaction, transactionCtx, currentInstallment,
                        transactionsToBeReprocessed);
                transactionsToBeReprocessed.sort(LoanTransactionComparator.INSTANCE);
                transactionsToBeReprocessed.forEach(transaction -> undoChargePayments(transaction, transactionCtx.getCurrency()));
                installmentsToReset.forEach(LoanRepaymentScheduleInstallment::resetPaidComponents);
            }

            loanSchedule.updateLoanSchedule(loan, installmentsUpToTransactionDate);

            if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx && loan.isInterestRecalculationEnabled()) {
                updateRepaymentPeriodsAfterAccelerateMaturityDate(progressiveTransactionCtx, transactionDate, transactionsToBeReprocessed,
                        installmentsToReset, currentInstallmentClosed);
            } else {
                // Same steps as the main replay: the changes are registered and applied by applyTransactionChanges
                transactionsToBeReprocessed.stream().filter(LoanTransaction::isNotReversed).sorted(LoanTransactionComparator.INSTANCE)
                        .forEach(transaction -> {
                            if (transaction.getTypeOf().isInterestRefund()) {
                                reprocessInterestRefundKeepingAmount(transaction, transactionCtx);
                            } else {
                                processSingleTransaction(transaction, transactionCtx);
                            }
                        });
            }
            loanBalanceService.updateLoanSummaryDerivedFields(loan);
        }
    }

    /**
     * Completes the set of transactions to replay so that it matches the installments to reset.
     * <p>
     * Resetting an installment erases everything allocated to it, so every transaction with an allocation on it has to
     * be replayed, and every other installment of such a transaction has to be reset too, or that part is allocated
     * twice. Credits are not added: the reset does not remove the credited principal, so a replay would add it again.
     *
     * @return the installments to reset, empty when no transaction has to be replayed
     */
    private List<LoanRepaymentScheduleInstallment> addTransactionsOfInstallmentsToReset(final LoanTransaction loanTransaction,
            final TransactionCtx transactionCtx, final LoanRepaymentScheduleInstallment currentInstallment,
            final List<LoanTransaction> transactionsToBeReprocessed) {
        if (transactionsToBeReprocessed.isEmpty()) {
            return List.of();
        }
        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        final LoanTransaction originalTransaction = findOriginalTransaction(loanTransaction, transactionCtx);
        final List<LoanRepaymentScheduleInstallment> keptInstallments = transactionCtx.getInstallments().stream()
                .filter(installment -> installment.getFromDate().isBefore(transactionDate)).toList();
        final Set<Integer> installmentNumbersToReset = new HashSet<>();
        installmentNumbersToReset.add(currentInstallment.getInstallmentNumber());

        List<LoanTransaction> newTransactions = transactionsToBeReprocessed;
        while (!newTransactions.isEmpty()) {
            newTransactions.stream().flatMap(transaction -> transaction.getLoanTransactionToRepaymentScheduleMappings().stream())
                    .map(mapping -> mapping.getInstallment().getInstallmentNumber())
                    .filter(number -> keptInstallments.stream().anyMatch(installment -> installment.getInstallmentNumber().equals(number)))
                    .forEach(installmentNumbersToReset::add);
            newTransactions = loanTransaction.getLoan().getLoanTransactions().stream()
                    .filter(transaction -> LoanTransactionComparator.INSTANCE.compare(transaction, originalTransaction) < 0)
                    .filter(transaction -> !transaction.isChargeback() && !transaction.isCreditBalanceRefund())
                    .map(transaction -> getProcessedTransaction(transactionCtx.getChangedTransactionDetail(), transaction))
                    .filter(transaction -> !transactionsToBeReprocessed.contains(transaction))
                    .filter(transaction -> transaction.getLoanTransactionToRepaymentScheduleMappings().stream()
                            .anyMatch(mapping -> installmentNumbersToReset.contains(mapping.getInstallment().getInstallmentNumber())))
                    .toList();
            transactionsToBeReprocessed.addAll(newTransactions);
        }
        return keptInstallments.stream().filter(installment -> installmentNumbersToReset.contains(installment.getInstallmentNumber()))
                .toList();
    }

    // On a reverse-replay the charge-off / termination is a copy without id; the order uses the original
    private LoanTransaction findOriginalTransaction(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx) {
        return transactionCtx.getChangedTransactionDetail().getTransactionChanges().stream()
                .filter(change -> loanTransaction.equals(change.getNewTransaction())).map(TransactionChangeData::getOldTransaction)
                .filter(Objects::nonNull).findFirst().orElse(loanTransaction);
    }

    // The replay pays the charges again, so what the transaction paid has to be taken off them first.
    // The deferred share of a fee refund did not pay the charge, so it is left out.
    private void undoChargePayments(final LoanTransaction transaction, final MonetaryCurrency currency) {
        transaction.getLoanChargesPaid().stream().filter(chargePaidBy -> MathUtil.isGreaterThanZero(chargePaidBy.getAmount()))
                .filter(chargePaidBy -> !transaction.isFeeRefund() || !LoanTransaction.isDeferredShareOfFeeRefund(chargePaidBy))
                .forEach(chargePaidBy -> chargePaidBy.getLoanCharge().undoPaidOrPartiallyAmountBy(
                        Money.of(currency, chargePaidBy.getAmount()), chargePaidBy.getInstallmentNumber(), Money.zero(currency)));
    }

    // The removed installments are merged into the current one, so their allocations belong to it.
    private void moveMappingsToCurrentInstallment(final List<LoanTransaction> transactions,
            final List<LoanRepaymentScheduleInstallment> removedInstallments, final LoanRepaymentScheduleInstallment currentInstallment,
            final MonetaryCurrency currency) {
        final Set<Integer> removedInstallmentNumbers = removedInstallments.stream()
                .map(LoanRepaymentScheduleInstallment::getInstallmentNumber).collect(Collectors.toSet());
        for (LoanTransaction transaction : transactions) {
            final Set<LoanTransactionToRepaymentScheduleMapping> mappings = transaction.getLoanTransactionToRepaymentScheduleMappings();
            LoanTransactionToRepaymentScheduleMapping currentMapping = mappings.stream()
                    .filter(mapping -> mapping.getInstallment().getInstallmentNumber().equals(currentInstallment.getInstallmentNumber()))
                    .findFirst().orElse(null);
            final List<LoanTransactionToRepaymentScheduleMapping> removedMappings = mappings.stream()
                    .filter(mapping -> removedInstallmentNumbers.contains(mapping.getInstallment().getInstallmentNumber())).toList();
            for (LoanTransactionToRepaymentScheduleMapping removedMapping : removedMappings) {
                // A new mapping, because the removed installment deletes its own mappings with it
                if (currentMapping == null) {
                    currentMapping = LoanTransactionToRepaymentScheduleMapping.createFrom(transaction, currentInstallment,
                            removedMapping.getPrincipalPortion(currency), removedMapping.getInterestPortion(currency),
                            removedMapping.getFeeChargesPortion(currency), removedMapping.getPenaltyChargesPortion(currency));
                    mappings.add(currentMapping);
                } else {
                    currentMapping.updateComponents(removedMapping.getPrincipalPortion(currency),
                            removedMapping.getInterestPortion(currency), removedMapping.getFeeChargesPortion(currency),
                            removedMapping.getPenaltyChargesPortion(currency));
                }
                mappings.remove(removedMapping);
            }
        }
    }

    /**
     * Adds back the installments that both start and fall due on the charge-off date.
     * <p>
     * {@link Loan#getInstallmentsUpToTransactionDate(LocalDate)} keeps an installment only when the transaction date is
     * strictly after its start date, so a zero-length installment starting on the charge-off date is left out and gets
     * dropped from the rebuilt schedule. That is exactly the shape of the down payment installment of a tranche
     * disbursed on the charge-off date: removing it strands the down payment already allocated to it, which the loan
     * summary then reports as a phantom overpayment.
     */
    private void keepInstallmentsStartingOnTransactionDate(final List<LoanRepaymentScheduleInstallment> installments,
            final List<LoanRepaymentScheduleInstallment> installmentsUpToTransactionDate, final LocalDate transactionDate) {
        final List<LoanRepaymentScheduleInstallment> missingInstallments = installments.stream().filter(
                installment -> transactionDate.equals(installment.getFromDate()) && transactionDate.equals(installment.getDueDate()))
                .filter(installment -> installmentsUpToTransactionDate.stream()
                        .noneMatch(i -> i.getInstallmentNumber().equals(installment.getInstallmentNumber())))
                .toList();

        if (missingInstallments.isEmpty()) {
            return;
        }

        installmentsUpToTransactionDate.addAll(missingInstallments);
        // Callers rely on the list being ordered by installment number to derive the next free number.
        installmentsUpToTransactionDate.sort(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber));
    }

    private void handleZeroInterestChargeOff(final LoanTransaction loanTransaction, final TransactionCtx transactionCtx) {
        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        final List<LoanRepaymentScheduleInstallment> installments = transactionCtx.getInstallments();
        final MonetaryCurrency currency = loanTransaction.getLoan().getCurrency();

        if (!installments.isEmpty()) {
            if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                    && loanTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
                // Additional installments are excluded from repaymentPeriods(), so exclude them here.
                installments.stream()
                        .filter(installment -> !installment.getFromDate().isAfter(transactionDate)
                                && installment.getDueDate().isAfter(transactionDate) && !installment.isAdditional())
                        .forEach(installment -> {
                            final BigDecimal interestOutstanding = installment.getInterestOutstanding(currency).getAmount();

                            // The later installments stay and contain the interest that is already paid there
                            final BigDecimal newInterest = MathUtil.subtractToZero(
                                    emiCalculator.getPeriodInterestTillDate(progressiveTransactionCtx.getModel(), installment.getFromDate(),
                                            installment.getDueDate(), transactionDate, true, false).getAmount(),
                                    getInterestMovedToLaterPeriods(progressiveTransactionCtx.getModel(), installment));
                            if (MathUtil.isGreaterThanZero(interestOutstanding) || MathUtil.isGreaterThanZero(newInterest)) {
                                final BigDecimal interestRemoved = MathUtil.subtract(MathUtil.nullToZero(installment.getInterestCharged()),
                                        newInterest);
                                installment.updatePrincipal(MathUtil.nullToZero(installment.getPrincipal()).add(interestRemoved));
                                installment.updateInterestCharged(newInterest);
                            }
                        });
                progressiveTransactionCtx.setChargedOff(true);
            } else {
                calculatePartialPeriodInterest(transactionCtx, transactionDate);
            }

            // Check if re-aging (before charge-off) used equal amortization - in that case, preserve interest for
            // re-aged installments
            final boolean reAgingUsedEqualAmortization = loanTransaction.getLoan().getLoanTransactions().stream() //
                    .filter(LoanTransaction::isReAge) //
                    .filter(t -> !t.getTransactionDate().isAfter(transactionDate)) //
                    .map(LoanTransaction::getLoanReAgeParameter) //
                    .filter(Objects::nonNull) //
                    .map(LoanReAgeParameter::getInterestHandlingType) //
                    .anyMatch(type -> type == LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST
                            || type == LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            installments.stream()
                    .filter(installment -> installment.getFromDate().isAfter(transactionDate) && !installment.isObligationsMet())
                    .filter(installment -> !(installment.isReAged() && reAgingUsedEqualAmortization)).forEach(installment -> {
                        final BigDecimal interestOutstanding = installment.getInterestOutstanding(currency).getAmount();
                        final BigDecimal updatedInterestCharged = installment.getInterestCharged(currency).getAmount()
                                .subtract(interestOutstanding);

                        if (interestOutstanding.compareTo(ZERO) > 0) {
                            final BigDecimal newPrincipal = installment.getPrincipal(currency).getAmount().add(interestOutstanding);

                            installment.updatePrincipal(newPrincipal);
                            installment.updateInterestCharged(updatedInterestCharged);
                        }
                    });

            final BigDecimal totalCreditedPrincipal = installments.stream() //
                    .filter(i -> !i.isAdditional()) //
                    .map(i -> MathUtil.nullToZero(i.getCreditedPrincipal())) //
                    .reduce(ZERO, BigDecimal::add);

            final Money scheduledPrincipal = Money.of(currency, installments.stream() //
                    .filter(i -> i.getPrincipal() != null && !i.isAdditional()) //
                    .map(LoanRepaymentScheduleInstallment::getPrincipal) //
                    .reduce(ZERO, BigDecimal::add));

            final Money totalPrincipal = loanTransaction.getLoan().getPrincipal() //
                    .plus(Money.of(currency, totalCreditedPrincipal));

            final Money amountToEditLastInstallment = totalPrincipal.minus(scheduledPrincipal);

            BigDecimal principalBalance = amountToEditLastInstallment.getAmount();
            for (int i = installments.size() - 1; i > 0 && ZERO.compareTo(principalBalance) != 0; i--) {
                final LoanRepaymentScheduleInstallment installment = installments.get(i);
                if (!installment.isAdditional() && !installment.isObligationsMet()) {
                    final BigDecimal installmentPrincipal = MathUtil.nullToZero(installment.getPrincipal());

                    installment.updatePrincipal(MathUtil.negativeToZero(installmentPrincipal.add(principalBalance)));
                    if (!installment.isObligationsMet()) {
                        installment.checkIfRepaymentPeriodObligationsAreMet(transactionDate, currency);
                    }
                    if (MathUtil.isLessThanOrEqualTo(MathUtil.abs(principalBalance), installmentPrincipal)) {
                        principalBalance = ZERO;
                    } else {
                        principalBalance = principalBalance.signum() < 0 ? principalBalance.add(installmentPrincipal)
                                : principalBalance.subtract(installmentPrincipal);
                    }
                }
            }
        }
    }

    private void calculatePartialPeriodInterest(final TransactionCtx transactionCtx, final LocalDate chargeOffDate) {
        transactionCtx.getInstallments().stream()
                .filter(installment -> !installment.getFromDate().isAfter(chargeOffDate) && installment.getDueDate().isAfter(chargeOffDate))
                .forEach(installment -> {
                    final BigDecimal totalInterest = installment.getInterestOutstanding(transactionCtx.getCurrency()).getAmount();
                    if (totalInterest.compareTo(ZERO) > 0) {
                        final long totalDaysInPeriod = ChronoUnit.DAYS.between(installment.getFromDate(), installment.getDueDate());
                        final long daysTillChargeOff = ChronoUnit.DAYS.between(installment.getFromDate(), chargeOffDate);

                        final MathContext mc = MoneyHelper.getMathContext();
                        final Money interestTillChargeOff = Money.of(transactionCtx.getCurrency(), totalInterest
                                .divide(BigDecimal.valueOf(totalDaysInPeriod), mc).multiply(BigDecimal.valueOf(daysTillChargeOff), mc), mc);

                        final BigDecimal interestRemoved = totalInterest.subtract(interestTillChargeOff.getAmount());
                        installment.updatePrincipal(MathUtil.nullToZero(installment.getPrincipal()).add(interestRemoved));
                        installment.updateInterestCharged(interestTillChargeOff.getAmount());
                    }
                });
    }

    private void handleChargePayment(LoanTransaction loanTransaction, TransactionCtx transactionCtx) {
        Money zero = Money.zero(transactionCtx.getCurrency());
        Money feeChargesPortion = zero;
        Money penaltyChargesPortion = zero;
        List<LoanTransactionToRepaymentScheduleMapping> transactionMappings = new ArrayList<>();
        LoanChargePaidBy loanChargePaidBy = loanTransaction.getLoanChargesPaid().stream().findFirst().get();
        LoanCharge loanCharge = loanChargePaidBy.getLoanCharge();
        Money amountToBePaid = Money.of(transactionCtx.getCurrency(), loanTransaction.getAmount());
        if (loanCharge.getAmountOutstanding(transactionCtx.getCurrency()).isLessThan(amountToBePaid)) {
            amountToBePaid = loanCharge.getAmountOutstanding(transactionCtx.getCurrency());
        }

        Money unprocessed = loanTransaction.getAmount(transactionCtx.getCurrency());
        int firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                .fetchFirstNormalInstallmentNumber(transactionCtx.getInstallments());
        for (final LoanRepaymentScheduleInstallment installment : transactionCtx.getInstallments()) {
            boolean isDue = loanCharge.isDueInPeriod(installment.getFromDate(), installment.getDueDate(),
                    installment.getInstallmentNumber().equals(firstNormalInstallmentNumber));
            if (isDue) {
                Integer installmentNumber = installment.getInstallmentNumber();
                Money paidAmount = loanCharge.updatePaidAmountBy(amountToBePaid, installmentNumber, zero);

                LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                        transactionMappings, loanTransaction, installment, transactionCtx.getCurrency());

                if (loanTransaction.isPenaltyPayment()) {
                    penaltyChargesPortion = installment.payPenaltyChargesComponent(loanTransaction.getTransactionDate(), paidAmount);
                    loanTransaction.setLoanChargesPaid(Collections
                            .singleton(new LoanChargePaidBy(loanTransaction, loanCharge, paidAmount.getAmount(), installmentNumber)));
                    addToTransactionMapping(loanTransactionToRepaymentScheduleMapping, zero, zero, zero, penaltyChargesPortion);
                } else {
                    feeChargesPortion = installment.payFeeChargesComponent(loanTransaction.getTransactionDate(), paidAmount);
                    loanTransaction.setLoanChargesPaid(Collections
                            .singleton(new LoanChargePaidBy(loanTransaction, loanCharge, paidAmount.getAmount(), installmentNumber)));
                    addToTransactionMapping(loanTransactionToRepaymentScheduleMapping, zero, zero, feeChargesPortion, zero);
                }

                loanTransaction.updateComponents(zero, zero, feeChargesPortion, penaltyChargesPortion);
                unprocessed = loanTransaction.getAmount(transactionCtx.getCurrency()).minus(paidAmount);
                loanTransaction.updateLoanTransactionToRepaymentScheduleMappings(transactionMappings);
            }
        }

        if (unprocessed.isGreaterThanZero()) {
            processTransaction(loanTransaction, transactionCtx, unprocessed);
        }
    }

    private Money refundTransactionHorizontally(LoanTransaction loanTransaction, TransactionCtx ctx, Money transactionAmountUnprocessed,
            List<PaymentAllocationType> paymentAllocationTypes, FutureInstallmentAllocationRule futureInstallmentAllocationRule,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances) {
        HorizontalPaymentAllocationContext paymentAllocationContext = new HorizontalPaymentAllocationContext(ctx, loanTransaction,
                paymentAllocationTypes, futureInstallmentAllocationRule, transactionMappings, balances);
        paymentAllocationContext.setTransactionAmountUnprocessed(transactionAmountUnprocessed);

        LoopGuard.runSafeDoWhileLoop(paymentAllocationContext.getCtx().getInstallments().size() * 100, //
                paymentAllocationContext, //
                (HorizontalPaymentAllocationContext context) -> !context.isExitCondition()
                        && context.getCtx().getInstallments().stream()
                                .anyMatch(installment -> installment.getTotalPaid(context.getCtx().getCurrency()).isGreaterThanZero())
                        && context.getTransactionAmountUnprocessed().isGreaterThanZero(), //
                context -> {
                    LoanRepaymentScheduleInstallment latestPastDueInstallment = getLatestPastDueInstallmentForRefund(
                            context.getLoanTransaction(), context.getCtx().getCurrency(), context.getCtx().getInstallments());
                    LoanRepaymentScheduleInstallment dueInstallment = getDueInstallmentForRefund(context.getLoanTransaction(),
                            context.getCtx().getCurrency(), context.getCtx().getInstallments());

                    List<LoanRepaymentScheduleInstallment> inAdvanceInstallments = getFutureInstallmentsForRefund(
                            context.getLoanTransaction(), context.getCtx().getCurrency(), context.getCtx().getInstallments(),
                            context.getFutureInstallmentAllocationRule());

                    int firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                            .fetchFirstNormalInstallmentNumber(context.getCtx().getInstallments());
                    for (PaymentAllocationType paymentAllocationType : context.getPaymentAllocationTypes()) {
                        switch (paymentAllocationType.getDueType()) {
                            case PAST_DUE -> {
                                if (latestPastDueInstallment != null) {
                                    Set<LoanCharge> oldestPastDueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            latestPastDueInstallment, firstNormalInstallmentNumber);
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), latestPastDueInstallment,
                                            context.getCtx().getCurrency());
                                    context.setAllocatedAmount(processPaymentAllocation(paymentAllocationType, latestPastDueInstallment,
                                            context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                            loanTransactionToRepaymentScheduleMapping, oldestPastDueInstallmentCharges,
                                            context.getBalances(), LoanRepaymentScheduleInstallment.PaymentAction.UNPAY));
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                } else {
                                    context.setExitCondition(true);
                                }
                            }
                            case DUE -> {
                                if (dueInstallment != null) {
                                    Set<LoanCharge> dueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            dueInstallment, firstNormalInstallmentNumber);
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), dueInstallment,
                                            context.getCtx().getCurrency());
                                    context.setAllocatedAmount(processPaymentAllocation(paymentAllocationType, dueInstallment,
                                            context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                            loanTransactionToRepaymentScheduleMapping, dueInstallmentCharges, context.getBalances(),
                                            LoanRepaymentScheduleInstallment.PaymentAction.UNPAY));
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                } else {
                                    context.setExitCondition(true);
                                }
                            }
                            case IN_ADVANCE -> {
                                int numberOfInstallments = inAdvanceInstallments.size();
                                if (numberOfInstallments > 0) {
                                    Money evenPortion = context.getTransactionAmountUnprocessed().dividedBy(numberOfInstallments,
                                            MoneyHelper.getMathContext());
                                    Money balanceAdjustment = context.getTransactionAmountUnprocessed()
                                            .minus(evenPortion.multipliedBy(numberOfInstallments));
                                    for (LoanRepaymentScheduleInstallment inAdvanceInstallment : inAdvanceInstallments) {
                                        Set<LoanCharge> inAdvanceInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                                inAdvanceInstallment, firstNormalInstallmentNumber);
                                        if (inAdvanceInstallment.equals(inAdvanceInstallments.get(numberOfInstallments - 1))) {
                                            evenPortion = evenPortion.add(balanceAdjustment);
                                        }
                                        LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                                context.getTransactionMappings(), context.getLoanTransaction(), inAdvanceInstallment,
                                                context.getCtx().getCurrency());
                                        context.setAllocatedAmount(processPaymentAllocation(paymentAllocationType, inAdvanceInstallment,
                                                context.getLoanTransaction(), evenPortion, loanTransactionToRepaymentScheduleMapping,
                                                inAdvanceInstallmentCharges, context.getBalances(),
                                                LoanRepaymentScheduleInstallment.PaymentAction.UNPAY));
                                        context.setTransactionAmountUnprocessed(
                                                context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                    }
                                } else {
                                    context.setExitCondition(true);
                                }
                            }
                        }
                    }
                });
        return paymentAllocationContext.getTransactionAmountUnprocessed();
    }

    private Money refundTransactionVertically(LoanTransaction loanTransaction, TransactionCtx ctx,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Money transactionAmountUnprocessed,
            FutureInstallmentAllocationRule futureInstallmentAllocationRule, Balances balances,
            PaymentAllocationType paymentAllocationType) {
        VerticalPaymentAllocationContext paymentAllocationContext = new VerticalPaymentAllocationContext(ctx, loanTransaction,
                futureInstallmentAllocationRule, transactionMappings, balances);
        paymentAllocationContext.setTransactionAmountUnprocessed(transactionAmountUnprocessed);
        paymentAllocationContext.setPaymentAllocationType(paymentAllocationType);
        LoopGuard.runSafeDoWhileLoop(paymentAllocationContext.getCtx().getInstallments().size() * 100, //
                paymentAllocationContext, //
                (VerticalPaymentAllocationContext context) -> context.getInstallment() != null
                        && context.getTransactionAmountUnprocessed().isGreaterThanZero()
                        && context.getAllocatedAmount().isGreaterThanZero(), //
                context -> {
                    switch (context.getPaymentAllocationType().getDueType()) {
                        case PAST_DUE -> {
                            context.setInstallment(getLatestPastDueInstallmentForRefund(context.getLoanTransaction(),
                                    context.getCtx().getCurrency(), context.getCtx().getInstallments()));
                            if (context.getInstallment() != null) {
                                Set<LoanCharge> oldestPastDueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                        context.getInstallment(), context.getFirstNormalInstallmentNumber());
                                LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                        context.getTransactionMappings(), context.getLoanTransaction(), context.getInstallment(),
                                        context.getCtx().getCurrency());
                                context.setAllocatedAmount(processPaymentAllocation(context.getPaymentAllocationType(),
                                        context.getInstallment(), context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                        loanTransactionToRepaymentScheduleMapping, oldestPastDueInstallmentCharges, context.getBalances(),
                                        LoanRepaymentScheduleInstallment.PaymentAction.UNPAY));
                                context.setTransactionAmountUnprocessed(
                                        context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                            }
                        }
                        case DUE -> {
                            context.setInstallment(getDueInstallmentForRefund(context.getLoanTransaction(), context.getCtx().getCurrency(),
                                    context.getCtx().getInstallments()));
                            if (context.getInstallment() != null) {
                                Set<LoanCharge> dueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                        context.getInstallment(), context.getFirstNormalInstallmentNumber());
                                LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                        context.getTransactionMappings(), context.getLoanTransaction(), context.getInstallment(),
                                        context.getCtx().getCurrency());
                                context.setAllocatedAmount(processPaymentAllocation(context.getPaymentAllocationType(),
                                        context.getInstallment(), context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                        loanTransactionToRepaymentScheduleMapping, dueInstallmentCharges, context.getBalances(),
                                        LoanRepaymentScheduleInstallment.PaymentAction.UNPAY));
                                context.setTransactionAmountUnprocessed(
                                        context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                            }
                        }
                        case IN_ADVANCE -> {
                            List<LoanRepaymentScheduleInstallment> currentInstallments = getFutureInstallmentsForRefund(
                                    context.getLoanTransaction(), context.getCtx().getCurrency(), context.getCtx().getInstallments(),
                                    context.getFutureInstallmentAllocationRule());
                            int numberOfInstallments = currentInstallments.size();
                            context.setAllocatedAmount(Money.zero(context.getCtx().getCurrency()));
                            if (numberOfInstallments > 0) {
                                Money evenPortion = context.getTransactionAmountUnprocessed().dividedBy(numberOfInstallments,
                                        MoneyHelper.getMathContext());
                                Money balanceAdjustment = context.getTransactionAmountUnprocessed()
                                        .minus(evenPortion.multipliedBy(numberOfInstallments));
                                for (LoanRepaymentScheduleInstallment internalCurrentInstallment : currentInstallments) {
                                    context.setInstallment(internalCurrentInstallment);
                                    Set<LoanCharge> inAdvanceInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            context.getInstallment(), context.getFirstNormalInstallmentNumber());
                                    if (internalCurrentInstallment.equals(currentInstallments.get(numberOfInstallments - 1))) {
                                        evenPortion = evenPortion.add(balanceAdjustment);
                                    }
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), context.getInstallment(),
                                            context.getCtx().getCurrency());
                                    Money internalUnpaidPortion = processPaymentAllocation(context.getPaymentAllocationType(),
                                            context.getInstallment(), context.getLoanTransaction(), evenPortion,
                                            loanTransactionToRepaymentScheduleMapping, inAdvanceInstallmentCharges, context.getBalances(),
                                            LoanRepaymentScheduleInstallment.PaymentAction.UNPAY);
                                    if (internalUnpaidPortion.isGreaterThanZero()) {
                                        context.setAllocatedAmount(internalUnpaidPortion);
                                    }
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(internalUnpaidPortion));
                                }
                            } else {
                                context.setInstallment(null);
                            }
                        }
                    }
                });
        return paymentAllocationContext.getTransactionAmountUnprocessed();
    }

    @Nullable
    private static LoanRepaymentScheduleInstallment getDueInstallmentForRefund(LoanTransaction loanTransaction, MonetaryCurrency currency,
            List<LoanRepaymentScheduleInstallment> installments) {
        return installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                .filter(installment -> loanTransaction.isOn(installment.getDueDate()))
                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).orElse(null);
    }

    @Nullable
    private static LoanRepaymentScheduleInstallment getLatestPastDueInstallmentForRefund(LoanTransaction loanTransaction,
            MonetaryCurrency currency, List<LoanRepaymentScheduleInstallment> installments) {
        return installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                .filter(e -> loanTransaction.isAfter(e.getDueDate()))
                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).orElse(null);
    }

    @NotNull
    private static List<LoanRepaymentScheduleInstallment> getFutureInstallmentsForRefund(LoanTransaction loanTransaction,
            MonetaryCurrency currency, List<LoanRepaymentScheduleInstallment> installments,
            FutureInstallmentAllocationRule futureInstallmentAllocationRule) {
        List<LoanRepaymentScheduleInstallment> inAdvanceInstallments = new ArrayList<>();
        if (FutureInstallmentAllocationRule.REAMORTIZATION.equals(futureInstallmentAllocationRule)) {
            inAdvanceInstallments = installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                    .filter(e -> loanTransaction.isBefore(e.getDueDate())).toList();
        } else if (FutureInstallmentAllocationRule.NEXT_INSTALLMENT.equals(futureInstallmentAllocationRule)) {
            inAdvanceInstallments = installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                    .filter(e -> loanTransaction.isBefore(e.getDueDate()))
                    .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream().toList();
        } else if (FutureInstallmentAllocationRule.LAST_INSTALLMENT.equals(futureInstallmentAllocationRule)) {
            inAdvanceInstallments = installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                    .filter(e -> loanTransaction.isBefore(e.getDueDate()))
                    .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream().toList();
        } else if (FutureInstallmentAllocationRule.NEXT_LAST_INSTALLMENT.equals(futureInstallmentAllocationRule)) {
            // try to resolve as current installment ( not due )
            inAdvanceInstallments = installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                    .filter(e -> loanTransaction.isBefore(e.getDueDate()))
                    .filter(f -> loanTransaction.isAfter(f.getFromDate()) || loanTransaction.isOn(f.getFromDate())).toList();
            // if there is no current installment, resolve similar to LAST_INSTALLMENT
            if (inAdvanceInstallments.isEmpty()) {
                inAdvanceInstallments = installments.stream().filter(installment -> installment.getTotalPaid(currency).isGreaterThanZero())
                        .filter(e -> loanTransaction.isBefore(e.getDueDate()))
                        .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream().toList();
            }
        }
        return inAdvanceInstallments;
    }

    private void processTransaction(LoanTransaction loanTransaction, TransactionCtx transactionCtx, Money transactionAmountUnprocessed) {
        List<LoanTransactionToRepaymentScheduleMapping> transactionMappings = new ArrayList<>();
        Money zero = Money.zero(transactionCtx.getCurrency());
        Balances balances = new Balances(zero, zero, zero, zero);
        transactionAmountUnprocessed = processPeriods(loanTransaction, transactionAmountUnprocessed, transactionMappings, balances,
                transactionCtx);

        loanTransaction.updateComponents(balances.getAggregatedPrincipalPortion(), balances.getAggregatedInterestPortion(),
                balances.getAggregatedFeeChargesPortion(), balances.getAggregatedPenaltyChargesPortion());
        loanTransaction.updateLoanTransactionToRepaymentScheduleMappings(transactionMappings);

        handleOverpayment(transactionAmountUnprocessed, loanTransaction, transactionCtx);
    }

    private Money processPeriods(LoanTransaction transaction, Money processAmount,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances, TransactionCtx transactionCtx) {
        LoanPaymentAllocationRule allocationRule = getAllocationRule(transaction);
        return processPeriods(transaction, processAmount, allocationRule, transactionMappings, balances, transactionCtx);
    }

    private Money processPeriods(LoanTransaction transaction, Money processAmount, LoanPaymentAllocationRule allocationRule,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances, TransactionCtx transactionCtx) {
        LoanScheduleProcessingType scheduleProcessingType = transaction.getLoan().getLoanProductRelatedDetail()
                .getLoanScheduleProcessingType();
        if (scheduleProcessingType.isHorizontal()) {
            return processPeriodsHorizontally(transaction, transactionCtx, processAmount, allocationRule, transactionMappings, balances);
        }
        if (scheduleProcessingType.isVertical()) {
            return processPeriodsVertically(transaction, transactionCtx, processAmount, allocationRule, transactionMappings, balances);
        }
        return processAmount;
    }

    private Money processPeriodsHorizontally(LoanTransaction loanTransaction, TransactionCtx transactionCtx,
            Money transactionAmountUnprocessed, LoanPaymentAllocationRule paymentAllocationRule,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances) {
        LinkedHashMap<DueType, List<PaymentAllocationType>> paymentAllocationsMap = paymentAllocationRule.getAllocationTypes().stream()
                .collect(Collectors.groupingBy(PaymentAllocationType::getDueType, LinkedHashMap::new,
                        mapping(Function.identity(), toList())));

        for (Map.Entry<DueType, List<PaymentAllocationType>> paymentAllocationsEntry : paymentAllocationsMap.entrySet()) {
            transactionAmountUnprocessed = processAllocationsHorizontally(loanTransaction, transactionCtx, transactionAmountUnprocessed,
                    paymentAllocationsEntry.getValue(), paymentAllocationRule.getFutureInstallmentAllocationRule(), transactionMappings,
                    balances);
        }
        return transactionAmountUnprocessed;
    }

    private Money processAllocationsHorizontally(LoanTransaction loanTransaction, TransactionCtx ctx, Money transactionAmountUnprocessed,
            List<PaymentAllocationType> paymentAllocationTypes, FutureInstallmentAllocationRule futureInstallmentAllocationRule,
            List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances) {
        if (MathUtil.isEmpty(transactionAmountUnprocessed)) {
            return transactionAmountUnprocessed;
        }
        HorizontalPaymentAllocationContext paymentAllocationContext = new HorizontalPaymentAllocationContext(ctx, loanTransaction,
                paymentAllocationTypes, futureInstallmentAllocationRule, transactionMappings, balances);
        paymentAllocationContext.setTransactionAmountUnprocessed(transactionAmountUnprocessed);

        if (isInterestRecalculationSupported(ctx, loanTransaction.getLoan())) {
            // Clear any previously skipped installments before re-evaluating
            ProgressiveTransactionCtx progressiveTransactionCtx = (ProgressiveTransactionCtx) ctx;
            progressiveTransactionCtx.getSkipRepaymentScheduleInstallments().clear();
            // The skip list must exclude an installment from re-selection in both branches: a not-fully-paid
            // installment which could not absorb any amount in a previous iteration (e.g. its model dues diverge
            // from the schedule by a rounding cent, or it is not represented in the interest schedule model) would
            // otherwise be selected again forever with zero allocation progress until the LoopGuard aborts.
            paymentAllocationContext
                    .setInAdvanceInstallmentsFilteringRules(installment -> loanTransaction.isBefore(installment.getDueDate())
                            && !progressiveTransactionCtx.getSkipRepaymentScheduleInstallments().contains(installment)
                            && (installment.isNotFullyPaidOff() || installment.isDueBalanceZero()));
        } else {
            paymentAllocationContext.setInAdvanceInstallmentsFilteringRules(
                    installment -> loanTransaction.isBefore(installment.getDueDate()) && installment.isNotFullyPaidOff());
        }
        // An early termination accelerates what it collapses onto its date, so on that date it is already past due
        final boolean terminatedEarly = isTerminatedEarlyBefore(loanTransaction, ctx);
        LoopGuard.runSafeDoWhileLoop(paymentAllocationContext.getCtx().getInstallments().size() * 100, //
                paymentAllocationContext, //
                (HorizontalPaymentAllocationContext context) -> !context.isExitCondition()
                        && context.getCtx().getInstallments().stream().anyMatch(LoanRepaymentScheduleInstallment::isNotFullyPaidOff)
                        && context.getTransactionAmountUnprocessed().isGreaterThanZero(), //
                context -> {
                    final Money unprocessedAtIterationStart = context.getTransactionAmountUnprocessed();
                    LoanRepaymentScheduleInstallment oldestPastDueInstallment = context.getCtx().getInstallments().stream()
                            .filter(LoanRepaymentScheduleInstallment::isNotFullyPaidOff)
                            .filter(e -> context.getLoanTransaction().isAfter(e.getDueDate())
                                    || (terminatedEarly && context.getLoanTransaction().isOn(e.getDueDate())))
                            .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).orElse(null);
                    LoanRepaymentScheduleInstallment dueInstallment = terminatedEarly ? null
                            : context.getCtx().getInstallments().stream().filter(LoanRepaymentScheduleInstallment::isNotFullyPaidOff)
                                    .filter(e -> context.getLoanTransaction().isOn(e.getDueDate()))
                                    .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).orElse(null);

                    // For having similar logic we are populating installment list even when the future installment
                    // allocation rule is NEXT_INSTALLMENT or LAST_INSTALLMENT hence the list has only one element.
                    List<LoanRepaymentScheduleInstallment> inAdvanceInstallments = new ArrayList<>();
                    if (FutureInstallmentAllocationRule.REAMORTIZATION.equals(context.getFutureInstallmentAllocationRule())) {
                        inAdvanceInstallments = context.getCtx().getInstallments().stream()
                                .filter(LoanRepaymentScheduleInstallment::isNotFullyPaidOff) //
                                .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate())) //
                                .toList(); //
                    } else if (FutureInstallmentAllocationRule.NEXT_INSTALLMENT.equals(context.getFutureInstallmentAllocationRule())) {
                        inAdvanceInstallments = context.getCtx().getInstallments().stream()
                                .filter(LoanRepaymentScheduleInstallment::isNotFullyPaidOff) //
                                .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate())) //
                                .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream() //
                                .toList(); //
                    } else if (FutureInstallmentAllocationRule.LAST_INSTALLMENT.equals(context.getFutureInstallmentAllocationRule())) {
                        inAdvanceInstallments = context.getCtx().getInstallments().stream()
                                .filter(context.getInAdvanceInstallmentsFilteringRules())
                                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream() //
                                .toList(); //
                    } else if (FutureInstallmentAllocationRule.NEXT_LAST_INSTALLMENT.equals(context.getFutureInstallmentAllocationRule())) {
                        // try to resolve as current installment ( not due )
                        inAdvanceInstallments = context.getCtx().getInstallments().stream()
                                .filter(LoanRepaymentScheduleInstallment::isNotFullyPaidOff) //
                                .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate())) //
                                .filter(f -> context.getLoanTransaction().isAfter(f.getFromDate())
                                        || context.getLoanTransaction().isOn(f.getFromDate())) //
                                .toList(); //
                        // if there is no current installment, resolve similar to LAST_INSTALLMENT
                        if (inAdvanceInstallments.isEmpty()) {
                            inAdvanceInstallments = context.getCtx().getInstallments().stream()
                                    .filter(context.getInAdvanceInstallmentsFilteringRules())
                                    .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream() //
                                    .toList(); //
                        }
                    }

                    int firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                            .fetchFirstNormalInstallmentNumber(context.getCtx().getInstallments());

                    for (PaymentAllocationType paymentAllocationType : context.getPaymentAllocationTypes()) {
                        switch (paymentAllocationType.getDueType()) {
                            case PAST_DUE -> {
                                if (oldestPastDueInstallment != null) {
                                    Set<LoanCharge> oldestPastDueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            oldestPastDueInstallment, firstNormalInstallmentNumber);
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), oldestPastDueInstallment,
                                            context.getCtx().getCurrency());
                                    Loan loan = context.getLoanTransaction().getLoan();
                                    if (isInterestRecalculationSupported(context.getCtx(), loan)) {
                                        context.setAllocatedAmount(handlingPaymentAllocationForInterestBearingProgressiveLoan(
                                                context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                context.getBalances(), paymentAllocationType, oldestPastDueInstallment,
                                                (ProgressiveTransactionCtx) context.getCtx(), loanTransactionToRepaymentScheduleMapping,
                                                oldestPastDueInstallmentCharges));
                                    } else {
                                        context.setAllocatedAmount(processPaymentAllocation(paymentAllocationType, oldestPastDueInstallment,
                                                context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                loanTransactionToRepaymentScheduleMapping, oldestPastDueInstallmentCharges,
                                                context.getBalances(), LoanRepaymentScheduleInstallment.PaymentAction.PAY));
                                    }
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                } else {
                                    context.setExitCondition(true);
                                }
                            }
                            case DUE -> {
                                if (dueInstallment != null) {
                                    Set<LoanCharge> dueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            dueInstallment, firstNormalInstallmentNumber);
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), dueInstallment,
                                            context.getCtx().getCurrency());
                                    Loan loan = context.getLoanTransaction().getLoan();
                                    if (isInterestRecalculationSupported(context.getCtx(), loan)) {
                                        context.setAllocatedAmount(
                                                handlingPaymentAllocationForInterestBearingProgressiveLoan(context.getLoanTransaction(),
                                                        context.getTransactionAmountUnprocessed(), context.getBalances(),
                                                        paymentAllocationType, dueInstallment, (ProgressiveTransactionCtx) context.getCtx(),
                                                        loanTransactionToRepaymentScheduleMapping, dueInstallmentCharges));
                                    } else {
                                        context.setAllocatedAmount(processPaymentAllocation(paymentAllocationType, dueInstallment,
                                                context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                loanTransactionToRepaymentScheduleMapping, dueInstallmentCharges, context.getBalances(),
                                                LoanRepaymentScheduleInstallment.PaymentAction.PAY));
                                    }
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                } else {
                                    context.setExitCondition(true);
                                }
                            }
                            case IN_ADVANCE -> {
                                int numberOfInstallments = inAdvanceInstallments.size();
                                if (numberOfInstallments > 0) {
                                    // This will be the same amount as transactionAmountUnprocessed in case of the
                                    // future
                                    // installment allocation is NEXT_INSTALLMENT or LAST_INSTALLMENT
                                    Money evenPortion = context.getTransactionAmountUnprocessed().dividedBy(numberOfInstallments,
                                            MoneyHelper.getMathContext());
                                    // Adjustment might be needed due to the divide operation and the rounding mode
                                    Money balanceAdjustment = context.getTransactionAmountUnprocessed()
                                            .minus(evenPortion.multipliedBy(numberOfInstallments));
                                    if (evenPortion.add(balanceAdjustment).isLessThanZero()) {
                                        // Note: Rounding mode DOWN grants that evenPortion cant pay more than
                                        // unprocessed
                                        // transaction amount.
                                        evenPortion = context.getTransactionAmountUnprocessed().dividedBy(numberOfInstallments,
                                                new MathContext(MoneyHelper.getMathContext().getPrecision(), RoundingMode.DOWN));
                                        balanceAdjustment = context.getTransactionAmountUnprocessed()
                                                .minus(evenPortion.multipliedBy(numberOfInstallments));
                                    }

                                    for (LoanRepaymentScheduleInstallment inAdvanceInstallment : inAdvanceInstallments) {
                                        Set<LoanCharge> inAdvanceInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                                inAdvanceInstallment, firstNormalInstallmentNumber);

                                        LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                                context.getTransactionMappings(), context.getLoanTransaction(), inAdvanceInstallment,
                                                context.getCtx().getCurrency());

                                        Loan loan = context.getLoanTransaction().getLoan();
                                        // Adjust the portion for the last installment
                                        if (inAdvanceInstallment.equals(inAdvanceInstallments.get(numberOfInstallments - 1))) {
                                            evenPortion = evenPortion.add(balanceAdjustment);
                                        }
                                        if (isInterestRecalculationSupported(context.getCtx(), loan)) {
                                            context.setAllocatedAmount(handlingPaymentAllocationForInterestBearingProgressiveLoan(
                                                    context.getLoanTransaction(), evenPortion, context.getBalances(), paymentAllocationType,
                                                    inAdvanceInstallment, (ProgressiveTransactionCtx) context.getCtx(),
                                                    loanTransactionToRepaymentScheduleMapping, inAdvanceInstallmentCharges));
                                        } else {
                                            context.setAllocatedAmount(processPaymentAllocation(paymentAllocationType, inAdvanceInstallment,
                                                    context.getLoanTransaction(), evenPortion, loanTransactionToRepaymentScheduleMapping,
                                                    inAdvanceInstallmentCharges, context.getBalances(),
                                                    LoanRepaymentScheduleInstallment.PaymentAction.PAY));
                                        }
                                        context.setTransactionAmountUnprocessed(
                                                context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                    }
                                } else {
                                    context.setExitCondition(true);
                                }
                            }
                        }
                    }
                    if (isInterestRecalculationSupported(ctx, loanTransaction.getLoan()) && !inAdvanceInstallments.isEmpty() && context
                            .getTransactionAmountUnprocessed().getAmount().compareTo(unprocessedAtIterationStart.getAmount()) == 0) {
                        // Nothing could be allocated to the selected in-advance installments in this iteration. The
                        // selection is deterministic, so re-running the same iteration would allocate nothing again;
                        // mark them as skipped to let the selector move on to the remaining installments instead of
                        // spinning until the LoopGuard aborts the whole transaction.
                        ((ProgressiveTransactionCtx) ctx).getSkipRepaymentScheduleInstallments().addAll(inAdvanceInstallments);
                    }
                });
        return paymentAllocationContext.getTransactionAmountUnprocessed();
    }

    private Money handlingPaymentAllocationForInterestBearingProgressiveLoan(LoanTransaction loanTransaction,
            Money transactionAmountUnprocessed, Balances balances, PaymentAllocationType paymentAllocationType,
            LoanRepaymentScheduleInstallment installment, ProgressiveTransactionCtx ctx,
            LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping, Set<LoanCharge> charges) {
        Money paidPortion;
        ProgressiveLoanInterestScheduleModel model = ctx.getModel();
        LocalDate payDate = loanTransaction.getTransactionDate();

        if (installment.isDownPayment() || installment.isAdditional()
                || installment.getDueDate().isAfter(ctx.getModel().getMaturityDate())) {
            // Skip interest and principal payment processing for down payment periods, additional periods and periods
            // after the loan maturity date. None of them is represented in the interest schedule model, since the model
            // is generated without down payment and additional installments, so they cannot be paid through the EMI
            // calculator. Additional installments need an explicit check because their due date stops being after the
            // maturity date as soon as a re-age or a reschedule extends the schedule beyond them.
            ctx.getSkipRepaymentScheduleInstallments().add(installment);
            return processPaymentAllocation(paymentAllocationType, installment, loanTransaction, transactionAmountUnprocessed,
                    loanTransactionToRepaymentScheduleMapping, charges, balances, LoanRepaymentScheduleInstallment.PaymentAction.PAY);
        }

        if (DueType.IN_ADVANCE.equals(paymentAllocationType.getDueType())) {
            payDate = calculateNewPayDateInCaseOfInAdvancePayment(loanTransaction, installment, ctx.isPrepayAttempt());
            updateRepaymentPeriodBalances(paymentAllocationType, installment, ctx, payDate);
        }

        paidPortion = processPaymentAllocation(paymentAllocationType, installment, loanTransaction, transactionAmountUnprocessed,
                loanTransactionToRepaymentScheduleMapping, charges, balances, LoanRepaymentScheduleInstallment.PaymentAction.PAY);

        if (PRINCIPAL.equals(paymentAllocationType.getAllocationType())) {
            emiCalculator.payPrincipal(model, installment.getFromDate(), installment.getDueDate(), payDate, paidPortion);
            updateInstallmentsByRepaymentPeriods(loanTransaction, ctx);
        } else if (INTEREST.equals(paymentAllocationType.getAllocationType())) {
            emiCalculator.payInterest(model, installment.getFromDate(), installment.getDueDate(), payDate, paidPortion);
            updateInstallmentsByRepaymentPeriods(loanTransaction, ctx);
        }
        return paidPortion;
    }

    /**
     * Finds the installment of a repayment period of the interest schedule model. The model does not hold the
     * additional installments, so the installment that follows one kept within the schedule (a re-age keeps those that
     * something was paid, waived or written off on) starts when that one ends, later than its repayment period. When no
     * installment has the dates of the repayment period, the regular installment with its due date is taken.
     */
    private static Optional<LoanRepaymentScheduleInstallment> findInstallmentOfRepaymentPeriod(
            final List<LoanRepaymentScheduleInstallment> installments, final LocalDate fromDate, final LocalDate dueDate) {
        return installments.stream().filter(i -> !i.isDownPayment() && fromDate.equals(i.getFromDate()) && dueDate.equals(i.getDueDate()))
                .findFirst().or(() -> installments.stream()
                        .filter(i -> !i.isDownPayment() && !i.isAdditional() && dueDate.equals(i.getDueDate())).findFirst());
    }

    private void updateInstallmentsByRepaymentPeriods(LoanTransaction loanTransaction, ProgressiveTransactionCtx ctx) {
        ctx.getModel().repaymentPeriods().forEach(rm -> {
            LoanRepaymentScheduleInstallment installment = findInstallmentOfRepaymentPeriod(ctx.getInstallments(), rm.getFromDate(),
                    rm.getDueDate()).orElse(null);
            if (installment != null) {
                installment.updatePrincipal(rm.getDuePrincipal().getAmount());
                installment.updateInterestCharged(rm.getDueInterest().getAmount());
                installment.setCreditedInterest(rm.getCreditedInterest().getAmount());
                installment.setCreditedPrincipal(rm.getCreditedPrincipal().getAmount());
                installment.updateObligationsMet(ctx.getCurrency(), loanTransaction.getTransactionDate());
            }
        });
    }

    private void updateRepaymentPeriodBalances(PaymentAllocationType paymentAllocationType,
            LoanRepaymentScheduleInstallment inAdvanceInstallment, ProgressiveTransactionCtx ctx, LocalDate payDate) {
        PeriodDueDetails payableDetails = emiCalculator.getDueAmounts(ctx.getModel(), inAdvanceInstallment.getFromDate(),
                inAdvanceInstallment.getDueDate(), payDate);

        if (payableDetails.getDueInterest().isZero() && payableDetails.getDuePrincipal().isZero()) {
            ctx.getSkipRepaymentScheduleInstallments().add(inAdvanceInstallment);
        }
        switch (paymentAllocationType) {
            case IN_ADVANCE_INTEREST -> inAdvanceInstallment.updateInterestCharged(payableDetails.getDueInterest().getAmount());
            case IN_ADVANCE_PRINCIPAL -> inAdvanceInstallment.updatePrincipal(payableDetails.getDuePrincipal().getAmount());
            default -> {
            }
        }
    }

    private boolean calculateIsPrepayAttempt(LoanTransaction loanTransaction, ProgressiveTransactionCtx progressiveTransactionCtx) {
        Loan loan = loanTransaction.getLoan();
        LoanRepaymentScheduleInstallment installment = loan.getRelatedRepaymentScheduleInstallment(loanTransaction.getTransactionDate());
        if (installment == null) {
            return false;
        }
        if (loan.getLoanInterestRecalculationDetails() == null) {
            return false;
        }
        OutstandingDetails outstandingAmounts = emiCalculator.getOutstandingAmountsTillDate(progressiveTransactionCtx.getModel(),
                installment.getDueDate());
        OutstandingAmountsDTO result = new OutstandingAmountsDTO(progressiveTransactionCtx.getCurrency()) //
                .principal(outstandingAmounts.getOutstandingPrincipal()) //
                .interest(outstandingAmounts.getOutstandingInterest());//

        return loanTransaction.getAmount(progressiveTransactionCtx.getCurrency()).isGreaterThanOrEqualTo(result.getTotalOutstanding());
    }

    private LocalDate calculateNewPayDateInCaseOfInAdvancePayment(LoanTransaction loanTransaction,
            LoanRepaymentScheduleInstallment inAdvanceInstallment, boolean prepayAttempt) {
        if (shouldRecalculateTillInstallmentDueDate(loanTransaction.getLoan().getLoanInterestRecalculationDetails(), prepayAttempt)) {
            return isInPeriod(loanTransaction.getTransactionDate(), inAdvanceInstallment, false) ? inAdvanceInstallment.getDueDate()
                    : loanTransaction.getTransactionDate();
        } else {
            return loanTransaction.getTransactionDate();
        }
    }

    private boolean shouldRecalculateTillInstallmentDueDate(LoanInterestRecalculationDetails recalculationDetails,
            boolean isPrepayAttempt) {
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
        return switch (recalculationDetails.getRestFrequencyType()) {
            case DAILY ->
                isPrepayAttempt && recalculationDetails.getPreCloseInterestCalculationStrategy().calculateTillRestFrequencyEnabled();
            case SAME_AS_REPAYMENT_PERIOD ->
                recalculationDetails.getPreCloseInterestCalculationStrategy().calculateTillRestFrequencyEnabled();
            case WEEKLY -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: WEEKLY");
            case MONTHLY -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: MONTHLY");
            case INVALID -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: INVALID");
        };
    }

    @NotNull
    private Set<LoanCharge> getLoanChargesOfInstallment(final TransactionCtx ctx, final LoanRepaymentScheduleInstallment installment,
            final int firstInstallmentNumber) {
        return getLoanChargesOfInstallment(ctx.getCharges(), ctx.getInstallments(), installment, firstInstallmentNumber);
    }

    /**
     * The charges of the installment that a payment of its fee or penalty portion can go to. In a replay, a charge is
     * in the installment only after its own change operation is processed. Before that, a payment must not go to it: an
     * earlier transaction would pay it with the amount of another charge of the installment.
     */
    @NotNull
    private Set<LoanCharge> getPayableLoanChargesOfInstallment(final TransactionCtx ctx, final LoanRepaymentScheduleInstallment installment,
            final int firstInstallmentNumber) {
        final Set<LoanCharge> chargesOfInstallment = getLoanChargesOfInstallment(ctx, installment, firstInstallmentNumber);
        if (ctx instanceof ProgressiveTransactionCtx progressiveCtx) {
            chargesOfInstallment.removeIf(loanCharge -> loanCharge.getId() != null && !progressiveCtx.isLoanChargeProcessed(loanCharge));
        }
        return chargesOfInstallment;
    }

    @NotNull
    private Set<LoanCharge> getLoanChargesOfInstallment(final Set<LoanCharge> charges,
            final List<LoanRepaymentScheduleInstallment> installments, final LoanRepaymentScheduleInstallment installment,
            final int firstInstallmentNumber) {
        if (installment.isDownPayment()) {
            return new HashSet<>(DownPaymentFees.ofPeriod(charges, installment, installments));
        }
        final boolean isFirstInstallment = installment.getInstallmentNumber().equals(firstInstallmentNumber);
        return charges.stream()
                .filter(loanCharge -> (loanCharge.isInstalmentFee() && loanCharge.hasInstallmentFor(installment))
                        || (installment.isReAged() && loanCharge.hasInstallmentFor(installment))
                        || loanCharge.isDueInPeriod(installment.getFromDate(), installment.getDueDate(), isFirstInstallment))
                .collect(Collectors.toSet());
    }

    /**
     * Whether an early termination dated on or before {@code loanTransaction} is already processed in this pass: a
     * transaction made earlier on the termination date keeps its allocation when the loan is reprocessed.
     */
    private static boolean isTerminatedEarlyBefore(final LoanTransaction loanTransaction, final TransactionCtx ctx) {
        final boolean terminationProcessed = !(ctx instanceof ProgressiveTransactionCtx progressiveCtx)
                || progressiveCtx.isContractTerminated();
        return terminationProcessed && loanTransaction.getLoan().isTerminatedEarlyOnDate(loanTransaction.getTransactionDate());
    }

    private Money processPeriodsVertically(LoanTransaction loanTransaction, TransactionCtx ctx, Money transactionAmountUnprocessed,
            LoanPaymentAllocationRule paymentAllocationRule, List<LoanTransactionToRepaymentScheduleMapping> transactionMappings,
            Balances balances) {
        Loan loan = loanTransaction.getLoan();
        VerticalPaymentAllocationContext paymentAllocationContext = new VerticalPaymentAllocationContext(ctx, loanTransaction,
                paymentAllocationRule.getFutureInstallmentAllocationRule(), transactionMappings, balances);
        paymentAllocationContext.setTransactionAmountUnprocessed(transactionAmountUnprocessed);
        // An early termination accelerates what it collapses onto its date, so on that date it is already past due
        final boolean terminatedEarly = isTerminatedEarlyBefore(loanTransaction, ctx);
        for (PaymentAllocationType paymentAllocationType : paymentAllocationRule.getAllocationTypes()) {
            paymentAllocationContext.setAllocatedAmount(Money.zero(ctx.getCurrency()));
            paymentAllocationContext.setInstallment(null);
            paymentAllocationContext.setPaymentAllocationType(paymentAllocationType);
            if (isInterestRecalculationSupported(ctx, loanTransaction.getLoan())) {
                // Clear any previously skipped installments before re-evaluating
                ProgressiveTransactionCtx progressiveTransactionCtx = (ProgressiveTransactionCtx) ctx;
                progressiveTransactionCtx.getSkipRepaymentScheduleInstallments().clear();
                paymentAllocationContext
                        .setInAdvanceInstallmentsFilteringRules(installment -> loanTransaction.isBefore(installment.getDueDate())
                                && installment.isOutstandingBalanceNotZero(paymentAllocationType.getAllocationType(), ctx.getCurrency())
                                && !progressiveTransactionCtx.getSkipRepaymentScheduleInstallments().contains(installment));
            } else {
                paymentAllocationContext.setInAdvanceInstallmentsFilteringRules(getFilterPredicate(
                        paymentAllocationContext.getPaymentAllocationType(), paymentAllocationContext.getCtx().getCurrency()));
            }
            LoopGuard.runSafeDoWhileLoop(paymentAllocationContext.getCtx().getInstallments().size() * 100, //
                    paymentAllocationContext, //
                    (VerticalPaymentAllocationContext context) -> context.getInstallment() != null
                            && context.getTransactionAmountUnprocessed().isGreaterThanZero()
                            && context.getAllocatedAmount().isGreaterThanZero(), //
                    context -> {
                        Predicate<LoanRepaymentScheduleInstallment> predicate = getFilterPredicate(context.getPaymentAllocationType(),
                                context.getCtx().getCurrency());
                        switch (context.getPaymentAllocationType().getDueType()) {
                            case PAST_DUE -> {
                                context.setInstallment(context.getCtx().getInstallments().stream().filter(predicate)
                                        .filter(e -> context.getLoanTransaction().isAfter(e.getDueDate())
                                                || (terminatedEarly && context.getLoanTransaction().isOn(e.getDueDate())))
                                        .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).orElse(null));
                                if (context.getInstallment() != null) {
                                    Set<LoanCharge> oldestPastDueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            context.getInstallment(), context.getFirstNormalInstallmentNumber());
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), context.getInstallment(),
                                            context.getCtx().getCurrency());

                                    if (isInterestRecalculationSupported(context.getCtx(), loan)) {
                                        context.setAllocatedAmount(handlingPaymentAllocationForInterestBearingProgressiveLoan(
                                                context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                context.getBalances(), paymentAllocationType, context.getInstallment(),
                                                (ProgressiveTransactionCtx) context.getCtx(), loanTransactionToRepaymentScheduleMapping,
                                                oldestPastDueInstallmentCharges));
                                    } else {
                                        context.setAllocatedAmount(
                                                processPaymentAllocation(context.getPaymentAllocationType(), context.getInstallment(),
                                                        context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                        loanTransactionToRepaymentScheduleMapping, oldestPastDueInstallmentCharges,
                                                        context.getBalances(), LoanRepaymentScheduleInstallment.PaymentAction.PAY));
                                    }
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                }
                            }
                            case DUE -> {
                                context.setInstallment(context.getCtx().getInstallments().stream().filter(predicate)
                                        .filter(e -> !terminatedEarly && context.getLoanTransaction().isOn(e.getDueDate()))
                                        .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).orElse(null));
                                if (context.getInstallment() != null) {
                                    Set<LoanCharge> dueInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                            context.getInstallment(), context.getFirstNormalInstallmentNumber());
                                    LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                            context.getTransactionMappings(), context.getLoanTransaction(), context.getInstallment(),
                                            context.getCtx().getCurrency());
                                    if (isInterestRecalculationSupported(context.getCtx(), loan)) {
                                        context.setAllocatedAmount(handlingPaymentAllocationForInterestBearingProgressiveLoan(
                                                context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                context.getBalances(), paymentAllocationType, context.getInstallment(),
                                                (ProgressiveTransactionCtx) context.getCtx(), loanTransactionToRepaymentScheduleMapping,
                                                dueInstallmentCharges));
                                    } else {
                                        context.setAllocatedAmount(
                                                processPaymentAllocation(context.getPaymentAllocationType(), context.getInstallment(),
                                                        context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                        loanTransactionToRepaymentScheduleMapping, dueInstallmentCharges,
                                                        context.getBalances(), LoanRepaymentScheduleInstallment.PaymentAction.PAY));
                                    }
                                    context.setTransactionAmountUnprocessed(
                                            context.getTransactionAmountUnprocessed().minus(context.getAllocatedAmount()));
                                }
                            }
                            case IN_ADVANCE -> {
                                // For having similar logic we are populating installment list even when the future
                                // installment
                                // allocation rule is NEXT_INSTALLMENT or LAST_INSTALLMENT hence the list has only one
                                // element.
                                List<LoanRepaymentScheduleInstallment> currentInstallments = new ArrayList<>();
                                if (FutureInstallmentAllocationRule.REAMORTIZATION.equals(context.getFutureInstallmentAllocationRule())) {
                                    currentInstallments = context.getCtx().getInstallments().stream()
                                            .filter(paymentAllocationContext.inAdvanceInstallmentsFilteringRules)
                                            .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate())).toList();
                                } else if (FutureInstallmentAllocationRule.NEXT_INSTALLMENT
                                        .equals(context.getFutureInstallmentAllocationRule())) {
                                    currentInstallments = context.getCtx().getInstallments().stream()
                                            .filter(paymentAllocationContext.inAdvanceInstallmentsFilteringRules)
                                            .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate()))
                                            .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream()
                                            .toList();
                                } else if (FutureInstallmentAllocationRule.LAST_INSTALLMENT
                                        .equals(context.getFutureInstallmentAllocationRule())) {
                                    currentInstallments = context.getCtx().getInstallments().stream()
                                            .filter(paymentAllocationContext.inAdvanceInstallmentsFilteringRules)
                                            .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate()))
                                            .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream()
                                            .toList();
                                } else if (FutureInstallmentAllocationRule.NEXT_LAST_INSTALLMENT
                                        .equals(context.getFutureInstallmentAllocationRule())) {
                                    // get current installment where from date < transaction date < to date OR
                                    // transaction date
                                    // is on first installment's first day ( from day )
                                    currentInstallments = context.getCtx().getInstallments().stream()
                                            .filter(paymentAllocationContext.inAdvanceInstallmentsFilteringRules)
                                            .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate()))
                                            .filter(f -> context.getLoanTransaction().isAfter(f.getFromDate())
                                                    || context.getLoanTransaction().isOn(f.getFromDate()))
                                            .toList();
                                    // if there is no current in advance installment resolve similar to LAST_INSTALLMENT
                                    if (currentInstallments.isEmpty()) {
                                        currentInstallments = context.getCtx().getInstallments().stream()
                                                .filter(paymentAllocationContext.inAdvanceInstallmentsFilteringRules)
                                                .filter(e -> context.getLoanTransaction().isBefore(e.getDueDate()))
                                                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber)).stream()
                                                .toList();
                                    }
                                }
                                int numberOfInstallments = currentInstallments.size();
                                context.setAllocatedAmount(Money.zero(context.getCtx().getCurrency()));
                                if (numberOfInstallments > 0) {
                                    // This will be the same amount as transactionAmountUnprocessed in case of the
                                    // future
                                    // installment allocation is NEXT_INSTALLMENT or LAST_INSTALLMENT
                                    Money evenPortion = context.getTransactionAmountUnprocessed().dividedBy(numberOfInstallments,
                                            MoneyHelper.getMathContext());
                                    // Adjustment might be needed due to the divide operation and the rounding mode
                                    Money balanceAdjustment = context.getTransactionAmountUnprocessed()
                                            .minus(evenPortion.multipliedBy(numberOfInstallments));
                                    for (LoanRepaymentScheduleInstallment internalCurrentInstallment : currentInstallments) {
                                        context.setInstallment(internalCurrentInstallment);
                                        Set<LoanCharge> inAdvanceInstallmentCharges = getPayableLoanChargesOfInstallment(context.getCtx(),
                                                context.getInstallment(), context.getFirstNormalInstallmentNumber());
                                        // Adjust the portion for the last installment
                                        if (internalCurrentInstallment.equals(currentInstallments.get(numberOfInstallments - 1))) {
                                            evenPortion = evenPortion.add(balanceAdjustment);
                                        }
                                        LoanTransactionToRepaymentScheduleMapping loanTransactionToRepaymentScheduleMapping = getTransactionMapping(
                                                context.getTransactionMappings(), context.getLoanTransaction(), context.getInstallment(),
                                                context.getCtx().getCurrency());
                                        if (isInterestRecalculationSupported(context.getCtx(), loan)) {
                                            Money internalPaidPortion = handlingPaymentAllocationForInterestBearingProgressiveLoan(
                                                    context.getLoanTransaction(), context.getTransactionAmountUnprocessed(),
                                                    context.getBalances(), paymentAllocationType, context.getInstallment(),
                                                    (ProgressiveTransactionCtx) context.getCtx(), loanTransactionToRepaymentScheduleMapping,
                                                    inAdvanceInstallmentCharges);
                                            // Some extra logic to allocate as much as possible across the installments
                                            // if
                                            // the
                                            // outstanding balances are different
                                            if (internalPaidPortion.isGreaterThanZero()) {
                                                context.setAllocatedAmount(internalPaidPortion);
                                            }
                                            context.setTransactionAmountUnprocessed(
                                                    context.getTransactionAmountUnprocessed().minus(internalPaidPortion));
                                        } else {
                                            Money internalPaidPortion = processPaymentAllocation(context.getPaymentAllocationType(),
                                                    context.getInstallment(), context.getLoanTransaction(), evenPortion,
                                                    loanTransactionToRepaymentScheduleMapping, inAdvanceInstallmentCharges,
                                                    context.getBalances(), LoanRepaymentScheduleInstallment.PaymentAction.PAY);

                                            // Some extra logic to allocate as much as possible across the installments
                                            // if
                                            // the
                                            // outstanding balances are different
                                            if (internalPaidPortion.isGreaterThanZero()) {
                                                context.setAllocatedAmount(internalPaidPortion);
                                            }
                                            context.setTransactionAmountUnprocessed(
                                                    context.getTransactionAmountUnprocessed().minus(internalPaidPortion));
                                        }
                                    }
                                } else {
                                    context.setInstallment(null);
                                }
                            }
                        }
                    });
        }
        return paymentAllocationContext.getTransactionAmountUnprocessed();
    }

    private Predicate<LoanRepaymentScheduleInstallment> getFilterPredicate(PaymentAllocationType paymentAllocationType,
            MonetaryCurrency currency) {
        return switch (paymentAllocationType.getAllocationType()) {
            case PENALTY -> p -> p.getPenaltyChargesOutstanding(currency).isGreaterThanZero();
            case FEE -> p -> p.getFeeChargesOutstanding(currency).isGreaterThanZero();
            case INTEREST -> p -> p.getInterestOutstanding(currency).isGreaterThanZero();
            case PRINCIPAL -> p -> p.getPrincipalOutstanding(currency).isGreaterThanZero();
        };
    }

    @AllArgsConstructor
    @Getter
    @Setter
    protected static final class Balances {

        private Money aggregatedPrincipalPortion;
        private Money aggregatedFeeChargesPortion;
        private Money aggregatedInterestPortion;
        private Money aggregatedPenaltyChargesPortion;
    }

    @AllArgsConstructor
    @Getter
    @Setter
    private static final class BalancesWithPaidInAdvance {

        private Money principal;
        private Money interest;
        private Money fee;
        private Money penalty;
        private Money paidInAdvance;
        private BigDecimal paidLate;
        private Set<LoanTransactionToRepaymentScheduleMapping> loanTransactionToRepaymentScheduleMappings;

        private BalancesWithPaidInAdvance(MonetaryCurrency currency) {
            this(Money.zero(currency), Money.zero(currency), Money.zero(currency), Money.zero(currency), Money.zero(currency), ZERO,
                    new LinkedHashSet<>());
        }

        private BalancesWithPaidInAdvance(LoanRepaymentScheduleInstallment i, MonetaryCurrency currency) {
            this(i.getPrincipalCompleted(currency), i.getInterestPaid(currency), i.getFeeChargesPaid(currency),
                    i.getPenaltyChargesPaid(currency), i.getTotalPaidInAdvance(currency), i.getTotalPaidLate(),
                    new LinkedHashSet<>(i.getLoanTransactionToRepaymentScheduleMappings()));
        }

        private static BalancesWithPaidInAdvance summarizerAccumulator(BalancesWithPaidInAdvance a, BalancesWithPaidInAdvance b) {
            Set<LoanTransactionToRepaymentScheduleMapping> set = new LinkedHashSet<>(
                    a.getLoanTransactionToRepaymentScheduleMappings().size() + b.getLoanTransactionToRepaymentScheduleMappings().size());
            set.addAll(a.getLoanTransactionToRepaymentScheduleMappings());
            set.addAll(b.getLoanTransactionToRepaymentScheduleMappings());
            return new BalancesWithPaidInAdvance(a.getPrincipal().add(b.getPrincipal()), a.getInterest().add(b.getInterest()),
                    a.getFee().add(b.getFee()), a.getPenalty().add(b.getPenalty()), a.getPaidInAdvance().add(b.getPaidInAdvance()),
                    MathUtil.nullToZero(a.getPaidLate()).add(MathUtil.nullToZero(b.getPaidLate())), set);
        }
    }

    private void mergeReAgedInstallment(final LoanRepaymentScheduleInstallment target,
            final LoanRepaymentScheduleInstallment reAgedInstallment, MonetaryCurrency currency, LocalDate transactionDate) {
        target.setAdditional(false);
        target.setReAged(true);
        target.setFromDate(reAgedInstallment.getFromDate());
        target.setDueDate(reAgedInstallment.getDueDate());
        target.setPrincipal(MathUtil.add(reAgedInstallment.getPrincipal(), target.getPrincipalCompleted()));

        target.setInterestCharged(MathUtil.add(reAgedInstallment.getInterestCharged(), target.getInterestPaid()));
        target.setInterestAccrued(MathUtil.add(target.getInterestAccrued(), reAgedInstallment.getInterestAccrued()));

        target.setFeeChargesCharged(MathUtil.add(reAgedInstallment.getFeeChargesCharged(), target.getFeeChargesCharged()));
        target.setFeeAccrued(MathUtil.add(target.getFeeAccrued(), reAgedInstallment.getFeeAccrued()));
        target.setPenaltyCharges(MathUtil.add(reAgedInstallment.getPenaltyCharges(), target.getPenaltyCharges()));
        target.setPenaltyAccrued(MathUtil.add(target.getPenaltyAccrued(), reAgedInstallment.getPenaltyAccrued()));

        target.updateObligationsMet(currency, transactionDate);
    }

    private LoanRepaymentScheduleInstallment insertOrReplaceRelatedInstallment(List<LoanRepaymentScheduleInstallment> installments,
            final LoanRepaymentScheduleInstallment reAgedInstallment, final MonetaryCurrency currency, final LocalDate transactionDate) {
        Optional<LoanRepaymentScheduleInstallment> first = installments.stream().filter(installment -> !installment.isDownPayment()
                && Objects.equals(installment.getInstallmentNumber(), reAgedInstallment.getInstallmentNumber())).findFirst();

        if (first.isPresent()) {
            int indexOfReplaceInstallment = installments.indexOf(first.get());
            LoanRepaymentScheduleInstallment target = installments.get(indexOfReplaceInstallment);

            if (target.isAdditional()) {
                // additional ( N+1 ) installment due date cannot be earlier than its original due date
                if (!target.getDueDate().isAfter(reAgedInstallment.getDueDate())) {
                    mergeReAgedInstallment(target, reAgedInstallment, currency, transactionDate);
                    return target;
                } else {
                    InstallmentProcessingHelper.addOneToInstallmentNumberFromInstallment(installments,
                            reAgedInstallment.getInstallmentNumber());
                    installments.add(reAgedInstallment);
                    reAgedInstallment.updateObligationsMet(currency, transactionDate);
                    return reAgedInstallment;
                }
            } else {
                mergeReAgedInstallment(target, reAgedInstallment, currency, transactionDate);
                return target;
            }
        } else {
            installments.add(reAgedInstallment);
            reAgedInstallment.updateObligationsMet(currency, transactionDate);
            return reAgedInstallment;
        }
    }

    private void handleReAge(LoanTransaction loanTransaction, TransactionCtx ctx) {
        loanTransaction.resetDerivedComponents();
        Loan loan = loanTransaction.getLoan();
        LoanReAgeParameter loanReAgeParameter = loanTransaction.getLoanReAgeParameter();

        if (loan.isInterestBearing()) {
            if (((loanReAgeParameter.getInterestHandlingType() == null)
                    || loanReAgeParameter.getInterestHandlingType().equals(LoanReAgeInterestHandlingType.DEFAULT))) {

                // re-aging logic for interest-bearing loans
                if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                        && loanTransaction.getLoan().isInterestBearingAndInterestRecalculationEnabled()) {
                    handleReAgeWithInterestRecalculationEnabled(loanTransaction, progressiveTransactionCtx);
                } else if (loanTransaction.getLoan().isInterestBearing() && !loanTransaction.getLoan().isInterestRecalculationEnabled()) {
                    // TODO: implement interestRecalculation = false logic
                    throw new UnsupportedOperationException(
                            "Logic for re-aging when interest bearing loan has interestRecalculation disabled is not implemented");
                }

            } else if (LoanReAgeInterestHandlingType.WAIVE_INTEREST.equals(loanReAgeParameter.getInterestHandlingType())) {
                throw new UnsupportedOperationException("WAIVE_INTEREST interest handling strategy for re-aging is not implemented");
            } else {
                if (LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST.equals(loanReAgeParameter.getInterestHandlingType())) {
                    CommonReAgeSettings settings = new CommonReAgeSettings(false, true, true, true);
                    if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                            && loanTransaction.getLoan().isInterestRecalculationEnabled()) {
                        handleReAgeEqualAmortizationEMICalculator(loanTransaction, settings, progressiveTransactionCtx);
                    } else {
                        handleReAgeWithCommonStrategy(loanTransaction, settings, ctx);
                    }
                } else if (LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST
                        .equals(loanReAgeParameter.getInterestHandlingType())) {
                    CommonReAgeSettings settings = new CommonReAgeSettings(true, true, true, true);
                    if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                            && loanTransaction.getLoan().isInterestRecalculationEnabled()) {
                        handleReAgeEqualAmortizationEMICalculator(loanTransaction, settings, progressiveTransactionCtx);
                    } else {
                        handleReAgeWithCommonStrategy(loanTransaction, settings, ctx);
                    }
                }
            }
        } else {
            CommonReAgeSettings settings = switch (loanReAgeParameter.getInterestHandlingType()) {
                case LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST -> new CommonReAgeSettings(false, false, true, true);
                case LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST -> new CommonReAgeSettings(true, false, true, true);
                case LoanReAgeInterestHandlingType.DEFAULT -> new CommonReAgeSettings();
                case null -> new CommonReAgeSettings();
                default -> throw new NotImplementedException();
            };
            handleReAgeWithCommonStrategy(loanTransaction, settings, ctx);
        }
        if (loanTransaction.getAmount().compareTo(ZERO) == 0) {
            loanTransaction.reverse();
        }
    }

    // visible for testing
    void updateInstallmentsByModelForReAging(final LoanTransaction loanTransaction, final ProgressiveTransactionCtx ctx,
            final LocalDate reAgePeriodStartDate) {
        final List<LoanRepaymentScheduleInstallment> installments = ctx.getInstallments();
        final LocalDate transactionDate = loanTransaction.getTransactionDate();

        final Optional<RepaymentPeriod> reAgeSpecialRepaymentPeriodOpt = ctx.getModel().repaymentPeriods().stream()
                .filter(RepaymentPeriod::isReAgedEarlyRepaymentHolder).findFirst();
        final Map<LoanTransactionToRepaymentScheduleMapping, LoanRepaymentScheduleInstallment> liftedMappingOrigins = new LinkedHashMap<>();
        final LoanRepaymentScheduleInstallment installmentWithMovedPaidAmounts = reAgeSpecialRepaymentPeriodOpt
                .map(repaymentPeriod -> createInstallmentWithMovedPaidAmounts(ctx, loanTransaction, installments, repaymentPeriod,
                        liftedMappingOrigins))
                .orElse(null);
        final AtomicBoolean movedPaidAmountsInstallmentUsed = new AtomicBoolean(false);

        // each loan charge once, however many installments it is lifted from
        final Set<LoanCharge> liftedLoanCharges = new LinkedHashSet<>();
        installments.stream().filter(installment -> !installment.getDueDate().isBefore(transactionDate))
                .forEach(i -> liftedLoanCharges.addAll(getLoanChargesOfInstallment(ctx, i, 1)));

        final Predicate<LoanRepaymentScheduleInstallment> droppedByReAge = i -> i.getInstallmentNumber() != null && !i.isDownPayment()
                && !i.getDueDate().isBefore(transactionDate);
        final Map<LoanCharge, List<LoanInstallmentCharge>> installmentFeesOfDroppedInstallments = installmentChargesOf(liftedLoanCharges,
                installments.stream().filter(droppedByReAge).toList());

        InstallmentProcessingHelper.removeInstallmentsIf(installments, droppedByReAge);

        final ListIterator<LoanRepaymentScheduleInstallment> iterator = installments.listIterator();

        final AtomicInteger installmentCounter = new AtomicInteger();

        ctx.getModel().repaymentPeriods().forEach(rp -> {
            LoanRepaymentScheduleInstallment installment = null;
            while (iterator.hasNext() && (installment == null || installment.isAdditional() || installment.isDownPayment())) {
                installment = iterator.next();
                installmentCounter.getAndIncrement();
            }
            // the loop above stops as soon as the installments run out, so the last one it looked at can still be an
            // additional or down payment installment, which this repayment period must not be matched against
            if (installment != null && (installment.isAdditional() || installment.isDownPayment())) {
                installment = null;
            }

            if (installment != null) {
                if (installment.isNotFullyPaidOff() || !installment.getFromDate().isBefore(reAgePeriodStartDate)) {
                    installment.setFromDate(rp.getFromDate());
                    installment.setDueDate(rp.getDueDate());

                    if (rp.getEmi().isZero()) {
                        installment.updatePrincipal(ZERO);
                        installment.updateInterestCharged(ZERO);
                    } else {
                        installment.updatePrincipal(rp.getDuePrincipal().getAmount());
                        installment.updateInterestCharged(rp.getDueInterest().getAmount());
                    }
                    if (!installment.getFromDate().isBefore(reAgePeriodStartDate)) {
                        installment.setReAged(true);
                    }
                    installment.setAdditional(false);
                    installment.setCreditedPrincipal(rp.getCreditedPrincipal().getAmount());
                    installment.setCreditedInterest(rp.getCreditedInterest().getAmount());
                    installment.updateObligationsMet(ctx.getCurrency(), transactionDate);
                }
            } else {
                if (rp.isReAgedEarlyRepaymentHolder() && installmentWithMovedPaidAmounts != null) {
                    iterator.add(installmentWithMovedPaidAmounts);
                    movedPaidAmountsInstallmentUsed.set(true);
                } else {
                    installmentCounter.getAndIncrement();
                    final LoanRepaymentScheduleInstallment newInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(
                            loanTransaction.getLoan(), installmentCounter.get(), rp.getFromDate(), rp.getDueDate(),
                            rp.getDuePrincipal().getAmount(), null, null, null);

                    if (rp.getDueInterest().isGreaterThanZero()) {
                        newInstallment.addToInterest(transactionDate, rp.getDueInterest());
                    }

                    newInstallment.setCreditedPrincipal(rp.getCreditedPrincipal().getAmount());
                    newInstallment.setCreditedInterest(rp.getCreditedInterest().getAmount());
                    newInstallment.updateObligationsMet(ctx.getCurrency(), transactionDate);
                    iterator.add(newInstallment);
                }
            }
        });

        if (installmentWithMovedPaidAmounts != null && !movedPaidAmountsInstallmentUsed.get()) {
            restoreLiftedMappings(liftedMappingOrigins);
        }

        moveInstallmentFeesOfDroppedInstallments(installmentFeesOfDroppedInstallments, installments,
                movedPaidAmountsInstallmentUsed.get() ? installmentWithMovedPaidAmounts : null, transactionDate, ctx.getCurrency());
        // Reprocessing an installment fee would charge it again on every installment: it was moved above instead
        for (LoanCharge loanCharge : liftedLoanCharges) {
            if (!loanCharge.isInstalmentFee()) {
                loanChargeRepaymentScheduleProcessing.reprocess(ctx.getCurrency(), loanTransaction.getLoan().getDisbursementDate(),
                        installments, loanCharge);
            }
        }

        reApplyInterestPauseOnReAgedInstallments(loanTransaction, ctx, reAgePeriodStartDate, installments);
    }

    /**
     * The installment charges of the installment fee loan charges that belong to the given installments, by loan
     * charge.
     */
    static Map<LoanCharge, List<LoanInstallmentCharge>> installmentChargesOf(final Collection<LoanCharge> loanCharges,
            final List<LoanRepaymentScheduleInstallment> installments) {
        final Set<LoanRepaymentScheduleInstallment> installmentSet = Collections.newSetFromMap(new IdentityHashMap<>());
        installmentSet.addAll(installments);
        final Map<LoanCharge, List<LoanInstallmentCharge>> installmentCharges = new LinkedHashMap<>();
        loanCharges.stream().filter(LoanCharge::isInstalmentFee).forEach(loanCharge -> {
            final List<LoanInstallmentCharge> chargesOfInstallments = loanCharge.getLoanInstallmentCharge().stream()
                    .filter(installmentCharge -> installmentSet.contains(installmentCharge.getInstallment())).toList();
            if (!chargesOfInstallments.isEmpty()) {
                installmentCharges.put(loanCharge, chargesOfInstallments);
            }
        });
        return installmentCharges;
    }

    /**
     * Moves the installment fees of the installments that a re-age dropped onto the installments that it made, so that
     * the schedule keeps each installment fee loan charge once:
     * <ul>
     * <li>what was paid or waived of them stays settled, on the installment that holds the amounts paid in advance, or
     * on the first re-aged installment when there is no such installment,</li>
     * <li>what is outstanding is spread equally over the re-aged installments.</li>
     * </ul>
     * The installment charges of the dropped installments leave their loan charge with them, and the loan charge gets
     * installment charges for the installments that took over the fee, which the repayments and waivers find by
     * installment number.
     */
    // Identity on purpose: the installment that holds the amounts paid in advance is told apart from the re-aged ones
    @SuppressWarnings("ReferenceEquality")
    void moveInstallmentFeesOfDroppedInstallments(final Map<LoanCharge, List<LoanInstallmentCharge>> installmentFeesOfDroppedInstallments,
            final List<LoanRepaymentScheduleInstallment> installments,
            final LoanRepaymentScheduleInstallment installmentWithMovedPaidAmounts, final LocalDate transactionDate,
            final MonetaryCurrency currency) {
        if (installmentFeesOfDroppedInstallments.isEmpty()) {
            return;
        }
        final List<LoanRepaymentScheduleInstallment> reAgedInstallments = installments.stream().filter(
                i -> i.isReAged() && i != installmentWithMovedPaidAmounts && !i.isDownPayment() && i.getDueDate().isAfter(transactionDate))
                .toList();
        final LoanRepaymentScheduleInstallment settledTarget = installmentWithMovedPaidAmounts != null ? installmentWithMovedPaidAmounts
                : reAgedInstallments.stream().findFirst().orElse(null);
        final List<LoanRepaymentScheduleInstallment> outstandingTargets = reAgedInstallments.isEmpty() && settledTarget != null
                ? List.of(settledTarget)
                : reAgedInstallments;

        installmentFeesOfDroppedInstallments.forEach((loanCharge, droppedInstallmentCharges) -> {
            Money paid = Money.zero(currency);
            Money waived = Money.zero(currency);
            Money paidThroughChargePayment = Money.zero(currency);
            Money outstanding = Money.zero(currency);
            for (final LoanInstallmentCharge installmentCharge : droppedInstallmentCharges) {
                paid = paid.plus(installmentCharge.getAmountPaid(currency));
                waived = waived.plus(installmentCharge.getAmountWaived(currency));
                paidThroughChargePayment = paidThroughChargePayment.plus(installmentCharge.getAmountThroughChargePayment(currency));
                outstanding = outstanding.plus(installmentCharge.getAmountOutstanding(currency));
                loanCharge.getLoanInstallmentCharge().remove(installmentCharge);
                installmentCharge.getInstallment().getInstallmentCharges().remove(installmentCharge);
            }

            final Money settled = paid.plus(waived);
            if (settled.isGreaterThanZero() && settledTarget != null) {
                final LoanInstallmentCharge settledCharge = addInstallmentCharge(loanCharge, settledTarget, settled, currency);
                settledCharge.setAmountWaived(waived.getAmount());
                settledCharge.setOutstandingAmount(paid.getAmount());
                settledCharge.updatePaidAmountBy(paid, paidThroughChargePayment);
                if (loanCharge.isPenaltyCharge()) {
                    settledTarget.addToPenaltyPaid(paid);
                    settledTarget.setPenaltyChargesWaived(MathUtil.add(settledTarget.getPenaltyChargesWaived(), waived.getAmount()));
                } else {
                    settledTarget.addToFeeChargesPaid(paid);
                    settledTarget.setFeeChargesWaived(MathUtil.add(settledTarget.getFeeChargesWaived(), waived.getAmount()));
                }
            }

            if (outstanding.isGreaterThanZero() && !outstandingTargets.isEmpty()) {
                final EqualAmortizationValues shares = emiCalculator.calculateEqualAmortizationValues(outstanding,
                        outstandingTargets.size(), null, currency);
                for (int index = 0; index < outstandingTargets.size(); index++) {
                    final Money share = shares.calculateValue(index);
                    if (share.isGreaterThanZero()) {
                        addInstallmentCharge(loanCharge, outstandingTargets.get(index), share, currency);
                    }
                }
            }
        });
        if (settledTarget != null) {
            settledTarget.updateObligationsMet(currency, transactionDate);
        }
        outstandingTargets.forEach(i -> i.updateObligationsMet(currency, transactionDate));
    }

    /**
     * Adds an installment charge of the loan charge to the installment, and charges its amount on the installment.
     */
    private static LoanInstallmentCharge addInstallmentCharge(final LoanCharge loanCharge,
            final LoanRepaymentScheduleInstallment installment, final Money amount, final MonetaryCurrency currency) {
        final LoanInstallmentCharge installmentCharge = new LoanInstallmentCharge(amount.getAmount(), loanCharge, installment);
        installment.getInstallmentCharges().add(installmentCharge);
        loanCharge.getLoanInstallmentCharge().add(installmentCharge);
        if (loanCharge.isPenaltyCharge()) {
            installment.addPenaltyCharges(amount);
        } else {
            installment.addToFeeCharges(amount);
        }
        return installmentCharge;
    }

    /**
     * Puts the mappings back onto the installment they were lifted from. Both sides of the association are mapped with
     * orphan removal, so a mapping that is left out of them is deleted when the changes are flushed.
     */
    private void restoreLiftedMappings(
            final Map<LoanTransactionToRepaymentScheduleMapping, LoanRepaymentScheduleInstallment> liftedMappingOrigins) {
        liftedMappingOrigins.forEach((mapping, originalInstallment) -> {
            mapping.setInstallment(originalInstallment);
            originalInstallment.getLoanTransactionToRepaymentScheduleMappings().add(mapping);
            mapping.getLoanTransaction().getLoanTransactionToRepaymentScheduleMappings().add(mapping);
        });
    }

    private void reApplyInterestPauseOnReAgedInstallments(final LoanTransaction loanTransaction, final ProgressiveTransactionCtx ctx,
            final LocalDate reAgePeriodStartDate, final List<LoanRepaymentScheduleInstallment> installments) {
        final List<LoanRepaymentScheduleInstallment> reAgedInstallments = installments.stream()
                .filter(LoanRepaymentScheduleInstallment::isReAged).toList();
        if (!reAgedInstallments.isEmpty()) {
            final LocalDate reAgeEndDate = reAgedInstallments.getLast().getDueDate();

            final List<LoanTermVariationsData> loanTermVariationsToReprocess = loanTransaction.getLoan().getActiveLoanTermVariations()
                    .stream().filter(ltv -> {
                        if (!ltv.getTermType().isInterestPauseVariation()) {
                            return false;
                        }

                        final LocalDate termFromFrom = ltv.getTermApplicableFrom();
                        final LocalDate termEndFrom = ltv.getDateValue();

                        if (termEndFrom == null) {
                            return !termFromFrom.isBefore(reAgePeriodStartDate) && termFromFrom.isBefore(reAgeEndDate);
                        }

                        return (!termFromFrom.isAfter(reAgePeriodStartDate) && !termEndFrom.isBefore(reAgePeriodStartDate))
                                || (termFromFrom.isAfter(reAgePeriodStartDate) && termFromFrom.isBefore(reAgeEndDate));
                    }).map(LoanTermVariations::toData).collect(Collectors.toCollection(ArrayList::new));

            for (LoanTermVariationsData termVariationsData : loanTermVariationsToReprocess) {
                processLoanTermVariation(termVariationsData, ctx);
            }
        }
    }

    /**
     * Creates a special installment to preserve paid amounts during the re-aging process.
     *
     * @param loanTransaction
     *            the re-aging transaction
     * @param installments
     *            list of existing loan repayment schedule installments
     * @param rp
     *            repayment period with moved paid amounts
     * @return new installment with moved paid amounts
     */
    private LoanRepaymentScheduleInstallment createInstallmentWithMovedPaidAmounts(final ProgressiveTransactionCtx ctx,
            final LoanTransaction loanTransaction, final List<LoanRepaymentScheduleInstallment> installments, final RepaymentPeriod rp,
            final Map<LoanTransactionToRepaymentScheduleMapping, LoanRepaymentScheduleInstallment> liftedMappingOrigins) {
        final MonetaryCurrency currency = loanTransaction.getLoan().loanCurrency();
        final LocalDate transactionDate = loanTransaction.getTransactionDate();
        final Optional<LoanRepaymentScheduleInstallment> firstReAgedInstallment = installments.stream()
                .filter(i -> (i.getInstallmentNumber() != null && !i.isDownPayment() && !i.getDueDate().isBefore(transactionDate)))
                .findFirst();

        int installmentNumberToInsertPaidInstallment = installments.getLast().getInstallmentNumber() + 1;
        if (firstReAgedInstallment.isPresent()) {
            installmentNumberToInsertPaidInstallment = firstReAgedInstallment.get().getInstallmentNumber();
        }

        final LoanRepaymentScheduleInstallment newInstallment = LoanRepaymentScheduleInstallment
                .newInstallmentWithMovedPaidAmountDuringReAging(loanTransaction.getLoan(), installmentNumberToInsertPaidInstallment,
                        rp.getFromDate(), rp.getDueDate(), rp.getDuePrincipal().getAmount(), rp.getDueInterest().getAmount());

        newInstallment.payPrincipalComponent(transactionDate, rp.getPaidPrincipal());
        newInstallment.payInterestComponent(transactionDate, rp.getPaidInterest());

        final BalancesWithPaidInAdvance paidInAdvanceBalances = liftEarlyRepaidBalances(installments, transactionDate, currency,
                ctx.getAlreadyProcessedTransactions());

        newInstallment.setTotalPaidInAdvance(paidInAdvanceBalances.getPaidInAdvance().getAmount());
        newInstallment.setTotalPaidLate(paidInAdvanceBalances.getPaidLate());
        paidInAdvanceBalances.loanTransactionToRepaymentScheduleMappings.forEach(m -> {
            liftedMappingOrigins.put(m, m.getInstallment());
            m.setInstallment(newInstallment);
            newInstallment.getLoanTransactionToRepaymentScheduleMappings().add(m);
            m.getLoanTransaction().getLoanTransactionToRepaymentScheduleMappings().add(m);
        });
        newInstallment.setCreditedPrincipal(rp.getCreditedPrincipal().getAmount());
        newInstallment.setCreditedInterest(rp.getCreditedInterest().getAmount());
        newInstallment.updateObligationsMet(currency, transactionDate);

        return newInstallment;
    }

    /**
     * Numbers the installments in order of their due dates and lets each installment start when the previous one ends.
     * A down payment falls due within a repayment period (on a later disbursement date), so it is left out of the
     * chaining: its dates are kept, and the installment after it starts when the installment before it ends.
     */
    private void reprocessInstallments(final List<LoanRepaymentScheduleInstallment> installments) {
        final AtomicInteger counter = new AtomicInteger(1);
        final AtomicReference<LocalDate> previousDueDate = new AtomicReference<>(null);
        installments.stream().sorted(LoanRepaymentScheduleInstallment::compareToByFromDueDate).forEachOrdered(i -> {
            i.updateInstallmentNumber(counter.getAndIncrement());
            if (i.isDownPayment()) {
                return;
            }
            final LocalDate prev = previousDueDate.get();
            if (prev != null && !i.getFromDate().isEqual(prev)) {
                i.updateFromDate(prev);
            }
            previousDueDate.set(i.getDueDate());
        });
        installments.sort(LoanRepaymentScheduleInstallment::compareToByFromDueDate);
    }

    @NotNull
    public static LoanPaymentAllocationRule getAllocationRule(LoanTransaction loanTransaction) {
        Loan loan = loanTransaction.getLoan();
        return loan.getPaymentAllocationRules().stream()
                .filter(e -> loanTransaction.getTypeOf() == e.getTransactionType().getLoanTransactionType()).findFirst()
                .orElse(getDefaultAllocationRule(loan));
    }

    @NotNull
    public static LoanPaymentAllocationRule getDefaultAllocationRule(Loan loan) {
        return loan.getPaymentAllocationRules().stream().filter(e -> e.getTransactionType().isDefault()).findFirst().orElseThrow();
    }

    private void updateRepaymentPeriodsAfterAccelerateMaturityDate(final ProgressiveTransactionCtx transactionCtx,
            final LocalDate transactionDate, final List<LoanTransaction> transactionsToBeReprocessed,
            final List<LoanRepaymentScheduleInstallment> installmentsToReset, final boolean currentInstallmentClosed) {
        transactionsToBeReprocessed.forEach(t -> t.getLoanTransactionToRepaymentScheduleMappings().clear());
        final List<RepaymentPeriod> repaymentPeriods = transactionCtx.getModel().repaymentPeriods();

        if (repaymentPeriods.isEmpty()) {
            return;
        }

        final List<RepaymentPeriod> periodsBeforeAccelerateMaturity = repaymentPeriods.stream()
                .filter(rp -> rp.getFromDate().isBefore(transactionDate)).toList();

        if (periodsBeforeAccelerateMaturity.isEmpty()) {
            return;
        }

        final RepaymentPeriod lastPeriod = periodsBeforeAccelerateMaturity.getLast();

        final List<RepaymentPeriod> periodsToRemove = repaymentPeriods.stream()
                .filter(rp -> DateUtils.isAfterInclusive(rp.getFromDate(), transactionDate)).toList();

        lastPeriod.setDueDate(transactionDate);
        lastPeriod.getInterestPeriods().removeIf(interestPeriod -> !interestPeriod.getFromDate().isBefore(transactionDate));

        final BigDecimal totalPrincipal = periodsToRemove.stream().map(rp -> rp.getDuePrincipal().getAmount()).reduce(ZERO,
                BigDecimal::add);

        final BigDecimal futureInterest = periodsToRemove.stream().filter(RepaymentPeriod::isReAged)
                .filter(rp -> !rp.getFixedInterest().isZero()).map(rp -> rp.getFixedInterest().getAmount()).reduce(ZERO, BigDecimal::add);

        if (currentInstallmentClosed) {
            // As on the installments, the amounts paid on the removed periods stay paid on the current one
            periodsToRemove.forEach(period -> {
                lastPeriod.addPaidPrincipalAmount(period.getPaidPrincipal());
                lastPeriod.addPaidInterestAmount(period.getPaidInterest());
            });
        }

        transactionCtx.getModel().removeRepaymentPeriodsAfter(lastPeriod);

        final BigDecimal newInterest = emiCalculator.getPeriodInterestTillDate(transactionCtx.getModel(), lastPeriod.getFromDate(),
                lastPeriod.getDueDate(), transactionDate, false, false).getAmount();

        if (futureInterest.compareTo(ZERO) > 0) {
            final MonetaryCurrency currency = transactionCtx.getCurrency();
            final MathContext mc = transactionCtx.getModel().mc();
            lastPeriod.setFixedInterest(lastPeriod.getFixedInterest().add(Money.of(currency, futureInterest, mc), mc));
        }

        lastPeriod.setEmi(lastPeriod.getDuePrincipal().add(totalPrincipal).add(newInterest).add(futureInterest));

        emiCalculator.calculateRateFactorForRepaymentPeriod(lastPeriod, transactionCtx.getModel());

        transactionCtx.getModel().disableEMIRecalculation();

        transactionCtx.getModel().repaymentPeriods().stream()
                .filter(repaymentPeriod -> repaymentPeriod.getFromDate().isBefore(transactionDate))
                .filter(repaymentPeriod -> installmentsToReset.stream()
                        .anyMatch(installment -> installment.getFromDate().equals(repaymentPeriod.getFromDate())))
                .forEach(RepaymentPeriod::resetDerivedComponents);

        for (LoanTransaction processTransaction : transactionsToBeReprocessed) {
            emiCalculator.addBalanceCorrection(transactionCtx.getModel(), processTransaction.getTransactionDate(),
                    processTransaction.getPrincipalPortion(transactionCtx.getCurrency()));
            if (processTransaction.getTypeOf().isInterestRefund()) {
                reprocessInterestRefundKeepingAmount(processTransaction, transactionCtx);
            } else {
                processSingleTransaction(processTransaction, transactionCtx);
            }
        }
    }

    // Accelerating the maturity does not change the interest up to the refund date, so the refund amount stays: it is
    // allocated without handleInterestRefund, which would recalculate it and add it to the refunded sum a second time.
    // As in processSingleTransaction, a refund already replaced in this replay (no id) is processed in place.
    private void reprocessInterestRefundKeepingAmount(final LoanTransaction interestRefund, final TransactionCtx ctx) {
        final boolean isNew = interestRefund.getId() == null;
        LoanTransaction processTransaction = interestRefund;
        if (!isNew) {
            processTransaction = LoanTransaction.copyTransactionProperties(interestRefund);
            ctx.getChangedTransactionDetail().addTransactionChange(new TransactionChangeData(interestRefund, processTransaction));
        }
        prepareForTransaction(processTransaction, ctx);
        handleRepayment(processTransaction, ctx);
        if (isNew) {
            checkRegisteredNewTransaction(interestRefund, ctx);
        } else {
            updateOrRegisterNewTransaction(interestRefund, processTransaction, ctx);
        }
    }

    private BigDecimal getInterestMovedToLaterPeriods(final ProgressiveLoanInterestScheduleModel model,
            final LoanRepaymentScheduleInstallment installment) {
        return model.findRepaymentPeriodByFromAndDueDate(installment.getFromDate(), installment.getDueDate())
                .map(repaymentPeriod -> model.getInterestMovedToLaterPeriods(repaymentPeriod).getAmount()).orElse(ZERO);
    }

    private BigDecimal getInterestTillChargeOffForPeriod(final Loan loan, final LocalDate chargeOffDate,
            final TransactionCtx transactionCtx) {
        BigDecimal interestTillChargeOff = ZERO;
        final MonetaryCurrency currency = loan.getCurrency();

        final List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments().stream()
                .filter(i -> !i.isAdditional()).toList();

        for (LoanRepaymentScheduleInstallment installment : installments) {
            final boolean isPastPeriod = !installment.getDueDate().isAfter(chargeOffDate);
            final boolean isInPeriod = !installment.getFromDate().isAfter(chargeOffDate) && installment.getDueDate().isAfter(chargeOffDate);

            BigDecimal interest = ZERO;

            if (isPastPeriod) {
                interest = installment.getInterestCharged(currency).minus(installment.getCreditedInterest()).getAmount();
            } else if (isInPeriod) {
                if (transactionCtx instanceof ProgressiveTransactionCtx progressiveTransactionCtx
                        && loan.isInterestBearingAndInterestRecalculationEnabled()) {
                    interest = emiCalculator.getPeriodInterestTillDate(progressiveTransactionCtx.getModel(), installment.getFromDate(),
                            installment.getDueDate(), chargeOffDate, true, false).getAmount();
                } else {
                    final BigDecimal totalInterest = installment.getInterestOutstanding(currency).getAmount();
                    if (LoanChargeOffBehaviour.ZERO_INTEREST.equals(loan.getLoanProductRelatedDetail().getChargeOffBehaviour())
                            || LoanChargeOffBehaviour.ACCELERATE_MATURITY
                                    .equals(loan.getLoanProductRelatedDetail().getChargeOffBehaviour())) {
                        interest = totalInterest;
                    } else {
                        final long totalDaysInPeriod = ChronoUnit.DAYS.between(installment.getFromDate(), installment.getDueDate());
                        final long daysTillChargeOff = ChronoUnit.DAYS.between(installment.getFromDate(), chargeOffDate);
                        final MathContext mc = MoneyHelper.getMathContext();

                        interest = Money.of(currency, totalInterest.divide(BigDecimal.valueOf(totalDaysInPeriod), mc)
                                .multiply(BigDecimal.valueOf(daysTillChargeOff), mc), mc).getAmount();
                    }
                }
            }
            interestTillChargeOff = interestTillChargeOff.add(interest);
        }

        return interestTillChargeOff;
    }

    private void createMissingAccrualTransactionDuringChargeOffIfNeeded(final BigDecimal newInterest,
            final LoanTransaction chargeOffTransaction, final LocalDate chargeOffDate, final TransactionCtx ctx) {
        final Loan loan = chargeOffTransaction.getLoan();
        final boolean accrualAllowed = configurationDomainService.isAllowCashAndNonCashAccrual()
                ? loan.isNoneOrCashOrUpfrontAccrualAccountingEnabledOnLoanProduct()
                        || loan.isPeriodicAccrualAccountingEnabledOnLoanProduct()
                : loan.isUpfrontAccrualAccountingEnabledOnLoanProduct() || loan.isPeriodicAccrualAccountingEnabledOnLoanProduct();
        if (!accrualAllowed) {
            return;
        }
        final List<LoanRepaymentScheduleInstallment> relevantInstallments = loan.getRepaymentScheduleInstallments().stream()
                .filter(i -> !i.getFromDate().isAfter(chargeOffDate)).toList();

        if (relevantInstallments.isEmpty()) {
            return;
        }

        // Accruals created earlier in the same reprocessing are not attached to the loan yet
        final List<LoanTransaction> accrualCandidates = Stream
                .concat(loan.getLoanTransactions().stream(),
                        ctx.getChangedTransactionDetail().getTransactionChanges().stream()
                                .filter(change -> change.getOldTransaction() == null).map(TransactionChangeData::getNewTransaction))
                .distinct().toList();

        final BigDecimal sumOfAccrualsTillChargeOff = accrualCandidates.stream()
                .filter(lt -> lt.isAccrual() && !lt.getTransactionDate().isAfter(chargeOffDate) && lt.isNotReversed())
                .map(lt -> Optional.ofNullable(lt.getInterestPortion()).orElse(ZERO)).reduce(ZERO, BigDecimal::add);

        final BigDecimal sumOfAccrualAdjustmentsTillChargeOff = accrualCandidates.stream()
                .filter(lt -> lt.isAccrualAdjustment() && !lt.getTransactionDate().isAfter(chargeOffDate) && lt.isNotReversed())
                .map(lt -> Optional.ofNullable(lt.getInterestPortion()).orElse(ZERO)).reduce(ZERO, BigDecimal::add);

        final BigDecimal missingAccrualAmount = newInterest.subtract(sumOfAccrualsTillChargeOff).add(sumOfAccrualAdjustmentsTillChargeOff);

        if (missingAccrualAmount.compareTo(ZERO) == 0) {
            return;
        }

        final LoanTransaction newAccrualTransaction;

        if (missingAccrualAmount.compareTo(ZERO) > 0) {
            newAccrualTransaction = accrueTransaction(loan, loan.getOffice(), chargeOffDate, missingAccrualAmount, missingAccrualAmount,
                    ZERO, ZERO, externalIdFactory.create());
        } else {
            newAccrualTransaction = accrualAdjustment(loan, loan.getOffice(), chargeOffDate, missingAccrualAmount.abs(),
                    missingAccrualAmount.abs(), ZERO, ZERO, externalIdFactory.create());
        }

        ctx.getChangedTransactionDetail().addNewTransactionChangeBeforeExistingOne(new TransactionChangeData(null, newAccrualTransaction),
                chargeOffTransaction);
    }

    @Getter
    @Setter
    private static class VerticalPaymentAllocationContext implements LoopContext {

        private final TransactionCtx ctx;
        private final LoanTransaction loanTransaction;
        private final FutureInstallmentAllocationRule futureInstallmentAllocationRule;
        private final List<LoanTransactionToRepaymentScheduleMapping> transactionMappings;
        private final Balances balances;
        private final int firstNormalInstallmentNumber;
        private LoanRepaymentScheduleInstallment installment;
        private Money transactionAmountUnprocessed;
        private Money allocatedAmount;
        private PaymentAllocationType paymentAllocationType;
        private Predicate<LoanRepaymentScheduleInstallment> inAdvanceInstallmentsFilteringRules;

        VerticalPaymentAllocationContext(TransactionCtx ctx, LoanTransaction loanTransaction,
                FutureInstallmentAllocationRule futureInstallmentAllocationRule,
                List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances) {
            this.ctx = ctx;
            this.loanTransaction = loanTransaction;
            this.futureInstallmentAllocationRule = futureInstallmentAllocationRule;
            this.transactionMappings = transactionMappings;
            this.balances = balances;
            firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                    .fetchFirstNormalInstallmentNumber(getCtx().getInstallments());
        }
    }

    @Getter
    @Setter
    private static class HorizontalPaymentAllocationContext implements LoopContext {

        private final TransactionCtx ctx;
        private final LoanTransaction loanTransaction;
        private final List<PaymentAllocationType> paymentAllocationTypes;
        private final FutureInstallmentAllocationRule futureInstallmentAllocationRule;
        private final List<LoanTransactionToRepaymentScheduleMapping> transactionMappings;
        private final Balances balances;
        private final int firstNormalInstallmentNumber;
        private LoanRepaymentScheduleInstallment installment;
        private Money transactionAmountUnprocessed;
        private Money allocatedAmount;
        private boolean exitCondition;
        private Predicate<LoanRepaymentScheduleInstallment> inAdvanceInstallmentsFilteringRules;

        HorizontalPaymentAllocationContext(TransactionCtx ctx, LoanTransaction loanTransaction,
                List<PaymentAllocationType> paymentAllocationTypes, FutureInstallmentAllocationRule futureInstallmentAllocationRule,
                List<LoanTransactionToRepaymentScheduleMapping> transactionMappings, Balances balances) {
            this.ctx = ctx;
            this.loanTransaction = loanTransaction;
            this.paymentAllocationTypes = paymentAllocationTypes;
            this.futureInstallmentAllocationRule = futureInstallmentAllocationRule;
            this.transactionMappings = transactionMappings;
            this.balances = balances;
            firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                    .fetchFirstNormalInstallmentNumber(getCtx().getInstallments());
        }
    }

    /**
     * Keeps an EMI recalculation from leaving an installment with less amount than what has already been paid on it,
     * which would show up as a negative outstanding amount on the loan. Called after a disbursement or a capitalized
     * income has recalculated the EMI amounts on the interest model, and before the installments are updated from the
     * model.
     * <p>
     * Only loans which do not report their payments to the interest model need this, therefore this is guarded by the
     * very same condition which decides whether the payments are reported to the model. The interest model of the other
     * loans knows the paid amounts on its own and corrects itself while the payments are processed.
     * <p>
     * Loan term variations recalculate the EMI amounts as well, but they are not aligned yet: each of them updates only
     * the installments which have not met their obligations, so none of them can leave a fully paid installment below
     * its paid amount. A partially paid installment still can be left below its paid amount by them.
     */
    private void alignModelWithPaidAmounts(final TransactionCtx ctx, final Loan loan, final ProgressiveLoanInterestScheduleModel model,
            final List<LoanRepaymentScheduleInstallment> installments, final LocalDate tillDate) {
        if (isInterestRecalculationSupported(ctx, loan)) {
            return;
        }
        emiCalculator.alignPeriodsWithPaidAmounts(model, EMICalculatorDataMapper.toRepaymentScheduleInstallmentDataList(installments),
                tillDate);
    }

    private boolean isInterestRecalculationSupported(TransactionCtx ctx, Loan loan) {
        if (ctx instanceof ProgressiveTransactionCtx progressiveTransactionCtx) {
            return loan.isInterestBearingAndInterestRecalculationEnabled() && !progressiveTransactionCtx.isChargedOff()
                    && !progressiveTransactionCtx.isWrittenOff() && !progressiveTransactionCtx.isContractTerminated();
        } else {
            return false;
        }
    }

    private BalancesWithPaidInAdvance liftEarlyRepaidBalances(List<LoanRepaymentScheduleInstallment> installments,
            LocalDate transactionDate, MonetaryCurrency currency, List<LoanTransaction> alreadyProcessedTransactions) {
        return installments.stream().filter(i -> !i.isDownPayment() && !i.isAdditional() && !i.getDueDate().isBefore(transactionDate))
                .map(installment -> {
                    alreadyProcessedTransactions.forEach(tr -> {
                        Set<LoanTransactionToRepaymentScheduleMapping> relatedMapping = tr.getLoanTransactionToRepaymentScheduleMappings()
                                .stream().filter(m -> m.getInstallment().equals(installment)).collect(Collectors.toSet());
                        installment.getLoanTransactionToRepaymentScheduleMappings().addAll(relatedMapping);
                    });
                    BalancesWithPaidInAdvance res = new BalancesWithPaidInAdvance(installment, currency);
                    installment.resetDerivedComponents();
                    installment.getLoanTransactionToRepaymentScheduleMappings()
                            .forEach(m -> m.getLoanTransaction().getLoanTransactionToRepaymentScheduleMappings().remove(m));
                    installment.getLoanTransactionToRepaymentScheduleMappings().clear();
                    return res;
                }).reduce(new BalancesWithPaidInAdvance(currency), BalancesWithPaidInAdvance::summarizerAccumulator);
    }

    private void handleReAgeEqualAmortizationEMICalculator(LoanTransaction loanTransaction, CommonReAgeSettings settings,
            ProgressiveTransactionCtx ctx) {
        ProgressiveLoanInterestScheduleModel model = ctx.getModel();
        MonetaryCurrency currency = ctx.getCurrency();
        List<LoanRepaymentScheduleInstallment> installments = ctx.getInstallments();
        LoanReAgeParameter loanReAgeParameter = loanTransaction.getLoanReAgeParameter();
        Integer numberOfReAgeInstallments = loanReAgeParameter.getNumberOfInstallments();
        LocalDate transactionDate = loanTransaction.getTransactionDate();

        OutstandingDetails outstandingDetails = emiCalculator.precalculateReAgeEqualAmortizationAmount(model, transactionDate,
                EMICalculatorDataMapper.toLoanReAgeParameterData(loanReAgeParameter));
        // must be taken before the outstanding balances are lifted from the installments
        OutstandingDetails amountsNotInModel = calculateOutstandingAmountsNotInModel(installments,
                outstandingDetails.getOutstandingPrincipal(), currency);
        liftAmountsNotInModelFromAdditionalInstallments(installments, transactionDate, amountsNotInModel, currency);

        OutstandingBalances outstandingBalances = liftOutstandingBalances(installments, transactionDate, currency,
                settings.isSkipDownPayments(), settings.isOnlyPayableInterest(), settings.isEqualInstallmentForInterest(),
                settings.isEqualInstallmentForFeesAndPenalties(), ctx);

        loanTransaction.updateComponentsAndTotal(
                outstandingDetails.getOutstandingPrincipal().plus(amountsNotInModel.getOutstandingPrincipal()),
                outstandingDetails.getOutstandingInterest().plus(amountsNotInModel.getOutstandingInterest()), outstandingBalances.fees,
                outstandingBalances.penalties);

        if (loanTransaction.getAmount().compareTo(ZERO) == 0) {
            loanTransaction.reverse();
        }

        // handle non EMI calculator portions

        EqualAmortizationValues calculatedFees = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.fees,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedPenalties = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.penalties,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedInterestAccrued = emiCalculator
                .calculateEqualAmortizationValues(outstandingBalances.interestAccrued, numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedFeeAccrued = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.feesAccrued,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedPenaltyAccrued = emiCalculator
                .calculateEqualAmortizationValues(outstandingBalances.penaltiesAccrued, numberOfReAgeInstallments, null, currency);

        List<ReAgedChargeEqualAmortizationValues> calculatedCharges = outstandingBalances.liftedLoanCharges().stream()
                .map(loanCharge -> new ReAgedChargeEqualAmortizationValues(loanCharge, emiCalculator.calculateEqualAmortizationValues(
                        getAmountOutstandingAtReAge(loanTransaction, loanCharge, currency), numberOfReAgeInstallments, null, currency)))
                .toList();

        // must be taken before the installments that the re-age drops are reset
        final WaivedCharges waivedOnDroppedInstallments = waivedChargesOfInstallmentsDueFrom(installments, transactionDate, currency);
        BalancesWithPaidInAdvance paidInAdvanceBalances = liftEarlyRepaidBalances(installments, transactionDate, currency,
                ctx.getAlreadyProcessedTransactions());

        emiCalculator.reAgeEqualAmortization(model, transactionDate, EMICalculatorDataMapper.toLoanReAgeParameterData(loanReAgeParameter),
                outstandingBalances.fees.add(outstandingBalances.penalties), calculatedFees.add(calculatedPenalties), amountsNotInModel);

        // an additional installment that falls within the re-aged schedule is dropped, unless something was paid,
        // waived or written off on it: its outstanding amounts were lifted above, so it holds only what settled it,
        // which must stay settled
        InstallmentProcessingHelper.removeInstallmentsIf(installments,
                i -> (i.getInstallmentNumber() != null && !i.isDownPayment() && !i.getDueDate().isBefore(transactionDate)
                        && !i.isAdditional())
                        || (i.isAdditional() && !i.getDueDate().isAfter(model.getMaturityDate()) && !hasSettledAmounts(i, currency)));

        installments.stream().filter(i -> i.isAdditional() && i.getDueDate().isAfter(model.getMaturityDate())).forEach(i -> {
            i.setFromDate(model.getMaturityDate());
            i.setInstallmentNumber(model.repaymentPeriods().size());
        });

        Set<LoanRepaymentScheduleInstallment> normalInstallmentsMarkedForRemoval = new HashSet<>(
                installments.stream().filter(i -> !i.isAdditional() && !i.isDownPayment()).toList());

        int reAgedInstallmentIndex = 0;
        LoanRepaymentScheduleInstallment firstCreatedInstallment = null;
        for (int index = 0; index < model.repaymentPeriods().size(); index++) {
            RepaymentPeriod rp = model.repaymentPeriods().get(index);
            if (rp.getDueDate().isBefore(transactionDate)) {
                // update existing
                Optional<LoanRepaymentScheduleInstallment> notReagedInstallment = findInstallmentOfRepaymentPeriod(installments,
                        rp.getFromDate(), rp.getDueDate());
                LoanRepaymentScheduleInstallment installment = notReagedInstallment.orElseThrow();
                installment.setInterestCharged(installment.getInterestPaid());
                installment.setPrincipal(installment.getPrincipalCompleted(currency).getAmount());
                installment.setInstallmentNumber(index + 1);
                installment.setCreditedPrincipal(rp.getCreditedPrincipal().getAmount());

                installment.updateObligationsMet(currency, transactionDate);
                normalInstallmentsMarkedForRemoval.remove(installment);
            } else {
                LoanRepaymentScheduleInstallment created = LoanRepaymentScheduleInstallment.newReAgedInstallment(loanTransaction.getLoan(),
                        index + 1, rp.getFromDate(), rp.getDueDate(), rp.getDuePrincipal().getAmount(), rp.getDueInterest().getAmount(),
                        ZERO, ZERO);

                if (rp.isReAgedEarlyRepaymentHolder()) {
                    created.setPrincipalCompleted(rp.getPaidPrincipal().getAmount());
                    created.setInterestPaid(rp.getPaidInterest().getAmount());

                    created.setFeeChargesCharged(paidInAdvanceBalances.getFee().getAmount());
                    created.setFeeChargesPaid(paidInAdvanceBalances.getFee().getAmount());
                    created.setPenaltyCharges(paidInAdvanceBalances.getPenalty().getAmount());
                    created.setPenaltyChargesPaid(paidInAdvanceBalances.getPenalty().getAmount());

                    created.setTotalPaidInAdvance(paidInAdvanceBalances.getPaidInAdvance().getAmount());

                    paidInAdvanceBalances.loanTransactionToRepaymentScheduleMappings.forEach(m -> {
                        m.setInstallment(created);
                        created.getLoanTransactionToRepaymentScheduleMappings().add(m);
                        m.getLoanTransaction().getLoanTransactionToRepaymentScheduleMappings().add(m);
                    });
                } else {
                    created.setFeeChargesCharged(calculatedFees.calculateValueBigDecimal(reAgedInstallmentIndex));
                    created.setPenaltyCharges(calculatedPenalties.calculateValueBigDecimal(reAgedInstallmentIndex));

                    created.setInterestAccrued(calculatedInterestAccrued.calculateValueBigDecimal(reAgedInstallmentIndex));
                    created.setFeeAccrued(calculatedFeeAccrued.calculateValueBigDecimal(reAgedInstallmentIndex));
                    created.setPenaltyAccrued(calculatedPenaltyAccrued.calculateValueBigDecimal(reAgedInstallmentIndex));

                    createChargeMappingsForInstallment(created, calculatedCharges, reAgedInstallmentIndex);
                    reAgedInstallmentIndex++;
                }
                created.setCreditedPrincipal(rp.getCreditedPrincipal().getAmount());
                created.setCreditedInterest(rp.getCreditedInterest().getAmount());
                keepWaivedCharges(created, firstCreatedInstallment == null ? waivedOnDroppedInstallments : WaivedCharges.none(currency));
                created.updateObligationsMet(currency, transactionDate);
                installments.add(created);
                if (firstCreatedInstallment == null) {
                    firstCreatedInstallment = created;
                }
            }
        }
        normalInstallmentsMarkedForRemoval.forEach(i -> InstallmentProcessingHelper.removeInstallment(installments, i));
        reprocessInstallments(installments);
        reApplyInstallmentFeeWaivers(loanTransaction, installments);

    }

    private void handleReAgeWithCommonStrategy(LoanTransaction loanTransaction, CommonReAgeSettings settings, TransactionCtx ctx) {
        MonetaryCurrency currency = ctx.getCurrency();
        Loan loan = loanTransaction.getLoan();
        List<LoanRepaymentScheduleInstallment> installments = ctx.getInstallments();
        LoanReAgeParameter loanReAgeParameter = loanTransaction.getLoanReAgeParameter();
        LocalDate transactionDate = loanTransaction.getTransactionDate();
        LocalDate originalMaturityDate = installments.stream()
                .filter(i -> !i.isDownPayment() && !i.isAdditional() && i.getDueDate() != null)
                .map(LoanRepaymentScheduleInstallment::getDueDate).max(LocalDate::compareTo).orElseThrow();

        Integer numberOfReAgeInstallments = loanReAgeParameter.getNumberOfInstallments();
        Integer installmentAmountInMultiplesOf = loanTransaction.getLoan().getLoanProductRelatedDetail()
                .getInstallmentAmountInMultiplesOf();

        OutstandingBalances outstandingBalances = liftOutstandingBalances(installments, transactionDate, currency,
                settings.isSkipDownPayments(), settings.isOnlyPayableInterest(), settings.isEqualInstallmentForInterest(),
                settings.isEqualInstallmentForFeesAndPenalties(), ctx);

        loanTransaction.updateComponentsAndTotal(outstandingBalances.principal, outstandingBalances.interest, outstandingBalances.fees,
                outstandingBalances.penalties);

        if (MathUtil.isZero(loanTransaction.getAmount())) {
            loanTransaction.reverse();
            return;
        }

        EqualAmortizationValues calculatedInterest = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.interest,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedFees = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.fees,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedPenalties = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.penalties,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedInterestAccrued = emiCalculator
                .calculateEqualAmortizationValues(outstandingBalances.interestAccrued, numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedFeeAccrued = emiCalculator.calculateEqualAmortizationValues(outstandingBalances.feesAccrued,
                numberOfReAgeInstallments, null, currency);
        EqualAmortizationValues calculatedPenaltyAccrued = emiCalculator
                .calculateEqualAmortizationValues(outstandingBalances.penaltiesAccrued, numberOfReAgeInstallments, null, currency);

        EqualAmortizationValues calculatedPrincipal = emiCalculator.calculateAdjustedEqualAmortizationValues(outstandingBalances.principal,
                outstandingBalances.principal.add(outstandingBalances.interest).add(outstandingBalances.fees)
                        .add(outstandingBalances.penalties),
                calculatedInterest.value().add(calculatedFees.value()).add(calculatedPenalties.value()), numberOfReAgeInstallments,
                installmentAmountInMultiplesOf, currency);

        List<ReAgedChargeEqualAmortizationValues> calculatedCharges = outstandingBalances.liftedLoanCharges().stream()
                .map(loanCharge -> new ReAgedChargeEqualAmortizationValues(loanCharge, emiCalculator.calculateEqualAmortizationValues(
                        getAmountOutstandingAtReAge(loanTransaction, loanCharge, currency), numberOfReAgeInstallments, null, currency)))
                .toList();

        LocalDate relativeStartDate = loanReAgeParameter.getStartDate().isBefore(transactionDate) ? loanReAgeParameter.getStartDate()
                : transactionDate;

        FirstReAgeInstallmentProps firstReAgeInstallmentProps = calculateFirstReAgeInstallmentProps(installments, relativeStartDate);

        BalancesWithPaidInAdvance balances = installments.stream()
                .filter(i -> !i.isDownPayment() && !i.isAdditional() && !i.getDueDate().isBefore(transactionDate)).map(installment -> {

                    BalancesWithPaidInAdvance res = new BalancesWithPaidInAdvance(installment, currency);
                    installment.setPrincipal(
                            installment.getPrincipal(currency).minus(installment.getPrincipalCompleted(currency)).getAmount());
                    installment.setPrincipalCompleted(null);
                    installment.setInterestCharged(
                            installment.getInterestCharged(currency).minus(installment.getInterestPaid(currency)).getAmount());
                    installment.setInterestPaid(null);
                    installment.setFeeChargesCharged(
                            installment.getFeeChargesCharged(currency).minus(installment.getFeeChargesPaid(currency)).getAmount());
                    installment.setFeeChargesPaid(null);
                    installment.setPenaltyCharges(
                            installment.getPenaltyChargesCharged(currency).minus(installment.getPenaltyChargesPaid(currency)).getAmount());
                    installment.setPenaltyChargesPaid(null);
                    installment.setTotalPaidInAdvance(null);
                    return res;
                }).reduce(new BalancesWithPaidInAdvance(currency), BalancesWithPaidInAdvance::summarizerAccumulator);

        if (!transactionDate.isAfter(originalMaturityDate)) {

            final int stubToMergeInstallmentNumber = firstReAgeInstallmentProps.reAgedInstallmentNumber() - 1;
            Optional<LoanRepaymentScheduleInstallment> stubToMergeOpt = installments.stream()
                    .filter(i -> stubToMergeInstallmentNumber == i.getInstallmentNumber()).findFirst();
            if (stubToMergeOpt.isPresent()) {
                LoanRepaymentScheduleInstallment stubToMerge = stubToMergeOpt.get();
                if (stubToMerge.isReAged() && stubToMerge.getTotalOutstanding(currency).isZero()
                        && stubToMerge.getTotalPaid(currency).isZero()) {
                    firstReAgeInstallmentProps = new FirstReAgeInstallmentProps(stubToMerge.getInstallmentNumber(),
                            stubToMerge.getFromDate());
                    InstallmentProcessingHelper.removeInstallment(installments, stubToMerge);
                }
            }

            final LoanRepaymentScheduleInstallment earlyRepaidInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(loan,
                    firstReAgeInstallmentProps.reAgedInstallmentNumber(), firstReAgeInstallmentProps.fromDate(), transactionDate,
                    balances.getPrincipal().getAmount(), balances.getInterest().getAmount(), balances.getFee().getAmount(),
                    balances.getPenalty().getAmount(), null, null, null);

            if (!settings.isEqualInstallmentForFeesAndPenalties) {
                // If charges should NOT reamortize by reage, we should manage to keep them related to the correct
                // installment.
                LoanRepaymentScheduleInstallment target = earlyRepaidInstallment;
                Set<LoanCharge> charges = ctx.getCharges();
                moveRelatedChargesToInstallment(charges, target, installments, currency);
            }

            earlyRepaidInstallment.setPrincipalCompleted(balances.getPrincipal().getAmount());
            earlyRepaidInstallment.setInterestPaid(balances.getInterest().getAmount());
            earlyRepaidInstallment.addToFeeChargesPaid(balances.getFee());
            earlyRepaidInstallment.addToPenaltyPaid(balances.getPenalty());

            earlyRepaidInstallment.setTotalPaidInAdvance(balances.getPaidInAdvance().getAmount());

            earlyRepaidInstallment.updateObligationsMet(currency, transactionDate);
            firstReAgeInstallmentProps = new FirstReAgeInstallmentProps(firstReAgeInstallmentProps.reAgedInstallmentNumber + 1,
                    transactionDate);

            InstallmentProcessingHelper.addOneToInstallmentNumberFromInstallment(installments,
                    earlyRepaidInstallment.getInstallmentNumber());
            installments.add(earlyRepaidInstallment);
        }

        // installment index which excludes earlyRepaidInstallment intallment index.
        Integer reAgedInstallmentIndex = 0;
        LoanRepaymentScheduleInstallment reAgedInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(loan,
                firstReAgeInstallmentProps.reAgedInstallmentNumber, firstReAgeInstallmentProps.fromDate, loanReAgeParameter.getStartDate(),
                calculatedPrincipal.value().getAmount(), calculatedInterest.value().getAmount(), calculatedFees.value().getAmount(),
                calculatedPenalties.value().getAmount(), calculatedInterestAccrued.value().getAmount(),
                calculatedFeeAccrued.value().getAmount(), calculatedPenaltyAccrued.value().getAmount());

        reAgedInstallment = insertOrReplaceRelatedInstallment(installments, reAgedInstallment, currency, transactionDate);
        final LoanRepaymentScheduleInstallment firstReAgedInstallment = reAgedInstallment;
        createChargeMappingsForInstallment(reAgedInstallment, calculatedCharges, reAgedInstallmentIndex);
        reAgedInstallmentIndex++;
        final MonthEndDueDateStrategy monthEndDueDateStrategy = LoanConfigurationDetailsMapper.monthEndDueDateStrategy(loan,
                loanMeetingCalendarService);
        for (int i = 1; i < numberOfReAgeInstallments; i++) {
            final LocalDate calculatedDueDate = scheduledDateGenerator.getRepaymentPeriodDate(loanReAgeParameter.getFrequencyType(),
                    loanReAgeParameter.getFrequencyNumber() * i, loanReAgeParameter.getStartDate(), monthEndDueDateStrategy);
            int nextReAgedInstallmentNumber = firstReAgeInstallmentProps.reAgedInstallmentNumber + i;

            reAgedInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(reAgedInstallment.getLoan(),
                    nextReAgedInstallmentNumber, reAgedInstallment.getDueDate(), calculatedDueDate,
                    calculatedPrincipal.calculateValueBigDecimal(reAgedInstallmentIndex),
                    calculatedInterest.calculateValueBigDecimal(reAgedInstallmentIndex),
                    calculatedFees.calculateValueBigDecimal(reAgedInstallmentIndex),
                    calculatedPenalties.calculateValueBigDecimal(reAgedInstallmentIndex),
                    calculatedInterestAccrued.calculateValueBigDecimal(reAgedInstallmentIndex),
                    calculatedFeeAccrued.calculateValueBigDecimal(reAgedInstallmentIndex),
                    calculatedPenaltyAccrued.calculateValueBigDecimal(reAgedInstallmentIndex));

            reAgedInstallment = insertOrReplaceRelatedInstallment(installments, reAgedInstallment, currency, transactionDate);
            createChargeMappingsForInstallment(reAgedInstallment, calculatedCharges, reAgedInstallmentIndex);
            reAgedInstallmentIndex++;
        }
        int lastReAgedInstallmentNumber = reAgedInstallment.getInstallmentNumber();
        List<LoanRepaymentScheduleInstallment> toRemove = installments.stream()
                .filter(i -> i != null && !i.isAdditional() && !i.isDownPayment() && i.getInstallmentNumber() != null
                        && i.getInstallmentNumber() > lastReAgedInstallmentNumber && i.getTotalPaid(currency).isZero())
                .toList();
        // the installments after the re-aged ones are removed, the fees and penalties waived on them are kept
        keepWaivedCharges(firstReAgedInstallment, waivedChargesOf(toRemove, currency));
        toRemove.forEach(i -> InstallmentProcessingHelper.removeInstallment(installments, i));
        reprocessInstallments(installments);
        reApplyInstallmentFeeWaivers(loanTransaction, installments);
    }

    // Identity on purpose: charges move only when the matching source is another installment instance than the target
    @SuppressWarnings("ReferenceEquality")
    private void moveRelatedChargesToInstallment(Set<LoanCharge> charges, LoanRepaymentScheduleInstallment target,
            List<LoanRepaymentScheduleInstallment> sources, MonetaryCurrency currency) {
        int firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper.fetchFirstNormalInstallmentNumber(sources);
        Set<LoanCharge> chargesOfNewInstallment = getLoanChargesOfInstallment(charges, sources, target, firstNormalInstallmentNumber);
        Integer targetInstallmentNumber = target.getInstallmentNumber();
        sources.stream().filter(source -> Objects.equals(source.getInstallmentNumber(), targetInstallmentNumber)).findFirst()
                .filter(source -> source != target).ifPresent(source -> {
                    // move fees
                    chargesOfNewInstallment.stream().filter(LoanCharge::isNotFullyPaid).filter(LoanCharge::isFeeCharge)
                            .forEach(loanCharge -> moveFeeCharge(loanCharge, source, target, currency));
                    // move penalties
                    chargesOfNewInstallment.stream().filter(LoanCharge::isNotFullyPaid).filter(LoanCharge::isPenaltyCharge)
                            .forEach(loanCharge -> movePenaltyCharge(loanCharge, source, target, currency));
                });
    }

    private void movePenaltyCharge(LoanCharge loanCharge, LoanRepaymentScheduleInstallment source, LoanRepaymentScheduleInstallment target,
            MonetaryCurrency currency) {
        source.setPenaltyCharges(MathUtil.subtract(source.getPenaltyCharges(), loanCharge.chargeAmount()));
        source.setPenaltyChargesPaid(MathUtil.subtract(source.getPenaltyChargesPaid(), loanCharge.getAmountPaid()));
        target.addPenaltyCharges(loanCharge.getAmount(currency));
        target.addToPenaltyPaid(loanCharge.getAmountPaid());
    }

    private void moveFeeCharge(LoanCharge loanCharge, LoanRepaymentScheduleInstallment source, LoanRepaymentScheduleInstallment target,
            MonetaryCurrency currency) {
        source.setFeeChargesCharged(MathUtil.subtract(source.getFeeChargesCharged(), loanCharge.chargeAmount()));
        source.setFeeChargesPaid(MathUtil.subtract(source.getFeeChargesPaid(), loanCharge.getAmountPaid()));
        target.addToFeeCharges(loanCharge.getAmount(currency));
        target.addToFeeChargesPaid(loanCharge.getAmountPaid());
    }

    private void createChargeMappingsForInstallment(final LoanRepaymentScheduleInstallment installment,
            List<ReAgedChargeEqualAmortizationValues> reAgedChargeEqualAmortizationValues, Integer index) {
        reAgedChargeEqualAmortizationValues.forEach(amortizationValue -> {
            final LoanInstallmentCharge installmentCharge = new LoanInstallmentCharge(
                    amortizationValue.equalAmortizationValues.calculateValueBigDecimal(index), amortizationValue.charge, installment);
            installment.getInstallmentCharges().add(installmentCharge);
            amortizationValue.charge.getLoanInstallmentCharge().add(installmentCharge);
        });
    }

    /**
     * The fees and penalties waived on the regular installments due on or after the date, which a re-age drops.
     */
    static WaivedCharges waivedChargesOfInstallmentsDueFrom(final List<LoanRepaymentScheduleInstallment> installments, final LocalDate date,
            final MonetaryCurrency currency) {
        return waivedChargesOf(installments.stream()
                .filter(i -> !i.isDownPayment() && !i.isAdditional() && i.getDueDate() != null && !i.getDueDate().isBefore(date)).toList(),
                currency);
    }

    /**
     * The fees and penalties waived on the installments.
     */
    static WaivedCharges waivedChargesOf(final List<LoanRepaymentScheduleInstallment> installments, final MonetaryCurrency currency) {
        return installments.stream().map(i -> new WaivedCharges(i.getFeeChargesWaived(currency), i.getPenaltyChargesWaived(currency)))
                .reduce(WaivedCharges.none(currency), WaivedCharges::plus);
    }

    /**
     * Keeps the fees and penalties waived on the installments that the re-age dropped on the first installment that the
     * re-age made: they stay charged and waived, as the paid amounts of the dropped installments stay charged and paid.
     */
    static void keepWaivedCharges(final LoanRepaymentScheduleInstallment installment, final WaivedCharges waivedCharges) {
        if (waivedCharges.fee().isGreaterThanZero()) {
            installment.setFeeChargesCharged(MathUtil.add(installment.getFeeChargesCharged(), waivedCharges.fee().getAmount()));
            installment.setFeeChargesWaived(MathUtil.add(installment.getFeeChargesWaived(), waivedCharges.fee().getAmount()));
        }
        if (waivedCharges.penalty().isGreaterThanZero()) {
            installment.setPenaltyCharges(MathUtil.add(installment.getPenaltyCharges(), waivedCharges.penalty().getAmount()));
            installment.setPenaltyChargesWaived(MathUtil.add(installment.getPenaltyChargesWaived(), waivedCharges.penalty().getAmount()));
        }
    }

    record WaivedCharges(Money fee, Money penalty) {

        static WaivedCharges none(final MonetaryCurrency currency) {
            return new WaivedCharges(Money.zero(currency), Money.zero(currency));
        }

        WaivedCharges plus(final WaivedCharges other) {
            return new WaivedCharges(fee.plus(other.fee), penalty.plus(other.penalty));
        }
    }

    /**
     * What was outstanding on the loan charge when the re-age was made. The installment fee waivers made after the
     * re-age, on its installments or on those of a later re-age, are not reprocessed, so the loan charge already holds
     * them when the re-age is replayed: they are added back, to be spread over the re-aged installments. The waivers
     * made on the installments of this re-age are waived on them again, see {@link #reApplyInstallmentFeeWaivers}, and
     * a later re-age takes over the others with the rest of the installment fee.
     */
    private static Money getAmountOutstandingAtReAge(final LoanTransaction reAge, final LoanCharge loanCharge,
            final MonetaryCurrency currency) {
        final BigDecimal waivedAfterReAge = installmentFeeWaiversOf(reAge, loanCharge, true).values().stream().reduce(ZERO,
                BigDecimal::add);
        return loanCharge.getAmountOutstanding(currency).plus(waivedAfterReAge);
    }

    /**
     * Waives the installment fees on the re-aged installments again, as the waivers made after the re-age waived them.
     * The re-age creates the installment charges of the re-aged installments anew each time it is replayed.
     * <p>
     * A waiver is waived again on the installment it was made on. What that installment cannot take is waived on the
     * other re-aged installments, so that the schedule keeps what the loan charge keeps waived. This happens when a
     * later re-age is undone: a waiver made on its installment, which took over the installment fee of several
     * installments of this re-age, now belongs to this re-age.
     */
    private static void reApplyInstallmentFeeWaivers(final LoanTransaction reAge,
            final List<LoanRepaymentScheduleInstallment> installments) {
        final Map<LoanCharge, List<LoanInstallmentCharge>> installmentChargesByLoanCharge = new LinkedHashMap<>();
        installments.stream().filter(LoanRepaymentScheduleInstallment::isReAged)
                .filter(installment -> !DateUtils.isBefore(installment.getDueDate(), reAge.getTransactionDate()))
                .sorted(Comparator.comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber))
                .forEach(installment -> installment.getInstallmentCharges().forEach(installmentCharge -> installmentChargesByLoanCharge
                        .computeIfAbsent(installmentCharge.getLoanCharge(), loanCharge -> new ArrayList<>()).add(installmentCharge)));
        installmentChargesByLoanCharge.forEach((loanCharge, installmentCharges) -> {
            BigDecimal notWaivedOnItsInstallment = ZERO;
            for (final Map.Entry<Integer, BigDecimal> waiver : installmentFeeWaiversOf(reAge, loanCharge, false).entrySet()) {
                final BigDecimal waived = installmentCharges.stream()
                        .filter(installmentCharge -> waiver.getKey().equals(installmentCharge.getInstallment().getInstallmentNumber()))
                        .findFirst().map(installmentCharge -> waiveAgain(installmentCharge, waiver.getValue(), reAge)).orElse(ZERO);
                notWaivedOnItsInstallment = notWaivedOnItsInstallment.add(waiver.getValue().subtract(waived));
            }
            for (final LoanInstallmentCharge installmentCharge : installmentCharges) {
                if (!MathUtil.isGreaterThanZero(notWaivedOnItsInstallment)) {
                    break;
                }
                notWaivedOnItsInstallment = notWaivedOnItsInstallment
                        .subtract(waiveAgain(installmentCharge, notWaivedOnItsInstallment, reAge));
            }
        });
    }

    /**
     * Waives the amount on the installment charge, no more than what is outstanding on it, and on its installment.
     *
     * @return the amount waived
     */
    private static BigDecimal waiveAgain(final LoanInstallmentCharge installmentCharge, final BigDecimal amount,
            final LoanTransaction reAge) {
        final BigDecimal waived = installmentCharge.waive(amount);
        if (MathUtil.isGreaterThanZero(waived)) {
            final LoanRepaymentScheduleInstallment installment = installmentCharge.getInstallment();
            installment.setFeeChargesWaived(MathUtil.add(installment.getFeeChargesWaived(), waived));
            installment.updateObligationsMet(installment.getLoan().getCurrency(), reAge.getTransactionDate());
        }
        return waived;
    }

    /**
     * The amounts of the installment fee waivers on the loan charge that were made after the re-age, by installment
     * number. Without the later re-ages, they are the waivers made on the installments of the re-age: those made after
     * the re-age and before the next one. A waiver made after a later re-age waived an installment of that re-age,
     * which may have the same number.
     */
    private static Map<Integer, BigDecimal> installmentFeeWaiversOf(final LoanTransaction reAge, final LoanCharge loanCharge,
            final boolean withLaterReAges) {
        final Map<Integer, BigDecimal> waivers = new HashMap<>();
        if (loanCharge == null || loanCharge.getId() == null || !loanCharge.isInstalmentFee()) {
            return waivers;
        }
        final List<LoanTransaction> savedReAges = reAge.getLoan().getLoanTransactions().stream()
                .filter(transaction -> transaction.isReAge() && transaction.isNotReversed() && transaction.getId() != null).toList();
        reAge.getLoan().getLoanTransactions().stream().filter(transaction -> transaction.isWaiveCharge() && transaction.isNotReversed()
                && (withLaterReAges ? isMadeAfter(transaction, reAge, savedReAges) : isMadeAfterReAge(transaction, reAge, savedReAges)))
                .flatMap(transaction -> transaction.getLoanChargesPaid().stream())
                .filter(paidBy -> paidBy.getInstallmentNumber() != null && paidBy.getLoanCharge() != null
                        && loanCharge.getId().equals(paidBy.getLoanCharge().getId()))
                .forEach(paidBy -> waivers.merge(paidBy.getInstallmentNumber(), paidBy.getAmount(), BigDecimal::add));
        return waivers;
    }

    /**
     * Whether the transaction was made after the re-age.
     */
    private static boolean isMadeAfter(final LoanTransaction transaction, final LoanTransaction reAge,
            final List<LoanTransaction> savedReAges) {
        return savedReAges.stream().filter(transaction::isMadeAfter).anyMatch(savedReAge -> standsFor(reAge, savedReAge));
    }

    /**
     * Whether the re-age is the last of the saved re-ages that the transaction was made after.
     */
    private static boolean isMadeAfterReAge(final LoanTransaction transaction, final LoanTransaction reAge,
            final List<LoanTransaction> savedReAges) {
        return savedReAges.stream().filter(transaction::isMadeAfter)
                .max(Comparator.comparing(LoanTransaction::getTransactionDate).thenComparing(LoanTransaction::getId))
                .filter(lastReAge -> standsFor(reAge, lastReAge)).isPresent();
    }

    /**
     * Whether the re-age is the saved re-age. A replayed re-age that replaces the saved one is not saved yet, so it
     * stands for the saved re-age on its date.
     */
    private static boolean standsFor(final LoanTransaction reAge, final LoanTransaction savedReAge) {
        return reAge.getId() != null ? reAge.getId().equals(savedReAge.getId())
                : DateUtils.compare(reAge.getTransactionDate(), savedReAge.getTransactionDate()) == 0;
    }

    private FirstReAgeInstallmentProps calculateFirstReAgeInstallmentProps(List<LoanRepaymentScheduleInstallment> installments,
            LocalDate startDate) {
        int reAgedInstallmentNumber;
        LocalDate fromDate;

        Optional<LoanRepaymentScheduleInstallment> lastNormalInstallmentOptional = installments.stream()
                .filter(i -> !i.isDownPayment() && i.getDueDate().isBefore(startDate))
                .max(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate));
        if (lastNormalInstallmentOptional.isEmpty()) {
            LoanRepaymentScheduleInstallment firstNormalInstallment = installments.stream().filter(i -> !i.isDownPayment())
                    .min(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate)).orElseThrow();
            reAgedInstallmentNumber = firstNormalInstallment.getInstallmentNumber();
            fromDate = firstNormalInstallment.getFromDate();
        } else {
            LoanRepaymentScheduleInstallment lastNormalInstallment = lastNormalInstallmentOptional.get();
            reAgedInstallmentNumber = lastNormalInstallment.getInstallmentNumber() + 1;
            fromDate = lastNormalInstallment.getDueDate();
        }
        return new FirstReAgeInstallmentProps(reAgedInstallmentNumber, fromDate);
    }

    private void handleReAgeWithInterestRecalculationEnabled(final LoanTransaction loanTransaction, final ProgressiveTransactionCtx ctx) {
        final MonetaryCurrency currency = ctx.getCurrency();
        final Loan loan = loanTransaction.getLoan();
        final MathContext mc = MoneyHelper.getMathContext();
        final List<LoanRepaymentScheduleInstallment> installments = ctx.getInstallments();
        final LocalDate reAgingStartDate = loanTransaction.getLoanReAgeParameter().getStartDate();

        final Money interestFromZeroedInstallments = emiCalculator.getOutstandingInterestTillDate(ctx.getModel(),
                loanTransaction.getTransactionDate());

        final BigDecimal interestRate = loan.getLoanRepaymentScheduleDetail().getAnnualNominalInterestRate();
        final Money modelOutstandingPrincipal = ctx.getModel().getTotalOutstandingPrincipal();
        final OutstandingDetails amountsNotInModel = calculateOutstandingAmountsNotInModel(installments, modelOutstandingPrincipal,
                currency);
        final Money totalOutstandingPrincipal = modelOutstandingPrincipal.plus(amountsNotInModel.getOutstandingPrincipal());
        // The re-aged EMI is sized for the principal of the model and adjusted to the principal not in the model once
        // that is credited on the re-age date, like the re-age does for the interest moved down from the closed
        // periods. Only a model without any principal left is sized for the principal not in it: re-aged periods with
        // an EMI of zero count as paid and the EMI would not be adjusted.
        final Money reAgedPrincipalForEmi = modelOutstandingPrincipal.isGreaterThanZero() ? modelOutstandingPrincipal
                : totalOutstandingPrincipal;

        final LoanApplicationTerms loanApplicationTerms = new LoanApplicationTerms.Builder().currency(currency.toData())
                .repaymentsStartingFromDate(reAgingStartDate).principal(reAgedPrincipalForEmi)
                .loanTermFrequency(loanTransaction.getLoanReAgeParameter().getNumberOfInstallments())
                .loanTermPeriodFrequencyType(loanTransaction.getLoanReAgeParameter().getFrequencyType())
                .numberOfRepayments(loanTransaction.getLoanReAgeParameter().getNumberOfInstallments())
                .repaymentEvery(loanTransaction.getLoanReAgeParameter().getFrequencyNumber())
                .repaymentPeriodFrequencyType(loanTransaction.getLoanReAgeParameter().getFrequencyType())
                .interestRatePerPeriod(interestRate)
                .interestRatePeriodFrequencyType(loan.getLoanRepaymentScheduleDetail().getRepaymentPeriodFrequencyType())
                .annualNominalInterestRate(interestRate).daysInMonthType(loan.getLoanProductRelatedDetail().fetchDaysInMonthType())
                .daysInYearType(loan.getLoanProductRelatedDetail().fetchDaysInYearType()).inArrearsTolerance(Money.zero(currency, mc))
                .isDownPaymentEnabled(false).downPaymentPercentage(ZERO).seedDate(reAgingStartDate)
                .interestRecognitionOnDisbursementDate(loan.getLoanProductRelatedDetail().isInterestRecognitionOnDisbursementDate())
                .daysInYearCustomStrategy(loan.getLoanProductRelatedDetail().getDaysInYearCustomStrategy())
                .interestMethod(loan.getLoanProductRelatedDetail().getInterestMethod())
                .allowPartialPeriodInterestCalculation(loan.getLoanProductRelatedDetail().isAllowPartialPeriodInterestCalculation())
                .monthEndDueDateStrategy(LoanConfigurationDetailsMapper.monthEndDueDateStrategy(loan, loanMeetingCalendarService)).mc(mc)
                .build();

        final LocalDate reAgePeriodStartDate = calculateFirstReAgedPeriodStartDate(loanTransaction);
        final LocalDate reAgeFirstDueDate = loanTransaction.getLoanReAgeParameter().getStartDate();
        // Update the existing model with re-aged periods
        emiCalculator.updateModelRepaymentPeriodsDuringReAge(ctx.getModel(), reAgePeriodStartDate, reAgeFirstDueDate,
                loanTransaction.getTransactionDate(), loanApplicationTerms, amountsNotInModel, mc);

        liftAmountsNotInModelFromAdditionalInstallments(installments, loanTransaction.getTransactionDate(), amountsNotInModel, currency);
        updateInstallmentsByModelForReAging(loanTransaction, ctx, reAgePeriodStartDate);

        loanTransaction.updateComponentsAndTotal(totalOutstandingPrincipal,
                interestFromZeroedInstallments.plus(amountsNotInModel.getOutstandingInterest()), Money.zero(currency),
                Money.zero(currency));
        reprocessInstallments(installments);
    }

    /**
     * A chargeback posted after maturity is booked only on the additional (N+1) installment, the interest schedule
     * model never sees it. Gives back the outstanding amounts of the additional installments that are missing from the
     * model, so the re-age can take them over instead of dropping them: the part of their outstanding principal that is
     * missing from the principal the model re-ages, and their outstanding interest, which the model never holds.
     */
    private OutstandingDetails calculateOutstandingAmountsNotInModel(final List<LoanRepaymentScheduleInstallment> installments,
            final Money modelOutstandingPrincipal, final MonetaryCurrency currency) {
        final List<LoanRepaymentScheduleInstallment> additionalInstallments = installments.stream()
                .filter(LoanRepaymentScheduleInstallment::isAdditional).toList();
        final Money additionalOutstandingInterest = additionalInstallments.stream().map(i -> i.getInterestOutstanding(currency))
                .reduce(Money.zero(currency), Money::plus);
        final Money additionalOutstandingPrincipal = additionalInstallments.stream().map(i -> i.getPrincipalOutstanding(currency))
                .reduce(Money.zero(currency), Money::plus);
        if (!additionalOutstandingPrincipal.isGreaterThanZero()) {
            return new OutstandingDetails(Money.zero(currency), MathUtil.negativeToZero(additionalOutstandingInterest));
        }
        final Money installmentsOutstandingPrincipal = installments.stream().filter(i -> !i.isDownPayment())
                .map(i -> i.getPrincipalOutstanding(currency)).reduce(Money.zero(currency), Money::plus);
        final Money missingFromModel = MathUtil.negativeToZero(installmentsOutstandingPrincipal.minus(modelOutstandingPrincipal));
        return new OutstandingDetails(MathUtil.min(additionalOutstandingPrincipal, missingFromModel, false),
                MathUtil.negativeToZero(additionalOutstandingInterest));
    }

    /**
     * Whether anything was paid, waived or written off on the installment. Such an installment cannot be dropped or
     * merged into another one without losing these amounts.
     */
    private static boolean hasSettledAmounts(final LoanRepaymentScheduleInstallment installment, final MonetaryCurrency currency) {
        return installment.getTotalPaid(currency) //
                .plus(installment.getInterestWaived(currency)) //
                .plus(installment.getFeeChargesWaived(currency)) //
                .plus(installment.getPenaltyChargesWaived(currency)) //
                .plus(installment.getPrincipalWrittenOff(currency)) //
                .plus(installment.getInterestWrittenOff(currency)) //
                .plus(installment.getFeeChargesWrittenOff(currency)) //
                .plus(installment.getPenaltyChargesWrittenOff(currency)) //
                .isGreaterThanZero();
    }

    /**
     * Takes the amounts that the re-aged periods took over off the additional installments, together with the credited
     * principal and interest that the chargeback or credit balance refund booked on them: the re-aged periods carry
     * them from now on. An additional installment that is left with nothing charged and nothing paid is removed.
     */
    private void liftAmountsNotInModelFromAdditionalInstallments(final List<LoanRepaymentScheduleInstallment> installments,
            final LocalDate transactionDate, final OutstandingDetails amountsNotInModel, final MonetaryCurrency currency) {
        Money principalToLift = amountsNotInModel.getOutstandingPrincipal();
        Money interestToLift = amountsNotInModel.getOutstandingInterest();
        if (!principalToLift.isGreaterThanZero() && !interestToLift.isGreaterThanZero()) {
            return;
        }
        for (LoanRepaymentScheduleInstallment installment : installments.stream().filter(LoanRepaymentScheduleInstallment::isAdditional)
                .toList()) {
            final Money liftedPrincipal = MathUtil.min(installment.getPrincipalOutstanding(currency), principalToLift, false);
            if (liftedPrincipal.isGreaterThanZero()) {
                installment.addToPrincipal(transactionDate, liftedPrincipal.negated());
                installment.setCreditedPrincipal(
                        MathUtil.negativeToZero(installment.getCreditedPrincipal(currency).minus(liftedPrincipal)).getAmount());
                principalToLift = principalToLift.minus(liftedPrincipal);
            }
            final Money liftedInterest = MathUtil.min(installment.getInterestOutstanding(currency), interestToLift, false);
            if (liftedInterest.isGreaterThanZero()) {
                installment.addToInterest(transactionDate, liftedInterest.negated());
                installment.setCreditedInterest(MathUtil.subtractToZero(installment.getCreditedInterest(), liftedInterest.getAmount()));
                interestToLift = interestToLift.minus(liftedInterest);
            }
            if (installment.getDue(currency).isZero() && installment.getTotalPaid(currency).isZero()) {
                InstallmentProcessingHelper.removeInstallment(installments, installment);
            }
        }
    }

    private static boolean hasInstallmentChargeOutstanding(final LoanRepaymentScheduleInstallment installment,
            final LoanCharge loanCharge) {
        return installment.getInstallmentCharges().stream()
                .anyMatch(installmentCharge -> loanCharge.equals(installmentCharge.getLoanCharge())
                        && MathUtil.isGreaterThanZero(installmentCharge.getAmountOutstanding()));
    }

    OutstandingBalances liftOutstandingBalances(List<LoanRepaymentScheduleInstallment> installments, LocalDate transactionDate,
            MonetaryCurrency currency, boolean skipDownPayments, boolean onlyPlayableInterest, boolean isEqualInstallmentForInterest,
            boolean isEqualInstallmentForFeesAndPenalties, TransactionCtx ctx) {

        AtomicReference<Money> outstandingPrincipalBalance = new AtomicReference<>(Money.zero(currency));
        AtomicReference<Money> outstandingInterestBalance = new AtomicReference<>(Money.zero(currency));
        AtomicReference<Money> outstandingFeesBalance = new AtomicReference<>(Money.zero(currency));
        AtomicReference<Money> outstandingPenaltiesBalance = new AtomicReference<>(Money.zero(currency));
        AtomicReference<Money> accruedInterestToMove = new AtomicReference<>(Money.zero(currency));
        AtomicReference<Money> accruedFeeToMove = new AtomicReference<>(Money.zero(currency));
        AtomicReference<Money> accruedPenaltyToMove = new AtomicReference<>(Money.zero(currency));
        // each loan charge once, however many installments it is lifted from: the re-age makes one installment charge
        // of each on every re-aged installment
        final Set<LoanCharge> liftedLoanCharges = new LinkedHashSet<>();

        installments.stream().filter(i -> !skipDownPayments || !i.isDownPayment()).forEach(i -> {
            Money principalOutstanding = i.getPrincipalOutstanding(currency);
            if (principalOutstanding.isGreaterThanZero()) {
                outstandingPrincipalBalance.set(outstandingPrincipalBalance.get().add(principalOutstanding));
                i.addToPrincipal(transactionDate, principalOutstanding.negated());
            }
            Money interestOutstanding = i.getInterestOutstanding(currency);
            if (isEqualInstallmentForInterest && interestOutstanding.isGreaterThanZero()) {
                outstandingInterestBalance.set(outstandingInterestBalance.get().add(interestOutstanding));
                i.addToInterest(transactionDate, interestOutstanding.negated());
                BigDecimal paid = MathUtil.nullToZero(i.getInterestPaid());
                BigDecimal accrued = MathUtil.nullToZero(i.getInterestAccrued());
                if (paid.compareTo(accrued) < 0) {
                    accruedInterestToMove.set(Money.of(currency, accrued.subtract(paid)));
                    i.setInterestAccrued(paid);
                }
            }

            if (isEqualInstallmentForFeesAndPenalties) {
                // the installment fee waivers made after the re-age are not reprocessed: when they waived all that is
                // outstanding of the loan charge, it is still outstanding on the installments, see
                // getAmountOutstandingAtReAge
                getLoanChargesOfInstallment(ctx, i, 1)//
                        .stream()//
                        .filter(c -> MathUtil.isGreaterThanZero(c.getAmountOutstanding()) || hasInstallmentChargeOutstanding(i, c))//
                        .forEach(liftedLoanCharges::add);
                Money feesOutstanding = i.getFeeChargesOutstanding(currency);
                Money penaltiesOutstanding = i.getPenaltyChargesOutstanding(currency);

                outstandingFeesBalance.set(outstandingFeesBalance.get().add(feesOutstanding));
                outstandingPenaltiesBalance.set(outstandingPenaltiesBalance.get().add(penaltiesOutstanding));

                i.setFeeChargesCharged(MathUtil.add(i.getFeeChargesPaid(), i.getFeeChargesWaived(), i.getFeeChargesWrittenOff()));
                i.setPenaltyCharges(MathUtil.add(i.getPenaltyChargesPaid(), i.getPenaltyChargesWaived(), i.getPenaltyChargesWrittenOff()));
            }
            if (isEqualInstallmentForFeesAndPenalties) {
                BigDecimal paid = MathUtil.nullToZero(i.getFeeChargesPaid());
                BigDecimal accrued = MathUtil.nullToZero(i.getFeeAccrued());
                if (paid.compareTo(accrued) < 0) {
                    accruedFeeToMove.set(Money.of(currency, accrued.subtract(paid)));
                    i.setFeeAccrued(paid);
                }
            }
            if (isEqualInstallmentForFeesAndPenalties) {
                BigDecimal paid = MathUtil.nullToZero(i.getPenaltyChargesPaid());
                BigDecimal accrued = MathUtil.nullToZero(i.getPenaltyAccrued());
                if (paid.compareTo(accrued) < 0) {
                    accruedPenaltyToMove.set(Money.of(currency, accrued.subtract(paid)));
                    i.setPenaltyAccrued(paid);
                }
            }
            i.updateObligationsMet(currency, transactionDate);
        });
        if (isEqualInstallmentForInterest && onlyPlayableInterest) {
            if (ctx instanceof ProgressiveTransactionCtx progressiveCtx) {
                ProgressiveLoanInterestScheduleModel model = progressiveCtx.getModel();
                outstandingInterestBalance
                        .set(emiCalculator.getOutstandingAmountsTillDate(model, transactionDate).getOutstandingInterest());
            } else {
                throw new IllegalStateException("TODO Fix me: Only progressive transaction context is supported");
            }
        }
        return new OutstandingBalances(outstandingPrincipalBalance.get(), outstandingInterestBalance.get(), accruedInterestToMove.get(),
                outstandingFeesBalance.get(), accruedFeeToMove.get(), outstandingPenaltiesBalance.get(), accruedPenaltyToMove.get(),
                List.copyOf(liftedLoanCharges));
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    private static final class CommonReAgeSettings {

        boolean onlyPayableInterest = false;
        boolean skipDownPayments = false;
        boolean isEqualInstallmentForInterest = false;
        boolean isEqualInstallmentForFeesAndPenalties = false;
    }

    private record ReAgedChargeEqualAmortizationValues(LoanCharge charge, EqualAmortizationValues equalAmortizationValues) {
    }

    private record FirstReAgeInstallmentProps(int reAgedInstallmentNumber, LocalDate fromDate) {
    }

    private record OutstandingBalances(Money principal, Money interest, Money interestAccrued, Money fees, Money feesAccrued,
            Money penalties, Money penaltiesAccrued, List<LoanCharge> liftedLoanCharges) {
    }

    private static LocalDate calculateFirstReAgedPeriodStartDate(final LoanTransaction loanTransaction) {
        final LoanReAgeParameter loanReAgeParameter = loanTransaction.getLoanReAgeParameter();
        final LocalDate reAgingStartDate = loanReAgeParameter.getStartDate();

        if (reAgingStartDate.isEqual(loanTransaction.getLoan().getDisbursementDate())) {
            return reAgingStartDate;
        }

        return switch (loanReAgeParameter.getFrequencyType()) {
            case DAYS -> reAgingStartDate.minusDays(loanReAgeParameter.getFrequencyNumber());
            case WEEKS -> reAgingStartDate.minusWeeks(loanReAgeParameter.getFrequencyNumber());
            case MONTHS -> reAgingStartDate.minusMonths(loanReAgeParameter.getFrequencyNumber());
            case YEARS -> reAgingStartDate.minusYears(loanReAgeParameter.getFrequencyNumber());
            case SEMI_MONTHLY -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: SEMI_MONTHLY");
            case WHOLE_TERM -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: WHOLE_TERM");
            case INVALID -> throw new IllegalStateException("Unexpected RecalculationFrequencyType: INVALID");
        };
    }
}
