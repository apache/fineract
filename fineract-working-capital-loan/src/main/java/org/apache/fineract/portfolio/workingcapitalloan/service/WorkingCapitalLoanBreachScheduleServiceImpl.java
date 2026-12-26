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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachPastDueChangeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanBreachScheduleData;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachAction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachActionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachPauseUtils;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachSchedule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachScheduleEvaluationUtils;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPausePeriod;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodBounds;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanBreachScheduleMapper;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachScheduleRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNearBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalBreachAmountCalculationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanBreachStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Slf4j
@Service
public class WorkingCapitalLoanBreachScheduleServiceImpl implements WorkingCapitalLoanBreachScheduleService {

    private static final int FIRST_PERIOD_NUMBER = 1;

    private final WorkingCapitalLoanBreachScheduleRepository repository;
    private final WorkingCapitalLoanBreachScheduleMapper mapper;
    private final WorkingCapitalLoanRepository loanRepository;
    private final WorkingCapitalLoanBreachActionRepository breachActionRepository;
    private final WorkingCapitalLoanNearBreachActionRepository nearBreachActionRepository;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanBalanceRepository balanceRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanActiveBreachResetResolver activeBreachResetResolver;
    private final WorkingCapitalLoanNearBreachRederivation nearBreachRederivation;
    private final WorkingCapitalLoanChargebackAfterMaturityResolver chargebackAfterMaturityResolver;

    @Override
    public boolean generateInitialPeriod(final WorkingCapitalLoan loan) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty() || isBreachEvaluationDisabled(loan.getId())) {
            return false;
        }

        final Optional<LocalDate> anchorDateOptional = resolveBreachAnchorDate(loan);
        if (anchorDateOptional.isEmpty()) {
            log.warn("No breach schedule anchor date found for WC loan {}, skipping initial breach schedule generation", loan.getId());
            return false;
        }

        final LocalDate fromDate = anchorDateOptional.get();
        final EffectiveBreachRescheduleParams params = resolveEffectiveRescheduleParams(loan.getId(), breachOpt.get());
        final LocalDate toDate = naturalToDate(loan, 1, fromDate, params);
        final BigDecimal minPaymentAmount = calculateMinPaymentAmount(loan, params);

        final WorkingCapitalLoanBreachSchedule period = createPeriod(loan, 1, fromDate, toDate, minPaymentAmount);
        applyRecordedPauses(period, findEffectivePauses(loan.getId()), activeRestartResetDates(loan.getId()));
        repository.saveAndFlush(period);
        log.debug("Generated initial breach schedule period for WC loan {}", loan.getId());
        return true;
    }

    @Override
    public boolean hasSchedule(final Long loanId) {
        return repository.existsByLoanId(loanId);
    }

    @Override
    public void deleteScheduleAndActions(final Long loanId) {
        repository.deleteByLoanId(loanId);
        breachActionRepository.deleteByWorkingCapitalLoanId(loanId);
        nearBreachActionRepository.deleteByWorkingCapitalLoanId(loanId);
        log.debug("Deleted breach schedule and actions for WC loan {}", loanId);
    }

    @Override
    public boolean generateNextPeriodIfNeeded(final WorkingCapitalLoan loan, final LocalDate businessDate) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty()) {
            return false;
        }

        final Optional<WorkingCapitalLoanBreachSchedule> latestPeriodOpt = repository.findTopByLoanIdOrderByPeriodNumberDesc(loan.getId());
        if (latestPeriodOpt.isEmpty() || latestPeriodOpt.get().getToDate().isAfter(businessDate)
                || isBreachEvaluationDisabled(loan.getId())) {
            return false;
        }

        final List<WorkingCapitalLoanBreachAction> reschedules = reschedulesOnTheTimeline(loan.getId());
        final List<WorkingCapitalLoanPausePeriod> effectivePauses = findEffectivePauses(loan.getId());
        final List<LocalDate> restartResetDates = activeRestartResetDates(loan.getId());
        final List<WorkingCapitalLoanBreachSchedule> newPeriods = new ArrayList<>();

        WorkingCapitalLoanBreachSchedule latestPeriod = latestPeriodOpt.get();
        while (!latestPeriod.getToDate().isAfter(businessDate)) {
            final int nextPeriodNumber = latestPeriod.getPeriodNumber() + 1;
            final LocalDate newFromDate = latestPeriod.getToDate().plusDays(1);
            final EffectiveBreachRescheduleParams params = paramsOverPeriod(loan, breachOpt.get(), reschedules, nextPeriodNumber,
                    newFromDate);
            final LocalDate newToDate = naturalToDate(loan, nextPeriodNumber, newFromDate, params);

            final WorkingCapitalLoanBreachSchedule nextPeriod = createPeriod(loan, nextPeriodNumber, newFromDate, newToDate,
                    calculateMinPaymentAmount(loan, params));
            applyRecordedPauses(nextPeriod, effectivePauses, restartResetDates);
            newPeriods.add(nextPeriod);
            latestPeriod = nextPeriod;
        }

        if (!newPeriods.isEmpty()) {
            repository.saveAllAndFlush(newPeriods);
            applyActiveResetFlags(loan);
            log.debug("Generated {} next breach schedule periods for WC loan {}", newPeriods.size(), loan.getId());
        }
        return !newPeriods.isEmpty();
    }

    @Override
    public boolean evaluateBreachOnDate(final WorkingCapitalLoanBreachSchedule period, final LocalDate businessDate) {
        final boolean canBreach = period.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0;
        if (canBreach) {
            if (!businessDate.isBefore(period.getToDate())) {
                period.setBreach(true);
            }
        } else {
            period.setBreach(false);
        }
        log.debug("Evaluated breach schedule period {} for WC loan {}: breach={}", period.getPeriodNumber(), period.getLoan().getId(),
                period.getBreach());
        return period.getBreach() != null;
    }

    @Override
    public void applyRepayment(final WorkingCapitalLoan loan, final LocalDate transactionDate, final BigDecimal amount) {
        final Long loanId = loan.getId();
        if (isBreachEvaluationDisabled(loanId)) {
            log.debug("Skipping breach schedule repayment update for WC loan {} - breach evaluation is disabled", loanId);
            return;
        }

        final Optional<WorkingCapitalLoanBreachSchedule> currentPeriod = repository
                .findByLoanIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(loanId, transactionDate, transactionDate);
        if (currentPeriod.isEmpty()) {
            recalculatePastDueAmountIfPeriodsHaveGap(loanId);
            return;
        }
        applyRepayment(currentPeriod.get(), amount, loanId);
        nearBreachRederivation.rederiveOpenPeriod(loan, currentPeriod.get());
        recalculatePastDueAmountIfBackdated(loanId, currentPeriod.get().getToDate());
    }

    @Override
    public void rederiveNearBreachIfReopened(final WorkingCapitalLoan loan, final LoanStatus statusBefore) {
        if ((statusBefore != null && statusBefore.isActive()) || !loan.isOpen() || isBreachEvaluationDisabled(loan.getId())) {
            return;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        repository.findByLoanIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(loan.getId(), businessDate, businessDate)
                .ifPresent(period -> nearBreachRederivation.rederiveOpenPeriod(loan, period));
    }

    private void recalculatePastDueAmountIfBackdated(final Long loanId, final LocalDate toDate) {
        if (toDate.isBefore(DateUtils.getBusinessLocalDate())) {
            recalculatePastDueAmount(loanId);
        }
    }

    /**
     * A repayment between the payoff and a chargeback after the maturity date is in no period. It still changes the
     * balance, so the cap of the open period is calculated again.
     */
    private void recalculatePastDueAmountIfPeriodsHaveGap(final Long loanId) {
        if (repository.existsByLoanIdAndPreviousToDateBeforeChargebackIsNotNull(loanId)) {
            recalculatePastDueAmount(loanId);
        }
    }

    private void applyRepayment(final WorkingCapitalLoanBreachSchedule period, BigDecimal payAmount, Long loanId) {
        BigDecimal newPaidAmount = period.getPaidAmount().add(payAmount);
        period.setPaidAmount(newPaidAmount);
        period.setOutstandingAmount(MathUtil.subtract(period.getMinPaymentAmount(), period.getPaidAmount()).max(BigDecimal.ZERO));
        if (period.getOutstandingAmount().compareTo(BigDecimal.ZERO) == 0) {
            period.setBreach(false);
        }
        log.debug("Applied repayment of {} to Breach Schedule period {} for WC loan {}", payAmount, period.getPeriodNumber(), loanId);
    }

    @Override
    public void applyRepaymentUndo(final WorkingCapitalLoan loan, final LocalDate transactionDate, final BigDecimal amount) {
        final Long loanId = loan.getId();
        if (isBreachEvaluationDisabled(loanId)) {
            log.debug("Skipping breach schedule repayment undo for WC loan {} - breach evaluation is disabled", loanId);
            return;
        }

        final Optional<WorkingCapitalLoanBreachSchedule> currentPeriod = repository
                .findByLoanIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(loanId, transactionDate, transactionDate);
        if (currentPeriod.isEmpty()) {
            recalculatePastDueAmountIfPeriodsHaveGap(loanId);
            return;
        }
        applyRepaymentUndo(currentPeriod.get(), amount, loanId);
        nearBreachRederivation.rederiveOpenPeriod(loan, currentPeriod.get());
        recalculatePastDueAmountIfBackdated(loanId, currentPeriod.get().getToDate());
    }

    private void applyRepaymentUndo(final WorkingCapitalLoanBreachSchedule period, final BigDecimal payAmount, final Long loanId) {
        period.setPaidAmount(period.getPaidAmount().subtract(payAmount).max(BigDecimal.ZERO));
        period.setOutstandingAmount(MathUtil.subtract(period.getMinPaymentAmount(), period.getPaidAmount()).max(BigDecimal.ZERO));
        recomputeBreach(period, DateUtils.getBusinessLocalDate());
        log.debug("Undid repayment of {} from Breach Schedule period {} for WC loan {}", payAmount, period.getPeriodNumber(), loanId);
    }

    @Override
    public void applyChargeback(final WorkingCapitalLoan loan, final LocalDate transactionDate) {
        if (!chargebackRaisesMinimumPayment(loan) || isBreachEvaluationDisabled(loan.getId())) {
            return;
        }
        // An overpayment can pay the full chargeback. Then the loan owes nothing and needs no more periods.
        if (hasOutstandingBalance(loan)) {
            // The day before: a period that ends on the chargeback date already contains it.
            generateNextPeriodIfNeeded(loan, transactionDate.minusDays(1));
        }
        syncChargebackAmounts(loan);
    }

    @Override
    public void startPeriodsAtChargebacksAfterMaturity(final WorkingCapitalLoan loan, final LocalDate since) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty() || isBreachEvaluationDisabled(loan.getId())) {
            return;
        }
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = nearBreachBaseline(loan);
        if (startPeriodsAtChargebacks(loan, breachOpt.get(), since)) {
            reprocessBreachSchedule(loan, nearBreachBaseline);
        }
    }

    private boolean startPeriodsAtChargebacks(final WorkingCapitalLoan loan, final WorkingCapitalBreach breach, final LocalDate since) {
        boolean started = false;
        for (final ChargebackAfterMaturity chargeback : chargebackAfterMaturityResolver.resolve(loan)) {
            if (!DateUtils.isBefore(chargeback.chargebackDate(), since)) {
                started |= startPeriodAtChargeback(loan, breach, chargeback);
            }
        }
        return started;
    }

    /**
     * Starts a new period on the date of a chargeback after the maturity date. The period that contains the date stops
     * on the day before. When no period contains it, the days without a period stay without one, because the customer
     * owed nothing on them. The new period uses the reschedules in force on its dates, as each generated period does.
     *
     * @return whether a period was started
     */
    private boolean startPeriodAtChargeback(final WorkingCapitalLoan loan, final WorkingCapitalBreach breach,
            final ChargebackAfterMaturity chargeback) {
        final LocalDate chargebackDate = chargeback.chargebackDate();
        // The periods must reach the payoff before the new period starts. The day before: a period that ends on the
        // payoff date already contains it.
        generateNextPeriodIfNeeded(loan, chargeback.maturityDate().minusDays(1));
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final Optional<WorkingCapitalLoanBreachSchedule> previousPeriodOpt = periods.stream()
                .filter(period -> DateUtils.isBefore(period.getFromDate(), chargebackDate)).reduce((first, second) -> second);
        if (previousPeriodOpt.isEmpty() || periods.stream().anyMatch(period -> chargebackDate.equals(period.getFromDate()))) {
            return false;
        }
        final WorkingCapitalLoanBreachSchedule previousPeriod = previousPeriodOpt.get();
        deletePeriodsAfter(periods, previousPeriod);
        final LocalDate previousToDate = previousPeriod.getToDate();
        if (!DateUtils.isBefore(previousToDate, chargebackDate)) {
            setPeriodBounds(previousPeriod, previousPeriod.getFromDate(), chargebackDate.minusDays(1));
        }
        capAtRepayments(loan, previousPeriod);
        repository.saveAndFlush(previousPeriod);

        final int periodNumber = previousPeriod.getPeriodNumber() + 1;
        final EffectiveBreachRescheduleParams params = paramsOverPeriod(loan, breach, reschedulesOnTheTimeline(loan.getId()), periodNumber,
                chargebackDate);
        final WorkingCapitalLoanBreachSchedule newPeriod = createPeriod(loan, periodNumber, chargebackDate,
                naturalToDate(loan, periodNumber, chargebackDate, params), calculateMinPaymentAmount(loan, params));
        applyRecordedPauses(newPeriod, findEffectivePauses(loan.getId()), List.of(chargebackDate));
        newPeriod.setPreviousToDateBeforeChargeback(previousToDate);
        repository.saveAndFlush(newPeriod);
        log.debug("Started breach schedule period {} for WC loan {} on the chargeback date {}", periodNumber, loan.getId(), chargebackDate);
        return true;
    }

    /**
     * The loan was paid off when the period stopped, so the customer did not owe more than the repayments of the
     * period.
     */
    private void capAtRepayments(final WorkingCapitalLoan loan, final WorkingCapitalLoanBreachSchedule period) {
        final BigDecimal repaid = TransactionDateAndAmountHolder.sumBetween(
                transactionRepository.fetchTransactionDateAndAmount(loan.getId(), LoanTransactionType.getRepaymentLikeTransactionTypes()),
                period.getFromDate(), period.getToDate());
        period.setMinPaymentAmount(MathUtil.nullToZero(period.getMinPaymentAmount()).min(repaid));
        recalculateOutstanding(period);
    }

    @Override
    public void removePeriodsOfObsoleteChargebacks(final WorkingCapitalLoan loan) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty() || !repository.existsByLoanIdAndPreviousToDateBeforeChargebackIsNotNull(loan.getId())
                || isBreachEvaluationDisabled(loan.getId())) {
            return;
        }
        final List<LocalDate> chargebackDates = chargebackAfterMaturityResolver.resolve(loan).stream()
                .map(ChargebackAfterMaturity::chargebackDate).toList();
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final Optional<WorkingCapitalLoanBreachSchedule> obsoletePeriodOpt = periods.stream()
                .filter(period -> period.isStartedByChargeback() && !chargebackDates.contains(period.getFromDate())).findFirst();
        if (obsoletePeriodOpt.isEmpty()) {
            return;
        }
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = nearBreachBaseline(loan);
        final WorkingCapitalLoanBreachSchedule obsoletePeriod = obsoletePeriodOpt.get();
        final LocalDate obsoleteFromDate = obsoletePeriod.getFromDate();
        final WorkingCapitalLoanBreachSchedule previousPeriod = periods.get(periods.indexOf(obsoletePeriod) - 1);
        setPeriodBounds(previousPeriod, previousPeriod.getFromDate(), obsoletePeriod.getPreviousToDateBeforeChargeback());
        deletePeriodsAfter(periods, previousPeriod);
        final boolean hasOutstandingBalance = hasOutstandingBalance(loan);
        if (hasOutstandingBalance && previousPeriod.getBaseMinPaymentAmount() != null) {
            // The loan is not paid off in this period any more, so the cap of the payoff does not apply.
            previousPeriod
                    .setMinPaymentAmount(MathUtil.add(previousPeriod.getBaseMinPaymentAmount(), previousPeriod.getChargebackAmount()));
        }
        repository.saveAndFlush(previousPeriod);
        final boolean started = startPeriodsAtChargebacks(loan, breachOpt.get(), obsoleteFromDate);
        // The undo of a chargeback can pay the loan off again. Then the schedule stops where it stopped before.
        reprocessBreachSchedule(loan, nearBreachBaseline, started || hasOutstandingBalance);
        log.debug("Removed the breach schedule periods from {} on for WC loan {}: no chargeback after maturity on that date",
                obsoleteFromDate, loan.getId());
    }

    private boolean hasOutstandingBalance(final WorkingCapitalLoan loan) {
        return balanceRepository.findByWcLoan_Id(loan.getId()).filter(balance -> MathUtil.isGreaterThanZero(balance.getTotalOutstanding()))
                .isPresent();
    }

    @Override
    public void syncChargebackAmounts(final WorkingCapitalLoan loan) {
        if (!chargebackRaisesMinimumPayment(loan) || isBreachEvaluationDisabled(loan.getId())) {
            return;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = WorkingCapitalLoanNearBreachBaseline.of(periods, businessDate);
        if (!updateChargebackAmounts(loan, periods, businessDate)) {
            return;
        }
        repository.saveAllAndFlush(periods);
        recalculatePastDueAmount(loan);
        nearBreachRederivation.rederiveSince(loan, periods, nearBreachBaseline, false);
    }

    /**
     * Writes the chargeback amount of each period and changes its minimum payment by the same amount. The caller must
     * invoke {@link #recalculatePastDueAmount(WorkingCapitalLoan)} afterwards, which applies the caps again.
     *
     * @return whether a period changed
     */
    private boolean updateChargebackAmounts(final WorkingCapitalLoan loan, final List<WorkingCapitalLoanBreachSchedule> periods,
            final LocalDate businessDate) {
        if (periods.isEmpty() || !chargebackRaisesMinimumPayment(loan)) {
            return false;
        }
        final List<TransactionDateAndAmountHolder> chargebacks = transactionRepository.findActiveChargebackAmounts(loan.getId());
        boolean changed = false;
        for (final WorkingCapitalLoanBreachSchedule period : periods) {
            final BigDecimal chargebackAmount = TransactionDateAndAmountHolder.sumBetween(chargebacks, period.getFromDate(),
                    period.getToDate());
            final BigDecimal change = chargebackAmount.subtract(MathUtil.nullToZero(period.getChargebackAmount()));
            if (change.signum() == 0) {
                continue;
            }
            period.setChargebackAmount(chargebackAmount);
            period.setMinPaymentAmount(MathUtil.nullToZero(period.getMinPaymentAmount()).add(change).max(BigDecimal.ZERO));
            recalculateOutstanding(period);
            recomputeBreach(period, businessDate);
            changed = true;
        }
        return changed;
    }

    private boolean chargebackRaisesMinimumPayment(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        return details != null && details.isChargebackRaisesBreachMinimumPayment();
    }

    private void recalculateOutstanding(final WorkingCapitalLoanBreachSchedule period) {
        period.setOutstandingAmount(MathUtil.subtract(period.getMinPaymentAmount(), period.getPaidAmount()).max(BigDecimal.ZERO));
    }

    @Override
    public boolean evaluateBreach(final WorkingCapitalLoan loan, final LocalDate businessDate) {
        // Sweep every expired period, not just the one covering the business date: with a LOAN_CREATION anchor the
        // first period can expire before the first COB touches the loan, so a single-period lookup would leave it
        // unbreached.
        return evaluateExpiredBreaches(loan, businessDate);
    }

    @Override
    public List<WorkingCapitalLoanBreachScheduleData> retrieveBreachSchedule(final Long loanId) {
        if (!loanRepository.existsById(loanId)) {
            throw new WorkingCapitalLoanNotFoundException(loanId);
        }
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loanId);
        return mapper.toDataList(periods);
    }

    @Override
    public void replayForBreachAction(final WorkingCapitalLoan loan, final WorkingCapitalLoanBreachAction action) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty()) {
            log.warn("No breach configuration found for WC loan {}, the {} leaves the schedule as it is", loan.getId(), action.getAction());
            return;
        }
        if (isBreachEvaluationDisabled(loan.getId())) {
            log.debug("Skipping breach schedule replay for WC loan {} - breach evaluation is disabled", loan.getId());
            return;
        }
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        if (periods.isEmpty()) {
            return;
        }
        replayPeriodsFrom(loan, breachOpt.get(), periods, replayStartPeriod(loan.getId(), action, periods));
    }

    @Override
    public void recalculateMinimumPayment(final WorkingCapitalLoan loan) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty() || isBreachEvaluationDisabled(loan.getId())) {
            return;
        }
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        if (periods.isEmpty()) {
            return;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final int currentPeriodNumber = periods.stream() //
                .filter(period -> !DateUtils.isBefore(period.getToDate(), businessDate)) //
                .findFirst() //
                .map(WorkingCapitalLoanBreachSchedule::getPeriodNumber) //
                .orElseGet(() -> periods.getLast().getPeriodNumber() + 1);
        replayPeriodsFrom(loan, breachOpt.get(), periods, currentPeriodNumber);
    }

    /**
     * Rebuilds the geometry of the periods from {@code firstPeriodNumber} on, in one forward walk over the recorded
     * actions.
     *
     * Each period takes the natural length of the parameters governing it, then the pauses it meets, then the cut of a
     * restart reset landing inside it, and its demand is rewritten when those parameters resolve to a different amount.
     * The order is the rule itself: a pause moves the due date out, and a reset that lands on the period it re-dated
     * takes the days back, because the reset date is a hard boundary and the restarted period starts on it.
     *
     * A chargeback after the maturity date is a hard boundary too. The payoff settled the periods before it, so the
     * replay starts at the earliest on the period that the last such chargeback started.
     */
    private void replayPeriodsFrom(final WorkingCapitalLoan loan, final WorkingCapitalBreach breach,
            final List<WorkingCapitalLoanBreachSchedule> periods, final int requestedFirstPeriodNumber) {
        final Optional<WorkingCapitalLoanBreachSchedule> startedByChargeback = lastPeriodStartedByChargeback(periods);
        final int firstPeriodNumber = startedByChargeback.map(WorkingCapitalLoanBreachSchedule::getPeriodNumber)
                .filter(periodNumber -> periodNumber > requestedFirstPeriodNumber).orElse(requestedFirstPeriodNumber);
        final List<WorkingCapitalLoanBreachSchedule> replayed = periods.stream()
                .filter(period -> period.getPeriodNumber() >= firstPeriodNumber).toList();
        if (replayed.isEmpty()) {
            applyActiveResetFlags(loan.getId(), periods);
            repository.saveAll(periods);
            recalculatePastDueAmount(loan);
            return;
        }
        final List<WorkingCapitalLoanBreachAction> reschedules = reschedulesOnTheTimeline(loan.getId());
        final List<WorkingCapitalLoanPausePeriod> effectivePauses = findEffectivePauses(loan.getId());
        final List<LocalDate> restartResetDates = activeRestartResetDates(loan.getId());
        final List<LocalDate> fixedFromDates = new ArrayList<>(restartResetDates);
        startedByChargeback.map(WorkingCapitalLoanBreachSchedule::getFromDate).ifPresent(fixedFromDates::add);
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = WorkingCapitalLoanNearBreachBaseline.of(periods, businessDate);
        LocalDate fromDate = replayed.getFirst().getFromDate();
        for (final WorkingCapitalLoanBreachSchedule period : replayed) {
            final EffectiveBreachRescheduleParams params = paramsOverPeriod(loan, breach, reschedules, period.getPeriodNumber(), fromDate);
            period.setFromDate(fromDate);
            period.setToDate(naturalToDate(loan, period.getPeriodNumber(), fromDate, params));
            applyRecordedPauses(period, effectivePauses, fixedFromDates);
            closeAtRestartReset(period, restartResetDates);
            applyResolvedDemand(period, calculateMinPaymentAmount(loan, params));
            recomputeBreach(period, businessDate);
            fromDate = period.getToDate().plusDays(1);
        }
        // The new period dates can move a chargeback to a different period.
        updateChargebackAmounts(loan, periods, businessDate);
        applyActiveResetFlags(loan.getId(), periods);
        repository.saveAll(periods);
        recalculatePastDueAmount(loan);
        nearBreachRederivation.rederiveSince(loan, periods, nearBreachBaseline, false);
        log.debug("Replayed breach schedule periods {}..{} of WC loan {} over {} effective pauses", firstPeriodNumber,
                replayed.getLast().getPeriodNumber(), loan.getId(), effectivePauses.size());
    }

    private static Optional<WorkingCapitalLoanBreachSchedule> lastPeriodStartedByChargeback(
            final List<WorkingCapitalLoanBreachSchedule> periods) {
        return periods.stream().filter(WorkingCapitalLoanBreachSchedule::isStartedByChargeback).reduce((first, second) -> second);
    }

    /**
     * The first period the replay has to touch: the one the action lands on.
     *
     * An action only reaches the period holding its date and the ones after it, so when nothing on the timeline comes
     * after it the earlier periods cannot have moved and replaying them would only risk re-dating settled history.
     * Behind an action that was already recorded the schedule is rebuilt from the start instead: the actions after it
     * have to be re-derived over the geometry it changes.
     *
     * An action dated past the end of the schedule lands on no period at all. It is left to the generation, which
     * applies the same rules to the periods it creates - taking the last, already expired period as the landing one
     * would re-date it under parameters that were not in force while it ran.
     *
     * An action dated in the gap before a period that a chargeback after the maturity date started lands on that
     * period.
     */
    private int replayStartPeriod(final Long loanId, final WorkingCapitalLoanBreachAction action,
            final List<WorkingCapitalLoanBreachSchedule> periods) {
        if (!isLastOnTheTimeline(loanId, action)) {
            return FIRST_PERIOD_NUMBER;
        }
        return periods.stream() //
                .filter(period -> !DateUtils.isAfter(action.getStartDate(), period.getToDate())) //
                .findFirst() //
                .map(WorkingCapitalLoanBreachSchedule::getPeriodNumber) //
                .orElseGet(() -> periods.getLast().getPeriodNumber() + 1);
    }

    private boolean isLastOnTheTimeline(final Long loanId, final WorkingCapitalLoanBreachAction action) {
        final List<WorkingCapitalLoanBreachAction> ordered = WorkingCapitalLoanActiveBreachResetResolver
                .chronological(breachActionRepository.findByWorkingCapitalLoanIdOrderById(loanId));
        return !ordered.isEmpty() && Objects.equals(ordered.getLast().getId(), action.getId());
    }

    /**
     * Writes the demand of a period when the parameters governing it resolve to a different amount. A replay that
     * changed nothing leaves the period exactly as it found it, so it stays idempotent. The chargebacks of the period
     * are added to the resolved demand.
     */
    private void applyResolvedDemand(final WorkingCapitalLoanBreachSchedule period, final BigDecimal minPaymentAmount) {
        if (!MathUtil.isEqualTo(period.getBaseMinPaymentAmount(), minPaymentAmount)) {
            period.setBaseMinPaymentAmount(minPaymentAmount);
            period.setMinPaymentAmount(MathUtil.add(minPaymentAmount, period.getChargebackAmount()));
            recalculateOutstanding(period);
        }
    }

    void splitPeriodAtReset(final WorkingCapitalLoan loan, final LocalDate resetDate) {
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final Optional<WorkingCapitalLoanBreachSchedule> anchorOpt = WorkingCapitalLoanBreachScheduleEvaluationUtils
                .resolveEvaluationPeriod(periods, resetDate);
        if (anchorOpt.isEmpty()) {
            log.debug("No breach schedule period to split at reset date {} for WC loan {}", resetDate, loan.getId());
            return;
        }
        final WorkingCapitalLoanBreachSchedule anchor = anchorOpt.get();
        if (DateUtils.isAfter(resetDate, anchor.getFromDate())) {
            setPeriodBounds(anchor, anchor.getFromDate(), resetDate.minusDays(1));
        }
        deletePeriodsAfter(periods, anchor);
        generateNextPeriodIfNeeded(loan, resetDate);
        log.debug("Split breach schedule period {} of WC loan {} at the reset date {}", anchor.getPeriodNumber(), loan.getId(), resetDate);
    }

    void restoreSplitPeriod(final WorkingCapitalLoan loan, final WorkingCapitalLoanBreachAction undoneReset) {
        final Optional<WorkingCapitalBreach> breachOpt = getBreachConfig(loan);
        if (breachOpt.isEmpty()) {
            log.warn("No breach configuration found for WC loan {}, the undo of the reset dated {} leaves the schedule as it is",
                    loan.getId(), undoneReset.getStartDate());
            return;
        }
        final LocalDate resetDate = undoneReset.getStartDate();
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        if (lastPeriodStartedByChargeback(periods).filter(period -> !DateUtils.isBefore(period.getFromDate(), resetDate)).isPresent()) {
            // The payoff settled the periods before the chargeback, and the chargeback period keeps its start date.
            log.debug("The reset dated {} is not after the last chargeback after maturity of WC loan {}, nothing to restore", resetDate,
                    loan.getId());
            return;
        }
        final Optional<WorkingCapitalLoanBreachSchedule> anchorOpt = WorkingCapitalLoanBreachScheduleEvaluationUtils
                .resolveEvaluationPeriod(periods, resetDate.minusDays(1));
        if (anchorOpt.isEmpty()) {
            log.debug("The reset dated {} started the breach schedule of WC loan {}, nothing to restore", resetDate, loan.getId());
            return;
        }
        final WorkingCapitalLoanBreachSchedule anchor = anchorOpt.get();
        final EffectiveBreachRescheduleParams params = resolveEffectiveRescheduleParams(loan.getId(), breachOpt.get(), undoneReset.getId());
        final LocalDate naturalToDate = naturalToDate(loan, anchor.getPeriodNumber(), anchor.getFromDate(), params);
        // Unlike the reschedules, every pause applies: a pause re-dates all periods whenever it is recorded. The resets
        // still active after the undo keep the start of the period they restarted in place.
        final WorkingCapitalLoanPeriodBounds bounds = WorkingCapitalLoanBreachPauseUtils.applyPauses(anchor.getFromDate(), naturalToDate,
                findEffectivePauses(loan.getId()), activeRestartResetDates(loan.getId()));
        if (anchor.getToDate().equals(bounds.toDate())) {
            log.debug("The reset dated {} did not split a period of WC loan {}, nothing to restore", resetDate, loan.getId());
            return;
        }
        setPeriodBounds(anchor, bounds.fromDate(), bounds.toDate());
        deletePeriodsAfter(periods, anchor);
        log.debug("Restored breach schedule period {} of WC loan {} to {} after the undo of the reset dated {}", anchor.getPeriodNumber(),
                loan.getId(), anchor.getToDate(), resetDate);
    }

    private void deletePeriodsAfter(final List<WorkingCapitalLoanBreachSchedule> periods, final WorkingCapitalLoanBreachSchedule anchor) {
        final List<WorkingCapitalLoanBreachSchedule> laterPeriods = periods.stream()
                .filter(period -> period.getPeriodNumber() > anchor.getPeriodNumber()).toList();
        if (laterPeriods.isEmpty()) {
            return;
        }
        repository.deleteAll(laterPeriods);
        // The deletes must reach the database before the regeneration inserts the replacement periods: Hibernate orders
        // inserts ahead of deletes within a flush, which makes the reused period numbers collide with the
        // uc_wc_breach_schedule_loan_period unique constraint.
        repository.flush();
    }

    @Override
    public void splitPeriodAtResetAndReprocess(final WorkingCapitalLoan loan, final LocalDate resetDate) {
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = nearBreachBaseline(loan);
        splitPeriodAtReset(loan, resetDate);
        reprocessBreachSchedule(loan, nearBreachBaseline);
    }

    @Override
    public void restoreSplitPeriodAndReprocess(final WorkingCapitalLoan loan, final WorkingCapitalLoanBreachAction undoneReset) {
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = nearBreachBaseline(loan);
        restoreSplitPeriod(loan, undoneReset);
        reprocessBreachSchedule(loan, nearBreachBaseline);
    }

    @Override
    public void reprocessBreachSchedule(final WorkingCapitalLoan loan) {
        reprocessBreachSchedule(loan, null);
    }

    /**
     * Reprocesses the breach schedule against the near breach state of {@code baselineBeforeRebuild}, or of the
     * schedule as loaded here when the caller did not rebuild it first.
     */
    private void reprocessBreachSchedule(final WorkingCapitalLoan loan, final WorkingCapitalLoanNearBreachBaseline baselineBeforeRebuild) {
        reprocessBreachSchedule(loan, baselineBeforeRebuild, true);
    }

    private void reprocessBreachSchedule(final WorkingCapitalLoan loan, final WorkingCapitalLoanNearBreachBaseline baselineBeforeRebuild,
            final boolean generatePeriods) {
        if (isBreachEvaluationDisabled(loan.getId())) {
            log.debug("Skipping breach schedule reprocessing for WC loan {} - breach evaluation is disabled", loan.getId());
            return;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        if (generatePeriods) {
            generateNextPeriodIfNeeded(loan, businessDate);
        }
        final List<WorkingCapitalLoanBreachSchedule> breachPeriods = repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId());
        final WorkingCapitalLoanNearBreachBaseline nearBreachBaseline = baselineBeforeRebuild != null ? baselineBeforeRebuild
                : WorkingCapitalLoanNearBreachBaseline.of(breachPeriods, businessDate);
        updateChargebackAmounts(loan, breachPeriods, businessDate);
        resetAllPeriodsForReprocessing(breachPeriods);
        applyActiveResetFlags(loan.getId(), breachPeriods);

        final List<TransactionDateAndAmountHolder> transactionDateAndAmountHolderList = transactionRepository
                .fetchTransactionDateAndAmount(loan.getId(), LoanTransactionType.getRepaymentLikeTransactionTypes());
        if (transactionDateAndAmountHolderList.isEmpty()) {
            breachPeriods.forEach(period -> recomputeBreach(period, businessDate));
        } else {
            breachPeriods.forEach(period -> {
                BigDecimal sumAmount = transactionDateAndAmountHolderList.stream().parallel().filter(
                        holder -> DateUtils.isDateInRangeInclusive(holder.transactionDate(), period.getFromDate(), period.getToDate()))
                        .map(TransactionDateAndAmountHolder::transactionAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                applyRepayment(period, sumAmount, loan.getId());
            });
            evaluateExpiredPeriods(breachPeriods, businessDate);
        }
        recalculatePastDueAmount(loan);
        nearBreachRederivation.rederiveSince(loan, breachPeriods, nearBreachBaseline, true);
    }

    private void resetAllPeriodsForReprocessing(final List<WorkingCapitalLoanBreachSchedule> periods) {
        for (final WorkingCapitalLoanBreachSchedule period : periods) {
            period.setPaidAmount(BigDecimal.ZERO);
            period.setOutstandingAmount(period.getMinPaymentAmount());
            period.setBreach(null);
        }
    }

    private WorkingCapitalLoanNearBreachBaseline nearBreachBaseline(final WorkingCapitalLoan loan) {
        return WorkingCapitalLoanNearBreachBaseline.of(repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId()),
                DateUtils.getBusinessLocalDate());
    }

    private void evaluateExpiredPeriods(List<WorkingCapitalLoanBreachSchedule> breachPeriods, LocalDate businessDate) {
        breachPeriods.stream() //
                .filter(period -> period.getBreach() == null) //
                .filter(period -> DateUtils.isBefore(period.getToDate(), businessDate)) //
                .toList().forEach(period -> {
                    boolean criteriaMet = period.getMinPaymentAmount().compareTo(period.getPaidAmount()) > 0;
                    period.setBreach(criteriaMet);
                });
    }

    private void recomputeBreach(final WorkingCapitalLoanBreachSchedule period, final LocalDate businessDate) {
        if (period.getOutstandingAmount().compareTo(BigDecimal.ZERO) == 0) {
            period.setBreach(false);
        } else if (businessDate.isAfter(period.getToDate())) {
            period.setBreach(true);
        } else {
            period.setBreach(null);
        }
    }

    private List<WorkingCapitalLoanPausePeriod> findEffectivePauses(final Long loanId) {
        return WorkingCapitalLoanBreachPauseUtils.toEffectivePauses(breachActionRepository.findByWorkingCapitalLoanIdOrderById(loanId));
    }

    private void applyRecordedPauses(final WorkingCapitalLoanBreachSchedule period, final List<WorkingCapitalLoanPausePeriod> pauses,
            final List<LocalDate> restartResetDates) {
        final WorkingCapitalLoanPeriodBounds bounds = WorkingCapitalLoanBreachPauseUtils.applyPauses(period.getFromDate(),
                period.getToDate(), pauses, restartResetDates);
        setPeriodBounds(period, bounds.fromDate(), bounds.toDate());
    }

    private void setPeriodBounds(final WorkingCapitalLoanBreachSchedule period, final LocalDate fromDate, final LocalDate toDate) {
        period.setFromDate(fromDate);
        period.setToDate(toDate);
        period.setNumberOfDays(inclusiveDays(fromDate, toDate));
    }

    private static int inclusiveDays(final LocalDate fromDate, final LocalDate toDate) {
        return (int) ChronoUnit.DAYS.between(fromDate, toDate) + 1;
    }

    private WorkingCapitalLoanBreachSchedule createPeriod(final WorkingCapitalLoan loan, final int periodNumber, final LocalDate fromDate,
            final LocalDate toDate, final BigDecimal minPaymentAmount) {
        final WorkingCapitalLoanBreachSchedule period = new WorkingCapitalLoanBreachSchedule();
        period.setLoan(loan);
        period.setPeriodNumber(periodNumber);
        setPeriodBounds(period, fromDate, toDate);
        period.setBaseMinPaymentAmount(minPaymentAmount);
        period.setMinPaymentAmount(minPaymentAmount);
        period.setPaidAmount(BigDecimal.ZERO);
        period.setOutstandingAmount(minPaymentAmount);
        period.setNearBreach(null);
        period.setBreach(null);
        return period;
    }

    private Optional<WorkingCapitalBreach> getBreachConfig(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        if (details == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(details.getBreach());
    }

    /**
     * Only the first period carries the breach grace days; every path that re-dates a period must agree on this or the
     * undo restore drifts by the grace days, which is why the rule itself lives in
     * {@link WorkingCapitalLoanBreachScheduleEvaluationUtils#calculateNaturalToDate} and is shared with the reschedule
     * validator.
     */
    private LocalDate naturalToDate(final WorkingCapitalLoan loan, final int periodNumber, final LocalDate fromDate,
            final EffectiveBreachRescheduleParams params) {
        return WorkingCapitalLoanBreachScheduleEvaluationUtils.calculateNaturalToDate(fromDate, periodNumber, params.frequency(),
                params.frequencyType(), getBreachGraceDays(loan));
    }

    /**
     * Closes a period the day before a reset that restarted the schedule, when the reset date falls inside it.
     *
     * A restart reset cuts its period short and starts a new one on the reset date, and that cut is not recoverable
     * from the frequency alone. Rebuilding the geometry from the natural lengths only would stretch the cut period back
     * to full length and swallow the period the reset started, which also moves the reset flag onto the merged period
     * and un-evaluates a breach that was already settled.
     *
     * The cut runs after the pauses, not before: a pause recorded inside the period before the reset extends that
     * period again on every replay, and a cut applied first would simply be re-opened by it. The reset date is a hard
     * boundary, so the paused days that would push the period past it are dropped rather than carried over: the
     * restarted period begins on the reset date and only the pauses reaching into it move its own end date.
     */
    private void closeAtRestartReset(final WorkingCapitalLoanBreachSchedule period, final List<LocalDate> restartResetDates) {
        restartResetDates.stream() //
                .filter(resetDate -> resetDate.isAfter(period.getFromDate()) && !resetDate.isAfter(period.getToDate())) //
                .min(Comparator.naturalOrder()) //
                .ifPresent(resetDate -> setPeriodBounds(period, period.getFromDate(), resetDate.minusDays(1)));
    }

    /**
     * Start dates of the active resets that restarted the schedule. A reset always falls inside an existing period and
     * splits it on the spot, so the generation never has to cut: only the replay, which rebuilds a period the reset
     * already cut, has to put the cut back. The generation, the replay and the undo restore all still need the dates to
     * keep the start of a restarted period in place under a pause.
     */
    private List<LocalDate> activeRestartResetDates(final Long loanId) {
        return activeBreachResetResolver.activeRestartResetDates(loanId);
    }

    private Integer getBreachGraceDays(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        return (details == null || details.getBreachGraceDays() == null) ? 0 : details.getBreachGraceDays();
    }

    private Optional<LocalDate> resolveBreachAnchorDate(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        final WorkingCapitalLoanBreachStartType breachStartType = (details == null || details.getBreachStartType() == null)
                ? WorkingCapitalLoanBreachStartType.DISBURSEMENT
                : details.getBreachStartType();
        if (WorkingCapitalLoanBreachStartType.LOAN_CREATION.equals(breachStartType)) {
            return Optional.ofNullable(loan.getSubmittedOnDate());
        }
        return loanRepository.findFirstActualDisbursementDate(loan.getId());
    }

    private BigDecimal calculateMinPaymentAmount(final WorkingCapitalLoan loan, final EffectiveBreachRescheduleParams params) {
        final BigDecimal breachAmount = params.minimumPayment();
        if (breachAmount == null) {
            return BigDecimal.ZERO;
        }
        if (WorkingCapitalBreachAmountCalculationType.FLAT.equals(params.minimumPaymentType())) {
            return breachAmount;
        }
        final BigDecimal principal = loan.getApprovedPrincipal();
        if (principal == null) {
            return BigDecimal.ZERO;
        }
        final BigDecimal discount = loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getDiscount() : null;
        final BigDecimal base = discount != null ? principal.add(discount) : principal;
        final BigDecimal rawAmount = MathUtil.percentageOf(base, breachAmount, MoneyHelper.getMathContext());
        return Money.of(loan.getCurrency(), rawAmount).getAmount();
    }

    private EffectiveBreachRescheduleParams resolveEffectiveRescheduleParams(final Long loanId, final WorkingCapitalBreach breach) {
        return resolveEffectiveRescheduleParams(loanId, breach, null);
    }

    private EffectiveBreachRescheduleParams resolveEffectiveRescheduleParams(final Long loanId, final WorkingCapitalBreach breach,
            final Long beforeActionId) {
        final List<WorkingCapitalLoanBreachAction> reschedules = reschedulesOnTheTimeline(loanId).stream()
                .filter(action -> beforeActionId == null || action.getId() < beforeActionId).toList();
        return effectiveParamsAsOf(breach, reschedules, null);
    }

    /** The recorded reschedules on their own timeline, earliest first. */
    private List<WorkingCapitalLoanBreachAction> reschedulesOnTheTimeline(final Long loanId) {
        return WorkingCapitalLoanActiveBreachResetResolver.chronological(breachActionRepository
                .findByWorkingCapitalLoanIdAndActionOrderByIdDesc(loanId, WorkingCapitalLoanBreachActionType.RESCHEDULE));
    }

    /**
     * The parameters governing a period: the ones in force when it opens, then the latest reschedule landing inside the
     * span they would give it.
     *
     * A reschedule settles the period it falls in, the way a reset does, and every period after it. A period that
     * closed before it therefore keeps the parameters of its own time - resolving the whole schedule against the latest
     * reschedule instead would re-date periods that expired under an earlier frequency.
     */
    private EffectiveBreachRescheduleParams paramsOverPeriod(final WorkingCapitalLoan loan, final WorkingCapitalBreach breach,
            final List<WorkingCapitalLoanBreachAction> reschedules, final int periodNumber, final LocalDate fromDate) {
        final EffectiveBreachRescheduleParams atOpening = effectiveParamsAsOf(breach, reschedules, fromDate);
        return effectiveParamsAsOf(breach, reschedules, naturalToDate(loan, periodNumber, fromDate, atOpening));
    }

    /**
     * The parameters in force on a date, or the latest recorded ones when no date is given. The payment and the
     * frequency are resolved independently: a reschedule can carry either group on its own and leaves the other as it
     * was.
     */
    private EffectiveBreachRescheduleParams effectiveParamsAsOf(final WorkingCapitalBreach breach,
            final List<WorkingCapitalLoanBreachAction> reschedulesOnTheTimeline, final LocalDate asOf) {
        final List<WorkingCapitalLoanBreachAction> inForce = reschedulesOnTheTimeline.stream()
                .filter(action -> asOf == null || !DateUtils.isAfter(action.getStartDate(), asOf)).toList().reversed();
        final Optional<WorkingCapitalLoanBreachAction> latestWithPayment = inForce.stream()
                .filter(action -> action.getMinimumPayment() != null).findFirst();
        final Optional<WorkingCapitalLoanBreachAction> latestWithFrequency = inForce.stream()
                .filter(action -> action.getFrequency() != null).findFirst();

        return new EffectiveBreachRescheduleParams(
                latestWithPayment.map(WorkingCapitalLoanBreachAction::getMinimumPayment).orElse(breach.getBreachAmount()),
                latestWithPayment.map(WorkingCapitalLoanBreachAction::getMinimumPaymentType)
                        .or(() -> Optional.ofNullable(breach.getBreachAmountCalculationType()))
                        .orElse(WorkingCapitalBreachAmountCalculationType.PERCENTAGE),
                latestWithFrequency.map(WorkingCapitalLoanBreachAction::getFrequency).orElse(breach.getBreachFrequency()),
                latestWithFrequency.map(WorkingCapitalLoanBreachAction::getFrequencyType).orElse(breach.getBreachFrequencyType()));
    }

    private boolean evaluateExpiredBreaches(final WorkingCapitalLoan loan, final LocalDate businessDate) {
        if (isBreachEvaluationDisabled(loan.getId())) {
            return false;
        }
        final List<WorkingCapitalLoanBreachSchedule> periods = repository
                .findByLoanIdAndBreachIsNullAndToDateLessThanEqualOrderByPeriodNumberAsc(loan.getId(), businessDate);
        boolean evaluated = false;
        for (final WorkingCapitalLoanBreachSchedule period : periods) {
            if (evaluateBreachOnDate(period, businessDate)) {
                repository.saveAndFlush(period);
                evaluated = true;
            }
        }
        return evaluated;
    }

    /**
     * While a Breach Disable is active the breach schedule is neither evaluated nor updated; the enable recalculates
     * every period as if the loan had never been disabled.
     */
    private boolean isBreachEvaluationDisabled(final Long loanId) {
        return breachActionRepository.isBreachDisabled(loanId);
    }

    @Override
    public void applyActiveResetFlags(final WorkingCapitalLoan loan) {
        applyActiveResetFlags(loan.getId(), repository.findByLoanIdOrderByPeriodNumberAsc(loan.getId()));
    }

    private void applyActiveResetFlags(final Long loanId, final List<WorkingCapitalLoanBreachSchedule> periods) {
        WorkingCapitalLoanBreachScheduleEvaluationUtils.applyResetFlags(periods, activeBreachResetResolver.activeResets(loanId));
    }

    @Override
    public void recalculatePastDueAmount(final WorkingCapitalLoan loan) {
        recalculatePastDueAmount(loan.getId());
    }

    private void recalculatePastDueAmount(final Long loanId) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        if (isBreachEvaluationDisabled(loanId)) {
            log.debug("Skipping breach past due recalculation for WC loan {} - breach evaluation is disabled", loanId);
            return;
        }
        final Optional<WorkingCapitalLoanBalance> balanceOpt = balanceRepository.findByWcLoan_Id(loanId);
        if (balanceOpt.isEmpty()) {
            return;
        }
        final List<WorkingCapitalLoanBreachSchedule> periods = repository.findByLoanIdOrderByPeriodNumberAsc(loanId);
        capLastPeriodToRemainingBalance(loanId, periods, balanceOpt.get(), businessDate);
        Optional<WorkingCapitalLoanBreachSchedule> lastResetPeriod = periods.stream().filter(WorkingCapitalLoanBreachSchedule::isReset)
                .reduce((a, b) -> b);
        final BigDecimal pastDueAmount;
        if (lastResetPeriod.isPresent()) {
            pastDueAmount = periods.subList(periods.indexOf(lastResetPeriod.get()), periods.size()).stream()
                    .filter(period -> !period.getToDate().isAfter(businessDate)).map(WorkingCapitalLoanBreachSchedule::getOutstandingAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).max(BigDecimal.ZERO);
        } else {
            pastDueAmount = periods.stream().filter(period -> !period.getToDate().isAfter(businessDate))
                    .map(WorkingCapitalLoanBreachSchedule::getOutstandingAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .max(BigDecimal.ZERO);
        }

        final WorkingCapitalLoanBalance balance = balanceOpt.get();
        final boolean changed = !MathUtil.isEqualTo(balance.getBreachPastDueAmount(), pastDueAmount);
        balance.setBreachPastDueAmount(pastDueAmount);

        log.debug("Recalculated breach past due amount for WC loan {}: {}", loanId, pastDueAmount);
        if (changed) {
            balanceRepository.saveAndFlush(balance);
            businessEventNotifierService
                    .notifyPostBusinessEvent(new WorkingCapitalLoanBreachPastDueChangeBusinessEvent(balance.getWcLoan()));
        }
    }

    /**
     * Caps the open period's minimum payment at what the customer can still owe against it - what they have already
     * paid into it plus the loan's remaining principal. In the last period of a loan the calculated minimum payment can
     * exceed what is still owed, and a period must never demand more than the balance.
     *
     * <p>
     * The cap is always derived from {@code baseMinPaymentAmount} plus the chargebacks of the period, never from the
     * possibly already-capped {@code minPaymentAmount}, so it is idempotent and lifts again on its own - up to the
     * calculated minimum payment - when the balance grows. The base is left untouched here; it is written only where
     * the minimum payment is calculated or rescheduled.
     *
     * <p>
     * The remaining principal includes any principal adjustment re-injected by an over-refunding credit balance refund,
     * which is how such an adjustment reaches the breach schedule. It is deliberately global: the adjustment is not
     * attributed to a period of its own.
     *
     * <p>
     * Only the still-open last period is capped. Once a period has expired its demand was settled by the balance of its
     * own time, so the cap it carried at expiry stands - re-capping it against today's balance would erase historical
     * breaches as soon as the loan is repaid.
     */
    private void capLastPeriodToRemainingBalance(final Long loanId, final List<WorkingCapitalLoanBreachSchedule> periods,
            final WorkingCapitalLoanBalance balance, final LocalDate businessDate) {
        if (periods.isEmpty()) {
            return;
        }
        final WorkingCapitalLoanBreachSchedule lastPeriod = periods.getLast();
        if (DateUtils.isBefore(lastPeriod.getToDate(), businessDate)) {
            return;
        }
        // A period predating the base column carries no base to restore from; its current minimum payment is the best
        // available stand-in. The Liquibase backfill means this only applies to rows written before the upgrade.
        final BigDecimal uncappedMinPaymentAmount = lastPeriod.getBaseMinPaymentAmount() != null
                ? MathUtil.add(lastPeriod.getBaseMinPaymentAmount(), lastPeriod.getChargebackAmount())
                : MathUtil.nullToZero(lastPeriod.getMinPaymentAmount());
        final BigDecimal paidAmount = MathUtil.nullToZero(lastPeriod.getPaidAmount());
        final BigDecimal cap = MathUtil.add(paidAmount, MathUtil.nullToZero(balance.getPrincipalOutstanding()));
        final BigDecimal cappedMinPaymentAmount = uncappedMinPaymentAmount.min(cap);

        lastPeriod.setMinPaymentAmount(cappedMinPaymentAmount);
        lastPeriod.setOutstandingAmount(MathUtil.subtract(cappedMinPaymentAmount, paidAmount).max(BigDecimal.ZERO));
        recomputeBreach(lastPeriod, businessDate);
        if (cappedMinPaymentAmount.compareTo(uncappedMinPaymentAmount) < 0) {
            log.debug("Capped Breach Schedule period {} minimum payment from {} to {} for WC loan {} - remaining principal {}",
                    lastPeriod.getPeriodNumber(), uncappedMinPaymentAmount, cappedMinPaymentAmount, loanId,
                    balance.getPrincipalOutstanding());
        }
    }
}
