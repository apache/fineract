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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.accounting.WorkingCapitalLoanAccountingProcessor;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanLifecycleStateMachine;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionComparator;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargePaidByRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionAllocationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanTransactionProcessor {

    private final WorkingCapitalLoanChargeRepository chargeRepository;
    private final WorkingCapitalLoanBalanceRepository balanceRepository;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanTransactionAllocationRepository allocationRepository;
    private final WorkingCapitalLoanChargePaidByRepository chargePaidByRepository;
    private final WorkingCapitalLoanTransactionAllocator transactionAllocator;
    private final WorkingCapitalLoanTransactionReprocessingService transactionReprocessingService;
    private final WorkingCapitalLoanAmortizationScheduleWriteService amortizationScheduleWriteService;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final WorkingCapitalLoanDelinquencyRangeScheduleService delinquencyRangeScheduleService;
    private final WorkingCapitalLoanLifecycleStateMachine stateMachine;
    private final WorkingCapitalLoanDiscountFeeAmortizationService discountFeeAmortizationService;
    private final WorkingCapitalLoanChargeAccrualService chargeAccrualService;
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final WorkingCapitalLoanTransactionFinder transactionFinder;

    /**
     * Books a repayment-like transaction: allocation, balance, amortization schedule, delinquency range schedule,
     * journal entries, breach schedule and the status transition with what depends on it.
     * <p>
     * Delinquency is not classified here. The caller saves the loan and then passes the returned mode to
     * {@link WorkingCapitalLoanDelinquencyClassificationService#classifyDelinquencyOnFinalState}, so classification
     * sees the status this transaction leaves the loan in.
     *
     * @return the delinquency classification the transaction owes: {@code ALWAYS} when the delinquency range schedule
     *         was rebuilt, {@code INSTANT} when the repayment was applied to it in place
     */
    public WorkingCapitalLoanDelinquencyClassificationMode processRepaymentLikeTransaction(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction transaction, final LocalDate transactionDate, final BigDecimal transactionAmount) {
        final Long loanId = loan.getId();
        final List<WorkingCapitalLoanCharge> charges = chargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(loanId);
        final boolean backdated = !isLastMonetaryAction(transaction);

        final WorkingCapitalLoanBalance balance = balanceRepository.findByWcLoan_Id(loanId)
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));

        final boolean isLoanOverpaidWithCurrentTransaction = MathUtil.isGreaterThanZero(balance.getOverpaymentAmount())
                || transactionAmount.compareTo(balance.getPrincipalOutstanding()) > 0;

        // A backdated transaction that can reshuffle later allocations is handed straight to reprocessing, which
        // allocates this transaction as part of the replay. Charges reshuffle across the whole history (full rebuild);
        // charge-free overpayment reshuffles only from the insertion point on (suffix rebuild). A money-mover before an
        // active charge-off also goes through reprocessing so the charge-off snapshot and routing can be restated, and
        // so does one before an active chargeback, whose split depends on the overpayment in front of it.
        // Either way, computing an incremental allocation first would only be rewound and redone.
        final boolean affectsChargeOffSnapshot = transactionFinder.isBeforeActiveChargeOff(loan, transaction);
        final boolean reprocessRebuildsEverything = backdated && (!charges.isEmpty() || isLoanOverpaidWithCurrentTransaction
                || affectsChargeOffSnapshot || transactionFinder.isBeforeActiveChargeback(loan, transaction));

        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification;
        if (reprocessRebuildsEverything) {
            if (charges.isEmpty()) {
                transactionReprocessingService.reprocessChargeFreeSuffix(loan, transactionDate, null);
            } else {
                transactionReprocessingService.reprocessTransactions(loan);
            }
            // A changed chronological order can redistribute principal across days in ways an incremental apply can't
            // express, so the delinquency schedule needs a full rebuild too.
            delinquencyClassification = delinquencyRangeScheduleService.reprocessSchedulePeriods(loan);
            // Reprocessing rebuilt this transaction's allocation from scratch, linked it back onto the transaction and
            // posted its journal entries.
            requireReplayedAllocation(loan, transaction);
        } else {
            // Decide and materialize the allocation for this single transaction against the current balance (the
            // charge-adjustment routing lives in the allocator), then persist the mutated aggregate.
            final WorkingCapitalLoanTransactionAllocator.Result allocated = transactionAllocator.allocate(loan, balance, charges,
                    transaction);
            final WorkingCapitalLoanTransactionAllocation allocation = allocated.allocation();

            chargeRepository.saveAll(charges);
            balanceRepository.saveAndFlush(balance);
            allocationRepository.saveAndFlush(allocation);
            chargePaidByRepository.saveAll(allocated.chargesPaidBy());

            // The amortization model records the principal on its actual day and recalculates forward.
            amortizationScheduleWriteService.applyRepayment(loan, transactionDate, allocated.plan().principalPortion());

            if (backdated) {
                // Reaching here backdated means the loan is charge-free and stays within principal, so the allocation
                // is principal-only regardless of sequence and the incremental apply above is already the final answer
                // - no allocation replay is needed. Delinquency is date-driven rather than allocation-driven, though,
                // so inserting a payment into an earlier period still requires rebuilding that schedule.
                delinquencyClassification = delinquencyRangeScheduleService.reprocessSchedulePeriods(loan);
            } else {
                delinquencyClassification = delinquencyRangeScheduleService.applyRepaymentToPeriods(loan, transactionDate,
                        transactionAmount);
            }

            accountingProcessor.postJournalEntries(loan, transaction, allocation,
                    transactionFinder.isAfterActiveChargeOffForAccountingRouting(loan, transaction));
        }

        completeRepaymentLikeTransaction(loan, transaction, transactionDate, transactionAmount);
        return delinquencyClassification;
    }

    /**
     * Books the remaining effects of a repayment-like transaction that a replay has already allocated and posted - an
     * adjustment's replacement booked into the undo's replay. The allocation, schedule, delinquency and journal entries
     * came from that replay; what it does not cover runs here. The replay's delinquency classification is owed by the
     * undo that ran it, so this owes none of its own.
     */
    public void completeReplayedRepaymentLikeTransaction(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction,
            final LocalDate transactionDate, final BigDecimal transactionAmount) {
        requireReplayedAllocation(loan, transaction);
        completeRepaymentLikeTransaction(loan, transaction, transactionDate, transactionAmount);
    }

    private void requireReplayedAllocation(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction) {
        if (transaction.getAllocation() == null) {
            // The replay allocates every transaction it is handed, so a missing allocation means it never ran - in
            // practice because the loan has no balance row to recompute, which both entry points skip on. The
            // transaction would otherwise be left with no allocation, no balance movement and no schedule entry, and
            // would either fail further downstream in the accounting posting or, with accounting off, be committed in
            // that broken state unnoticed.
            throw new IllegalStateException("Reprocessing did not allocate WC loan transaction " + transaction.getId() + " on loan "
                    + loan.getId() + "; the loan most likely has no balance row, which reprocessing skips on");
        }
    }

    private void completeRepaymentLikeTransaction(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction,
            final LocalDate transactionDate, final BigDecimal transactionAmount) {
        // Breach schedule is maintained incrementally here; reprocessing does not rebuild it.
        breachScheduleService.applyRepayment(loan, transactionDate, transactionAmount);
        // A backdated repayment can use up a later chargeback, which then does not extend the schedules any more.
        // It can also pay the loan off before a later chargeback, which then starts a period.
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);

        stateMachine.determineAndTransition(loan, transactionDate);
        recalculateOverpaidOnDate(loan, transaction);
        recalculateSettlementDates(loan);
        triggerInlineAmortizationIfLoanClosed(loan, transactionDate);
        // On early closure the loan leaves the COB scope, so any charge whose due-date accrual has not been posted yet
        // is accrued as of the day the loan settled - not the day the closing transaction happens to carry.
        chargeAccrualService.accrueOnClosure(loan, closureIncomeDate(loan, transactionDate));
    }

    /**
     * Re-derives {@code overpaidOnDate}, correcting the optimistic value the lifecycle state machine stamps when a loan
     * first becomes overpaid.
     * <p>
     * The rule is: the first day of the current overpaid period, as {@link #findStartOfCurrentOverpayment} finds it --
     * the first day money was actually on the loan in excess of what was due, and stayed on it since. That is not the
     * same as the date of whichever transaction triggered the transition, which is all the state machine knows. Two
     * cases make them differ:
     * <ul>
     * <li>a backdated transaction tips an already-settled loan into overpayment: the transition is stamped with the
     * transaction's own earlier date, but the loan was only fully paid later;</li>
     * <li>an undo removes the earliest of several overpaying transactions and leaves the loan overpaid: no transition
     * fires at all, so the stored date survives on a day that no longer carries an overpayment.</li>
     * </ul>
     * The guard skips the query when the stored value cannot have gone stale. A transaction dated on the business date
     * is not backdated, so no reallocation can have moved the earliest overpaying transaction; and one dated after the
     * stored date cannot become the new earliest either.
     * <p>
     * Finding nothing is a deliberate no-op rather than a clear. A loan whose overpayment came from the one-directional
     * clamp in {@code WorkingCapitalLoanWritePlatformServiceImpl.updateBalanceForDiscountChange}, before that path
     * reprocessed allocations, has no transaction carrying an overpayment portion at all -- its date is left as the
     * backfill found it, which for those rows is null.
     * <p>
     * A transaction after the stored date cannot move the start of the current overpaid period either: a repayment only
     * adds to an overpayment that already exists, and a refund or a chargeback that ends the overpayment leaves the
     * loan not overpaid, which returns before the guard.
     */
    public void recalculateOverpaidOnDate(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction) {
        // Mirrors determineAndTransition's own tolerance of a not-yet-established status: it returns without
        // transitioning when the loan has no balance, which leaves the status unset on a freshly built loan.
        if (loan.getLoanStatus() == null || !loan.getLoanStatus().isOverpaid()) {
            return;
        }
        final LocalDate storedDate = loan.getOverpaidOnDate();
        final LocalDate transactionDate = transaction.getTransactionDate();
        final boolean storedDateMayBeStale = storedDate == null
                || (!transactionDate.isAfter(storedDate) && !transactionDate.isEqual(DateUtils.getBusinessLocalDate()));
        if (!storedDateMayBeStale) {
            return;
        }
        rederiveOverpaidOnDate(loan);
    }

    /**
     * Sets the overpaid-on date of an overpaid loan to the first day of its current overpaid period. This method does
     * not use the guard of {@link #recalculateOverpaidOnDate(WorkingCapitalLoan, WorkingCapitalLoanTransaction)}. Use
     * it when the state machine can have set the business date on a loan that was overpaid before, for example after
     * the undo of a chargeback. When the history shows no overpaid period, the date does not change.
     */
    public void rederiveOverpaidOnDate(final WorkingCapitalLoan loan) {
        if (loan.getLoanStatus() == null || !loan.getLoanStatus().isOverpaid()) {
            return;
        }
        final List<WorkingCapitalLoanTransaction> transactions = transactionRepository
                .findByWcLoan_IdOrderByTransactionDateAscIdAsc(loan.getId());
        findStartOfCurrentOverpayment(transactions).ifPresent(loan::setOverpaidOnDate);
    }

    /**
     * Finds the first day of the current overpaid period from the stored allocations.
     * <p>
     * The first repayment with an overpayment portion is not always the start of the current period. A refund or a
     * chargeback can use all of its overpayment, and a later repayment can then make the loan overpaid again. A
     * discount fee adjustment can also make the loan overpaid, on a day after the last repayment.
     *
     * @return the start date of the overpaid period that is open at the end of the history, or empty when the loan has
     *         no excess at the end
     */
    static Optional<LocalDate> findStartOfCurrentOverpayment(final List<WorkingCapitalLoanTransaction> transactions) {
        final List<WorkingCapitalLoanTransaction> history = activeInReplayOrder(transactions);
        return findStartOfOpenPeriod(history, 0, excess -> excess.signum() > 0);
    }

    /**
     * Finds the day on which the loan was settled: the date of the last repayment that paid a due amount, or a later
     * date when the loan needed a discount fee adjustment too.
     */
    static Optional<LocalDate> findSettlementDate(final List<WorkingCapitalLoanTransaction> transactions) {
        final List<WorkingCapitalLoanTransaction> history = activeInReplayOrder(transactions);
        return findStartOfOpenPeriod(history, Math.max(indexOfLastDuePayment(history), 0), excess -> excess.signum() >= 0);
    }

    private static List<WorkingCapitalLoanTransaction> activeInReplayOrder(final List<WorkingCapitalLoanTransaction> transactions) {
        return transactions.stream().filter(txn -> !txn.isReversed() && txn.getAllocation() != null)
                .sorted(WorkingCapitalLoanTransactionComparator.TRANSACTION_ORDER).toList();
    }

    /**
     * Finds the first day of the last period in which the excess agrees with the condition.
     * <p>
     * The overpayment portion of a repayment-like transaction adds to a running overpayment. The overpayment portion of
     * a credit balance refund or a chargeback is the overpayment that the transaction used, so it subtracts from it.
     * <p>
     * A replay allocates each repayment against the final discount fee. Thus, the overpayment portion of a repayment
     * includes the discount fee adjustments that came after it, although the customer still owed that amount until the
     * adjustment. The excess on a day is the running overpayment less these later adjustments.
     *
     * @param firstIndex
     *            the index of the first transaction that can start a period
     */
    private static Optional<LocalDate> findStartOfOpenPeriod(final List<WorkingCapitalLoanTransaction> history, final int firstIndex,
            final Predicate<BigDecimal> condition) {
        final List<WorkingCapitalLoanTransaction> laterAdjustments = findAdjustmentsAfterLastDuePayment(history);
        BigDecimal pendingAdjustments = laterAdjustments.stream().map(WorkingCapitalLoanTransaction::getTransactionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal runningOverpayment = BigDecimal.ZERO;
        LocalDate periodStart = null;
        for (int i = 0; i < history.size(); i++) {
            final WorkingCapitalLoanTransaction txn = history.get(i);
            final BigDecimal overpaymentPortion = MathUtil.nullToZero(txn.getAllocation().getOverpaymentPortion());
            final LoanTransactionType type = txn.getTypeOf();
            if (laterAdjustments.contains(txn)) {
                pendingAdjustments = pendingAdjustments.subtract(txn.getTransactionAmount());
            } else if (type.isRepaymentType()) {
                runningOverpayment = runningOverpayment.add(overpaymentPortion);
            } else if (type == LoanTransactionType.CREDIT_BALANCE_REFUND || type == LoanTransactionType.CHARGEBACK) {
                runningOverpayment = runningOverpayment.subtract(overpaymentPortion).max(BigDecimal.ZERO);
            } else {
                continue;
            }
            if (i < firstIndex || !condition.test(runningOverpayment.subtract(pendingAdjustments))) {
                periodStart = null;
            } else if (periodStart == null) {
                periodStart = txn.getTransactionDate();
            }
        }
        return Optional.ofNullable(periodStart);
    }

    /**
     * The discount fee adjustments that changed the amount owed after the last repayment that paid a due amount.
     * <p>
     * The adjustment must have a later position in the replay order, and the user must have booked it after the
     * repayment. When the user books a backdated repayment after the adjustment, the loan already owes the smaller
     * amount. Then the repayment settles the loan on its own date.
     */
    private static List<WorkingCapitalLoanTransaction> findAdjustmentsAfterLastDuePayment(
            final List<WorkingCapitalLoanTransaction> history) {
        final int lastDuePayment = indexOfLastDuePayment(history);
        return history.stream().skip(lastDuePayment + 1L).filter(txn -> txn.getTypeOf() == LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT)
                .filter(txn -> lastDuePayment < 0 || txn.getId() > history.get(lastDuePayment).getId()).toList();
    }

    /** The index of the last repayment-like transaction that is not fully an overpayment, or -1 when there is none. */
    private static int indexOfLastDuePayment(final List<WorkingCapitalLoanTransaction> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            final WorkingCapitalLoanTransaction txn = history.get(i);
            if (txn.getTypeOf().isRepaymentType()
                    && MathUtil.nullToZero(txn.getAllocation().getOverpaymentPortion()).compareTo(txn.getTransactionAmount()) < 0) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Whether nothing monetary sorts after this transaction: no later non-reversed transaction, and no active charge
     * due on or after its date. When it holds, an incremental balance and schedule update is enough, because no other
     * allocation can depend on this transaction. When it does not, the whole history has to be re-allocated.
     */
    public boolean isLastMonetaryAction(final WorkingCapitalLoanTransaction transaction) {
        final Long loanId = transaction.getWcLoan().getId();
        final OffsetDateTime createdDateTime = transaction.getCreatedDate().isPresent() ? transaction.getCreatedDate().get()
                : DateUtils.getAuditOffsetDateTime();
        return !transactionRepository.existsLaterTransaction(loanId, transaction.getTransactionDate(), createdDateTime)
                && !chargeRepository.existsActiveChargeDueOnOrAfter(loanId, transaction.getTransactionDate(), createdDateTime);
    }

    public void triggerInlineAmortizationIfLoanClosed(final WorkingCapitalLoan loan, final LocalDate transactionDate) {
        if (loan.isClosedWrittenOff() || loan.isClosedObligationsMet() || loan.isOverpaid()) {
            final BigDecimal discount = loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getDiscount()
                    : null;
            final boolean adjustmentNeeded = loan.getBalance() != null
                    && MathUtil.isGreaterThanZero(loan.getBalance().getRealizedIncomeFromDiscountFee());

            if (MathUtil.isGreaterThanZero(discount) || adjustmentNeeded) {
                discountFeeAmortizationService.processDiscountFeeAmortization(loan, settlementDate(loan, transactionDate));
            }
        }
    }

    /**
     * Re-derives the two dates published as {@code timeline.closedOnDate} and {@code timeline.actualMaturityDate} from
     * the loan's history, correcting the optimistic values the lifecycle state machine stamps when a loan settles.
     * <p>
     * The machine stamps whichever transaction triggered the transition, which is the day the loan settled only when
     * that transaction is also the one that finished the settlement. A backdated repayment completing an already
     * part-paid loan is not, and neither is a surplus payment, a refund or an undo on an already-settled loan. It is
     * the same defect {@link #recalculateOverpaidOnDate} fixes on {@code overpaidOnDate}, reaching the API the same way
     * through {@code WorkingCapitalLoanSummaryMapper.buildTimeline}.
     * <p>
     * Must be called wherever a transaction can settle the loan, alongside
     * {@link #recalculateOverpaidOnDate(WorkingCapitalLoan, WorkingCapitalLoanTransaction)}: the repayment path here, a
     * discount fee adjustment and a transaction undo. {@link #settlementDate} reads what this writes, so a site that
     * settles a loan without correcting these dates would date the closing amortization and the closure accruals from
     * the raw stamp.
     * <p>
     * A credit balance refund is deliberately not one of those sites. It is a real money movement rather than a
     * reallocation of one, and the account is not closed until it happens, so it closes the loan on its own date the
     * way core's {@code DefaultLoanLifecycleStateMachine} does.
     */
    public void recalculateSettlementDates(final WorkingCapitalLoan loan) {
        // Mirrors determineAndTransition's own tolerance of a not-yet-established status: a freshly built loan with no
        // balance is left unset.
        final LoanStatus status = loan.getLoanStatus();
        if (status == null || (!status.isOverpaid() && !status.isClosedObligationsMet())) {
            return;
        }
        final LocalDate settledOn = settlementDateFromHistory(loan);
        if (settledOn == null) {
            return;
        }
        // An overpaid loan has met its obligations too, so it carries a maturity date even though it is not closed.
        loan.setMaturedOnDate(settledOn);
        if (status.isClosedObligationsMet()) {
            loan.setClosedOnDate(settledOn);
        }
    }

    /**
     * The day the loan's obligations were met, read off its history rather than off the event in hand: the last
     * repayment the loan actually needed. Money is allocated in date order, so everything after that payment - a
     * surplus payment, and the refund or undo that takes the surplus away again - is excess, and excess says nothing
     * about when the loan was settled. Being a function of history alone it lands on the same day whichever event
     * recalculates it, including when that moves the answer earlier.
     * <p>
     * A discount fee adjustment can settle a loan too, because it decreases the amount owed to the amount already paid.
     * It is not a repayment-like transaction, so the query does not find it. When an adjustment comes after the last
     * repayment that the loan needed, the transactions show which of the two settled the loan.
     */
    private LocalDate settlementDateFromHistory(final WorkingCapitalLoan loan) {
        final LocalDate lastDuePaymentDate = transactionRepository.findLatestActiveTransactionDateWithDuePortion(loan.getId(),
                LoanTransactionType.getRepaymentLikeTransactionTypes());
        if (lastDuePaymentDate == null || !transactionRepository.existsActiveTransactionAfter(loan.getId(),
                LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, lastDuePaymentDate)) {
            return lastDuePaymentDate;
        }
        return findSettlementDate(transactionRepository.findByWcLoan_IdOrderByTransactionDateAscIdAsc(loan.getId()))
                .orElse(lastDuePaymentDate);
    }

    /**
     * The day the loan actually became settled, which is the day the whole discount is earned - not the date of
     * whichever transaction happened to trigger the recalculation.
     * <p>
     * The two are the same only when the triggering transaction is also the chronologically last one. A backdated
     * repayment that completes an already part-paid loan is not: it carries an earlier date, while the money that
     * finished the settlement arrived later. Dating the closing amortization on the trigger would recognize the income
     * before that cash came in.
     * <p>
     * Mirrors core's {@code getFinalAccrualTransactionDate}: it reads the loan's settlement state rather than the
     * transaction in hand. It reads {@code maturedOnDate}, which
     * {@link #recalculateSettlementDates(WorkingCapitalLoan)} re-derives immediately before this runs and maintains on
     * an overpaid loan as well as a closed one, so the income, the closure accruals and the closure the API reports are
     * all dated from the same answer rather than drifting apart.
     * <p>
     * Never earlier than the triggering transaction. Settlement can be completed by something that is not a repayment
     * at all - a write-off, a waiver, a charge adjustment - and for those the trigger's own date remains the best
     * answer, so this only ever moves the recognition later, never earlier than it is booked today.
     */
    private LocalDate settlementDate(final WorkingCapitalLoan loan, final LocalDate transactionDate) {
        final LocalDate settledOn = settledOn(loan);
        return settledOn == null || !settledOn.isAfter(transactionDate) ? transactionDate : settledOn;
    }

    /**
     * The day the loan settled, for the income that belongs to the closure itself rather than to whichever transaction
     * revealed it.
     * <p>
     * Unlike {@link #settlementDate} this is not floored at the transaction in hand, because the two answer different
     * questions. The discount is measured against a schedule, and a schedule changes on the day it is changed, so an
     * adjustment arriving after the settlement earns its correction on its own later day. A charge accrual is not: it
     * recognizes income the closure leaves unrecognized, and the closure happened when the loan met its obligations. A
     * surplus payment, a credit balance refund or an undo arriving afterwards hands back or removes money the loan
     * never needed, so none of them closed it and none of them may date its income.
     * <p>
     * Falls back to {@code transactionDate} for a loan with no settlement date of its own - a write-off, where the
     * closing transaction is the settlement.
     */
    public LocalDate closureIncomeDate(final WorkingCapitalLoan loan, final LocalDate transactionDate) {
        final LocalDate settledOn = settledOn(loan);
        return settledOn == null ? transactionDate : settledOn;
    }

    private static LocalDate settledOn(final WorkingCapitalLoan loan) {
        return loan.isOverpaid() || loan.isClosedObligationsMet() ? loan.getMaturedOnDate() : null;
    }
}
