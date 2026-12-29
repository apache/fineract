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
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil;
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

    @Override
    @Transactional
    public void processDeferredChargeAmortizationTillDate(@NonNull final Loan loan, @NonNull final LocalDate tillDate,
            final boolean addJournal) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }

        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : tillDate;
        LocalDate tillDatePlusOne = tillDate.plusDays(1);
        if (tillDatePlusOne.isAfter(maturityDate)) {
            tillDatePlusOne = maturityDate;
        }

        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            BigDecimal amortizationAmount;
            AmortizationType amortizationType;
            if (!balance.isDeleted()) {
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    // EFFECTIVE_RATE recognition is out of scope for this COB step; leave unrecognized untouched.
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
                final List<AmortizationAdjustment> adjustments = adjustmentsForBalance(balance, adjustmentTxns);
                final LocalDate windowEnd = resolveWindowEnd(balance, maturityDate);
                final BigDecimal grossAmortizedAmount = loanAmortizationAllocationService
                        .calculateGrossAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                final BigDecimal netDeferredAmount = MathUtil.subtract(balance.getAmount(),
                        MathUtil.nullToZero(balance.getAmountAdjustment()));
                final boolean fullyAmortizedOnSaleOrClosure = MathUtil.isZero(balance.getUnrecognizedAmount())
                        && grossAmortizedAmount.compareTo(netDeferredAmount) >= 0;
                LocalDate effectiveTillDate = fullyAmortizedOnSaleOrClosure ? windowEnd : tillDatePlusOne;
                if (DateUtils.isAfter(effectiveTillDate, windowEnd)) {
                    effectiveTillDate = windowEnd;
                }
                final BigDecimal amortizationTillDate = EqualAmortizationUtil.calculateTotalAmortizationTillDate(balance.getAmount(),
                        balance.getDate(), adjustments, windowEnd, effectiveTillDate, loan.getCurrency()).getAmount();
                if (alreadyAmortizedAmount.compareTo(amortizationTillDate) > 0) {
                    amortizationAmount = alreadyAmortizedAmount.subtract(amortizationTillDate);
                    amortizationType = AmortizationType.AM_ADJ;
                } else {
                    amortizationAmount = amortizationTillDate.subtract(alreadyAmortizedAmount);
                    amortizationType = AmortizationType.AM;
                }
                balance.setUnrecognizedAmount(MathUtil.subtract(balance.getAmount(), balance.getAmountAdjustment(), amortizationTillDate));
            } else {
                // Reverse only previously recognized income (not amount − unrecognized, which includes adjustments).
                amortizationAmount = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                        loan.getId());
                amortizationType = AmortizationType.AM_ADJ;
                balance.setClosed(true);
            }
            buckets.add(balance, amortizationAmount, amortizationType);
        }

        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, tillDate, addJournal, buckets, null);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanClosure(@NonNull final Loan loan, final boolean addJournal) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }

        releaseRemainingDeferredChargeIncome(loan, getFinalDeferredChargeAmortizationTransactionDate(loan), addJournal, balances);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanSale(@NonNull final Loan loan, @NonNull final LocalDate transactionDate,
            final boolean addJournal) {
        // Transfer may run before the daily deferred-charge COB step. Create due specified-due-date deferrals first so
        // a charge that becomes effective on the settlement date is released on that date.
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, transactionDate);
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
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, settlementDate);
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
     * Recalculates each open FLAT balance to its window end and posts AM or AM_ADJ against already recognized income.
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
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    continue;
                }
                // Charge-off already released remaining unrecognized (and may have linked ADJUSTMENT after that). Do
                // not recalculate AM/AM_ADJ — that would claw back fee income a second time.
                if (loan.isChargedOff()) {
                    continue;
                }
                // Recalculate to window end (same approach as capitalized income / buy-down fee on closure) so a
                // waive or charge adjustment after partial recognition can reverse excess recognized income, not only
                // release remaining unrecognized.
                final List<LoanTransaction> adjustmentTxns = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
                final List<AmortizationAdjustment> adjustments = adjustmentsForBalance(balance, adjustmentTxns);
                final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                        .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                final LocalDate windowEnd = resolveWindowEnd(balance, maturityDate);
                final BigDecimal amortizationTillDate = EqualAmortizationUtil.calculateTotalAmortizationTillDate(balance.getAmount(),
                        balance.getDate(), adjustments, windowEnd, windowEnd, loan.getCurrency()).getAmount();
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
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, chargeOffDate);
        processDeferredChargeAmortizationTillDate(loan, chargeOffDate, true);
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
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    continue;
                }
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
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnLoanUndoChargeOff(@NonNull final LoanTransaction chargeOffTransaction) {
        final Loan loan = chargeOffTransaction.getLoan();
        reverseAmortizationOfChargeOff(loan, chargeOffTransaction,
                transaction -> isRelatedToChargeOffOrItsReplay(transaction, chargeOffTransaction));
        restoreBalancesAfterChargeOff(loan, balance -> waivedAmountWithoutAdjustment(loan, balance));
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnChargeOffLift(@NonNull final LoanTransaction liftedChargeOff) {
        final Loan loan = liftedChargeOff.getLoan();
        reverseAmortizationOfChargeOff(loan, liftedChargeOff, transaction -> isRelatedToChargeOffOrItsReplay(transaction, liftedChargeOff));
        // A waive that caused this replay is not linked yet. Its own lifecycle adjustment changes the balance later, so
        // fold only the waives made after the charge-off.
        restoreBalancesAfterChargeOff(loan, balance -> waivedAmountWithoutAdjustment(loan, balance)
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

    private void restoreBalancesAfterChargeOff(final Loan loan, final Function<LoanDeferredChargeBalance, BigDecimal> amountToFold) {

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
    }

    /**
     * Charge-off release amortization is RELATED to the charge-off transaction. A reverse-replay replaces the
     * charge-off and keeps RELATED pointing at the old one; follow the REPLAYED chain from the current charge-off.
     */
    private boolean isRelatedToChargeOffOrItsReplay(final LoanTransaction amortization, final LoanTransaction chargeOffTransaction) {
        return amortization.getLoanTransactionRelations().stream()
                .filter(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType()))
                .map(LoanTransactionRelation::getToTransaction)
                .anyMatch(relatedTo -> isSameOrReplayedFrom(chargeOffTransaction, relatedTo));
    }

    private boolean isSameOrReplayedFrom(final LoanTransaction chargeOffTransaction, final LoanTransaction relatedTo) {
        LoanTransaction cursor = chargeOffTransaction;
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
            } else if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE
                    || MathUtil.isGreaterThanZero(waivedAmountWithoutAdjustment(loan, balance))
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
        if (!loan.isChargedOff() || lifecycleTransaction.getId() == null
                || DateUtils.isAfter(lifecycleTransaction.getTransactionDate(), loan.getChargedOffOnDate())) {
            return;
        }
        final LoanTransaction chargeOffTransaction = loan.findChargedOffTransaction();
        if (chargeOffTransaction == null || !isAdjustedBeforeChargeOff(lifecycleTransaction, chargeOffTransaction)) {
            return;
        }
        final LoanDeferredChargeBalance balance = loanDeferredChargeBalanceRepository
                .findBalanceForAdjustment(lifecycleTransaction.getId());
        if (balance == null) {
            return;
        }
        if (lifecycleTransaction.isChargeAdjustment()) {
            // The replay ran before the changed charge adjustment was linked: settle now.
            processDeferredChargeAmortizationOnChargeOffReplay(chargeOffTransaction, chargeOffTransaction);
            return;
        }
        if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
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
     */
    private void settleBalanceOnChargeOff(final Loan loan, final LoanDeferredChargeBalance balance,
            final LoanTransaction chargeOffTransaction, final AmortizationBuckets buckets, final AmortizationBuckets catchUp) {
        final List<LoanTransaction> linkedAdjustments = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
        final BigDecimal adjustedAfterChargeOff = linkedAdjustments.stream()
                .filter(adjustment -> !isAdjustedBeforeChargeOff(adjustment, chargeOffTransaction)).map(LoanTransaction::getAmount)
                .map(MathUtil::nullToZero).reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal amountToRecognize = balance.getAmount().subtract(MathUtil.nullToZero(balance.getAmountAdjustment()))
                .add(adjustedAfterChargeOff);

        BigDecimal recognized = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(),
                loan.getId());
        BigDecimal amortizationTillChargeOff = calculateAmortizationTillChargeOff(loan, balance, chargeOffTransaction, linkedAdjustments);
        if (recognized.compareTo(amortizationTillChargeOff) > 0 && isReleasedBySaleBeforeChargeOff(loan, balance, chargeOffTransaction)) {
            amortizationTillChargeOff = recognized;
        }
        amortizationTillChargeOff = amortizationTillChargeOff.min(amountToRecognize);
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
        final List<AmortizationAdjustment> adjustments = adjustmentsForBalance(balance, linkedAdjustments,
                adjustment -> isAdjustedBeforeChargeOff(adjustment, chargeOffTransaction));
        return EqualAmortizationUtil.calculateTotalAmortizationTillDate(balance.getAmount(), balance.getDate(), adjustments, windowEnd,
                tillDatePlusOne, loan.getCurrency()).getAmount();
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
            final AmortizationBuckets buckets, final LoanTransaction chargeOffTransaction) {
        if (MathUtil.isGreaterThanZero(buckets.amFee) || MathUtil.isGreaterThanZero(buckets.amInterest)) {
            saveAmortizationTransaction(loan, transactionDate, addJournal, true, buckets.amFee, buckets.amInterest, buckets.amMappings,
                    chargeOffTransaction);
        }
        if (MathUtil.isGreaterThanZero(buckets.adjFee) || MathUtil.isGreaterThanZero(buckets.adjInterest)) {
            saveAmortizationTransaction(loan, transactionDate, addJournal, false, buckets.adjFee, buckets.adjInterest,
                    buckets.amAdjMappings, chargeOffTransaction);
        }
    }

    private void saveAmortizationTransaction(final Loan loan, final LocalDate transactionDate, final boolean addJournal,
            final boolean isAmortization, final BigDecimal feeAbs, final BigDecimal interestAbs,
            final List<LoanAmortizationAllocationMapping> loanAmortizationAllocationMappings, final LoanTransaction chargeOffTransaction) {
        LoanTransaction transaction = isAmortization
                ? LoanTransaction.deferredChargeAmortization(loan, transactionDate, feeAbs, interestAbs, externalIdFactory.create())
                : LoanTransaction.deferredChargeAmortizationAdjustment(loan, transactionDate, feeAbs, interestAbs,
                        externalIdFactory.create());
        if (chargeOffTransaction != null) {
            LoanTransactionRelation.linkToTransaction(transaction, chargeOffTransaction, LoanTransactionRelationTypeEnum.RELATED);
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

    private static List<AmortizationAdjustment> adjustmentsForBalance(final LoanDeferredChargeBalance balance,
            final List<LoanTransaction> adjustmentTxns, final Predicate<LoanTransaction> included) {
        final List<AmortizationAdjustment> adjustments = new ArrayList<>(
                EqualAmortizationUtil.toAdjustments(adjustmentTxns.stream().filter(included).toList()));
        BigDecimal linkedTotal = BigDecimal.ZERO;
        for (final LoanTransaction adjustmentTxn : adjustmentTxns) {
            linkedTotal = linkedTotal.add(MathUtil.nullToZero(adjustmentTxn.getAmount()));
        }
        final BigDecimal unpaired = MathUtil.negativeToZero(MathUtil.nullToZero(balance.getAmountAdjustment()).subtract(linkedTotal));
        if (MathUtil.isGreaterThanZero(unpaired)) {
            adjustments.add(new AmortizationAdjustment(balance.getDate(), unpaired));
        }
        return adjustments;
    }

    /**
     * FULL_LOAN_TERM → current maturity. NUMBER_OF_DAYS → min(stored window end, maturity) at calculation time. Missing
     * stored window end falls back to maturity.
     */
    static LocalDate resolveWindowEnd(final LoanDeferredChargeBalance balance, final LocalDate maturityDate) {
        if (balance.getPeriodType() == ChargeAmortizationPeriodType.NUMBER_OF_DAYS && balance.getWindowEndDate() != null) {
            return DateUtils.isAfter(balance.getWindowEndDate(), maturityDate) ? maturityDate : balance.getWindowEndDate();
        }
        return maturityDate;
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
