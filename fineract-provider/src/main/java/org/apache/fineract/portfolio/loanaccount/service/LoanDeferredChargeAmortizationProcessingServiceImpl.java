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
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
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

    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanJournalEntryPoster journalEntryPoster;
    private final ExternalIdFactory externalIdFactory;
    private final LoanAmortizationAllocationService loanAmortizationAllocationService;
    private final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;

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
                // Charge already waived (e.g. due-date waive that reverse-replayed this charge-off): do not release
                // again — the lifecycle adjustment owns unrecognized / amount_adjustment.
                if (balance.getLoanCharge() != null && balance.getLoanCharge().isWaived()) {
                    continue;
                }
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

        loan.getLoanTransactions().stream()
                .filter(transaction -> transaction.isDeferredChargeAmortization() || transaction.isDeferredChargeAmortizationAdjustment())
                .filter(transaction -> transaction.getTransactionDate().equals(chargeOffTransaction.getTransactionDate())
                        && isRelatedToChargeOffOrItsReplay(transaction, chargeOffTransaction))
                .forEach(transaction -> {
                    transaction.reverse();
                    journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
                    final LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(transaction);
                    businessEventNotifierService.notifyPostBusinessEvent(new LoanAdjustTransactionBusinessEvent(data));
                });

        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal chargedOff = MathUtil.nullToZero(balance.getChargedOffAmount());
            // Waive after charge-off left the balance untouched; the charge stays waived with no further recognition.
            // Fold the released amount into amount_adjustment so tillDate/COB does not restore amortization.
            if (balance.getLoanCharge() != null && balance.getLoanCharge().isWaived()) {
                balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(chargedOff));
            } else {
                balance.setUnrecognizedAmount(MathUtil.add(balance.getUnrecognizedAmount(), chargedOff));
            }
            balance.setChargedOffAmount(BigDecimal.ZERO);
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

        loan.getLoanTransactions().stream()
                .filter(transaction -> transaction.isDeferredChargeAmortization() || transaction.isDeferredChargeAmortizationAdjustment())
                .filter(transaction -> transaction.getTransactionDate().equals(oldChargeOff.getTransactionDate())
                        && transaction.getLoanTransactionRelations().stream()
                                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                                        && oldChargeOff.equals(rel.getToTransaction())))
                .forEach(transaction -> {
                    transaction.reverse();
                    journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
                    final LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(transaction);
                    businessEventNotifierService.notifyPostBusinessEvent(new LoanAdjustTransactionBusinessEvent(data));
                });

        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loan.getId());
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal chargedOff = MathUtil.nullToZero(balance.getChargedOffAmount());
            balance.setUnrecognizedAmount(MathUtil.add(balance.getUnrecognizedAmount(), chargedOff));
            balance.setChargedOffAmount(BigDecimal.ZERO);
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);

        processDeferredChargeAmortizationOnLoanChargeOff(loan, newChargeOff);
        // The AM_ADJ of an earlier waive was RELATED to the old charge-off and is reversed above: post it again.
        reverseExcessAmortizationOnChargeOff(loan, newChargeOff,
                balances.stream().filter(balance -> balance.getLoanCharge() != null && balance.getLoanCharge().isWaived()).toList());
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(@NonNull final LoanTransaction lifecycleTransaction) {
        final Loan loan = lifecycleTransaction.getLoan();
        final LocalDate chargeOffDate = loan.getChargedOffOnDate();
        if (!loan.isChargedOff() || lifecycleTransaction.getId() == null
                || DateUtils.isAfter(lifecycleTransaction.getTransactionDate(), chargeOffDate)) {
            return;
        }
        final LoanTransaction chargeOffTransaction = loan.findChargedOffTransaction();
        final LoanDeferredChargeBalance balance = loanDeferredChargeBalanceRepository
                .findBalanceForAdjustment(lifecycleTransaction.getId());
        if (chargeOffTransaction == null || balance == null) {
            return;
        }
        reverseExcessAmortizationOnChargeOff(loan, chargeOffTransaction, List.of(balance));
    }

    /**
     * Posts one AM_ADJ on the charge-off date, RELATED to the charge-off, for income of {@code balances} recognized
     * above the target of the tillDate catch-up run on charge-off, including lifecycle adjustments linked since then.
     */
    private void reverseExcessAmortizationOnChargeOff(final Loan loan, final LoanTransaction chargeOffTransaction,
            final List<LoanDeferredChargeBalance> balances) {
        final LocalDate chargeOffDate = chargeOffTransaction.getTransactionDate();
        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                continue;
            }
            final BigDecimal amortizationTillDate = calculateAmortizationTillChargeOff(loan, balance, chargeOffDate);
            final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                    .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
            if (alreadyAmortizedAmount.compareTo(amortizationTillDate) <= 0) {
                continue;
            }
            buckets.add(balance, alreadyAmortizedAmount.subtract(amortizationTillDate), AmortizationType.AM_ADJ);
            balance.setUnrecognizedAmount(
                    MathUtil.negativeToZero(MathUtil.subtract(balance.getAmount(), balance.getAmountAdjustment(), amortizationTillDate)));
            loanDeferredChargeBalanceRepository.save(balance);
        }
        saveAmortizationTransactions(loan, chargeOffDate, true, buckets, chargeOffTransaction);
    }

    private BigDecimal calculateAmortizationTillChargeOff(final Loan loan, final LoanDeferredChargeBalance balance,
            final LocalDate chargeOffDate) {
        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : chargeOffDate;
        final LocalDate windowEnd = resolveWindowEnd(balance, maturityDate);
        LocalDate tillDatePlusOne = chargeOffDate.plusDays(1);
        if (DateUtils.isAfter(tillDatePlusOne, windowEnd)) {
            tillDatePlusOne = windowEnd;
        }
        final List<AmortizationAdjustment> adjustments = adjustmentsForBalance(balance,
                loanTransactionRepository.findAdjustments(balance.getLoanTransaction()));
        return EqualAmortizationUtil.calculateTotalAmortizationTillDate(balance.getAmount(), balance.getDate(), adjustments, windowEnd,
                tillDatePlusOne, loan.getCurrency()).getAmount();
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
        final List<AmortizationAdjustment> adjustments = new ArrayList<>(EqualAmortizationUtil.toAdjustments(adjustmentTxns));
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
