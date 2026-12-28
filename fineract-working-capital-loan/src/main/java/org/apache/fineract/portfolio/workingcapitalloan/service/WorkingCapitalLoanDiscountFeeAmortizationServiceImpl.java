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
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDiscountFeeAmortizationTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.accounting.WorkingCapitalLoanAccountingProcessor;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanTransactionData;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class WorkingCapitalLoanDiscountFeeAmortizationServiceImpl implements WorkingCapitalLoanDiscountFeeAmortizationService {

    private static final List<LoanTransactionType> AMORTIZATION_TYPES = List.of(LoanTransactionType.DISCOUNT_FEE_AMORTIZATION,
            LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT);

    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanTransactionRelationRepository transactionRelationRepository;
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final ExternalIdFactory externalIdFactory;
    private final ProjectedAmortizationScheduleRepositoryWrapper scheduleRepositoryWrapper;
    private final WorkingCapitalLoanTransactionFinder transactionFinder;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanTransactionDataFactory transactionDataFactory;

    @Override
    @Transactional
    public void processDiscountFeeAmortization(final WorkingCapitalLoan loan, final LocalDate transactionDate) {
        // Evaluate the schedule target against the discount in force on the COB date being processed. During a COB
        // fast-forward (catch-up over skipped days) this keeps a replayed day that precedes a discount fee adjustment
        // from reacting to that not-yet-effective adjustment, so the resulting amortization adjustment is never dated
        // before the discount adjustment that caused it.
        final BigDecimal scheduleAmortization = calculateScheduleAmortization(loan, transactionDate);
        // Fully paid (obligations met) or overpaid: recognize the whole discount immediately. The schedule carries an
        // NPV residual that a lump-sum payoff never fully consumes, so close must recognize the full discount, not the
        // schedule amount. Written-off / charge-off states follow a separate write-off accounting path and are excluded
        // here.
        final boolean fullyPaid = loan.isOverpaid() || loan.isClosedObligationsMet();
        // Derive the already-amortized income from the (non-reversed) amortization transactions rather than the cached
        // balance, so the recalculation stays correct after backdated payments, reversals or schedule config changes.
        // Bounded by the same date as the target above: a replayed day corrects itself against the income posted by
        // that day, or it would reverse income dated after it and date the reversal before what it reverses.
        // The closing top-up is not bounded: its target is the whole discount, not the schedule as of a day, so it is
        // measured against everything posted. A backdated settlement can precede income COB already posted against a
        // payment that has since become surplus, and leaving that income out would recognize it a second time.
        final BigDecimal alreadyPosted = fullyPaid ? queryNetAmortized(loan.getId()) : queryNetAmortizedAsOf(loan.getId(), transactionDate);

        if (MathUtil.isZero(scheduleAmortization) && !fullyPaid && MathUtil.isZero(alreadyPosted)) {
            log.debug("Skipping discount fee amortization for WC loan [{}] - no amortization on schedule", loan.getId());
            return;
        }

        final BigDecimal discount = loan.getLoanProductRelatedDetails() != null ? loan.getLoanProductRelatedDetails().getDiscount()
                : BigDecimal.ZERO;

        final BigDecimal amortizationAmount = fullyPaid && MathUtil.isGreaterThanZero(discount) ? discount.subtract(alreadyPosted)
                : scheduleAmortization.subtract(alreadyPosted);

        if (MathUtil.isZero(amortizationAmount)) {
            log.debug("Skipping discount fee amortization for WC loan [{}] - no new amount to amortize (schedule={}, posted={})",
                    loan.getId(), scheduleAmortization, alreadyPosted);
            return;
        }

        // On a charged-off loan the recognized amortization is routed to the charge-off expense account instead of
        // discount-fee income (handled by the accounting processor via the isChargedOff flag).
        if (MathUtil.isGreaterThanZero(amortizationAmount)) {
            final WorkingCapitalLoanTransaction amortizationTxn = WorkingCapitalLoanTransaction.discountFeeAmortization(loan,
                    amortizationAmount, transactionDate, externalIdFactory.create());
            transactionRepository.saveAndFlush(amortizationTxn);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new WorkingCapitalLoanDiscountFeeAmortizationTransactionBusinessEvent(amortizationTxn, loan.getId()));
            accountingProcessor.postJournalEntriesForDiscountFeeAmortization(loan, amortizationTxn,
                    transactionFinder.isAfterActiveChargeOffForAccountingRouting(loan, amortizationTxn));
        } else {
            final BigDecimal adjustmentAmount = amortizationAmount.negate();
            final WorkingCapitalLoanTransaction adjustmentTxn = WorkingCapitalLoanTransaction.discountFeeAmortizationAdjustment(loan,
                    adjustmentAmount, transactionDate, externalIdFactory.create());
            linkToTriggeringDiscountAdjustment(loan, adjustmentTxn, fullyPaid, alreadyPosted);
            transactionRepository.saveAndFlush(adjustmentTxn);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new WorkingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionBusinessEvent(adjustmentTxn, loan.getId()));
            accountingProcessor.postJournalEntriesForDiscountFeeAmortizationAdjustment(loan, adjustmentTxn,
                    transactionFinder.isAfterActiveChargeOffForAccountingRouting(loan, adjustmentTxn));
        }

        recalculateRealizedIncome(loan);

        log.debug("Posted discount fee amortization of {} for WC loan [{}]", amortizationAmount, loan.getId());
    }

    @Override
    @Transactional
    public void processFinalDiscountFeeAmortization(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction relatedTransaction) {
        // The amortization transaction (and the balance it feeds) is tracked regardless of accounting rule, matching
        // the periodic amortization path; only the journal entry posting below is conditional on the accounting rule.
        // Credit routing (discount-fee income vs charge-off / write-off expense) is decided by the accounting processor
        // from the loan's terminal state.
        final WorkingCapitalLoanBalance balance = loan.getBalance();
        final BigDecimal netDiscount = balance == null ? BigDecimal.ZERO
                : MathUtil.subtract(MathUtil.nullToZero(balance.getTotalDiscountFee()),
                        MathUtil.nullToZero(balance.getTotalDiscountFeeAdjustment()));
        final BigDecimal alreadyPosted = queryNetAmortized(loan.getId());
        final BigDecimal delta = MathUtil.subtract(netDiscount, alreadyPosted);
        if (MathUtil.isZero(delta)) {
            log.debug("Skipping final discount fee amortization for WC loan [{}] - nothing left to recognize", loan.getId());
            return;
        }

        final LocalDate transactionDate = relatedTransaction.getTransactionDate();
        if (MathUtil.isGreaterThanZero(delta)) {
            final WorkingCapitalLoanTransaction amortizationTxn = WorkingCapitalLoanTransaction.discountFeeAmortization(loan, delta,
                    transactionDate, externalIdFactory.create());
            linkToRelatedTransaction(amortizationTxn, relatedTransaction);
            transactionRepository.saveAndFlush(amortizationTxn);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new WorkingCapitalLoanDiscountFeeAmortizationTransactionBusinessEvent(amortizationTxn, loan.getId()));
            accountingProcessor.postJournalEntriesForDiscountFeeAmortization(loan, amortizationTxn, true);

        } else {
            final BigDecimal adjustmentAmount = delta.negate();
            final WorkingCapitalLoanTransaction adjustmentTxn = WorkingCapitalLoanTransaction.discountFeeAmortizationAdjustment(loan,
                    adjustmentAmount, transactionDate, externalIdFactory.create());
            linkToRelatedTransaction(adjustmentTxn, relatedTransaction);
            transactionRepository.saveAndFlush(adjustmentTxn);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new WorkingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionBusinessEvent(adjustmentTxn, loan.getId()));
            accountingProcessor.postJournalEntriesForDiscountFeeAmortizationAdjustment(loan, adjustmentTxn, true);
        }

        recalculateRealizedIncome(loan);

        log.debug("Posted final discount fee correction of {} for WC loan [{}]", delta, loan.getId());
    }

    @Override
    @Transactional
    public void undoFinalDiscountFeeAmortization(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction relatedTransaction) {
        // A terminal event may have linked either a amortization or a amortization adjustment.
        undoLinkedFinalCorrections(loan, relatedTransaction, LoanTransactionType.DISCOUNT_FEE_AMORTIZATION);
        undoLinkedFinalCorrections(loan, relatedTransaction, LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT);
    }

    @Override
    @Transactional
    public void restateFinalDiscountFeeAmortization(final WorkingCapitalLoan loan, final WorkingCapitalLoanBalance balance,
            final WorkingCapitalLoanTransaction relatedTransaction) {
        final List<WorkingCapitalLoanTransaction> linkedAmortizations = transactionRelationRepository
                .findAllByToTransactionAndFromTransactionTransactionType(relatedTransaction, LoanTransactionType.DISCOUNT_FEE_AMORTIZATION)
                .stream().map(WorkingCapitalLoanTransactionRelation::getFromTransaction).toList();
        final List<WorkingCapitalLoanTransaction> linkedAdjustments = transactionRelationRepository
                .findAllByToTransactionAndFromTransactionTransactionType(relatedTransaction,
                        LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT)
                .stream().map(WorkingCapitalLoanTransactionRelation::getFromTransaction).toList();

        if (linkedAmortizations.isEmpty() && linkedAdjustments.isEmpty()) {
            // Charge-off / write-off never posted a terminal correction. Reconcile now if the pool needs one.
            processFinalDiscountFeeAmortization(loan, relatedTransaction);
            return;
        }

        final BigDecimal netDiscount = balance == null ? BigDecimal.ZERO
                : MathUtil.subtract(MathUtil.nullToZero(balance.getTotalDiscountFee()),
                        MathUtil.nullToZero(balance.getTotalDiscountFeeAdjustment()));
        final BigDecimal netAmortized = queryNetAmortized(loan.getId());
        final BigDecimal linkedFinalNetPosted = linkedFinalNetPosted(linkedAmortizations, linkedAdjustments);
        // Exclude the live linked terminal correction(s) so the target matches what processFinal would post now.
        final BigDecimal netAmortizedExcludingLinkedFinal = MathUtil.subtract(netAmortized, linkedFinalNetPosted);
        final BigDecimal targetDelta = MathUtil.subtract(netDiscount, netAmortizedExcludingLinkedFinal);

        if (MathUtil.isGreaterThanZero(targetDelta)) {
            reverseLiveCorrections(loan, linkedAdjustments);
            ensureFinalCorrection(loan, relatedTransaction, linkedAmortizations, targetDelta, false);
        } else if (MathUtil.isLessThanZero(targetDelta)) {
            reverseLiveCorrections(loan, linkedAmortizations);
            ensureFinalCorrection(loan, relatedTransaction, linkedAdjustments, targetDelta.negate(), true);
        } else {
            reverseLiveCorrections(loan, linkedAmortizations);
            reverseLiveCorrections(loan, linkedAdjustments);
        }

        recalculateRealizedIncome(loan);
    }

    private static BigDecimal linkedFinalNetPosted(final List<WorkingCapitalLoanTransaction> linkedAmortizations,
            final List<WorkingCapitalLoanTransaction> linkedAdjustments) {
        BigDecimal contribution = BigDecimal.ZERO;
        for (final WorkingCapitalLoanTransaction amortization : linkedAmortizations) {
            if (!amortization.isReversed()) {
                contribution = MathUtil.add(contribution, MathUtil.nullToZero(amortization.getTransactionAmount()));
            }
        }
        for (final WorkingCapitalLoanTransaction adjustment : linkedAdjustments) {
            if (!adjustment.isReversed()) {
                contribution = MathUtil.subtract(contribution, MathUtil.nullToZero(adjustment.getTransactionAmount()));
            }
        }
        return contribution;
    }

    private void reverseLiveCorrections(final WorkingCapitalLoan loan, final List<WorkingCapitalLoanTransaction> corrections) {
        for (final WorkingCapitalLoanTransaction correctionTxn : corrections) {
            if (correctionTxn.isReversed()) {
                continue;
            }
            correctionTxn.setReversed(true);
            correctionTxn.setReversedOnDate(DateUtils.getBusinessLocalDate());
            transactionRepository.saveAndFlush(correctionTxn);
            accountingProcessor.postReversalJournalEntries(loan, correctionTxn);
            final WorkingCapitalLoanTransactionData reversedTxnData = transactionDataFactory.create(correctionTxn);
            businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanAdjustTransactionBusinessEvent(
                    WorkingCapitalLoanAdjustTransactionBusinessEvent.Data.reversal(reversedTxnData), loan.getId()));
        }
    }

    // Identity on purpose: every linked correction except the one being reused is reversed
    @SuppressWarnings("ReferenceEquality")
    private void ensureFinalCorrection(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction relatedTransaction,
            final List<WorkingCapitalLoanTransaction> linkedCorrections, final BigDecimal amount, final boolean amortizationAdjustment) {
        final WorkingCapitalLoanTransaction correctionToReuse = linkedCorrections.isEmpty() ? null : linkedCorrections.getLast();
        for (final WorkingCapitalLoanTransaction correction : linkedCorrections) {
            if (correction != correctionToReuse && !correction.isReversed()) {
                reverseLiveCorrections(loan, List.of(correction));
            }
        }
        if (correctionToReuse == null) {
            final WorkingCapitalLoanTransaction correctionTxn = amortizationAdjustment
                    ? WorkingCapitalLoanTransaction.discountFeeAmortizationAdjustment(loan, amount, relatedTransaction.getTransactionDate(),
                            externalIdFactory.create())
                    : WorkingCapitalLoanTransaction.discountFeeAmortization(loan, amount, relatedTransaction.getTransactionDate(),
                            externalIdFactory.create());
            linkToRelatedTransaction(correctionTxn, relatedTransaction);
            transactionRepository.saveAndFlush(correctionTxn);
            if (amortizationAdjustment) {
                businessEventNotifierService.notifyPostBusinessEvent(
                        new WorkingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionBusinessEvent(correctionTxn, loan.getId()));
                accountingProcessor.postJournalEntriesForDiscountFeeAmortizationAdjustment(loan, correctionTxn, true);
            } else {
                businessEventNotifierService.notifyPostBusinessEvent(
                        new WorkingCapitalLoanDiscountFeeAmortizationTransactionBusinessEvent(correctionTxn, loan.getId()));
                accountingProcessor.postJournalEntriesForDiscountFeeAmortization(loan, correctionTxn, true);
            }
            return;
        }

        final boolean wasReversed = correctionToReuse.isReversed();
        if (wasReversed) {
            correctionToReuse.setReversed(false);
            correctionToReuse.setReversedOnDate(null);
        } else if (MathUtil.nullToZero(correctionToReuse.getTransactionAmount()).compareTo(amount) == 0) {
            return;
        }
        correctionToReuse.updateAmount(amount);
        transactionRepository.saveAndFlush(correctionToReuse);
        if (amortizationAdjustment) {
            accountingProcessor.restateJournalEntriesForDiscountFeeAmortizationAdjustment(loan, correctionToReuse, true);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new WorkingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionBusinessEvent(correctionToReuse, loan.getId()));
        } else {
            accountingProcessor.restateJournalEntriesForDiscountFeeAmortization(loan, correctionToReuse, true);
            businessEventNotifierService.notifyPostBusinessEvent(
                    new WorkingCapitalLoanDiscountFeeAmortizationTransactionBusinessEvent(correctionToReuse, loan.getId()));
        }
    }

    private void undoLinkedFinalCorrections(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction relatedTransaction,
            final LoanTransactionType transactionType) {
        final List<WorkingCapitalLoanTransaction> linked = transactionRelationRepository
                .findAllByToTransactionAndFromTransactionReversedAndFromTransactionTransactionType(relatedTransaction, false,
                        transactionType)
                .stream().map(WorkingCapitalLoanTransactionRelation::getFromTransaction).toList();
        if (linked.isEmpty()) {
            return;
        }

        reverseLiveCorrections(loan, linked);
        recalculateRealizedIncome(loan);

        log.debug("Reversed final discount fee {} for WC loan [{}]", transactionType, loan.getId());
    }

    private void linkToRelatedTransaction(final WorkingCapitalLoanTransaction correctionTransaction,
            final WorkingCapitalLoanTransaction relatedTransaction) {
        correctionTransaction.getLoanTransactionRelations().add(new WorkingCapitalLoanTransactionRelation(correctionTransaction,
                relatedTransaction, LoanTransactionRelationTypeEnum.RELATED));
    }

    @Override
    @Transactional
    public void recalculateRealizedIncome(final WorkingCapitalLoan loan) {
        if (loan.getBalance() == null) {
            return;
        }
        // Requires any amortization transaction posts/reversals to be flushed first, so the aggregate sees them.
        loan.getBalance().setRealizedIncomeFromDiscountFee(queryNetAmortized(loan.getId()));
    }

    private BigDecimal queryNetAmortized(final Long loanId) {
        return transactionRepository.sumNetAmortization(loanId, LoanTransactionType.DISCOUNT_FEE_AMORTIZATION,
                LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT);
    }

    private BigDecimal queryNetAmortizedAsOf(final Long loanId, final LocalDate asOfDate) {
        return transactionRepository.sumNetAmortizationAsOf(loanId, LoanTransactionType.DISCOUNT_FEE_AMORTIZATION,
                LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT, asOfDate);
    }

    private BigDecimal calculateScheduleAmortization(final WorkingCapitalLoan loan, final LocalDate cobDate) {
        return calculateScheduleAmortization(loan, cobDate, BigDecimal.ZERO);
    }

    /** The schedule amortization on {@code cobDate}, with {@code extraDiscount} added to the discount in force then. */
    private BigDecimal calculateScheduleAmortization(final WorkingCapitalLoan loan, final LocalDate cobDate,
            final BigDecimal extraDiscount) {
        final MathContext mc = MoneyHelper.getMathContext();
        return scheduleRepositoryWrapper.readModel(loan.getId(), mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .map(model -> model.totalActualAmortizationAsOf(discountInForceOn(loan, model, cobDate).add(extraDiscount), cobDate))
                .orElse(BigDecimal.ZERO);
    }

    /**
     * The total discount fee in force on {@code cobDate}. The model's discount is the latest (net of every adjustment);
     * adding back the non-reversed discount fee adjustments dated after the COB date yields the discount that was
     * effective on a replayed day, so a fast-forward does not evaluate amortization against a not-yet-effective change.
     */
    private BigDecimal discountInForceOn(final WorkingCapitalLoan loan, final ProjectedAmortizationScheduleModel model,
            final LocalDate cobDate) {
        final BigDecimal notYetEffective = transactionRepository.sumDiscountFeeAdjustmentsAfter(loan.getId(),
                LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, cobDate);
        return model.discountFeeAmount().getAmount().add(notYetEffective);
    }

    /**
     * Links the amortization adjustment to the latest discount fee adjustment, but only when discount fee adjustments
     * caused it. The undo of a discount fee adjustment reverses the amortization adjustments linked to it, so a link to
     * an unrelated one would give back income that a chargeback or a repayment undo took back.
     *
     * <p>
     * A discount fee adjustment is the cause when the two conditions below are true:
     * <ul>
     * <li>No active amortization was posted for it yet. A later decrease has a different cause.</li>
     * <li>Without it, the income earned is not less than the income posted. Thus, it explains the full decrease.</li>
     * </ul>
     */
    private void linkToTriggeringDiscountAdjustment(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction amortizationAdjustment, final boolean fullyPaid, final BigDecimal alreadyPosted) {
        final LocalDate transactionDate = amortizationAdjustment.getTransactionDate();
        final List<WorkingCapitalLoanTransaction> pendingAdjustments = transactionRepository
                .findActiveByTypeOrderByIdDesc(loan.getId(), LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT).stream()
                .filter(discountAdjustment -> !DateUtils.isAfter(discountAdjustment.getTransactionDate(), transactionDate))
                .filter(discountAdjustment -> !isAlreadyAmortized(loan, discountAdjustment)).toList();
        if (pendingAdjustments.isEmpty()) {
            return;
        }
        final BigDecimal pendingAmount = pendingAdjustments.stream().map(WorkingCapitalLoanTransaction::getTransactionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal earnedWithoutThem = fullyPaid ? loan.getLoanProductRelatedDetails().getDiscount().add(pendingAmount)
                : calculateScheduleAmortization(loan, transactionDate, pendingAmount);
        if (earnedWithoutThem.compareTo(alreadyPosted) < 0) {
            return;
        }
        amortizationAdjustment.getLoanTransactionRelations().add(new WorkingCapitalLoanTransactionRelation(amortizationAdjustment,
                pendingAdjustments.getFirst(), LoanTransactionRelationTypeEnum.RELATED));
    }

    /** Whether an amortization transaction posted after the discount fee adjustment already includes its effect. */
    private boolean isAlreadyAmortized(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction discountAdjustment) {
        return transactionRepository.existsActiveTransactionPostedAfter(loan.getId(), AMORTIZATION_TYPES, discountAdjustment.getId(),
                discountAdjustment.getTransactionDate());
    }
}
