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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyAction;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyFrequencyType;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRule;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRuleRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanDelinquencyRangeScheduleData;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDelinquencyAction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDelinquencyPauseUtils;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDelinquencyRangeSchedule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPausePeriodUtils;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodBounds;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanDelinquencyRangeScheduleMapper;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanDelinquencyActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanDelinquencyRangeScheduleRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanDelinquencyRangeScheduleTagHistoryRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanDelinquencyStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Slf4j
@Service
public class WorkingCapitalLoanDelinquencyRangeScheduleServiceImpl implements WorkingCapitalLoanDelinquencyRangeScheduleService {

    private final WorkingCapitalLoanDelinquencyRangeScheduleRepository loanDelinquencyRangeScheduleRepository;
    private final WorkingCapitalLoanDelinquencyRangeScheduleTagHistoryRepository delinquencyRangeScheduleTagHistoryRepository;
    private final WorkingCapitalLoanDelinquencyActionRepository loanDelinquencyActionRepository;
    private final WorkingCapitalLoanDelinquencyRangeScheduleMapper capitalLoanDelinquencyRangeScheduleMapper;
    private final DelinquencyMinimumPaymentPeriodAndRuleRepository minimumPaymentPeriodAndRuleRepository;
    private final WorkingCapitalLoanDelinquencyClassificationService delinquencyClassificationService;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanChargebackAfterMaturityResolver chargebackAfterMaturityResolver;

    @Override
    public boolean generateInitialPeriod(WorkingCapitalLoan loan) {
        final DelinquencyMinimumPaymentPeriodAndRule rule = getMinimumPaymentRule(loan);
        if (rule == null || isDelinquencyDisabled(loan)) {
            return false;
        }

        final LocalDate fromDate = resolveScheduleAnchorDate(loan);
        if (fromDate == null) {
            log.warn("No anchor date found for WC loan {}, skipping initial period generation", loan.getId());
            return false;
        }

        final EffectiveDelinquencyRescheduleParams params = resolveEffectiveRescheduleParams(loan.getId(), rule);
        final LocalDate toDate = WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils.calculateNaturalToDate(fromDate, 1,
                params.frequency(), params.frequencyType(), getDelinquencyGraceDays(loan));

        final WorkingCapitalLoanDelinquencyRangeSchedule period = buildPeriod(loan, 1, fromDate, toDate,
                calculateExpectedAmount(loan, params));

        loanDelinquencyRangeScheduleRepository.saveAndFlush(period);
        log.debug("Generated initial delinquency range schedule period for WC loan {}", loan.getId());
        return true;
    }

    @Override
    public boolean hasSchedule(Long loanId) {
        return loanDelinquencyRangeScheduleRepository.findTopByLoanIdOrderByPeriodNumberDesc(loanId).isPresent();
    }

    @Override
    public void deleteScheduleAndActions(final Long loanId) {
        // Tag history references the periods, so it has to go first.
        delinquencyRangeScheduleTagHistoryRepository.deleteByLoanId(loanId);
        loanDelinquencyRangeScheduleRepository.deleteByLoanId(loanId);
        loanDelinquencyActionRepository.deleteByWorkingCapitalLoanId(loanId);
        log.debug("Deleted delinquency range schedule and actions for WC loan {}", loanId);
    }

    @Override
    public List<WorkingCapitalLoanDelinquencyRangeSchedule> generateNextPeriodIfNeeded(WorkingCapitalLoan loan, LocalDate businessDate) {
        List<WorkingCapitalLoanDelinquencyRangeSchedule> result = new ArrayList<>();
        final DelinquencyMinimumPaymentPeriodAndRule rule = getMinimumPaymentRule(loan);
        if (rule == null) {
            return result;
        }

        final Optional<WorkingCapitalLoanDelinquencyRangeSchedule> latestPeriodOpt = loanDelinquencyRangeScheduleRepository
                .findTopByLoanIdOrderByPeriodNumberDesc(loan.getId());
        if (latestPeriodOpt.isEmpty() || latestPeriodOpt.get().getToDate().isAfter(businessDate) || isDelinquencyDisabled(loan)) {
            return result;
        }

        final EffectiveDelinquencyRescheduleParams params = resolveEffectiveRescheduleParams(loan.getId(), rule);
        final BigDecimal expectedAmount = calculateExpectedAmount(loan, params);

        WorkingCapitalLoanDelinquencyRangeSchedule latestPeriod = latestPeriodOpt.get();
        while (!latestPeriod.getToDate().isAfter(businessDate)) {
            final LocalDate newFromDate = latestPeriod.getToDate().plusDays(1);
            final LocalDate newToDate = WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils.calculateToDate(newFromDate,
                    params.frequency(), params.frequencyType());
            final WorkingCapitalLoanDelinquencyRangeSchedule nextPeriod = buildPeriod(loan, latestPeriod.getPeriodNumber() + 1, newFromDate,
                    newToDate, expectedAmount);
            applyRecordedPauses(nextPeriod, loan);

            latestPeriod = loanDelinquencyRangeScheduleRepository.saveAndFlush(nextPeriod);
            result.add(latestPeriod);
            log.debug("Generated next delinquency range schedule period {} for WC loan {}", nextPeriod.getPeriodNumber(), loan.getId());
        }
        return result;
    }

    @Override
    public WorkingCapitalLoanDelinquencyClassificationMode applyRepaymentToPeriods(WorkingCapitalLoan loan, LocalDate transactionDate,
            BigDecimal amount) {
        if (isDelinquencyDisabled(loan)) {
            log.debug("Skipping delinquency range schedule repayment for WC loan {} - delinquency is disabled", loan.getId());
            return WorkingCapitalLoanDelinquencyClassificationMode.NONE;
        }
        allocateRepayment(loan, transactionDate, amount);
        applyRemainingBalanceCap(loan);
        // The in-place path classifies only when instant delinquency calculation is on; the COB catches up otherwise.
        return WorkingCapitalLoanDelinquencyClassificationMode.INSTANT;
    }

    @Override
    public WorkingCapitalLoanDelinquencyClassificationMode reprocessSchedulePeriods(final WorkingCapitalLoan loan) {
        return reprocessSchedulePeriods(loan, true);
    }

    @Override
    public WorkingCapitalLoanDelinquencyClassificationMode reprocessSchedulePeriodsAfterChargeback(final WorkingCapitalLoan loan) {
        return reprocessSchedulePeriods(loan, false);
    }

    private WorkingCapitalLoanDelinquencyClassificationMode reprocessSchedulePeriods(final WorkingCapitalLoan loan,
            final boolean generateWhenNothingIsOwed) {
        if (isDelinquencyDisabled(loan)) {
            log.debug("Skipping delinquency range schedule reprocessing for WC loan {} - delinquency is disabled", loan.getId());
            return WorkingCapitalLoanDelinquencyClassificationMode.NONE;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final boolean periodsRemoved = removePeriodsOfObsoleteChargebacks(loan);
        // The undo of a chargeback can pay the loan off again. Then the schedule stops where it stopped before.
        if ((generateWhenNothingIsOwed && !periodsRemoved) || hasOutstandingBalance(loan)) {
            generateNextPeriodIfNeeded(loan, businessDate);
        }
        List<WorkingCapitalLoanDelinquencyRangeSchedule> delinquencyRangePeriods = resetAllPeriodsForReprocessing(loan);

        final List<TransactionDateAndAmountHolder> repayments = transactionRepository.fetchTransactionDateAndAmount(loan.getId(),
                LoanTransactionType.getRepaymentLikeTransactionTypes());
        if (!repayments.isEmpty()) {
            replayRepayments(loan, delinquencyRangePeriods, repayments);
        }

        // One cap pass suffices after the last chargeback: the cascade pays oldest-first, so only the trailing
        // period(s) can still exceed the balance once the whole replay is done.
        applyRemainingBalanceCap(loan);
        evaluateUnevaluatedExpiredPeriods(loan, businessDate);
        // The rebuild may have changed any period, so the classification it owes is unconditional.
        return WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS;
    }

    @Override
    public void startPeriodsAtChargebacksAfterMaturity(final WorkingCapitalLoan loan, final LocalDate since) {
        final DelinquencyMinimumPaymentPeriodAndRule rule = getMinimumPaymentRule(loan);
        if (rule == null || isDelinquencyDisabled(loan)) {
            return;
        }
        chargebackAfterMaturityResolver.resolve(loan).stream() //
                .filter(chargeback -> !DateUtils.isBefore(chargeback.chargebackDate(), since)) //
                .forEach(chargeback -> startPeriodAtChargeback(loan, rule, chargeback));
    }

    /**
     * Starts a new period on the date of a chargeback after the maturity date. The period that contains the date stops
     * on the day before. When no period contains it, the days without a period stay without one, because the customer
     * owed nothing on them. The new period uses the latest reschedule, as each generated period does.
     */
    private void startPeriodAtChargeback(final WorkingCapitalLoan loan, final DelinquencyMinimumPaymentPeriodAndRule rule,
            final ChargebackAfterMaturity chargeback) {
        final LocalDate chargebackDate = chargeback.chargebackDate();
        // The periods must reach the payoff before the new period starts. The day before: a period that ends on the
        // payoff date already contains it.
        generateNextPeriodIfNeeded(loan, chargeback.maturityDate().minusDays(1));
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final Optional<WorkingCapitalLoanDelinquencyRangeSchedule> previousPeriodOpt = periods.stream()
                .filter(period -> DateUtils.isBefore(period.getFromDate(), chargebackDate)).reduce((first, second) -> second);
        if (previousPeriodOpt.isEmpty() || periods.stream().anyMatch(period -> chargebackDate.equals(period.getFromDate()))) {
            return;
        }
        final WorkingCapitalLoanDelinquencyRangeSchedule previousPeriod = previousPeriodOpt.get();
        deletePeriodsWithTags(periods.stream().filter(period -> period.getPeriodNumber() > previousPeriod.getPeriodNumber()).toList());
        final LocalDate previousToDate = previousPeriod.getToDate();
        if (!DateUtils.isBefore(previousToDate, chargebackDate)) {
            previousPeriod.setToDate(chargebackDate.minusDays(1));
            loanDelinquencyRangeScheduleRepository.saveAndFlush(previousPeriod);
        }

        final EffectiveDelinquencyRescheduleParams params = resolveEffectiveRescheduleParams(loan.getId(), rule);
        final LocalDate toDate = extendToDateFrom(loan, chargebackDate, WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils
                .calculateToDate(chargebackDate, params.frequency(), params.frequencyType()));
        final WorkingCapitalLoanDelinquencyRangeSchedule newPeriod = buildPeriod(loan, previousPeriod.getPeriodNumber() + 1, chargebackDate,
                toDate, calculateExpectedAmount(loan, params));
        newPeriod.setPreviousToDateBeforeChargeback(previousToDate);
        loanDelinquencyRangeScheduleRepository.saveAndFlush(newPeriod);
        log.debug("Started delinquency range schedule period {} for WC loan {} on the chargeback date {}", newPeriod.getPeriodNumber(),
                loan.getId(), chargebackDate);
    }

    /** The end date of a period whose start date does not move: a pause counts only from the start date on. */
    private LocalDate extendToDateFrom(final WorkingCapitalLoan loan, final LocalDate fromDate, final LocalDate toDate) {
        return WorkingCapitalLoanPausePeriodUtils.applyPauses(fromDate, toDate,
                WorkingCapitalLoanDelinquencyPauseUtils.toEffectivePauses(findAllActions(loan.getId())), List.of(fromDate)).toDate();
    }

    /**
     * Removes the periods that a chargeback after the maturity date started, when it is not such a chargeback any more.
     * This occurs after the undo of the chargeback, or after a change of the transactions before it. The previous
     * period gets its end date back. The chargebacks that are still after the maturity date start their periods again.
     *
     * @return whether periods were removed
     */
    private boolean removePeriodsOfObsoleteChargebacks(final WorkingCapitalLoan loan) {
        if (!loanDelinquencyRangeScheduleRepository.existsByLoanIdAndPreviousToDateBeforeChargebackIsNotNull(loan.getId())) {
            return false;
        }
        final List<LocalDate> chargebackDates = chargebackAfterMaturityResolver.resolve(loan).stream()
                .map(ChargebackAfterMaturity::chargebackDate).toList();
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final Optional<WorkingCapitalLoanDelinquencyRangeSchedule> obsoletePeriodOpt = periods.stream()
                .filter(period -> period.isStartedByChargeback() && !chargebackDates.contains(period.getFromDate())).findFirst();
        if (obsoletePeriodOpt.isEmpty()) {
            return false;
        }
        final WorkingCapitalLoanDelinquencyRangeSchedule obsoletePeriod = obsoletePeriodOpt.get();
        final LocalDate obsoleteFromDate = obsoletePeriod.getFromDate();
        final WorkingCapitalLoanDelinquencyRangeSchedule previousPeriod = periods.get(periods.indexOf(obsoletePeriod) - 1);
        previousPeriod.setToDate(obsoletePeriod.getPreviousToDateBeforeChargeback());
        deletePeriodsWithTags(periods.subList(periods.indexOf(obsoletePeriod), periods.size()));
        loanDelinquencyRangeScheduleRepository.saveAndFlush(previousPeriod);
        startPeriodsAtChargebacksAfterMaturity(loan, obsoleteFromDate);
        log.debug("Removed the delinquency range schedule periods from {} on for WC loan {}: no chargeback after maturity on that date",
                obsoleteFromDate, loan.getId());
        return true;
    }

    /** The tag history references the periods, so it has to go first. The new periods use the period numbers again. */
    private void deletePeriodsWithTags(final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods) {
        if (periods.isEmpty()) {
            return;
        }
        delinquencyRangeScheduleTagHistoryRepository.deleteAll(delinquencyRangeScheduleTagHistoryRepository.findByRangeScheduleIn(periods));
        delinquencyRangeScheduleTagHistoryRepository.flush();
        loanDelinquencyRangeScheduleRepository.deleteAll(periods);
        loanDelinquencyRangeScheduleRepository.flush();
    }

    private static boolean hasOutstandingBalance(final WorkingCapitalLoan loan) {
        return loan.getBalance() != null && MathUtil.isGreaterThanZero(loan.getBalance().getTotalOutstanding());
    }

    @Override
    public WorkingCapitalLoanDelinquencyClassificationMode reprocessSchedulePeriodsIfAnyEnded(final WorkingCapitalLoan loan) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        // Only the latest period needs checking: the earlier ones end before it does.
        final boolean anyPeriodEnded = loanDelinquencyRangeScheduleRepository.findTopByLoanIdOrderByPeriodNumberDesc(loan.getId())
                .map(latestPeriod -> latestPeriod.getToDate().isBefore(businessDate)).orElse(false);
        return anyPeriodEnded ? reprocessSchedulePeriods(loan) : WorkingCapitalLoanDelinquencyClassificationMode.NONE;
    }

    /**
     * Allocates the repayments again, period by period. A chargeback increases the principal, so the final cap is too
     * high for the periods that ended before it. Thus, the replay stops at each chargeback date and applies the cap of
     * that time. Without this cap, a later repayment pays more into an ended period than the customer owed for it. The
     * repayments on the chargeback date count as later repayments.
     */
    private void replayRepayments(final WorkingCapitalLoan loan, final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods,
            final List<TransactionDateAndAmountHolder> repayments) {
        final List<TransactionDateAndAmountHolder> chargebacks = chargebacksInBalance(loan);
        final List<LocalDate> chargebackDates = chargebacks.stream().map(TransactionDateAndAmountHolder::transactionDate).distinct()
                .sorted().toList();
        for (final WorkingCapitalLoanDelinquencyRangeSchedule period : periods) {
            LocalDate fromDate = period.getFromDate();
            for (final LocalDate chargebackDate : chargebackDates) {
                if (DateUtils.isDateInRangeInclusive(chargebackDate, period.getFromDate(), period.getToDate())) {
                    allocateRepayment(loan, period.getToDate(),
                            TransactionDateAndAmountHolder.sumBetween(repayments, fromDate, chargebackDate.minusDays(1)));
                    capPeriodsEndedBeforeChargeback(loan, periods, chargebackDate, chargebacks);
                    fromDate = chargebackDate;
                }
            }
            allocateRepayment(loan, period.getToDate(),
                    TransactionDateAndAmountHolder.sumBetween(repayments, fromDate, period.getToDate()));
        }
    }

    private void capPeriodsEndedBeforeChargeback(final WorkingCapitalLoan loan,
            final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods, final LocalDate chargebackDate,
            final List<TransactionDateAndAmountHolder> chargebacks) {
        final BigDecimal principalOutstanding = principalOutstandingWithoutReductionsSince(loan, chargebackDate);
        periods.stream().filter(period -> DateUtils.isBefore(period.getToDate(), chargebackDate))
                .forEach(period -> capPeriodToRemainingBalance(period, withoutLaterChargebacks(principalOutstanding, period, chargebacks)));
    }

    /**
     * The principal outstanding plus all that decreased it on or after the date: the repaid principal, the discount fee
     * adjustments and the write-off. The chargebacks since the date are still part of it.
     */
    private BigDecimal principalOutstandingWithoutReductionsSince(final WorkingCapitalLoan loan, final LocalDate date) {
        final LocalDate dayBefore = date.minusDays(1);
        final BigDecimal repaidPrincipal = TransactionDateAndAmountHolder.sumAfter(transactionRepository
                .fetchTransactionDateAndPrincipalPortion(loan.getId(), LoanTransactionType.getRepaymentLikeTransactionTypes()), dayBefore);
        return MathUtil.add(principalOutstanding(loan), loan.getBalance().getPrincipalWrittenOff(), repaidPrincipal,
                transactionRepository.sumDiscountFeeAdjustmentsAfter(loan.getId(), LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, dayBefore));
    }

    private List<WorkingCapitalLoanDelinquencyRangeSchedule> resetAllPeriodsForReprocessing(final WorkingCapitalLoan loan) {
        final List<TransactionDateAndAmountHolder> raisingChargebacks = chargebackRaisesMinimumPayment(loan)
                ? transactionRepository.findActiveChargebackAmounts(loan.getId())
                : List.of();
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        for (final WorkingCapitalLoanDelinquencyRangeSchedule period : periods) {
            // Reset to the uncapped base first so the cap re-derives cleanly from the replayed balance
            // (null only for periods created before this column existed), and add the chargebacks of the period.
            applyChargebackAmount(period, raisingChargebacks);
            period.setPaidAmount(period.getReset() ? null : BigDecimal.ZERO);
            period.setOutstandingAmount(period.getExpectedAmount());
            period.setMinPaymentCriteriaMet(null);
            period.setDelinquentAmount(null);
            period.setDelinquentDays(null);
        }
        return periods;
    }

    private boolean chargebackRaisesMinimumPayment(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        return details != null && details.isChargebackRaisesDelinquencyMinimumPayment();
    }

    /**
     * Sets the expected amount of the period to its base plus the full amount of the chargebacks dated in it. The
     * amounts come from the chargeback transactions each time, so an undo, a replay or a change of the period dates
     * cannot leave an old amount behind.
     */
    private void applyChargebackAmount(final WorkingCapitalLoanDelinquencyRangeSchedule period,
            final List<TransactionDateAndAmountHolder> raisingChargebacks) {
        final BigDecimal previousAmount = MathUtil.nullToZero(period.getChargebackAmount());
        final BigDecimal chargebackAmount = TransactionDateAndAmountHolder.sumBetween(raisingChargebacks, period.getFromDate(),
                period.getToDate());
        period.setChargebackAmount(chargebackAmount);
        if (period.getBaseExpectedAmount() != null) {
            period.setExpectedAmount(period.getBaseExpectedAmount().add(chargebackAmount));
        } else if (period.getExpectedAmount() != null) {
            period.setExpectedAmount(period.getExpectedAmount().subtract(previousAmount).add(chargebackAmount));
        }
    }

    private void allocateRepayment(final WorkingCapitalLoan loan, final LocalDate transactionDate, final BigDecimal amount) {
        final Long loanId = loan.getId();
        List<WorkingCapitalLoanDelinquencyRangeSchedule> pastOpenPeriods = loanDelinquencyRangeScheduleRepository
                .findPastOpenPeriodsForRepayment(loanId, transactionDate);
        Optional<WorkingCapitalLoanDelinquencyRangeSchedule> currentPeriod = loanDelinquencyRangeScheduleRepository
                .findByLoanIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(loanId, transactionDate, transactionDate);
        BigDecimal transactionAmount = amount;
        for (WorkingCapitalLoanDelinquencyRangeSchedule period : pastOpenPeriods) {
            BigDecimal payAmount = MathUtil.min(transactionAmount, period.getOutstandingAmount(), true);
            transactionAmount = transactionAmount.subtract(payAmount);
            period.setPaidAmount(MathUtil.nullToZero(period.getPaidAmount()).add(payAmount));
            period.setOutstandingAmount(MathUtil.nullToZero(period.getOutstandingAmount()).subtract(payAmount));
            if (period.getOutstandingAmount().compareTo(BigDecimal.ZERO) <= 0) {
                period.setMinPaymentCriteriaMet(true);
                period.setDelinquentAmount(BigDecimal.ZERO);
                period.setDelinquentDays(0L);
            }
            loanDelinquencyRangeScheduleRepository.saveAndFlush(period);
            log.debug("Applied repayment of {} to delinquency range schedule period {} for WC loan {}", payAmount, period.getPeriodNumber(),
                    loanId);
            if (transactionAmount.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
        }
        if (currentPeriod.isPresent() && !currentPeriod.get().getReset()) {
            WorkingCapitalLoanDelinquencyRangeSchedule period = currentPeriod.get();
            BigDecimal newPaidAmount = MathUtil.nullToZero(period.getPaidAmount()).add(transactionAmount);
            period.setPaidAmount(newPaidAmount);
            period.setOutstandingAmount(MathUtil.nullToZero(period.getExpectedAmount()).subtract(newPaidAmount).max(BigDecimal.ZERO));
            if (newPaidAmount.compareTo(MathUtil.nullToZero(period.getExpectedAmount())) >= 0) {
                period.setMinPaymentCriteriaMet(true);
                period.setDelinquentAmount(BigDecimal.ZERO);
                period.setDelinquentDays(0L);
            }
            loanDelinquencyRangeScheduleRepository.saveAndFlush(period);
            log.debug("Applied repayment of {} to delinquency range schedule period {} for WC loan {}", amount, period.getPeriodNumber(),
                    loanId);
        }
        // No classification here: the command classifies once at its end, on the final loan state and with the real
        // business date. Classifying inside the replay would use the synthetic per-period dates (transactions are
        // remapped to the period toDate, possibly in the future) and lift tags with a wrong date.
    }

    @Override
    public boolean evaluateExpiredPeriods(WorkingCapitalLoan loan, LocalDate businessDate) {
        if (isDelinquencyDisabled(loan)) {
            return false;
        }
        return evaluateUnevaluatedExpiredPeriods(loan, businessDate);
    }

    private boolean evaluateUnevaluatedExpiredPeriods(final WorkingCapitalLoan loan, final LocalDate businessDate) {
        List<WorkingCapitalLoanDelinquencyRangeSchedule> unevaluatedPeriods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdAndToDateLessThanEqualAndMinPaymentCriteriaMetIsNull(loan.getId(), businessDate);
        boolean evaluated = false;
        for (WorkingCapitalLoanDelinquencyRangeSchedule period : unevaluatedPeriods) {
            if (period.getReset()) {
                continue;
            }
            capPeriodToRemainingBalance(period, loan);
            boolean criteriaMet = period.getPaidAmount().compareTo(period.getExpectedAmount()) >= 0;
            period.setMinPaymentCriteriaMet(criteriaMet);
            loanDelinquencyRangeScheduleRepository.saveAndFlush(period);
            evaluated = true;
            log.debug("Evaluated delinquency range schedule period {} for WC loan {}: criteriaMet={}", period.getPeriodNumber(),
                    loan.getId(), criteriaMet);
        }
        return evaluated;
    }

    @Override
    public List<WorkingCapitalLoanDelinquencyRangeScheduleData> retrieveRangeSchedule(Long loanId) {
        List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loanId);
        return capitalLoanDelinquencyRangeScheduleMapper.toDataList(periods);
    }

    @Override
    public void rescheduleMinimumPayment(final WorkingCapitalLoan loan, final WorkingCapitalLoanDelinquencyAction action) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final DelinquencyMinimumPaymentPeriodAndRule rule = getMinimumPaymentRule(loan);
        if (rule == null) {
            log.warn("No minimum payment rule found for WC loan {}, skipping reschedule", loan.getId());
            return;
        }
        final EffectiveDelinquencyRescheduleParams params = resolveEffectiveRescheduleParams(loan.getId(), rule);
        final BigDecimal newExpectedAmount = calculateExpectedAmount(loan, params);
        final boolean frequencyProvided = action.getFrequency() != null;

        loanDelinquencyRangeScheduleRepository.findCurrentOpenPeriod(loan.getId(), businessDate).ifPresent(currentPeriod -> {
            if (frequencyProvided) {
                final LocalDate newToDate = resolveRescheduledToDate(loan, currentPeriod, action.getFrequency(), action.getFrequencyType());
                currentPeriod.setToDate(newToDate);
            }
            currentPeriod.setBaseExpectedAmount(newExpectedAmount);
            loanDelinquencyRangeScheduleRepository.saveAndFlush(currentPeriod);

            final List<WorkingCapitalLoanDelinquencyRangeSchedule> futurePeriods = loanDelinquencyRangeScheduleRepository
                    .findFuturePeriodsOrderByPeriodNumberAsc(loan.getId(), businessDate);
            updateFuturePeriods(currentPeriod, futurePeriods, newExpectedAmount, params.frequency(), params.frequencyType());
        });

        log.debug("Rescheduled delinquency range schedule for WC loan {}: new minimumPayment={} {}, frequency={} {}", loan.getId(),
                params.minimumPayment(), params.minimumPaymentType(), params.frequency(), params.frequencyType());
    }

    @Override
    public void recalculateBaseExpectedAmount(final WorkingCapitalLoan loan) {
        final DelinquencyMinimumPaymentPeriodAndRule rule = getMinimumPaymentRule(loan);
        if (rule == null || isDelinquencyDisabled(loan)) {
            return;
        }
        final BigDecimal expectedAmount = calculateExpectedAmount(loan, resolveEffectiveRescheduleParams(loan.getId(), rule));
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findNotEndedPeriods(loan.getId(), DateUtils.getBusinessLocalDate());
        periods.forEach(period -> period.setBaseExpectedAmount(expectedAmount));
        loanDelinquencyRangeScheduleRepository.saveAll(periods);
    }

    private LocalDate resolveRescheduledToDate(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanDelinquencyRangeSchedule currentPeriod, final Integer frequency,
            final DelinquencyFrequencyType frequencyType) {
        if (currentPeriod.isStartedByChargeback()) {
            return extendToDateFrom(loan, currentPeriod.getFromDate(), WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils
                    .calculateToDate(currentPeriod.getFromDate(), frequency, frequencyType));
        }
        return WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils.calculateRescheduledToDate(currentPeriod.getFromDate(),
                currentPeriod.getPeriodNumber(), frequency, frequencyType, getDelinquencyGraceDays(loan), findAllActions(loan.getId()));
    }

    /**
     * While a Delinquency Disable is active the range schedule is neither evaluated nor updated; the enable
     * recalculates every period as if the loan had never been disabled.
     */
    private boolean isDelinquencyDisabled(final WorkingCapitalLoan loan) {
        return delinquencyClassificationService.isDelinquencyDisabled(loan);
    }

    private Integer getDelinquencyGraceDays(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        return details == null ? null : details.getDelinquencyGraceDays();
    }

    @Override
    public WorkingCapitalLoanDelinquencyClassificationMode resumeActivePause(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanDelinquencyAction activePause, final WorkingCapitalLoanDelinquencyAction resumeAction) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final LocalDate originalPauseEnd = activePause.getEndDate();
        final LocalDate resumeDate = resumeAction.getStartDate();

        final WorkingCapitalLoanDelinquencyAction saved = loanDelinquencyActionRepository.saveAndFlush(activePause);
        log.debug("Resumed WC loan delinquency pause {} for loan {}: shortened pause end from {} to {}", saved.getId(), loan.getId(),
                originalPauseEnd, resumeDate);

        shrinkPeriodsForPause(loan, activePause.getStartDate(), originalPauseEnd, resumeDate);
        if (isDelinquencyDisabled(loan)) {
            return WorkingCapitalLoanDelinquencyClassificationMode.NONE;
        }
        // Shortened periods may have ended by now. Classification is left to the caller, like every other schedule
        // update, so it runs once at the end of the command.
        evaluateUnevaluatedExpiredPeriods(loan, businessDate);
        return WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS;
    }

    @Override
    public void resetPeriods(WorkingCapitalLoan loan, WorkingCapitalLoanDelinquencyAction action) {
        LocalDate resetDate = action.getStartDate();

        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        if (action.getStartNewPeriod() != null && action.getStartNewPeriod()) {
            final WorkingCapitalLoanDelinquencyRangeSchedule cutPeriod = findPeriodToCut(periods, resetDate);
            if (!cutPeriod.getFromDate().isEqual(resetDate)) {
                discardPeriodsAfter(periods, cutPeriod);
                cutPeriod.setToDate(resetDate.minusDays(1));
                List<WorkingCapitalLoanDelinquencyRangeSchedule> newPeriods = generateNextPeriodIfNeeded(loan, resetDate);
                moveChargebacksToRestartedPeriods(loan, newPeriods);
                periods.addAll(newPeriods);
            }
        }

        periods.stream().filter(p -> !Objects.equals(p.getReset(), true) && p.getToDate().isBefore(action.getStartDate()))
                .forEach(p1 -> resetPeriod(p1, resetDate));
    }

    /** A chargeback dated on the reset date was in the period that the reset cut. It goes to the new period. */
    private void moveChargebacksToRestartedPeriods(final WorkingCapitalLoan loan,
            final List<WorkingCapitalLoanDelinquencyRangeSchedule> newPeriods) {
        if (newPeriods.isEmpty() || !chargebackRaisesMinimumPayment(loan)) {
            return;
        }
        final List<TransactionDateAndAmountHolder> chargebacks = transactionRepository.findActiveChargebackAmounts(loan.getId());
        newPeriods.forEach(period -> {
            applyChargebackAmount(period, chargebacks);
            if (MathUtil.isGreaterThanZero(period.getChargebackAmount())) {
                period.setOutstandingAmount(period.getExpectedAmount());
                capPeriodToRemainingBalance(period, loan);
                loanDelinquencyRangeScheduleRepository.saveAndFlush(period);
            }
        });
    }

    /**
     * The period the reset date falls in. It is usually the last one, but a pause recorded with a start date in an
     * already generated period pushes the later periods past the business date, so the reset date can sit in an earlier
     * period. Falls back to the last period when no period covers the reset date.
     */
    private WorkingCapitalLoanDelinquencyRangeSchedule findPeriodToCut(final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods,
            final LocalDate resetDate) {
        return periods.stream().filter(p -> !p.getFromDate().isAfter(resetDate) && !p.getToDate().isBefore(resetDate)).findFirst()
                .orElse(periods.getLast());
    }

    /**
     * Drops the periods after the one the reset cuts, since the new period replaces them. They all start after the
     * reset date, which is the business date, so none of them has been evaluated, tagged or allocated a repayment yet.
     */
    private void discardPeriodsAfter(final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods,
            final WorkingCapitalLoanDelinquencyRangeSchedule cutPeriod) {
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> laterPeriods = periods.stream()
                .filter(p -> p.getPeriodNumber() > cutPeriod.getPeriodNumber()).toList();
        if (laterPeriods.isEmpty()) {
            return;
        }
        loanDelinquencyRangeScheduleRepository.deleteAll(laterPeriods);
        loanDelinquencyRangeScheduleRepository.flush();
        periods.removeAll(laterPeriods);
    }

    private void resetPeriod(WorkingCapitalLoanDelinquencyRangeSchedule period, LocalDate resetDate) {
        period.reset();
        delinquencyClassificationService.applyDelinquencyTagForRange(period.getLoan(), period, null, resetDate);
    }

    @Override
    public void undoResetPeriods(WorkingCapitalLoan loan, WorkingCapitalLoanDelinquencyAction action,
            List<WorkingCapitalLoanDelinquencyAction> byWorkingCapitalLoanIdOrderById) {

        List<WorkingCapitalLoanDelinquencyAction> activeResets = byWorkingCapitalLoanIdOrderById.stream()
                .filter(a -> DelinquencyAction.RESET.equals(a.getAction()) && a.getEndDate() == null).toList();
        if (!activeResets.isEmpty()) {
            activeResets.getLast().setEndDate(action.getStartDate());
        }
        LocalDate lastActiveResetStartDate = activeResets.size() >= 2 ? activeResets.get(activeResets.size() - 2).getStartDate() : null;

        if (lastActiveResetStartDate == null) {
            loanDelinquencyRangeScheduleRepository.clearResetBeforeActionStartDate(loan.getId(), action.getStartDate());
        } else {
            loanDelinquencyRangeScheduleRepository.clearResetBeforeActionStartDateFromLastActiveReset(loan.getId(), action.getStartDate(),
                    lastActiveResetStartDate);
        }
    }

    /**
     * Takes the days a resume removed from a pause back out of the periods the pause had extended. The reset date is a
     * hard boundary here as well: a period the reset already cut keeps its end on the day before the reset, and the
     * period the reset started keeps its start on the reset date, whether the pause began before it or not. This still
     * holds after the reset is undone, since the undo leaves the cut in place. The days removed are the same seen from
     * the pause start or from the reset date, since a resume cannot predate the reset. A period that a chargeback after
     * the maturity date started keeps its start date for the same reason.
     */
    private void shrinkPeriodsForPause(final WorkingCapitalLoan loan, final LocalDate pauseStart, final LocalDate originalPauseEnd,
            final LocalDate newPauseEnd) {
        final long daysToRemove = WorkingCapitalLoanDelinquencyPauseUtils.calculateDaysRemovedOnResume(pauseStart, newPauseEnd,
                originalPauseEnd);
        if (daysToRemove <= 0) {
            return;
        }
        final List<LocalDate> restartResetDates = WorkingCapitalLoanDelinquencyPauseUtils.restartResetDates(findAllActions(loan.getId()));
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        for (final WorkingCapitalLoanDelinquencyRangeSchedule period : periods) {
            if (period.getMinPaymentCriteriaMet() != null || Boolean.TRUE.equals(period.getReset())) {
                continue;
            }
            if (!period.getToDate().isBefore(pauseStart)) {
                period.setToDate(period.getToDate().minusDays(daysToRemove));
            }
            if (period.getFromDate().isAfter(pauseStart) && !restartResetDates.contains(period.getFromDate())
                    && !period.isStartedByChargeback()) {
                period.setFromDate(period.getFromDate().minusDays(daysToRemove));
            }
        }
        loanDelinquencyRangeScheduleRepository.saveAll(periods);
        log.debug("Shortened delinquency range schedule periods for WC loan {} by {} days due to pause resume [{} - {} -> {}]",
                loan.getId(), daysToRemove, pauseStart, originalPauseEnd, newPauseEnd);
    }

    /**
     * Resolves the date the delinquency clock starts ticking, based on the loan's configured
     * {@link WorkingCapitalLoanDelinquencyStartType}.
     *
     * <ul>
     * <li>{@code LOAN_CREATION}: the loan submitted-on date is used as the basis.</li>
     * <li>{@code DISBURSEMENT} (or unset): the first actual disbursement date is used as the basis.</li>
     * </ul>
     *
     * The configured {@code delinquencyGraceDays} are not applied here: they extend the {@code toDate} of the first
     * period in {@link #generateInitialPeriod(WorkingCapitalLoan)}, so the anchor date stays the raw
     * {@code delinquencyStartDate} exposed by the read model. The read model derives
     * {@code delinquencyEffectiveStartDate} from it by shifting it forward by the grace days.
     */
    private LocalDate resolveScheduleAnchorDate(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        final WorkingCapitalLoanDelinquencyStartType startType = details != null ? details.getDelinquencyStartType() : null;
        if (WorkingCapitalLoanDelinquencyStartType.LOAN_CREATION.equals(startType)) {
            return loan.getSubmittedOnDate();
        }
        return loan.getFirstActualDisbursementDate();
    }

    private DelinquencyMinimumPaymentPeriodAndRule getMinimumPaymentRule(WorkingCapitalLoan loan) {
        if (loan.getLoanProductRelatedDetails() == null) {
            return null;
        }
        DelinquencyBucket delinquencyBucket = loan.getLoanProductRelatedDetails().getDelinquencyBucket();
        if (delinquencyBucket == null) {
            return null;
        }
        return minimumPaymentPeriodAndRuleRepository.findByBucketId(delinquencyBucket.getId()).orElse(null);
    }

    private BigDecimal calculateExpectedAmount(final WorkingCapitalLoan loan, final EffectiveDelinquencyRescheduleParams params) {
        final BigDecimal principal = loan.getApprovedPrincipal();
        if (principal == null || params.minimumPayment() == null) {
            return BigDecimal.ZERO;
        }

        final BigDecimal rawAmount;
        if (DelinquencyMinimumPaymentType.FLAT.equals(params.minimumPaymentType())) {
            rawAmount = params.minimumPayment();
        } else {
            final BigDecimal discount = loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getDiscount()
                    : null;
            final BigDecimal base = discount != null ? principal.add(discount) : principal;
            rawAmount = MathUtil.percentageOf(base, params.minimumPayment(), MoneyHelper.getMathContext());
        }
        return Money.of(loan.getCurrency(), rawAmount).getAmount();
    }

    private WorkingCapitalLoanDelinquencyRangeSchedule buildPeriod(final WorkingCapitalLoan loan, final int periodNumber,
            final LocalDate fromDate, final LocalDate toDate, final BigDecimal expectedAmount) {
        final WorkingCapitalLoanDelinquencyRangeSchedule period = new WorkingCapitalLoanDelinquencyRangeSchedule();
        period.setLoan(loan);
        period.setPeriodNumber(periodNumber);
        period.setFromDate(fromDate);
        period.setToDate(toDate);
        resetPeriodExpectation(period, expectedAmount);
        capPeriodToRemainingBalance(period, loan);
        return period;
    }

    private void resetPeriodExpectation(final WorkingCapitalLoanDelinquencyRangeSchedule period, final BigDecimal expectedAmount) {
        period.setBaseExpectedAmount(expectedAmount);
        period.setExpectedAmount(MathUtil.add(expectedAmount, period.getChargebackAmount()));
        period.setPaidAmount(BigDecimal.ZERO);
        period.setOutstandingAmount(period.getExpectedAmount());
        period.setMinPaymentCriteriaMet(null);
    }

    private BigDecimal principalOutstanding(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanBalance balance = loan.getBalance();
        return balance != null ? balance.getPrincipalOutstanding() : null;
    }

    private void capPeriodToRemainingBalance(final WorkingCapitalLoanDelinquencyRangeSchedule period, final WorkingCapitalLoan loan) {
        final BigDecimal principalOutstanding = principalOutstanding(loan);
        if (principalOutstanding != null) {
            capPeriodToRemainingBalance(period, withoutLaterChargebacks(principalOutstanding, period, chargebacksInBalance(loan)));
        }
    }

    private void applyRemainingBalanceCap(final WorkingCapitalLoan loan) {
        final BigDecimal principalOutstanding = principalOutstanding(loan);
        if (principalOutstanding == null) {
            return;
        }
        final List<TransactionDateAndAmountHolder> chargebacks = chargebacksInBalance(loan);
        final BigDecimal totalChargedBack = chargebacks.stream().map(TransactionDateAndAmountHolder::transactionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // The lowest cap that a period can have. The query finds all the periods that can exceed their own cap.
        final BigDecimal lowestCap = principalOutstanding.subtract(totalChargedBack).max(BigDecimal.ZERO);
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> cappedPeriods = new ArrayList<>();
        for (final WorkingCapitalLoanDelinquencyRangeSchedule period : loanDelinquencyRangeScheduleRepository
                .findOpenPeriodsExceedingRemainingBalanceCap(loan.getId(), lowestCap)) {
            if (capPeriodToRemainingBalance(period, withoutLaterChargebacks(principalOutstanding, period, chargebacks))) {
                cappedPeriods.add(period);
            }
        }
        if (!cappedPeriods.isEmpty()) {
            loanDelinquencyRangeScheduleRepository.saveAll(cappedPeriods);
        }
    }

    /**
     * The principal of the chargebacks that is part of the principal outstanding. Loans without a chargeback do not
     * need the query.
     */
    private List<TransactionDateAndAmountHolder> chargebacksInBalance(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanBalance balance = loan.getBalance();
        return balance != null && MathUtil.isGreaterThanZero(balance.getPrincipalChargedBack())
                ? transactionRepository.fetchTransactionDateAndPrincipalPortion(loan.getId(), List.of(LoanTransactionType.CHARGEBACK))
                : List.of();
    }

    /**
     * The principal outstanding without the chargebacks dated after the period. The customer did not owe these amounts
     * in the period, so a later chargeback must not raise the expected amount of an ended period.
     */
    private static BigDecimal withoutLaterChargebacks(final BigDecimal principalOutstanding,
            final WorkingCapitalLoanDelinquencyRangeSchedule period, final List<TransactionDateAndAmountHolder> chargebacks) {
        return principalOutstanding.subtract(TransactionDateAndAmountHolder.sumAfter(chargebacks, period.getToDate())).max(BigDecimal.ZERO);
    }

    /**
     * Shrinks the period's expected amount to at most what the customer can still owe against it
     * ({@code paidAmount + principalOutstanding}). Reaching zero outstanding this way counts as the minimum payment
     * criteria being met (the remaining balance is fully paid) - including for a period the repayment cascade skipped
     * because the debt ran out before reaching it.
     */
    private boolean capPeriodToRemainingBalance(final WorkingCapitalLoanDelinquencyRangeSchedule period,
            final BigDecimal principalOutstanding) {
        if (Boolean.TRUE.equals(period.getMinPaymentCriteriaMet()) || period.getExpectedAmount() == null) {
            return false;
        }
        final BigDecimal paidAmount = MathUtil.nullToZero(period.getPaidAmount());
        final BigDecimal cap = paidAmount.add(principalOutstanding);
        if (period.getExpectedAmount().compareTo(cap) <= 0) {
            return false;
        }
        period.setExpectedAmount(cap);
        final BigDecimal outstanding = cap.subtract(paidAmount).max(BigDecimal.ZERO);
        period.setOutstandingAmount(outstanding);
        if (outstanding.signum() == 0) {
            period.setMinPaymentCriteriaMet(true);
            period.setDelinquentAmount(BigDecimal.ZERO);
            period.setDelinquentDays(0L);
        }
        return true;
    }

    private EffectiveDelinquencyRescheduleParams resolveEffectiveRescheduleParams(final Long loanId,
            final DelinquencyMinimumPaymentPeriodAndRule rule) {
        final List<WorkingCapitalLoanDelinquencyAction> reschedules = loanDelinquencyActionRepository
                .findByWorkingCapitalLoanIdAndActionOrderByIdDesc(loanId, DelinquencyAction.RESCHEDULE);
        final Optional<WorkingCapitalLoanDelinquencyAction> latestWithPayment = reschedules.stream()
                .filter(action -> action.getMinimumPayment() != null).findFirst();
        final Optional<WorkingCapitalLoanDelinquencyAction> latestWithFrequency = reschedules.stream()
                .filter(action -> action.getFrequency() != null).findFirst();

        return new EffectiveDelinquencyRescheduleParams(
                latestWithPayment.map(WorkingCapitalLoanDelinquencyAction::getMinimumPayment).orElse(rule.getMinimumPayment()),
                latestWithPayment.map(WorkingCapitalLoanDelinquencyAction::getMinimumPaymentType)
                        .or(() -> Optional.ofNullable(rule.getMinimumPaymentType())).orElse(DelinquencyMinimumPaymentType.PERCENTAGE),
                latestWithFrequency.map(WorkingCapitalLoanDelinquencyAction::getFrequency).orElse(rule.getFrequency()),
                latestWithFrequency.map(WorkingCapitalLoanDelinquencyAction::getFrequencyType).orElse(rule.getFrequencyType()));
    }

    private List<WorkingCapitalLoanDelinquencyAction> findAllActions(final Long loanId) {
        return loanDelinquencyActionRepository.findByWorkingCapitalLoanIdOrderById(loanId);
    }

    /**
     * Re-dates a freshly built period by the recorded pauses. A period started by a reset inside an active pause keeps
     * its start on the reset date and only counts the pause from there (see
     * {@link WorkingCapitalLoanDelinquencyPauseUtils#applyRecordedPauses}); otherwise the restarted period would move
     * past the pause and leave the days in between belonging to no period.
     */
    private void applyRecordedPauses(final WorkingCapitalLoanDelinquencyRangeSchedule period, final WorkingCapitalLoan loan) {
        if (period == null || period.getFromDate() == null || period.getToDate() == null) {
            return;
        }
        final WorkingCapitalLoanPeriodBounds bounds = WorkingCapitalLoanDelinquencyPauseUtils.applyRecordedPauses(period.getFromDate(),
                period.getToDate(), findAllActions(loan.getId()));
        period.setFromDate(bounds.fromDate());
        period.setToDate(bounds.toDate());
    }

    private void updateFuturePeriods(final WorkingCapitalLoanDelinquencyRangeSchedule currentPeriod,
            final List<WorkingCapitalLoanDelinquencyRangeSchedule> existingFuturePeriods, final BigDecimal expectedAmount,
            final Integer frequency, final DelinquencyFrequencyType frequencyType) {
        int periodNumber = currentPeriod.getPeriodNumber();
        LocalDate fromDate = currentPeriod.getToDate().plusDays(1);

        for (final WorkingCapitalLoanDelinquencyRangeSchedule period : existingFuturePeriods) {
            final LocalDate toDate = WorkingCapitalLoanDelinquencyRangeScheduleEvaluationUtils.calculateToDate(fromDate, frequency,
                    frequencyType);
            periodNumber++;

            period.setPeriodNumber(periodNumber);
            period.setFromDate(fromDate);
            period.setToDate(toDate);
            resetPeriodExpectation(period, expectedAmount);

            fromDate = toDate.plusDays(1);
        }
        loanDelinquencyRangeScheduleRepository.saveAll(existingFuturePeriods);
    }

    @Override
    public void extendPeriodsForPause(final WorkingCapitalLoan loan, final LocalDate pauseStart, final LocalDate pauseEnd) {
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> allPeriods = loanDelinquencyRangeScheduleRepository
                .findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        // The payoff settled the periods before a chargeback after the maturity date, so a pause does not move them.
        // The
        // period that the chargeback started keeps its start date, and the pause counts only from that date on.
        final Optional<WorkingCapitalLoanDelinquencyRangeSchedule> startedByChargeback = allPeriods.stream()
                .filter(WorkingCapitalLoanDelinquencyRangeSchedule::isStartedByChargeback).reduce((first, second) -> second);
        final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = startedByChargeback
                .map(first -> allPeriods.subList(allPeriods.indexOf(first), allPeriods.size())).orElse(allPeriods);
        final LocalDate effectivePauseStart = startedByChargeback.map(WorkingCapitalLoanDelinquencyRangeSchedule::getFromDate)
                .filter(fromDate -> DateUtils.isAfter(fromDate, pauseStart)).orElse(pauseStart);
        final long pauseDays = WorkingCapitalLoanPausePeriodUtils.calculatePauseExtensionDays(effectivePauseStart, pauseEnd);
        for (WorkingCapitalLoanDelinquencyRangeSchedule period : periods) {
            if (!period.getToDate().isBefore(effectivePauseStart)) {
                period.setToDate(period.getToDate().plusDays(pauseDays));
            }
            if (period.getFromDate().isAfter(effectivePauseStart)) {
                period.setFromDate(period.getFromDate().plusDays(pauseDays));
            }
        }
        loanDelinquencyRangeScheduleRepository.saveAll(periods);
        log.debug("Extended delinquency range schedule periods for WC loan {} by {} days due to pause [{} - {}]", loan.getId(), pauseDays,
                pauseStart, pauseEnd);
    }

}
