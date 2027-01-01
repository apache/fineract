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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizedChargeLifecycleSplit;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionComparator;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeWindowHistoryRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanEffectiveRateCalculationRepository;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
public class LoanDeferredChargeWritePlatformServiceImpl implements LoanDeferredChargeWritePlatformService {

    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanDeferredChargeBalanceRepository deferredChargeBalanceRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final ExternalIdFactory externalIdFactory;
    private final LoanJournalEntryPoster journalEntryPoster;
    private final LoanAmortizationAllocationService loanAmortizationAllocationService;
    private final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    private final LoanDeferredChargeWindowHistoryRepository loanDeferredChargeWindowHistoryRepository;
    private final LoanEffectiveRateCalculationRepository loanEffectiveRateCalculationRepository;

    @Override
    @Transactional
    public void createForEffectiveCharge(final Loan loan, final LoanCharge loanCharge, final LocalDate transactionDate) {
        // A charge waived before it became effective never defers any income.
        if (loanCharge == null || !loanCharge.isAmortized() || loanCharge.isWaived()) {
            return;
        }
        // Remaining deferred income was released on charge-off; do not open a new deferral while charged off.
        if (loan != null && loan.isChargedOff()) {
            return;
        }
        // Never post a DEFERRED_CHARGE after the business date. Specified-due-date charges due later wait until due,
        // unless an early-recognition event dates the Deferred Charge on or before the business date.
        if (DateUtils.isAfter(transactionDate, DateUtils.getBusinessLocalDate())) {
            return;
        }
        // Open or closed: a closed (fully amortized) balance still means this charge was already deferred.
        if (loanCharge.getId() != null
                && deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(loanCharge.getId()).isPresent()) {
            log.debug("Skipping DEFERRED_CHARGE for loan charge {}: non-deleted balance already exists", loanCharge.getId());
            return;
        }

        final Money amount = Money.of(loan.getCurrency(), loanCharge.amount());
        final LoanTransaction deferredChargeTransaction = LoanTransaction.deferredCharge(loan, amount, transactionDate,
                externalIdFactory.create());
        loan.addLoanTransaction(deferredChargeTransaction);
        loanTransactionRepository.saveAndFlush(deferredChargeTransaction);

        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(loanCharge);
        balance.setLoanTransaction(deferredChargeTransaction);
        balance.setDate(transactionDate);
        balance.setAmount(deferredChargeTransaction.getAmount());
        balance.setUnrecognizedAmount(deferredChargeTransaction.getAmount());
        balance.setPeriodType(loanCharge.getAmortizationPeriodType());
        balance.setCalculationType(loanCharge.getAmortizationCalculationType());
        balance.setIncomeType(loanCharge.getAmortizationIncomeType());
        balance.setWindowEndDate(resolveWindowEndDate(loanCharge, transactionDate));
        final LocalDate maturityDate = loan.getMaturityDate();
        final LocalDate appliedWindowEndDate = balance.resolveWindowEnd(maturityDate != null ? maturityDate : transactionDate);
        balance.setAppliedWindowEndDate(appliedWindowEndDate);
        deferredChargeBalanceRepository.saveAndFlush(balance);

        journalEntryPoster.postJournalEntriesForLoanTransaction(deferredChargeTransaction, false, false);

        // The listeners calculate the amortization from the balance, thus the earlier adjustments must be on it.
        applyEarlierChargeAdjustments(loan, balance);

        businessEventNotifierService
                .notifyPostBusinessEvent(new LoanDeferredChargeTransactionCreatedBusinessEvent(deferredChargeTransaction));
    }

    /**
     * Charge adjustments made before the deferral debited fee income. Move them to the deferred income of the new
     * balance.
     */
    private void applyEarlierChargeAdjustments(final Loan loan, final LoanDeferredChargeBalance balance) {
        final List<LoanTransaction> earlierAdjustments = loan.getLoanTransactions().stream().filter(LoanTransaction::isChargeAdjustment)
                .filter(adjustment -> adjustment.getLoanTransactionRelations().stream()
                        .anyMatch(relation -> LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT.equals(relation.getRelationType())
                                && balance.getLoanCharge().equals(relation.getToCharge())))
                .filter(adjustment -> adjustment.getLoanTransactionRelations().stream()
                        .noneMatch(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType())))
                .toList();
        for (final LoanTransaction adjustment : earlierAdjustments) {
            if (journalEntryPoster.isAccountingClosedFor(adjustment)) {
                log.debug("Charge adjustment {} stays on fee income: the accounting is closed for its date", adjustment.getId());
                continue;
            }
            applyChargeLifecycleAdjustment(balance.getLoanCharge(), adjustment, adjustment.getAmount());
            loanTransactionRepository.saveAndFlush(adjustment);
            journalEntryPoster.repostJournalEntriesForLoanTransaction(adjustment);
        }
    }

    @Override
    @Transactional
    public void createDueSpecifiedDueDateDeferrals(final Loan loan, final LocalDate asOfDate, final boolean recognizeNotYetDueOnAsOfDate) {
        createDueSpecifiedDueDateDeferrals(loan, asOfDate, recognizeNotYetDueOnAsOfDate, false);
    }

    @Override
    @Transactional
    public void createDueSpecifiedDueDateDeferrals(final Loan loan, final LocalDate asOfDate, final boolean recognizeNotYetDueOnAsOfDate,
            final boolean skipChargesSubmittedAfterAsOfDate) {
        if (loan == null || asOfDate == null) {
            return;
        }
        for (final LoanCharge charge : loan.getCharges()) {
            if (!charge.isActive() || !charge.isAmortized() || !charge.isSpecifiedDueDate() || charge.isWaived()
                    || charge.getDueLocalDate() == null) {
                continue;
            }
            if (!DateUtils.isAfter(charge.getDueLocalDate(), asOfDate)) {
                createForEffectiveCharge(loan, charge, charge.getDueLocalDate());
            } else if (recognizeNotYetDueOnAsOfDate) {
                // Termination leaves a charge submitted after the termination date until its due date. Closure and
                // charge-off still create that Deferred Charge dated the event date.
                if (skipChargesSubmittedAfterAsOfDate && charge.getSubmittedOnDate() != null
                        && DateUtils.isAfter(charge.getSubmittedOnDate(), asOfDate)) {
                    continue;
                }
                createForEffectiveCharge(loan, charge, asOfDate);
            }
        }
    }

    @Override
    @Transactional
    public void resetBalance(final Long loanId) {
        // History rows reference the balance with ON DELETE RESTRICT; undo disbursal hard-deletes the balances.
        loanDeferredChargeWindowHistoryRepository.deleteByLoanId(loanId);
        loanEffectiveRateCalculationRepository.deletePeriodsByLoanId(loanId);
        loanEffectiveRateCalculationRepository.deleteChargesByLoanId(loanId);
        loanEffectiveRateCalculationRepository.deleteByLoanId(loanId);
        deferredChargeBalanceRepository.delete((root, _, criteriaBuilder) -> criteriaBuilder.equal(root.get("loan").get("id"), loanId));
    }

    @Override
    @Transactional
    public Optional<LoanTransaction> reverseForLoanCharge(final Long loanChargeId) {
        // Include closed balances: undo must still reverse the DEFERRED_CHARGE after the balance was closed.
        return deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(loanChargeId).map(balance -> {
            final LoanTransaction deferredChargeTransaction = balance.getLoanTransaction();
            deferredChargeTransaction.reverse();
            balance.setDeleted(true);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            return deferredChargeTransaction;
        });
    }

    @Override
    @Transactional
    public void applyChargeLifecycleAdjustment(final LoanCharge loanCharge, final LoanTransaction lifecycleTransaction,
            final BigDecimal adjustmentAmount) {
        applyChargeLifecycleAdjustment(loanCharge, lifecycleTransaction, adjustmentAmount, false);
    }

    @Override
    @Transactional
    public void applyChargeLifecycleAdjustment(final LoanCharge loanCharge, final LoanTransaction lifecycleTransaction,
            final BigDecimal adjustmentAmount, final boolean chargeOffDroppedTheWaivedFee) {
        if (loanCharge == null || !loanCharge.isAmortized() || loanCharge.getId() == null || lifecycleTransaction == null) {
            return;
        }
        final Optional<LoanDeferredChargeBalance> balanceOpt = deferredChargeBalanceRepository
                .findByLoanChargeIdAndDeletedFalseAndClosedFalse(loanCharge.getId());
        if (balanceOpt.isEmpty()) {
            return;
        }
        final LoanDeferredChargeBalance balance = balanceOpt.get();
        final Loan loan = balance.getLoan();
        // A charged-off waive uses the open-loan path only when this waive dropped the fee from charge-off. The waive
        // date is not used: after contract termination a due-date waive can be dated on or before charge-off while
        // charge-off still includes the fee. Charge adjustment keeps the date rule.
        if (loan != null && loan.isChargedOff()
                && !isClearedByLifecycleTransaction(loan, lifecycleTransaction, chargeOffDroppedTheWaivedFee)) {
            // Charge-off already released unrecognized into charged_off. Charge adjustment reduces charged_off so
            // recognized + charged_off + adjusted still equals the deferred amount.
            if (!lifecycleTransaction.isChargeAdjustment()) {
                return;
            }
        }
        BigDecimal appliedAmount = adjustmentAmount;
        if (lifecycleTransaction.getTypeOf() != null && lifecycleTransaction.getTypeOf().isWaiveCharges()) {
            appliedAmount = storeWaiverSplit(loanCharge, lifecycleTransaction, balance, adjustmentAmount);
        }
        if (MathUtil.isEmpty(appliedAmount) || !MathUtil.isGreaterThanZero(appliedAmount)) {
            if (lifecycleTransaction.getTypeOf() != null && lifecycleTransaction.getTypeOf().isWaiveCharges()
                    && lifecycleTransaction.getUnrecognizedIncomePortion() != null) {
                LoanTransactionRelation.linkToTransaction(lifecycleTransaction, balance.getLoanTransaction(),
                        LoanTransactionRelationTypeEnum.ADJUSTMENT);
                deferredChargeBalanceRepository.saveAndFlush(balance);
            }
            return;
        }
        if (loan != null && loan.isChargedOff()
                && !isClearedByLifecycleTransaction(loan, lifecycleTransaction, chargeOffDroppedTheWaivedFee)) {
            balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(appliedAmount));
            recalculateChargedOffAmount(balance);
            LoanTransactionRelation.linkToTransaction(lifecycleTransaction, balance.getLoanTransaction(),
                    LoanTransactionRelationTypeEnum.ADJUSTMENT);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            return;
        }
        balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(appliedAmount));
        if (loan != null && loan.isChargedOff()) {
            // The lifecycle transaction clears the fee, not the charge-off: drop charged_off so unrecognized is
            // recomputed from amount − adjustment − already amortized (charge-off reverse-replay reverses RELATED
            // release separately).
            balance.setChargedOffAmount(BigDecimal.ZERO);
        }
        recalculateUnrecognizedAmount(balance);
        LoanTransactionRelation.linkToTransaction(lifecycleTransaction, balance.getLoanTransaction(),
                LoanTransactionRelationTypeEnum.ADJUSTMENT);
        deferredChargeBalanceRepository.saveAndFlush(balance);
    }

    private static boolean isClearedByLifecycleTransaction(final Loan loan, final LoanTransaction lifecycleTransaction,
            final boolean chargeOffDroppedTheWaivedFee) {
        if (lifecycleTransaction.isChargesWaiver()) {
            return chargeOffDroppedTheWaivedFee;
        }
        final LocalDate transactionDate = lifecycleTransaction.getTransactionDate();
        final LocalDate chargedOffOn = loan.getChargedOffOnDate();
        return transactionDate != null && DateUtils.isBefore(transactionDate, chargedOffOn);
    }

    @Override
    @Transactional
    public void restoreChargeLifecycleAdjustment(final LoanTransaction lifecycleTransaction) {
        if (lifecycleTransaction == null || lifecycleTransaction.getId() == null) {
            return;
        }
        final List<LoanDeferredChargeBalance> balances = deferredChargeBalanceRepository
                .findBalancesForAdjustment(lifecycleTransaction.getId());
        if (balances == null || balances.isEmpty()) {
            return;
        }
        final Set<LoanTransaction> changedRefunds = new LinkedHashSet<>();
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal adjustmentAmount = lifecycleTransaction.deferredChargeLifecycleAdjustmentAmount(balance.getLoanCharge());
            balance.setAmountAdjustment(
                    MathUtil.negativeToZero(MathUtil.nullToZero(balance.getAmountAdjustment()).subtract(adjustmentAmount)));
            recalculateRemainingAmount(balance);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            if (isSplitRefund(lifecycleTransaction)) {
                changedRefunds.addAll(splitLaterRefunds(balance, lifecycleTransaction, otherRefunds(balance, lifecycleTransaction)));
            }
        }
        postSplitAgain(changedRefunds);
    }

    @Override
    @Transactional
    public void applyChargeRefund(final LoanCharge loanCharge, final LoanTransaction chargeRefundTransaction) {
        if (loanCharge == null || chargeRefundTransaction == null || !loanCharge.isAmortized() || loanCharge.getId() == null) {
            return;
        }
        if (alreadyLinked(chargeRefundTransaction)) {
            return;
        }
        final Optional<LoanDeferredChargeBalance> balanceOpt = deferredChargeBalanceRepository
                .findByLoanChargeIdAndDeletedFalseAndClosedFalse(loanCharge.getId());
        if (balanceOpt.isEmpty()) {
            return;
        }
        final LoanDeferredChargeBalance balance = balanceOpt.get();
        final List<LoanTransaction> refunds = otherRefunds(balance, chargeRefundTransaction);
        final BigDecimal deferredPart = splitRefund(balance, chargeRefundTransaction,
                remainingDeferred(balance, isDatedBeforeChargeOff(chargeRefundTransaction)), refunds);
        chargeRefundTransaction.updateUnrecognizedIncomePortionAllowingZero(deferredPart);
        applyRefundAdjustment(chargeRefundTransaction, balance, deferredPart);
        loanTransactionRepository.saveAndFlush(chargeRefundTransaction);
        refunds.add(chargeRefundTransaction);
        postSplitAgain(splitLaterRefunds(balance, chargeRefundTransaction, refunds));
    }

    @Override
    @Transactional
    public void applyFeeRefund(final LoanTransaction feeRefundTransaction) {
        applyFeeRefund(feeRefundTransaction, isDatedBeforeChargeOff(feeRefundTransaction));
    }

    @Override
    @Transactional
    public void reapplyFeeRefund(final LoanTransaction oldFeeRefund, final LoanTransaction newFeeRefund) {
        // A fee refund made before the split debited fee income only and did not change the balance.
        if (oldFeeRefund.getUnrecognizedIncomePortion() == null) {
            return;
        }
        final boolean replaced = newFeeRefund != null && newFeeRefund.isNotReversed();
        if (replaced) {
            if (oldFeeRefund.getAmount().compareTo(newFeeRefund.getAmount()) == 0) {
                return;
            }
            newFeeRefund.getLoanTransactionRelations()
                    .removeIf(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType()));
            newFeeRefund.getLoanChargesPaid().removeIf(LoanTransaction::isDeferredShareOfFeeRefund);
            loanTransactionRepository.saveAndFlush(newFeeRefund);
        }
        final Set<LoanTransaction> changedRefunds = new LinkedHashSet<>();
        // The replay already removed the shares of the old fee refund, so add up the adjustments that remain.
        for (final LoanDeferredChargeBalance balance : deferredChargeBalanceRepository.findBalancesForAdjustment(oldFeeRefund.getId())) {
            balance.setAmountAdjustment(loanTransactionRepository.findAdjustments(balance.getLoanTransaction()).stream()
                    .map(adjustment -> adjustment.deferredChargeLifecycleAdjustmentAmount(balance.getLoanCharge()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            recalculateRemainingAmount(balance);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            if (!replaced) {
                changedRefunds.addAll(splitLaterRefunds(balance, oldFeeRefund, otherRefunds(balance, oldFeeRefund)));
            }
        }
        postSplitAgain(changedRefunds);
        if (replaced) {
            applyFeeRefund(newFeeRefund, isReleasedAgainByChargeOff(newFeeRefund));
        }
    }

    private void applyFeeRefund(final LoanTransaction feeRefundTransaction, final boolean chargeOffReleasesAgain) {
        if (alreadyLinked(feeRefundTransaction)) {
            return;
        }
        final Map<LoanCharge, BigDecimal> feeShares = AmortizedChargeLifecycleSplit.feeRefundShares(feeRefundTransaction);
        if (feeShares.keySet().stream().noneMatch(LoanCharge::isAmortized)) {
            return;
        }
        // The entries of a transaction without a split debit fee income, also for a charge with interest income.
        final boolean postedWithoutSplit = feeRefundTransaction.getUnrecognizedIncomePortion() == null;
        final BigDecimal earlierDeferredTotal = MathUtil.nullToZero(feeRefundTransaction.getUnrecognizedIncomePortion());
        feeRefundTransaction.updateUnrecognizedIncomePortionAllowingZero(BigDecimal.ZERO);
        final Set<LoanTransaction> changedRefunds = new LinkedHashSet<>();
        for (final Map.Entry<LoanCharge, BigDecimal> feeShare : feeShares.entrySet()) {
            final LoanCharge fee = feeShare.getKey();
            if (!fee.isAmortized() || fee.getId() == null || !MathUtil.isGreaterThanZero(feeShare.getValue())) {
                continue;
            }
            final Optional<LoanDeferredChargeBalance> balanceOpt = deferredChargeBalanceRepository
                    .findByLoanChargeIdAndDeletedFalseAndClosedFalse(fee.getId());
            if (balanceOpt.isEmpty()) {
                continue;
            }
            final LoanDeferredChargeBalance balance = balanceOpt.get();
            final List<LoanTransaction> refunds = otherRefunds(balance, feeRefundTransaction);
            final BigDecimal deferredPart = splitRefund(balance, feeRefundTransaction, remainingDeferred(balance, chargeOffReleasesAgain),
                    refunds);
            feeRefundTransaction.getLoanChargesPaid().add(new LoanChargePaidBy(feeRefundTransaction, fee, deferredPart, null));
            feeRefundTransaction
                    .updateUnrecognizedIncomePortionAllowingZero(feeRefundTransaction.getUnrecognizedIncomePortion().add(deferredPart));
            applyRefundAdjustment(feeRefundTransaction, balance, deferredPart);
            refunds.add(feeRefundTransaction);
            changedRefunds.addAll(splitLaterRefunds(balance, feeRefundTransaction, refunds));
        }
        loanTransactionRepository.saveAndFlush(feeRefundTransaction);
        if (feeRefundTransaction.getUnrecognizedIncomePortion().compareTo(earlierDeferredTotal) != 0 || (postedWithoutSplit
                && MathUtil.isGreaterThanZero(AmortizedChargeLifecycleSplit.recognizedInterestIncome(feeRefundTransaction)))) {
            changedRefunds.add(feeRefundTransaction);
        }
        postSplitAgain(changedRefunds);
    }

    /**
     * Splits a refund by the income recognized before the refund date, without the income that the earlier refunds of
     * the charge already reversed.
     *
     * @return the part of the refund that cancels deferred income
     */
    private BigDecimal splitRefund(final LoanDeferredChargeBalance balance, final LoanTransaction refund,
            final BigDecimal remainingDeferred, final List<LoanTransaction> refunds) {
        final LoanCharge charge = balance.getLoanCharge();
        final BigDecimal alreadyReversed = refunds.stream().filter(other -> LoanTransactionComparator.INSTANCE.compare(other, refund) < 0)
                .map(other -> AmortizedChargeLifecycleSplit.reversedIncome(other, charge)).reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal recognized = MathUtil
                .negativeToZero(recognizedBefore(balance, refund.getTransactionDate()).subtract(alreadyReversed));
        return AmortizedChargeLifecycleSplit
                .refund(recognized, remainingDeferred, AmortizedChargeLifecycleSplit.refundedAmount(refund, charge)).deferredPart();
    }

    /**
     * A new, changed or undone refund changes how much recognized income is left for the later refunds of the charge,
     * so they are split again in their order.
     *
     * @param refunds
     *            the active refunds of the charge
     * @return the refunds that have a new split
     */
    private Set<LoanTransaction> splitLaterRefunds(final LoanDeferredChargeBalance balance, final LoanTransaction changedRefund,
            final List<LoanTransaction> refunds) {
        final LoanCharge charge = balance.getLoanCharge();
        final List<LoanTransaction> laterRefunds = refunds.stream()
                .filter(refund -> LoanTransactionComparator.INSTANCE.compare(refund, changedRefund) > 0)
                .sorted(LoanTransactionComparator.INSTANCE).toList();
        final Set<LoanTransaction> changedRefunds = new LinkedHashSet<>();
        for (final LoanTransaction refund : laterRefunds) {
            final BigDecimal earlierDeferredPart = refund.deferredChargeLifecycleAdjustmentAmount(charge);
            final BigDecimal remainingDeferred = MathUtil
                    .nullToZero(isReleasedAgainByChargeOff(refund) ? balance.getChargedOffAmount() : balance.getUnrecognizedAmount());
            final BigDecimal deferredPart = splitRefund(balance, refund,
                    MathUtil.negativeToZero(remainingDeferred.add(earlierDeferredPart)), refunds);
            if (deferredPart.compareTo(earlierDeferredPart) == 0) {
                continue;
            }
            changeDeferredPart(refund, charge, earlierDeferredPart, deferredPart);
            balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).subtract(earlierDeferredPart).add(deferredPart));
            recalculateRemainingAmount(balance);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            changedRefunds.add(refund);
        }
        return changedRefunds;
    }

    private void changeDeferredPart(final LoanTransaction refund, final LoanCharge charge, final BigDecimal earlierDeferredPart,
            final BigDecimal deferredPart) {
        if (refund.getTypeOf().isFeeRefund()) {
            refund.getLoanChargesPaid().stream().filter(
                    chargePaidBy -> LoanTransaction.isDeferredShareOfFeeRefund(chargePaidBy) && chargePaidBy.getLoanCharge().equals(charge))
                    .forEach(chargePaidBy -> chargePaidBy.setAmount(deferredPart));
        }
        refund.updateUnrecognizedIncomePortionAllowingZero(
                refund.getUnrecognizedIncomePortion().subtract(earlierDeferredPart).add(deferredPart));
        loanTransactionRepository.saveAndFlush(refund);
    }

    private void postSplitAgain(final Set<LoanTransaction> changedRefunds) {
        changedRefunds.stream().filter(journalEntryPoster::hasJournalEntries)
                .forEach(journalEntryPoster::repostJournalEntriesForLoanTransaction);
    }

    private List<LoanTransaction> otherRefunds(final LoanDeferredChargeBalance balance, final LoanTransaction refund) {
        return loanTransactionRepository.findAdjustments(balance.getLoanTransaction()).stream()
                .filter(other -> isSplitRefund(other) && !other.equals(refund)).collect(Collectors.toCollection(ArrayList::new));
    }

    private static boolean isSplitRefund(final LoanTransaction transaction) {
        return transaction.getUnrecognizedIncomePortion() != null
                && (transaction.getTypeOf().isChargeRefund() || transaction.getTypeOf().isFeeRefund());
    }

    /**
     * The replay of a charge-off releases the deferred income again after the refunds dated until the charge-off, so
     * the released income is still available for them.
     */
    private static boolean isReleasedAgainByChargeOff(final LoanTransaction refund) {
        final Loan loan = refund.getLoan();
        return loan.isChargedOff() && !DateUtils.isAfter(refund.getTransactionDate(), loan.getChargedOffOnDate());
    }

    /**
     * The release of the charge-off is settled again after a new refund dated before the charge-off. A new refund dated
     * on the charge-off date is made after the release, so nothing is released again for it.
     */
    private static boolean isDatedBeforeChargeOff(final LoanTransaction refund) {
        final Loan loan = refund.getLoan();
        return loan.isChargedOff() && DateUtils.isBefore(refund.getTransactionDate(), loan.getChargedOffOnDate());
    }

    private static BigDecimal remainingDeferred(final LoanDeferredChargeBalance balance, final boolean chargeOffReleasesAgain) {
        return chargeOffReleasesAgain ? MathUtil.negativeToZero(balance.getChargedOffAmount()) : balance.getUnrecognizedAmount();
    }

    /**
     * The daily amortization of a day is booked by the COB of the next day, so the income of the refund date itself is
     * not recognized yet when the refund is made.
     */
    private BigDecimal recognizedBefore(final LoanDeferredChargeBalance balance, final LocalDate date) {
        return loanAmortizationAllocationMappingRepository
                .findNonReversedAmortizationMappingsByBaseTransactionAndLoan(balance.getLoanTransaction().getId(),
                        balance.getLoan().getId())
                .stream().filter(mapping -> DateUtils.isBefore(mapping.getAmortizationDate(), date))
                .map(AmortizationAllocationMappingDTO::getRecognizedIncomeChange).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal storeWaiverSplit(final LoanCharge loanCharge, final LoanTransaction waiveTransaction,
            final LoanDeferredChargeBalance balance, final BigDecimal waivedAmount) {
        final BigDecimal earlierLosses = earlierWaiverLosses(balance);
        final BigDecimal deferredAmount = MathUtil.nullToZero(balance.getAmount()).subtract(earlierLosses);
        final BigDecimal recognized = MathUtil.negativeToZero(recognizedForSplit(balance).subtract(earlierLosses));
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(deferredAmount,
                balance.getAmountAdjustment(), recognized, waivedAmount);
        // The waiver was created with the full waived amount in the fee/penalty portion. Replace that with the loss.
        replaceWaiverChargePortions(loanCharge, waiveTransaction, split.recognizedPart());
        waiveTransaction.updateUnrecognizedIncomePortionAllowingZero(split.deferredPart());
        loanTransactionRepository.saveAndFlush(waiveTransaction);
        return split.deferredPart();
    }

    private void replaceWaiverChargePortions(final LoanCharge loanCharge, final LoanTransaction waiveTransaction, final BigDecimal loss) {
        final MonetaryCurrency currency = loanCharge.getLoan().getCurrency();
        // resetDerivedComponents also clears outstandingLoanBalance, which the waive already stored.
        final BigDecimal outstandingLoanBalance = waiveTransaction.getOutstandingLoanBalance();
        waiveTransaction.resetDerivedComponents();
        if (loanCharge.isPenaltyCharge()) {
            waiveTransaction.updateChargesComponents(Money.zero(currency), Money.of(currency, loss));
        } else {
            waiveTransaction.updateChargesComponents(Money.of(currency, loss), Money.zero(currency));
        }
        if (outstandingLoanBalance != null) {
            waiveTransaction.updateOutstandingLoanBalance(outstandingLoanBalance);
        }
    }

    private BigDecimal earlierWaiverLosses(final LoanDeferredChargeBalance balance) {
        return loanTransactionRepository.findAdjustments(balance.getLoanTransaction()).stream()
                .filter(txn -> txn.getTypeOf().isWaiveCharges() && txn.getUnrecognizedIncomePortion() != null)
                .map(txn -> MathUtil.nullToZero(txn.getFeeChargesPortion()).add(MathUtil.nullToZero(txn.getPenaltyChargesPortion())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal recognizedForSplit(final LoanDeferredChargeBalance balance) {
        final BigDecimal alreadyAmortized = loanAmortizationAllocationService
                .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), balance.getLoan().getId());
        final Loan loan = balance.getLoan();
        if (loan != null && loan.isChargedOff()) {
            return MathUtil.negativeToZero(
                    alreadyAmortized.subtract(chargeOffReleaseAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId())));
        }
        return MathUtil.nullToZero(alreadyAmortized);
    }

    private void applyRefundAdjustment(final LoanTransaction refundTransaction, final LoanDeferredChargeBalance balance,
            final BigDecimal deferredPart) {
        if (MathUtil.isGreaterThanZero(deferredPart)) {
            balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(deferredPart));
            recalculateRemainingAmount(balance);
        }
        LoanTransactionRelation.linkToTransaction(refundTransaction, balance.getLoanTransaction(),
                LoanTransactionRelationTypeEnum.ADJUSTMENT);
        deferredChargeBalanceRepository.saveAndFlush(balance);
    }

    private static boolean alreadyLinked(final LoanTransaction lifecycleTransaction) {
        return lifecycleTransaction.getLoanTransactionRelations().stream()
                .anyMatch(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType()));
    }

    private void recalculateRemainingAmount(final LoanDeferredChargeBalance balance) {
        final Loan loan = balance.getLoan();
        if (loan != null && loan.isChargedOff()) {
            recalculateChargedOffAmount(balance);
        } else {
            recalculateUnrecognizedAmount(balance);
        }
    }

    /**
     * Sets unrecognized = amount − amount_adjustment − already amortized, clipped at zero. When already amortized is
     * above the new net amount, unrecognized stays zero until the next amortization run reverses the excess.
     */
    private void recalculateUnrecognizedAmount(final LoanDeferredChargeBalance balance) {
        final BigDecimal alreadyAmortized = loanAmortizationAllocationService
                .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), balance.getLoan().getId());
        balance.setUnrecognizedAmount(MathUtil.negativeToZero(
                MathUtil.subtract(balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()), alreadyAmortized)));
    }

    /**
     * While charged off, charged_off = amount − amount_adjustment − fee income recognized before the charge-off
     * release. It is negative when a charge adjustment is above the charged-off amount: the charge adjustment then also
     * takes back income recognized before the charge-off, and recognized + charged_off + adjusted stays the deferred
     * amount. Fee income is alreadyAmortized minus AM mappings whose amortization transaction is RELATED to charge-off.
     * Same formula on apply and restore so reverse after an oversize adjustment restores the pre-adjust charged_off.
     */
    private void recalculateChargedOffAmount(final LoanDeferredChargeBalance balance) {
        final Long baseTransactionId = balance.getLoanTransaction().getId();
        final Long loanId = balance.getLoan().getId();
        final BigDecimal alreadyAmortized = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(baseTransactionId, loanId);
        final BigDecimal chargeOffRelease = chargeOffReleaseAmortizedAmount(baseTransactionId, loanId);
        final BigDecimal recognizedBeforeChargeOff = MathUtil.negativeToZero(alreadyAmortized.subtract(chargeOffRelease));
        balance.setChargedOffAmount(
                MathUtil.subtract(balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()), recognizedBeforeChargeOff));
    }

    private BigDecimal chargeOffReleaseAmortizedAmount(final Long baseTransactionId, final Long loanId) {
        final List<AmortizationAllocationMappingDTO> amMappings = loanAmortizationAllocationMappingRepository
                .findAmortizationMappingsByBaseTransactionAndLoan(baseTransactionId, loanId).stream()
                .filter(mapping -> mapping.getAmortizationType() == AmortizationType.AM).toList();
        if (amMappings.isEmpty()) {
            return BigDecimal.ZERO;
        }
        final Map<Long, LoanTransaction> amortizationById = loanTransactionRepository
                .findAllById(
                        amMappings.stream().map(AmortizationAllocationMappingDTO::getAmortizationLoanTransactionId).distinct().toList())
                .stream().collect(Collectors.toMap(LoanTransaction::getId, txn -> txn));
        BigDecimal total = BigDecimal.ZERO;
        for (final AmortizationAllocationMappingDTO mapping : amMappings) {
            final LoanTransaction amortizationTxn = amortizationById.get(mapping.getAmortizationLoanTransactionId());
            if (amortizationTxn == null || amortizationTxn.isReversed()) {
                continue;
            }
            final boolean relatedToChargeOff = amortizationTxn.getLoanTransactionRelations().stream()
                    .anyMatch(relation -> LoanTransactionRelationTypeEnum.RELATED.equals(relation.getRelationType())
                            && relation.getToTransaction() != null && relation.getToTransaction().isChargeOff());
            if (relatedToChargeOff) {
                total = total.add(MathUtil.nullToZero(mapping.getAmount()));
            }
        }
        return total;
    }

    private static LocalDate resolveWindowEndDate(final LoanCharge loanCharge, final LocalDate windowStart) {
        if (loanCharge.getAmortizationPeriodType() != ChargeAmortizationPeriodType.NUMBER_OF_DAYS
                || loanCharge.getAmortizationDays() == null) {
            return null;
        }
        return windowStart.plusDays(loanCharge.getAmortizationDays());
    }
}
