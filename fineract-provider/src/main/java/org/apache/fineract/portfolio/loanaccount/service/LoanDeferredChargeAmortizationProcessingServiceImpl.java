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
package org.apache.fineract.portfolio.loanaccount.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.investor.data.ExternalTransferStatus;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferRepository;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeWindowHistory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeWindowHistoryRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeFlatRecognition.WindowState;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil.AmortizationAdjustment;
import org.jspecify.annotations.NonNull;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class LoanDeferredChargeAmortizationProcessingServiceImpl implements LoanDeferredChargeAmortizationProcessingService {

    private static final List<ExternalTransferStatus> SETTLED_SALE_STATUSES = List.of(ExternalTransferStatus.ACTIVE,
            ExternalTransferStatus.ACTIVE_INTERMEDIATE);

    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanJournalEntryPoster journalEntryPoster;
    private final ExternalIdFactory externalIdFactory;
    private final LoanAmortizationAllocationService loanAmortizationAllocationService;
    private final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    private final ExternalAssetOwnerTransferRepository externalAssetOwnerTransferRepository;
    private final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    private final LoanDeferredChargeWindowHistoryRepository loanDeferredChargeWindowHistoryRepository;
    private final LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService;

    @Override
    @Transactional
    public void processDeferredChargeAmortizationTillDate(@NonNull final Loan loan, @NonNull final LocalDate tillDate,
            final boolean addJournal) {
        // Contract termination shortens maturity. Daily recognition and later adjustments keep the window last applied
        // before termination; only COB / charge-off on a non-terminated loan rebase to the current schedule.
        amortizeOpenBalancesTillDate(loan, tillDate, addJournal, !loan.isContractTermination(), false);
    }

    /**
     * @param rebaseToCurrentWindow
     *            {@code true} for COB / charge-off catch-up, which follow the current schedule window. {@code false}
     *            for contract-termination catch-up: termination shortens maturity to the termination date, and that
     *            move is not a remaining-window rebase. Catch-up then uses the window last applied before termination
     *            so the termination-day slice stays a normal AM and the remainder can be released as a RELATED
     *            transaction.
     * @param skipZeroUnrecognized
     *            {@code true} for termination catch-up. Later charge adjustments stay on the daily {@code tillDate} run
     *            so AM_ADJ is dated on the adjustment day, not on the termination date. Also skips balances dated on or
     *            after {@code tillDate}: a specified-due-date charge due on or after termination is recognized in one
     *            shot, not caught up.
     */
    private void amortizeOpenBalancesTillDate(final Loan loan, final LocalDate tillDate, final boolean addJournal,
            final boolean rebaseToCurrentWindow, final boolean skipZeroUnrecognized) {
        amortizeOpenBalancesTillDate(loan, tillDate, addJournal, rebaseToCurrentWindow, skipZeroUnrecognized, false);
    }

    private void amortizeOpenBalancesTillDate(final Loan loan, final LocalDate tillDate, final boolean addJournal,
            final boolean rebaseToCurrentWindow, final boolean skipZeroUnrecognized, final boolean skipProcessedByContractTermination) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }

        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : tillDate;
        LocalDate tillDatePlusOne = tillDate.plusDays(1);
        if (rebaseToCurrentWindow && tillDatePlusOne.isAfter(maturityDate)) {
            tillDatePlusOne = maturityDate;
        }

        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            BigDecimal amortizationAmount;
            AmortizationType amortizationType;
            if (!balance.isDeleted()) {
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    continue;
                }
                if (skipZeroUnrecognized && MathUtil.isZero(balance.getUnrecognizedAmount())) {
                    continue;
                }
                if (skipZeroUnrecognized && balance.getDate() != null && !DateUtils.isBefore(balance.getDate(), tillDate)) {
                    continue;
                }
                if (skipProcessedByContractTermination && balance.isProcessedByContractTermination()) {
                    continue;
                }
                if (isSpecifiedDueDateDueAfter(balance, tillDate) && MathUtil.isGreaterThanZero(balance.getUnrecognizedAmount())) {
                    continue;
                }
                final List<LoanTransaction> adjustmentTxns = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
                final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                        .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                // Waive after charge-off folds charged_off into amount_adjustment without an ADJUSTMENT relation; U=0
                // and no linked adjustments means there is nothing left for COB to recognize or claw back.
                if (MathUtil.isZero(balance.getUnrecognizedAmount()) && adjustmentTxns.isEmpty()) {
                    continue;
                }
                // Catch-up of an earlier COB day must ignore a later charge adjustment so AM_ADJ stays on the
                // adjustment date. The FLAT target after a release still uses window end.
                final List<AmortizationAdjustment> adjustments = adjustmentsForBalanceAsOfTillDate(balance, adjustmentTxns, tillDate);
                final BigDecimal adjustmentAsOfTillDate = adjustmentAmountOnOrBeforeTillDate(balance, adjustmentTxns, tillDate);
                final boolean restoredPreviousWindow = restoreWindowAsOf(balance, tillDate);
                final boolean rebaseThisBalance = rebaseToCurrentWindow && !restoredPreviousWindow;
                final LocalDate windowEnd = windowEndForCatchUp(balance, maturityDate, rebaseThisBalance);
                final List<AmortizationAllocationMappingDTO> mappings = mappingsFor(balance, loan.getId());
                if (rebaseThisBalance) {
                    snapshotWindowIfChanging(balance, windowEnd);
                    LoanDeferredChargeFlatRecognition.persistWindowState(balance, windowEnd, mappings, alreadyAmortizedAmount);
                }
                final WindowState window = LoanDeferredChargeFlatRecognition.bookingWindow(balance, windowEnd, mappings,
                        alreadyAmortizedAmount);
                final BigDecimal grossAmortizedAmount = loanAmortizationAllocationService
                        .calculateGrossAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                final BigDecimal netDeferredAmount = MathUtil.subtract(balance.getAmount(), adjustmentAsOfTillDate);
                final boolean fullyAmortizedOnSaleOrClosure = MathUtil.isZero(balance.getUnrecognizedAmount())
                        && grossAmortizedAmount.compareTo(netDeferredAmount) >= 0;
                LocalDate effectiveTillDate = fullyAmortizedOnSaleOrClosure ? windowEnd : tillDatePlusOne;
                if (DateUtils.isAfter(effectiveTillDate, windowEnd)) {
                    effectiveTillDate = windowEnd;
                }
                final BigDecimal amortizationTillDate = LoanDeferredChargeFlatRecognition.bookedRecognizable(balance, adjustments, window,
                        effectiveTillDate, loan.getCurrency());
                if (alreadyAmortizedAmount.compareTo(amortizationTillDate) > 0) {
                    amortizationAmount = alreadyAmortizedAmount.subtract(amortizationTillDate);
                    amortizationType = AmortizationType.AM_ADJ;
                } else {
                    amortizationAmount = amortizationTillDate.subtract(alreadyAmortizedAmount);
                    amortizationType = AmortizationType.AM;
                }
                balance.setUnrecognizedAmount(MathUtil.subtract(balance.getAmount(), adjustmentAsOfTillDate, amortizationTillDate));
            } else {
                // Reverse only previously recognized income (not amount − unrecognized, which includes adjustments).
                amortizationAmount = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                        loan.getId());
                amortizationType = AmortizationType.AM_ADJ;
                balance.setClosed(true);
            }
            buckets.add(balance, amortizationAmount, amortizationType);
        }

        applyEffectiveRateTillDate(loan, tillDate, skipZeroUnrecognized, skipProcessedByContractTermination, buckets);

        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, tillDate, addJournal, buckets, null);
    }

    private void applyEffectiveRateTillDate(final Loan loan, final LocalDate tillDate, final boolean skipZeroUnrecognized,
            final boolean skipProcessedByContractTermination, final AmortizationBuckets buckets) {
        if (loanDeferredChargeEffectiveRateService == null
                || !loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(loan.getId())) {
            return;
        }
        // The stored plan has its own end date, which can be after the maturity date.
        final var recognizable = loanDeferredChargeEffectiveRateService.recognizableTillDate(loan, tillDate.plusDays(1), tillDate);
        for (final var entry : recognizable.entrySet()) {
            final LoanDeferredChargeBalance balance = entry.getKey();
            if (skipZeroUnrecognized && MathUtil.isZero(balance.getUnrecognizedAmount())) {
                continue;
            }
            if (skipZeroUnrecognized && balance.getDate() != null && !DateUtils.isBefore(balance.getDate(), tillDate)) {
                continue;
            }
            if (skipProcessedByContractTermination && balance.isProcessedByContractTermination()) {
                continue;
            }
            if (isSpecifiedDueDateDueAfter(balance, tillDate) && MathUtil.isGreaterThanZero(balance.getUnrecognizedAmount())) {
                continue;
            }
            // Sale, closure and full daily recognition leave unrecognized at 0. A later COB or reopen must not claw
            // that income back. A later waive or charge adjustment must still reverse the excess.
            if (loanDeferredChargeEffectiveRateService.keepsReleasedIncome(loan, balance)) {
                continue;
            }
            final BigDecimal already = loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance);
            final BigDecimal amortizationTillDate = entry.getValue();
            final BigDecimal adjustment = MathUtil.nullToZero(balance.getAmountAdjustment());
            balance.setUnrecognizedAmount(MathUtil.subtract(balance.getAmount(), adjustment, amortizationTillDate));
            if (already.compareTo(amortizationTillDate) > 0) {
                buckets.add(balance, already.subtract(amortizationTillDate), AmortizationType.AM_ADJ);
            } else {
                buckets.add(balance, amortizationTillDate.subtract(already), AmortizationType.AM);
            }
        }
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanClosure(@NonNull final Loan loan, final boolean addJournal) {
        final LocalDate transactionDate = getFinalDeferredChargeAmortizationTransactionDate(loan);
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, transactionDate, true);
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }

        releaseRemainingDeferredChargeIncome(loan, transactionDate, addJournal, balances);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanSale(@NonNull final Loan loan, @NonNull final LocalDate transactionDate,
            final boolean addJournal) {
        // Transfer may run before the daily deferred-charge COB step. Create due specified-due-date deferrals first so
        // a charge that becomes effective on the settlement date is released on that date.
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, transactionDate, false);
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }
        releaseRemainingDeferredChargeIncome(loan, transactionDate, addJournal, balances);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationAfterLoanSale(@NonNull final Loan loan, @NonNull final LocalDate settlementDate,
            @NonNull final LocalDate transactionDate, final boolean addJournal) {
        // The sale did not create deferrals on a charged-off loan. Create the ones that were due on the settlement
        // date.
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, settlementDate, false);
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId())
                .stream().filter(balance -> isIncludedInSale(balance, settlementDate)).toList();
        if (balances.isEmpty()) {
            return;
        }
        releaseRemainingDeferredChargeIncome(loan, transactionDate, addJournal, balances);
    }

    /**
     * A sale includes the charges that were on the loan and effective on the settlement date. The submitted date is
     * necessary because a charge added after the sale can have an earlier due date.
     */
    private static boolean isIncludedInSale(final LoanDeferredChargeBalance balance, final LocalDate settlementDate) {
        final LocalDate submittedOnDate = balance.getLoanCharge() == null ? null : balance.getLoanCharge().getSubmittedOnDate();
        return !DateUtils.isAfter(balance.getDate(), settlementDate)
                && (submittedOnDate == null || !DateUtils.isAfter(submittedOnDate, settlementDate));
    }

    /**
     * Recalculates each open FLAT balance to its window end and releases remaining EFFECTIVE_RATE unrecognized income.
     * Non-deleted balances stay open with unrecognized 0 so a later reopen or post-sale COB keeps the one-shot.
     */
    private void releaseRemainingDeferredChargeIncome(final Loan loan, final LocalDate transactionDate, final boolean addJournal,
            final List<LoanDeferredChargeBalance> balances) {
        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : transactionDate;
        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            BigDecimal amortizationAmount;
            AmortizationType amortizationType;
            if (!balance.isDeleted()) {
                // Charge-off already released remaining unrecognized (and may have linked ADJUSTMENT after that). Do
                // not recalculate AM/AM_ADJ — that would claw back fee income a second time.
                if (loan.isChargedOff()) {
                    continue;
                }
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    // Same as FLAT: after a waive or charge adjustment the already recognized income can sit above
                    // the remaining deferred amount, so closure must reverse that excess, not only release
                    // unrecognized.
                    final BigDecimal alreadyAmortizedAmount = MathUtil.nullToZero(loanAmortizationAllocationService
                            .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId()));
                    final BigDecimal netDeferred = MathUtil.subtract(balance.getAmount(),
                            MathUtil.nullToZero(balance.getAmountAdjustment()));
                    if (alreadyAmortizedAmount.compareTo(netDeferred) > 0) {
                        amortizationAmount = alreadyAmortizedAmount.subtract(netDeferred);
                        amortizationType = AmortizationType.AM_ADJ;
                    } else {
                        amortizationAmount = netDeferred.subtract(alreadyAmortizedAmount);
                        amortizationType = AmortizationType.AM;
                    }
                    balance.setUnrecognizedAmount(BigDecimal.ZERO);
                    buckets.add(balance, amortizationAmount, amortizationType);
                    continue;
                }
                // Recalculate to window end (same approach as capitalized income / buy-down fee on closure) so a
                // waive or charge adjustment after partial recognition can reverse excess recognized income, not only
                // release remaining unrecognized.
                final List<LoanTransaction> adjustmentTxns = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
                final List<AmortizationAdjustment> adjustments = adjustmentsForBalance(balance, adjustmentTxns);
                final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                        .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                // Pay-off / write-off / overpay move actual maturity to the close date. That is not a schedule-changing
                // rebase: keep the contractual FLAT target at window end so a waive still claws back recognized income.
                final LocalDate windowEnd = resolveWindowEnd(balance, maturityDate);
                final BigDecimal amortizationTillDate = LoanDeferredChargeFlatRecognition.originalRecognizable(balance, adjustments,
                        windowEnd, windowEnd, loan.getCurrency());
                if (alreadyAmortizedAmount.compareTo(amortizationTillDate) > 0) {
                    amortizationAmount = alreadyAmortizedAmount.subtract(amortizationTillDate);
                    amortizationType = AmortizationType.AM_ADJ;
                } else {
                    amortizationAmount = amortizationTillDate.subtract(alreadyAmortizedAmount);
                    amortizationType = AmortizationType.AM;
                }
                balance.setUnrecognizedAmount(BigDecimal.ZERO);
            } else {
                amortizationAmount = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                        loan.getId());
                amortizationType = AmortizationType.AM_ADJ;
                balance.setClosed(true);
            }
            buckets.add(balance, amortizationAmount, amortizationType);
        }

        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, transactionDate, addJournal, buckets, null);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationBeforeChargeOff(@NonNull final Loan loan, @NonNull final LocalDate chargeOffDate) {
        reverseDeferredChargeActivityAfter(loan, chargeOffDate);
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, chargeOffDate, true);
        // Charge-off PRE runs before the loan is marked charged off. A live loan still rebases to the current schedule
        // window. After contract termination maturity is already shortened, so catch-up keeps the window last applied.
        amortizeOpenBalancesTillDate(loan, chargeOffDate, true, !loan.isContractTermination(), false);
        storeWindowEndBeforeChargeOff(loan, chargeOffDate);
    }

    /**
     * The charge-off can shorten the loan (ACCELERATE_MATURITY). A later settlement against the charge-off needs the
     * window end that the catch-up amortization used.
     */
    private void storeWindowEndBeforeChargeOff(final Loan loan, final LocalDate chargeOffDate) {
        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : chargeOffDate;
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }
        balances.forEach(balance -> balance.setChargeOffWindowEndDate(resolveWindowEnd(balance, maturityDate)));
        loanDeferredChargeBalanceRepository.saveAll(balances);
    }

    /**
     * Matches accrual charge-off behaviour: reverse all deferred-charge amortization / adjustments after the charge-off
     * date (restoring unrecognized on open balances), reopen deleted balances that were touched so tillDate can
     * recreate their adjustment as of the charge-off date, then reverse Deferred Charge transactions dated after the
     * charge-off date and remove those balances (deleted + closed).
     */
    private void reverseDeferredChargeActivityAfter(final Loan loan, final LocalDate chargeOffDate) {
        final List<LoanDeferredChargeBalance> balancesTouched = new ArrayList<>();
        final List<LoanDeferredChargeBalance> deletedBalancesToReopen = new ArrayList<>();
        loan.getLoanTransactions().stream().filter(transaction -> !transaction.isReversed())
                .filter(transaction -> transaction.isDeferredChargeAmortization() || transaction.isDeferredChargeAmortizationAdjustment())
                .filter(transaction -> DateUtils.isAfter(transaction.getTransactionDate(), chargeOffDate)).forEach(transaction -> {
                    transaction.reverse();
                    journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
                    businessEventNotifierService.notifyPostBusinessEvent(
                            new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(transaction)));
                    applyReversedAmortizationToBalances(loan, transaction, balancesTouched, deletedBalancesToReopen);
                });

        for (final LoanDeferredChargeBalance balance : deletedBalancesToReopen) {
            final Long baseTxnId = balance.getLoanTransaction() == null ? null : balance.getLoanTransaction().getId();
            final BigDecimal alreadyAmortized = baseTxnId == null ? BigDecimal.ZERO
                    : MathUtil.nullToZero(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(baseTxnId, loan.getId()));
            balance.setUnrecognizedAmount(MathUtil.subtractToZero(balance.getAmount(), alreadyAmortized));
            balance.setClosed(false);
            balancesTouched.add(balance);
        }

        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            final LoanTransaction deferredCharge = balance.getLoanTransaction();
            if (deferredCharge == null || deferredCharge.isReversed()
                    || !DateUtils.isAfter(deferredCharge.getTransactionDate(), chargeOffDate)) {
                continue;
            }
            deferredCharge.reverse();
            journalEntryPoster.postJournalEntriesForLoanTransaction(deferredCharge, false, false);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(deferredCharge)));
            balance.setDeleted(true);
            balance.setClosed(true);
            balancesTouched.add(balance);
        }
        if (!balancesTouched.isEmpty()) {
            loanDeferredChargeBalanceRepository.saveAll(balancesTouched);
        }
    }

    private void applyReversedAmortizationToBalances(final Loan loan, final LoanTransaction amortizationTransaction,
            final List<LoanDeferredChargeBalance> balancesTouched, final List<LoanDeferredChargeBalance> deletedBalancesToReopen) {
        if (amortizationTransaction.getId() == null) {
            return;
        }
        for (final LoanAmortizationAllocationMapping mapping : loanAmortizationAllocationService
                .fetchLoanTransactionAllocationByAmortizationLoanTransactionId(amortizationTransaction.getId(), loan.getId())) {
            loanDeferredChargeBalanceRepository.findByLoanTransactionId(mapping.getBaseLoanTransactionId()).ifPresent(balance -> {
                if (balance.isDeleted()) {
                    if (!deletedBalancesToReopen.contains(balance)) {
                        deletedBalancesToReopen.add(balance);
                    }
                    return;
                }
                final BigDecimal amount = MathUtil.nullToZero(mapping.getAmount());
                if (mapping.getAmortizationType() == AmortizationType.AM) {
                    balance.setUnrecognizedAmount(MathUtil.add(balance.getUnrecognizedAmount(), amount));
                } else {
                    balance.setUnrecognizedAmount(MathUtil.subtractToZero(balance.getUnrecognizedAmount(), amount));
                }
                balancesTouched.add(balance);
            });
        }
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanChargeOff(@NonNull final Loan loan,
            @NonNull final LoanTransaction chargeOffTransaction) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }

        LocalDate transactionDate = loan.getChargedOffOnDate();
        if (transactionDate == null) {
            transactionDate = DateUtils.getBusinessLocalDate();
        }

        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            BigDecimal amortizationAmount;
            AmortizationType amortizationType;
            if (!balance.isDeleted()) {
                // Waives and charge adjustments made before the charge-off already reduced unrecognized. A partly paid
                // and then waived charge releases only its paid part here.
                amortizationAmount = MathUtil.nullToZero(balance.getUnrecognizedAmount());
                amortizationType = AmortizationType.AM;
                balance.setChargedOffAmount(amortizationAmount);
                balance.setUnrecognizedAmount(BigDecimal.ZERO);
            } else {
                amortizationAmount = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                        loan.getId());
                amortizationType = AmortizationType.AM_ADJ;
                balance.setClosed(true);
            }
            buckets.add(balance, amortizationAmount, amortizationType);
        }

        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, transactionDate, true, buckets, chargeOffTransaction);
        final LocalDate linkDate = chargeOffTransaction.getTransactionDate() != null ? chargeOffTransaction.getTransactionDate()
                : transactionDate;
        linkSpecifiedDueDateDeferralsCreatedBeforeDueDate(loan, linkDate, chargeOffTransaction);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanUndoChargeOff(@NonNull final LoanTransaction chargeOffTransaction) {
        final Loan loan = chargeOffTransaction.getLoan();
        reverseAmortizationOfChargeOff(loan, chargeOffTransaction,
                transaction -> isRelatedToChargeOffOrItsReplay(transaction, chargeOffTransaction));
        restoreBalancesAfterChargeOff(loan, chargeOffTransaction, balance -> waivedAmountWithoutAdjustment(loan, balance));
        solveEffectiveRateAfterUndo(loan);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnChargeOffLift(@NonNull final LoanTransaction liftedChargeOff) {
        final Loan loan = liftedChargeOff.getLoan();
        reverseAmortizationOfChargeOff(loan, liftedChargeOff, transaction -> isRelatedToChargeOffOrItsReplay(transaction, liftedChargeOff));
        // A waive that caused this replay is not linked yet. Its own lifecycle adjustment changes the balance later, so
        // fold only the waives made after the charge-off.
        restoreBalancesAfterChargeOff(loan, liftedChargeOff, balance -> waivedAmountWithoutAdjustment(loan, balance)
                .min(waivedAmountAfter(loan, balance, liftedChargeOff.getTransactionDate())));
    }

    /**
     * Reverses the amortization RELATED to the charge-off. The flush is necessary because a replay runs with flush mode
     * COMMIT: without it, the queries for the recognized amount still count the reversed transactions.
     */
    private void reverseAmortizationOfChargeOff(final Loan loan, final LoanTransaction chargeOffTransaction,
            final Predicate<LoanTransaction> relatedToChargeOff) {
        final List<LoanTransaction> amortizations = loan.getLoanTransactions().stream()
                .filter(transaction -> transaction.isDeferredChargeAmortization() || transaction.isDeferredChargeAmortizationAdjustment())
                .filter(transaction -> transaction.getTransactionDate().equals(chargeOffTransaction.getTransactionDate())
                        && relatedToChargeOff.test(transaction))
                .toList();
        if (amortizations.isEmpty()) {
            return;
        }
        amortizations.forEach(transaction -> {
            transaction.reverse();
            journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
            final LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(transaction);
            businessEventNotifierService.notifyPostBusinessEvent(new LoanAdjustTransactionBusinessEvent(data));
        });
        loanTransactionRepository.flush();
    }

    private void restoreBalancesAfterChargeOff(final Loan loan, final LoanTransaction chargeOffTransaction,
            final Function<LoanDeferredChargeBalance, BigDecimal> amountToFold) {

        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal chargedOff = MathUtil.nullToZero(balance.getChargedOffAmount());
            // Waive after charge-off left the balance untouched; the waived amount gets no further recognition. Fold it
            // into amount_adjustment so tillDate/COB does not restore amortization. The rest (e.g. the paid part of the
            // charge) goes back to unrecognized.
            final BigDecimal folded = MathUtil.isGreaterThanZero(chargedOff) ? chargedOff.min(amountToFold.apply(balance))
                    : BigDecimal.ZERO;
            balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(folded));
            // The charged-off amount is negative when a charge adjustment also took back recognized income. The
            // subsequent amortization reverses that income, thus nothing is left to recognize.
            balance.setUnrecognizedAmount(
                    MathUtil.negativeToZero(MathUtil.add(balance.getUnrecognizedAmount(), chargedOff.subtract(folded))));
            balance.setChargedOffAmount(BigDecimal.ZERO);
            balance.setChargeOffWindowEndDate(null);
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);
        reverseSpecifiedDueDateDeferralsCreatedBeforeDueDate(loan, chargeOffTransaction.getTransactionDate(), chargeOffTransaction);
    }

    /**
     * Release amortization is RELATED to the charge-off or contract-termination transaction. A reverse-replay replaces
     * that transaction and keeps RELATED pointing at the old one; follow the REPLAYED chain from the current one.
     */
    private boolean isRelatedToOrItsReplay(final LoanTransaction amortization, final LoanTransaction relatedTransaction) {
        return amortization.getLoanTransactionRelations().stream()
                .filter(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType()))
                .map(LoanTransactionRelation::getToTransaction).anyMatch(relatedTo -> isSameOrReplayedFrom(relatedTransaction, relatedTo));
    }

    private boolean isRelatedToChargeOffOrItsReplay(final LoanTransaction amortization, final LoanTransaction chargeOffTransaction) {
        return isRelatedToOrItsReplay(amortization, chargeOffTransaction);
    }

    private List<AmortizationAllocationMappingDTO> mappingsFor(final LoanDeferredChargeBalance balance, final Long loanId) {
        if (balance.getLoanTransaction() == null || balance.getLoanTransaction().getId() == null) {
            return List.of();
        }
        return loanAmortizationAllocationMappingRepository
                .findNonReversedAmortizationMappingsByBaseTransactionAndLoan(balance.getLoanTransaction().getId(), loanId);
    }

    private boolean isSameOrReplayedFrom(final LoanTransaction relatedTransaction, final LoanTransaction relatedTo) {
        LoanTransaction cursor = relatedTransaction;
        while (cursor != null) {
            if (cursor.equals(relatedTo)) {
                return true;
            }
            cursor = cursor.getLoanTransactionRelations().stream()
                    .filter(rel -> LoanTransactionRelationTypeEnum.REPLAYED.equals(rel.getRelationType()))
                    .map(LoanTransactionRelation::getToTransaction).findFirst().orElse(null);
        }
        return false;
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnChargeOffReplay(@NonNull final LoanTransaction oldChargeOff,
            @NonNull final LoanTransaction newChargeOff) {
        final Loan loan = oldChargeOff.getLoan();

        reverseAmortizationOfChargeOff(loan, oldChargeOff,
                transaction -> transaction.getLoanTransactionRelations().stream()
                        .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                                && oldChargeOff.equals(rel.getToTransaction())));

        final AmortizationBuckets buckets = new AmortizationBuckets();
        final AmortizationBuckets catchUp = new AmortizationBuckets();
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            if (balance.isDeleted()) {
                buckets.add(balance, loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                        loan.getId()), AmortizationType.AM_ADJ);
                balance.setClosed(true);
            } else if (MathUtil.isGreaterThanZero(waivedAmountWithoutAdjustment(loan, balance))
                    || hasChargeAdjustmentInProgress(loan, balance, newChargeOff)) {
                // The waive or changed charge adjustment that caused this replay is not linked yet. Its own lifecycle
                // adjustment settles the balance.
                balance.setUnrecognizedAmount(MathUtil
                        .negativeToZero(MathUtil.add(balance.getUnrecognizedAmount(), MathUtil.nullToZero(balance.getChargedOffAmount()))));
                balance.setChargedOffAmount(BigDecimal.ZERO);
            } else {
                settleBalanceOnChargeOff(loan, balance, newChargeOff, buckets, catchUp);
            }
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, newChargeOff.getTransactionDate(), true, catchUp, null);
        saveAmortizationTransactions(loan, newChargeOff.getTransactionDate(), true, buckets, newChargeOff);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(@NonNull final LoanTransaction lifecycleTransaction) {
        final Loan loan = lifecycleTransaction.getLoan();
        if (!loan.isChargedOff() || lifecycleTransaction.getId() == null) {
            return;
        }
        final LoanTransaction chargeOffTransaction = loan.findChargedOffTransaction();
        if (chargeOffTransaction == null) {
            return;
        }
        // The charge-off released the deferred income before the refund was split. A fee refund can change several
        // balances. A refund dated on the charge-off date is made after the release and does not change it.
        if (lifecycleTransaction.isFeeRefund() || lifecycleTransaction.isChargeRefund()) {
            if (lifecycleTransaction.getUnrecognizedIncomePortion() != null
                    && DateUtils.isBefore(lifecycleTransaction.getTransactionDate(), chargeOffTransaction.getTransactionDate())) {
                processDeferredChargeAmortizationOnChargeOffReplay(chargeOffTransaction, chargeOffTransaction);
            }
            return;
        }
        // A waive dated after charge-off still settles when apply linked it: the fee left charge-off, and any paid
        // remainder must go to charge-off expense. A charged-off waive with no ADJUSTMENT link stays a no-op.
        if (lifecycleTransaction.isChargesWaiver()) {
            final LoanDeferredChargeBalance waivedBalance = loanDeferredChargeBalanceRepository
                    .findBalanceForAdjustment(lifecycleTransaction.getId());
            if (waivedBalance == null) {
                return;
            }
            settleChargedOffLifecycleBalance(loan, lifecycleTransaction, chargeOffTransaction, waivedBalance);
            return;
        }
        if (DateUtils.isAfter(lifecycleTransaction.getTransactionDate(), loan.getChargedOffOnDate())
                || !isAdjustedBeforeChargeOff(lifecycleTransaction, chargeOffTransaction)) {
            return;
        }
        final LoanDeferredChargeBalance balance = loanDeferredChargeBalanceRepository
                .findBalanceForAdjustment(lifecycleTransaction.getId());
        if (balance == null) {
            return;
        }
        settleChargedOffLifecycleBalance(loan, lifecycleTransaction, chargeOffTransaction, balance);
    }

    private void settleChargedOffLifecycleBalance(final Loan loan, final LoanTransaction lifecycleTransaction,
            final LoanTransaction chargeOffTransaction, final LoanDeferredChargeBalance balance) {
        if (lifecycleTransaction.isChargeAdjustment()) {
            // The replay ran before the changed charge adjustment was linked: settle now.
            processDeferredChargeAmortizationOnChargeOffReplay(chargeOffTransaction, chargeOffTransaction);
            return;
        }
        final AmortizationBuckets buckets = new AmortizationBuckets();
        final AmortizationBuckets catchUp = new AmortizationBuckets();
        settleBalanceOnChargeOff(loan, balance, chargeOffTransaction, buckets, catchUp);
        loanDeferredChargeBalanceRepository.save(balance);
        saveAmortizationTransactions(loan, chargeOffTransaction.getTransactionDate(), true, catchUp, null);
        saveAmortizationTransactions(loan, chargeOffTransaction.getTransactionDate(), true, buckets, chargeOffTransaction);
    }

    /**
     * Settles a balance against the charge-off, when no amortization is RELATED to that charge-off for the balance:
     * reverses the income recognized above the charge-off date target or recognizes the income missing below it, then
     * releases the rest of the deferred income. The missing income goes to {@code catchUp}. It is not RELATED to the
     * charge-off, because it is fee income and not a part of the release.
     * <p>
     * Only adjustments made before the charge-off reduce the release. A charge adjustment made after the charge-off
     * debits fee income instead of deferred income, so its amount must be released too. The amount to recognize is
     * negative when the waives and charge adjustments together are above the charge amount.
     * <p>
     * A sale before the charge-off recognized the remaining income already. That income stays fee income: only the part
     * above the amount to recognize is reversed.
     * <p>
     * A waiver with a stored deferred part already booked the recognized unpaid income as a loss, so the recognized
     * income is not reversed.
     */
    private void settleBalanceOnChargeOff(final Loan loan, final LoanDeferredChargeBalance balance,
            final LoanTransaction chargeOffTransaction, final AmortizationBuckets buckets, final AmortizationBuckets catchUp) {
        final List<LoanTransaction> linkedAdjustments = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
        final BigDecimal adjustedAfterChargeOff = linkedAdjustments.stream()
                .filter(adjustment -> !reducesChargeOffRelease(adjustment, chargeOffTransaction))
                .map(adjustment -> adjustmentAmountForBalance(balance, adjustment)).reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal amountToRecognize = balance.getAmount().subtract(MathUtil.nullToZero(balance.getAmountAdjustment()))
                .add(adjustedAfterChargeOff);

        BigDecimal recognized = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                loan.getId());
        BigDecimal amortizationTillChargeOff;
        if (isSpecifiedDueDateDueAfter(balance, chargeOffTransaction.getTransactionDate())) {
            // A charge due after the charge-off has no income to catch up. The release includes all deferred income.
            amortizationTillChargeOff = recognized;
        } else {
            amortizationTillChargeOff = calculateAmortizationTillChargeOff(loan, balance, chargeOffTransaction, linkedAdjustments);
            if (recognized.compareTo(amortizationTillChargeOff) > 0
                    && isReleasedBySaleBeforeChargeOff(loan, balance, chargeOffTransaction)) {
                amortizationTillChargeOff = recognized;
            }
        }
        amortizationTillChargeOff = amortizationTillChargeOff.min(amountToRecognize);
        if (recognized.compareTo(amortizationTillChargeOff) > 0 && linkedAdjustments.stream()
                .anyMatch(adjustment -> adjustment.isChargesWaiver() && adjustment.getUnrecognizedIncomePortion() != null)) {
            amortizationTillChargeOff = recognized;
        }
        if (recognized.compareTo(amortizationTillChargeOff) < 0) {
            catchUp.add(balance, amortizationTillChargeOff.subtract(recognized), AmortizationType.AM);
            recognized = amortizationTillChargeOff;
        } else if (recognized.compareTo(amortizationTillChargeOff) > 0 && amountToRecognize.compareTo(balance.getAmount()) < 0) {
            buckets.add(balance, recognized.subtract(amortizationTillChargeOff), AmortizationType.AM_ADJ);
            recognized = amortizationTillChargeOff;
        }
        buckets.add(balance, amountToRecognize.subtract(recognized), AmortizationType.AM);
        balance.setChargedOffAmount(MathUtil.subtract(balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()), recognized));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
    }

    /**
     * Uses the transfer history and not the current owner, because a buyback does not reverse the release of the sale.
     * The creation time is necessary because a loan can be charged off and then sold on the same date. That sale
     * releases nothing.
     */
    private boolean isReleasedBySaleBeforeChargeOff(final Loan loan, final LoanDeferredChargeBalance balance,
            final LoanTransaction chargeOffTransaction) {
        return originalTransaction(chargeOffTransaction).getCreatedDate()
                .flatMap(chargeOffCreatedDate -> externalAssetOwnerTransferRepository.findLatestSettlementDateUntil(loan.getId(),
                        SETTLED_SALE_STATUSES, chargeOffTransaction.getTransactionDate(), chargeOffCreatedDate))
                .filter(settlementDate -> isIncludedInSale(balance, settlementDate)).isPresent();
    }

    private BigDecimal calculateAmortizationTillChargeOff(final Loan loan, final LoanDeferredChargeBalance balance,
            final LoanTransaction chargeOffTransaction, final List<LoanTransaction> linkedAdjustments) {
        final LocalDate chargeOffDate = chargeOffTransaction.getTransactionDate();
        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : chargeOffDate;
        final LocalDate windowEnd = balance.getChargeOffWindowEndDate() != null ? balance.getChargeOffWindowEndDate()
                : resolveWindowEnd(balance, maturityDate);
        LocalDate tillDatePlusOne = chargeOffDate.plusDays(1);
        if (DateUtils.isAfter(tillDatePlusOne, windowEnd)) {
            tillDatePlusOne = windowEnd;
        }
        if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE
                && loanDeferredChargeEffectiveRateService != null) {
            return MathUtil.nullToZero(loanDeferredChargeEffectiveRateService
                    .recognizableTillDate(loan, chargeOffDate.plusDays(1), chargeOffDate).get(balance));
        }
        final List<AmortizationAdjustment> adjustments = adjustmentsForBalance(balance, linkedAdjustments,
                adjustment -> reducesChargeOffRelease(adjustment, chargeOffTransaction));
        final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
        final List<AmortizationAllocationMappingDTO> mappings = mappingsFor(balance, loan.getId());
        final WindowState window = LoanDeferredChargeFlatRecognition.bookingWindow(balance, windowEnd, mappings, alreadyAmortizedAmount);
        return LoanDeferredChargeFlatRecognition.bookedRecognizable(balance, adjustments, window, tillDatePlusOne, loan.getCurrency());
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnContractTermination(@NonNull final Loan loan,
            @NonNull final LoanTransaction terminationTransaction) {
        final LocalDate terminationDate = terminationTransaction.getTransactionDate() != null ? terminationTransaction.getTransactionDate()
                : DateUtils.getBusinessLocalDate();
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, terminationDate, true, true);
        // Catch-up and early Deferred Charge linking apply only to balances this termination has not processed yet.
        // A later same-day add is still unprocessed, so it is treated as present at termination.
        amortizeOpenBalancesTillDate(loan, terminationDate, true, false, true, true);
        linkSpecifiedDueDateDeferralsCreatedBeforeDueDate(loan, terminationDate, terminationTransaction);

        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }
        final AmortizationBuckets firstRelease = new AmortizationBuckets();
        final AmortizationBuckets laterRelease = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            if (balance.isDeleted()) {
                continue;
            }
            // A Deferred Charge dated after termination belongs to a charge added later. Leave it for due-date COB
            // or closure, and do not mark it processed.
            if (balance.getDate() != null && DateUtils.isAfter(balance.getDate(), terminationDate)) {
                continue;
            }
            final BigDecimal amortizationAmount = MathUtil.nullToZero(balance.getUnrecognizedAmount());
            balance.setUnrecognizedAmount(BigDecimal.ZERO);
            if (balance.isProcessedByContractTermination()) {
                // Restored unrecognized after the first processing is recognized on the current business / COB date
                // and is not linked to termination.
                laterRelease.add(balance, amortizationAmount, AmortizationType.AM);
            } else {
                firstRelease.add(balance, amortizationAmount, AmortizationType.AM);
                balance.setProcessedByContractTermination(true);
            }
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, terminationDate, true, firstRelease, terminationTransaction);
        saveAmortizationTransactions(loan, DateUtils.getBusinessLocalDate(), true, laterRelease, null);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnUndoContractTermination(@NonNull final LoanTransaction terminationTransaction) {
        final Loan loan = terminationTransaction.getLoan();
        final List<LoanDeferredChargeBalance> balancesTouched = new ArrayList<>();
        final List<LoanDeferredChargeBalance> deletedBalancesToReopen = new ArrayList<>();
        loan.getLoanTransactions().stream()
                .filter(transaction -> transaction.isDeferredChargeAmortization() || transaction.isDeferredChargeAmortizationAdjustment())
                .filter(transaction -> !transaction.isReversed() && isRelatedToOrItsReplay(transaction, terminationTransaction))
                .forEach(transaction -> {
                    transaction.reverse();
                    journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
                    businessEventNotifierService.notifyPostBusinessEvent(
                            new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(transaction)));
                    applyReversedAmortizationToBalances(loan, transaction, balancesTouched, deletedBalancesToReopen);
                });
        if (!balancesTouched.isEmpty()) {
            loanDeferredChargeBalanceRepository.saveAll(balancesTouched);
        }
        reverseSpecifiedDueDateDeferralsCreatedBeforeDueDate(loan, terminationTransaction.getTransactionDate(), terminationTransaction);
        clearProcessedByContractTermination(loan);
        solveEffectiveRateAfterUndo(loan);
    }

    /**
     * The undo of a charge-off or a contract termination can remove a charge that was deferred early, or restore an
     * amount that changed in the meantime. A solve that still agrees with the charges stays in use.
     */
    private void solveEffectiveRateAfterUndo(final Loan loan) {
        if (loanDeferredChargeEffectiveRateService != null
                && loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(loan.getId())) {
            loanDeferredChargeEffectiveRateService.ensureSolve(loan, DateUtils.getBusinessLocalDate());
        }
    }

    private void clearProcessedByContractTermination(final Loan loan) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalse(loan.getId());
        boolean changed = false;
        for (final LoanDeferredChargeBalance balance : balances) {
            if (balance.isProcessedByContractTermination()) {
                balance.setProcessedByContractTermination(false);
                changed = true;
            }
        }
        if (changed) {
            loanDeferredChargeBalanceRepository.saveAll(balances);
        }
    }

    /**
     * Persist which early-recognition event created a specified-due-date Deferred Charge dated before the charge due
     * date, so undo reverses only that event's Deferred Charge.
     */
    private void linkSpecifiedDueDateDeferralsCreatedBeforeDueDate(final Loan loan, final LocalDate eventDate,
            final LoanTransaction eventTransaction) {
        if (eventDate == null || eventTransaction == null) {
            return;
        }
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            final LoanCharge charge = balance.getLoanCharge();
            final LoanTransaction deferredCharge = balance.getLoanTransaction();
            if (charge == null || !charge.isSpecifiedDueDate() || charge.getDueLocalDate() == null
                    || !DateUtils.isAfter(charge.getDueLocalDate(), eventDate) || deferredCharge == null || balance.getDate() == null
                    || !balance.getDate().equals(eventDate)) {
                continue;
            }
            if (isRelatedToChargeOffOrContractTermination(deferredCharge)) {
                continue;
            }
            if (eventTransaction.isContractTermination() && balance.isProcessedByContractTermination()) {
                continue;
            }
            LoanTransactionRelation.linkToTransaction(deferredCharge, eventTransaction, LoanTransactionRelationTypeEnum.RELATED);
            loanTransactionRepository.saveAndFlush(deferredCharge);
        }
    }

    private boolean isRelatedToChargeOffOrContractTermination(final LoanTransaction deferredCharge) {
        return deferredCharge.getLoanTransactionRelations().stream()
                .filter(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType()))
                .map(LoanTransactionRelation::getToTransaction)
                .anyMatch(relatedTo -> relatedTo != null && (relatedTo.isChargeOff() || relatedTo.isContractTermination()));
    }

    /**
     * A specified-due-date charge due after an early-recognition event was deferred before its due date. Undo of that
     * event reverses the Deferred Charge it created. If the due date has already arrived, recreate it dated the due
     * date so daily amortization starts from the charge due date.
     */
    private void reverseSpecifiedDueDateDeferralsCreatedBeforeDueDate(final Loan loan, final LocalDate eventDate,
            final LoanTransaction eventTransaction) {
        if (eventDate == null || eventTransaction == null) {
            return;
        }
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            final LoanCharge charge = balance.getLoanCharge();
            final LoanTransaction deferredCharge = balance.getLoanTransaction();
            if (charge == null || charge.getId() == null || !charge.isSpecifiedDueDate() || charge.getDueLocalDate() == null
                    || !DateUtils.isAfter(charge.getDueLocalDate(), eventDate) || deferredCharge == null
                    || !isRelatedToOrItsReplay(deferredCharge, eventTransaction)) {
                continue;
            }
            loanDeferredChargeWritePlatformService.reverseForLoanCharge(charge.getId()).ifPresent(reversed -> {
                journalEntryPoster.postJournalEntriesForLoanTransaction(reversed, false, false);
                businessEventNotifierService.notifyPostBusinessEvent(
                        new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(reversed)));
            });
            if (!DateUtils.isAfter(charge.getDueLocalDate(), DateUtils.getBusinessLocalDate())) {
                loanDeferredChargeWritePlatformService.createForEffectiveCharge(loan, charge, charge.getDueLocalDate());
            }
        }
    }

    private static boolean isSpecifiedDueDateDueAfter(final LoanDeferredChargeBalance balance, final LocalDate tillDate) {
        final LoanCharge charge = balance.getLoanCharge();
        return charge != null && charge.isSpecifiedDueDate() && charge.getDueLocalDate() != null
                && DateUtils.isAfter(charge.getDueLocalDate(), tillDate);
    }

    /**
     * A linked waive already reduced deferred income, including a waive dated after charge-off that dropped the fee. A
     * charge adjustment reduces the release only when it was made before the charge-off.
     */
    private static boolean reducesChargeOffRelease(final LoanTransaction adjustment, final LoanTransaction chargeOffTransaction) {
        return adjustment.isChargesWaiver() || isAdjustedBeforeChargeOff(adjustment, chargeOffTransaction);
    }

    /**
     * True when the waive or charge adjustment debits deferred income, because the charge-off does not include its
     * amount. A waive dated on the charge-off date always does. A charge adjustment dated on that date does only when
     * it was made before the charge-off.
     */
    static boolean isAdjustedBeforeChargeOff(final LoanTransaction adjustment, final LoanTransaction chargeOffTransaction) {
        if (!DateUtils.isEqual(adjustment.getTransactionDate(), chargeOffTransaction.getTransactionDate())) {
            return DateUtils.isBefore(adjustment.getTransactionDate(), chargeOffTransaction.getTransactionDate());
        }
        if (!adjustment.isChargeAdjustment()) {
            return true;
        }
        final Long adjustmentId = originalTransaction(adjustment).getId();
        final Long chargeOffId = originalTransaction(chargeOffTransaction).getId();
        return adjustmentId != null && chargeOffId != null && adjustmentId < chargeOffId;
    }

    /**
     * A reverse-replay gives the transaction a new id. The id and the creation time of the first transaction of the
     * REPLAYED chain keep the order in which the transactions were made.
     */
    private static LoanTransaction originalTransaction(final LoanTransaction transaction) {
        LoanTransaction cursor = transaction;
        LoanTransaction replayedFrom = transaction;
        while (replayedFrom != null) {
            cursor = replayedFrom;
            replayedFrom = cursor.getLoanTransactionRelations().stream()
                    .filter(rel -> LoanTransactionRelationTypeEnum.REPLAYED.equals(rel.getRelationType()))
                    .map(LoanTransactionRelation::getToTransaction).findFirst().orElse(null);
        }
        return cursor;
    }

    /**
     * True when the charge has a charge adjustment that is dated before the charge-off and has no ADJUSTMENT relation
     * yet. A charge adjustment dated before the deferral can stay without the relation, so it is not in progress.
     */
    private static boolean hasChargeAdjustmentInProgress(final Loan loan, final LoanDeferredChargeBalance balance,
            final LoanTransaction chargeOffTransaction) {
        return balance.getLoanCharge() != null && loan.getLoanTransactions().stream().filter(LoanTransaction::isChargeAdjustment)
                .filter(adjustment -> !DateUtils.isBefore(adjustment.getTransactionDate(), balance.getDate())
                        && DateUtils.isBefore(adjustment.getTransactionDate(), chargeOffTransaction.getTransactionDate()))
                .filter(adjustment -> adjustment.getLoanTransactionRelations().stream()
                        .anyMatch(rel -> LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT.equals(rel.getRelationType())
                                && balance.getLoanCharge().equals(rel.getToCharge())))
                .anyMatch(adjustment -> adjustment.getLoanTransactionRelations().stream()
                        .noneMatch(rel -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(rel.getRelationType())));
    }

    private static BigDecimal waivedAmountAfter(final Loan loan, final LoanDeferredChargeBalance balance, final LocalDate chargeOffDate) {
        return loan.getLoanTransactions().stream().filter(LoanTransaction::isChargesWaiver)
                .filter(waive -> DateUtils.isAfter(waive.getTransactionDate(), chargeOffDate))
                .filter(waive -> waive.getLoanChargesPaid().stream()
                        .anyMatch(paidBy -> paidBy.getLoanCharge().equals(balance.getLoanCharge())))
                .map(LoanTransaction::getAmount).map(MathUtil::nullToZero).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Waived amount of the charge that no ADJUSTMENT relation represents: the waive is still in progress, or it is
     * dated after the charge-off and did not change the balance.
     */
    private BigDecimal waivedAmountWithoutAdjustment(final Loan loan, final LoanDeferredChargeBalance balance) {
        if (balance.getLoanCharge() == null) {
            return BigDecimal.ZERO;
        }
        final BigDecimal waived = MathUtil.nullToZero(balance.getLoanCharge().getAmountWaived(loan.getCurrency()).getAmount());
        if (!MathUtil.isGreaterThanZero(waived)) {
            return BigDecimal.ZERO;
        }
        final BigDecimal linkedWaives = loanTransactionRepository.findAdjustments(balance.getLoanTransaction()).stream()
                .filter(LoanTransaction::isChargesWaiver).map(LoanTransaction::getAmount).map(MathUtil::nullToZero)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return MathUtil.subtractToZero(waived, linkedWaives);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationForDeletedBalances(@NonNull final Loan loan, @NonNull final LocalDate transactionDate,
            final boolean addJournal) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId())
                .stream().filter(LoanDeferredChargeBalance::isDeleted).toList();
        if (balances.isEmpty()) {
            return;
        }

        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            // Reverse recognized income only — amount − unrecognized would also count adjustments.
            final BigDecimal amortizationAmount = loanAmortizationAllocationService
                    .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
            balance.setClosed(true);
            buckets.add(balance, amortizationAmount, AmortizationType.AM_ADJ);
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, transactionDate, addJournal, buckets, null);
    }

    /**
     * Builds AM / AM_ADJ transactions from the gross mapping totals of this run (not income-type nets). Each mapping is
     * attached to the matching transaction type so allocation rows are never dropped when AM and AM_ADJ cancel in a
     * net. Up to two transactions per run when both directions exist and the types differ.
     */
    private void saveAmortizationTransactions(final Loan loan, final LocalDate transactionDate, final boolean addJournal,
            final AmortizationBuckets buckets, final LoanTransaction relatedTransaction) {
        if (MathUtil.isGreaterThanZero(buckets.amFee) || MathUtil.isGreaterThanZero(buckets.amInterest)) {
            saveAmortizationTransaction(loan, transactionDate, addJournal, true, buckets.amFee, buckets.amInterest, buckets.amMappings,
                    relatedTransaction);
        }
        if (MathUtil.isGreaterThanZero(buckets.adjFee) || MathUtil.isGreaterThanZero(buckets.adjInterest)) {
            saveAmortizationTransaction(loan, transactionDate, addJournal, false, buckets.adjFee, buckets.adjInterest,
                    buckets.amAdjMappings, relatedTransaction);
        }
    }

    private void saveAmortizationTransaction(final Loan loan, final LocalDate transactionDate, final boolean addJournal,
            final boolean isAmortization, final BigDecimal feeAbs, final BigDecimal interestAbs,
            final List<LoanAmortizationAllocationMapping> loanAmortizationAllocationMappings, final LoanTransaction relatedTransaction) {
        LoanTransaction transaction = isAmortization
                ? LoanTransaction.deferredChargeAmortization(loan, transactionDate, feeAbs, interestAbs, externalIdFactory.create())
                : LoanTransaction.deferredChargeAmortizationAdjustment(loan, transactionDate, feeAbs, interestAbs,
                        externalIdFactory.create());
        if (relatedTransaction != null) {
            LoanTransactionRelation.linkToTransaction(transaction, relatedTransaction, LoanTransactionRelationTypeEnum.RELATED);
        }
        loan.addLoanTransaction(transaction);

        transaction = loanTransactionRepository.saveAndFlush(transaction);
        final LoanTransaction finalTransaction = transaction;
        loanAmortizationAllocationMappings.forEach(loanAmortizationAllocationMapping -> loanAmortizationAllocationService
                .setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(loanAmortizationAllocationMapping, finalTransaction));

        if (addJournal) {
            journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
        }

        final BusinessEvent<?> event = isAmortization ? new LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent(transaction)
                : new LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent(transaction);
        businessEventNotifierService.notifyPostBusinessEvent(event);
    }

    /**
     * FLAT util segments from ADJUSTMENT relations, plus any balance {@code amount_adjustment} not yet represented by
     * those relations (e.g. charged_off folded into amount_adjustment on undo charge-off after a waive that did not
     * touch the deferred balance).
     */
    static List<AmortizationAdjustment> adjustmentsForBalance(final LoanDeferredChargeBalance balance,
            final List<LoanTransaction> adjustmentTxns) {
        return adjustmentsForBalance(balance, adjustmentTxns, _ -> true);
    }

    /**
     * Catch-up uses every linked adjustment to compute the unpaired remainder, then keeps only the adjustments dated on
     * or before {@code tillDate}. A later linked adjustment must not become an unpaired remainder on the balance date.
     */
    static List<AmortizationAdjustment> adjustmentsForBalanceAsOfTillDate(final LoanDeferredChargeBalance balance,
            final List<LoanTransaction> adjustmentTxns, final LocalDate tillDate) {
        return adjustmentsForBalance(balance, adjustmentTxns, adjustment -> isAdjustmentOnOrBeforeTillDate(adjustment, tillDate),
                adjustmentTxns);
    }

    private static List<AmortizationAdjustment> adjustmentsForBalance(final LoanDeferredChargeBalance balance,
            final List<LoanTransaction> adjustmentTxns, final Predicate<LoanTransaction> included) {
        return adjustmentsForBalance(balance, adjustmentTxns, included, adjustmentTxns.stream().filter(included).toList());
    }

    private static List<AmortizationAdjustment> adjustmentsForBalance(final LoanDeferredChargeBalance balance,
            final List<LoanTransaction> adjustmentTxns, final Predicate<LoanTransaction> included,
            final List<LoanTransaction> linkedForUnpaired) {
        final List<AmortizationAdjustment> adjustments = new ArrayList<>();
        for (final LoanTransaction adjustmentTxn : adjustmentTxns) {
            if (!included.test(adjustmentTxn)) {
                continue;
            }
            final BigDecimal adjustmentAmount = adjustmentAmountForBalance(balance, adjustmentTxn);
            adjustments.add(new AmortizationAdjustment(adjustmentTxn.deferredChargeAdjustmentSpreadDate(), adjustmentAmount));
        }
        final BigDecimal linkedTotal = linkedForUnpaired.stream().map(adjustmentTxn -> adjustmentAmountForBalance(balance, adjustmentTxn))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal unpaired = MathUtil.negativeToZero(MathUtil.nullToZero(balance.getAmountAdjustment()).subtract(linkedTotal));
        if (MathUtil.isGreaterThanZero(unpaired)) {
            adjustments.add(new AmortizationAdjustment(balance.getDate(), unpaired));
        }
        return adjustments;
    }

    static BigDecimal adjustmentAmountForBalance(final LoanDeferredChargeBalance balance, final LoanTransaction adjustmentTxn) {
        if (adjustmentTxn.getTypeOf() != null && adjustmentTxn.getTypeOf().isFeeRefund()) {
            return adjustmentTxn.deferredChargeLifecycleAdjustmentAmount(balance.getLoanCharge());
        }
        if (adjustmentTxn.getUnrecognizedIncomePortion() != null && adjustmentTxn.getTypeOf() != null
                && (adjustmentTxn.getTypeOf().isWaiveCharges() || adjustmentTxn.getTypeOf().isChargeRefund())) {
            return adjustmentTxn.getUnrecognizedIncomePortion();
        }
        return MathUtil.nullToZero(adjustmentTxn.getAmount());
    }

    /**
     * Adjustments dated after {@code tillDate} belong to a later COB day. Catch-up of an earlier day must not apply
     * them. The filter uses the transaction date; a new waiver is spread from its submitted date.
     */
    private static boolean isAdjustmentOnOrBeforeTillDate(final LoanTransaction adjustment, final LocalDate tillDate) {
        final LocalDate transactionDate = adjustment.getDateOf() != null ? adjustment.getDateOf() : adjustment.getTransactionDate();
        return transactionDate == null || !DateUtils.isAfter(transactionDate, tillDate);
    }

    /**
     * Live {@code amount_adjustment} minus linked adjustments dated after {@code tillDate}. Unpaired adjustment stays,
     * because {@link #adjustmentsForBalance} dates it on the balance date.
     */
    static BigDecimal adjustmentAmountOnOrBeforeTillDate(final LoanDeferredChargeBalance balance,
            final List<LoanTransaction> adjustmentTxns, final LocalDate tillDate) {
        BigDecimal laterLinked = BigDecimal.ZERO;
        for (final LoanTransaction adjustmentTxn : adjustmentTxns) {
            final LocalDate adjustmentDate = adjustmentTxn.getDateOf() != null ? adjustmentTxn.getDateOf()
                    : adjustmentTxn.getTransactionDate();
            if (adjustmentDate != null && DateUtils.isAfter(adjustmentDate, tillDate)) {
                laterLinked = laterLinked.add(adjustmentAmountForBalance(balance, adjustmentTxn));
            }
        }
        return MathUtil.negativeToZero(MathUtil.nullToZero(balance.getAmountAdjustment()).subtract(laterLinked));
    }

    /**
     * FULL_LOAN_TERM → current maturity. NUMBER_OF_DAYS → min(stored window end, maturity) at calculation time. Missing
     * stored window end falls back to maturity.
     */
    static LocalDate resolveWindowEnd(final LoanDeferredChargeBalance balance, final LocalDate maturityDate) {
        return balance.resolveWindowEnd(maturityDate);
    }

    private static LocalDate windowEndForCatchUp(final LoanDeferredChargeBalance balance, final LocalDate maturityDate,
            final boolean rebaseToCurrentWindow) {
        if (!rebaseToCurrentWindow && balance.getAppliedWindowEndDate() != null) {
            return balance.getAppliedWindowEndDate();
        }
        return resolveWindowEnd(balance, maturityDate);
    }

    private void snapshotWindowIfChanging(final LoanDeferredChargeBalance balance, final LocalDate currentWindowEnd) {
        final LocalDate applied = balance.getAppliedWindowEndDate();
        if (balance.getId() == null || applied == null || applied.equals(currentWindowEnd)) {
            return;
        }
        loanDeferredChargeWindowHistoryRepository.save(LoanDeferredChargeWindowHistory.snapshot(balance));
    }

    /**
     * When catch-up is dated before the current remaining-window start, restore the window that was in effect then.
     */
    private boolean restoreWindowAsOf(final LoanDeferredChargeBalance balance, final LocalDate tillDate) {
        boolean restored = false;
        while (balance.getWindowStartDate() != null && tillDate.isBefore(balance.getWindowStartDate())) {
            final LoanDeferredChargeWindowHistory previous = balance.getId() == null ? null
                    : loanDeferredChargeWindowHistoryRepository.findFirstByBalanceIdOrderByIdDesc(balance.getId()).orElse(null);
            if (previous == null) {
                break;
            }
            previous.restoreOnto(balance);
            loanDeferredChargeWindowHistoryRepository.delete(previous);
            restored = true;
        }
        return restored;
    }

    private static LocalDate getFinalDeferredChargeAmortizationTransactionDate(final Loan loan) {
        final LoanStatus status = loan.getStatus();
        return switch (status) {
            case CLOSED_OBLIGATIONS_MET -> loan.getClosedOnDate();
            case OVERPAID -> loan.getOverpaidOnDate();
            case CLOSED_WRITTEN_OFF -> loan.getWrittenOffOnDate();
            default -> throw new IllegalStateException("Unexpected value: " + status);
        };
    }

    /**
     * Collects per-run AM / AM_ADJ allocation mappings and FEE / INTEREST portion totals shared by tillDate, closure,
     * charge-off and deleted-balance paths.
     */
    private final class AmortizationBuckets {

        private final List<LoanAmortizationAllocationMapping> amMappings = new ArrayList<>();
        private final List<LoanAmortizationAllocationMapping> amAdjMappings = new ArrayList<>();
        private BigDecimal amFee = BigDecimal.ZERO;
        private BigDecimal amInterest = BigDecimal.ZERO;
        private BigDecimal adjFee = BigDecimal.ZERO;
        private BigDecimal adjInterest = BigDecimal.ZERO;

        private void add(final LoanDeferredChargeBalance balance, final BigDecimal amortizationAmount,
                final AmortizationType amortizationType) {
            if (!MathUtil.isGreaterThanZero(amortizationAmount)) {
                return;
            }
            final LoanAmortizationAllocationMapping mapping = loanAmortizationAllocationService
                    .createAmortizationAllocationMappingWithBaseLoanTransaction(balance.getLoanTransaction(), amortizationAmount,
                            amortizationType);
            final boolean interestIncome = balance.getIncomeType() == ChargeAmortizationIncomeType.INTEREST;
            if (amortizationType == AmortizationType.AM) {
                amMappings.add(mapping);
                if (interestIncome) {
                    amInterest = MathUtil.add(amInterest, amortizationAmount);
                } else {
                    amFee = MathUtil.add(amFee, amortizationAmount);
                }
            } else {
                amAdjMappings.add(mapping);
                if (interestIncome) {
                    adjInterest = MathUtil.add(adjInterest, amortizationAmount);
                } else {
                    adjFee = MathUtil.add(adjFee, amortizationAmount);
                }
            }
        }
    }
}
