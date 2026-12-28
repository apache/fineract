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
                final List<LoanTransaction> adjustments = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
                final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                        .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                if (MathUtil.isZero(balance.getUnrecognizedAmount()) && adjustments.isEmpty()) {
                    continue;
                }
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
                final BigDecimal amortizationTillDate = EqualAmortizationUtil
                        .calculateTotalAmortizationTillDate(balance.getAmount(), balance.getDate(),
                                EqualAmortizationUtil.toAdjustments(adjustments), windowEnd, effectiveTillDate, loan.getCurrency())
                        .getAmount();
                if (alreadyAmortizedAmount.compareTo(amortizationTillDate) > 0) {
                    amortizationAmount = alreadyAmortizedAmount.subtract(amortizationTillDate);
                    amortizationType = AmortizationType.AM_ADJ;
                } else {
                    amortizationAmount = amortizationTillDate.subtract(alreadyAmortizedAmount);
                    amortizationType = AmortizationType.AM;
                }
                balance.setUnrecognizedAmount(MathUtil.subtract(balance.getAmount(), balance.getAmountAdjustment(), amortizationTillDate));
            } else {
                amortizationAmount = balance.getAmount().subtract(balance.getUnrecognizedAmount());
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

        final LocalDate transactionDate = getFinalDeferredChargeAmortizationTransactionDate(loan);
        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            BigDecimal amortizationAmount;
            AmortizationType amortizationType;
            if (!balance.isDeleted()) {
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    continue;
                }
                // Waive posts Dr deferred / Cr receivable for the waived amount but does not yet reduce
                // unrecognizedAmount. Release only the non-waived remainder; leave the waived part in unrecognized so
                // undo-waive after reopen can still recognize it. A later closure subtracts amountWaived again.
                final BigDecimal unrecognized = MathUtil.nullToZero(balance.getUnrecognizedAmount());
                final BigDecimal amountWaived = balance.getLoanCharge() == null ? BigDecimal.ZERO
                        : MathUtil.nullToZero(balance.getLoanCharge().getAmountWaived(loan.getCurrency()).getAmount());
                amortizationAmount = MathUtil.subtractToZero(unrecognized, amountWaived);
                amortizationType = AmortizationType.AM;
                balance.setUnrecognizedAmount(MathUtil.subtractToZero(unrecognized, amortizationAmount));
            } else {
                amortizationAmount = balance.getAmount().subtract(balance.getUnrecognizedAmount());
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
                // Same as closure: waive already cleared receivable via deferred liability but does not reduce
                // unrecognizedAmount yet — release only the non-waived remainder and leave the waived part.
                final BigDecimal unrecognized = MathUtil.nullToZero(balance.getUnrecognizedAmount());
                final BigDecimal amountWaived = balance.getLoanCharge() == null ? BigDecimal.ZERO
                        : MathUtil.nullToZero(balance.getLoanCharge().getAmountWaived(loan.getCurrency()).getAmount());
                amortizationAmount = MathUtil.subtractToZero(unrecognized, amountWaived);
                amortizationType = AmortizationType.AM;
                balance.setChargedOffAmount(amortizationAmount);
                balance.setUnrecognizedAmount(MathUtil.subtractToZero(unrecognized, amortizationAmount));
            } else {
                amortizationAmount = balance.getAmount().subtract(balance.getUnrecognizedAmount());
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
            balance.setUnrecognizedAmount(
                    MathUtil.add(balance.getUnrecognizedAmount(), MathUtil.nullToZero(balance.getChargedOffAmount())));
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
    public void processDeferredChargeAmortizationForDeletedBalances(@NonNull final Loan loan, @NonNull final LocalDate transactionDate,
            final boolean addJournal) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId())
                .stream().filter(LoanDeferredChargeBalance::isDeleted).toList();
        if (balances.isEmpty()) {
            return;
        }

        final AmortizationBuckets buckets = new AmortizationBuckets();
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal amortizationAmount = balance.getAmount().subtract(balance.getUnrecognizedAmount());
            balance.setClosed(true);
            buckets.add(balance, amortizationAmount, AmortizationType.AM_ADJ);
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, transactionDate, addJournal, buckets, null);
    }

    /**
     * Builds AM / AM_ADJ transactions from the gross mapping totals of this run (not income-type nets). Each mapping is
     * attached to the matching transaction type so allocation rows are never dropped when AM and AM_ADJ cancel in a
     * net. Up to two transactions per run when both directions exist (tech-lead: two is fine when types differ).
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
