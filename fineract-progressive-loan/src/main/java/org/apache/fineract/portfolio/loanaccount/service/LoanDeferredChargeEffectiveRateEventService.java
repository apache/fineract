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

import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanRescheduledDueAdjustScheduleBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanRescheduledDueCalendarChangeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanRescheduledDueHolidayBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanScheduleVariationsAddedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanScheduleVariationsDeletedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanUndoDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanUndoLastDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanDeleteChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeUndoBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reaging.LoanReAgeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reaging.LoanUndoReAgeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reamortization.LoanReAmortizeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reamortization.LoanUndoReAmortizeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeAdjustmentPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeRefundBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionFeeRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionGoodwillCreditPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionInterestPaymentWaiverPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionMakeRepaymentPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionMerchantIssuedRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionPayoutRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationTrigger;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionToRepaymentScheduleMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;

/**
 * Stores a new effective-rate solve when a ticket trigger changes planned cash flows or the unrecognized ER amount.
 * Late and on-schedule repayments do not recalculate. Undo recalculates only when the undone repayment was a
 * prepayment.
 */
@Slf4j
@RequiredArgsConstructor
public class LoanDeferredChargeEffectiveRateEventService {

    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanDeferredChargeEffectiveRateService effectiveRateService;
    /**
     * Reverse clears repayment-schedule mappings, so the PRE listener records whether the transaction being undone was
     * a prepayment. The POST listener then recalculates after the loan has been reprocessed.
     */
    private final ThreadLocal<Long> undonePrepaymentTransactionId = new ThreadLocal<>();

    @PostConstruct
    public void addListeners() {
        businessEventNotifierService.addPostBusinessEventListener(LoanDeferredChargeTransactionCreatedBusinessEvent.class,
                new DeferredChargeListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanDisbursalBusinessEvent.class, new DisbursalListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoLastDisbursalBusinessEvent.class,
                new UndoLastDisbursalListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoDisbursalBusinessEvent.class, new UndoDisbursalListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanRescheduledDueAdjustScheduleBusinessEvent.class,
                new RescheduleListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanRescheduledDueHolidayBusinessEvent.class, new HolidayListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanRescheduledDueCalendarChangeBusinessEvent.class,
                new CalendarChangeListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanReAgeBusinessEvent.class, new ReAgeListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoReAgeBusinessEvent.class, new UndoReAgeListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanReAmortizeBusinessEvent.class, new ReAmortizeListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoReAmortizeBusinessEvent.class, new UndoReAmortizeListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanScheduleVariationsAddedBusinessEvent.class,
                new InterestRateChangeListener<>());
        businessEventNotifierService.addPostBusinessEventListener(LoanScheduleVariationsDeletedBusinessEvent.class,
                new InterestRateChangeListener<>());
        businessEventNotifierService.addPostBusinessEventListener(LoanWaiveChargeBusinessEvent.class, new WaiveListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanWaiveChargeUndoBusinessEvent.class, new WaiveUndoListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanChargeAdjustmentPostBusinessEvent.class,
                new ChargeAdjustmentListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanChargeRefundBusinessEvent.class, new ChargeRefundListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionFeeRefundPostBusinessEvent.class, new FeeRefundListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanDeleteChargeBusinessEvent.class, new ChargeDeletedListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionMakeRepaymentPostBusinessEvent.class,
                new PrepaymentListener<>());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionMerchantIssuedRefundPostBusinessEvent.class,
                new PrepaymentListener<>());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionPayoutRefundPostBusinessEvent.class,
                new PrepaymentListener<>());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionGoodwillCreditPostBusinessEvent.class,
                new PrepaymentListener<>());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionInterestPaymentWaiverPostBusinessEvent.class,
                new PrepaymentListener<>());
        businessEventNotifierService.addPreBusinessEventListener(LoanAdjustTransactionBusinessEvent.class,
                new RepaymentAdjustPreListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanAdjustTransactionBusinessEvent.class,
                new TransactionAdjustListener());
    }

    private void recalculate(final Loan loan, final LocalDate asOfDate, final LoanEffectiveRateCalculationTrigger trigger) {
        if (loan == null || loan.getLoanProductRelatedDetail() == null
                || !loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
            return;
        }
        if (loan.getId() == null || !effectiveRateService.hasOpenEffectiveRateBalances(loan.getId())
                || effectiveRateService.isFullyRecognized(loan)) {
            return;
        }
        final LocalDate solveDate = asOfDate != null ? asOfDate : DateUtils.getBusinessLocalDate();
        log.debug("Effective-rate recalculation for loan {} as of {} ({})", loan.getId(), solveDate, trigger);
        effectiveRateService.solveAndStore(loan, solveDate, trigger);
    }

    private final class DeferredChargeListener implements BusinessEventListener<LoanDeferredChargeTransactionCreatedBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanDeferredChargeTransactionCreatedBusinessEvent event) {
            final LoanTransaction transaction = event.get();
            if (!effectiveRateService.isEffectiveRateDeferredCharge(transaction)) {
                return;
            }
            final Loan loan = transaction.getLoan();
            if (!effectiveRateService.hasSavedScheduleModel(loan)) {
                return;
            }
            recalculate(loan, transaction.getTransactionDate(), LoanEffectiveRateCalculationTrigger.DEFERRED_CHARGE);
        }
    }

    private final class DisbursalListener implements BusinessEventListener<LoanDisbursalBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanDisbursalBusinessEvent event) {
            final Loan loan = event.get();
            recalculate(loan, disbursementAsOfDate(loan), LoanEffectiveRateCalculationTrigger.DISBURSEMENT);
        }
    }

    private final class UndoLastDisbursalListener implements BusinessEventListener<LoanUndoLastDisbursalBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoLastDisbursalBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.UNDO_DISBURSEMENT);
        }
    }

    private final class UndoDisbursalListener implements BusinessEventListener<LoanUndoDisbursalBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoDisbursalBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.UNDO_DISBURSEMENT);
        }
    }

    private final class RescheduleListener implements BusinessEventListener<LoanRescheduledDueAdjustScheduleBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanRescheduledDueAdjustScheduleBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.RESCHEDULE);
        }
    }

    private final class ReAgeListener implements BusinessEventListener<LoanReAgeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanReAgeBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.REAGE);
        }
    }

    private final class UndoReAgeListener implements BusinessEventListener<LoanUndoReAgeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoReAgeBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.UNDO_REAGE);
        }
    }

    private final class ReAmortizeListener implements BusinessEventListener<LoanReAmortizeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanReAmortizeBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.REAMORTIZE);
        }
    }

    private final class UndoReAmortizeListener implements BusinessEventListener<LoanUndoReAmortizeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoReAmortizeBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.UNDO_REAMORTIZE);
        }
    }

    private final class InterestRateChangeListener<T extends LoanBusinessEvent> implements BusinessEventListener<T> {

        @Override
        public void onBusinessEvent(final T event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.INTEREST_RATE_CHANGE);
        }
    }

    private final class WaiveListener implements BusinessEventListener<LoanWaiveChargeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanWaiveChargeBusinessEvent event) {
            final LoanCharge charge = event.get();
            if (charge.getAmortizationCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                recalculate(charge.getLoan(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.WAIVE);
            }
        }
    }

    private final class WaiveUndoListener implements BusinessEventListener<LoanWaiveChargeUndoBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanWaiveChargeUndoBusinessEvent event) {
            final LoanCharge charge = event.get();
            if (charge.getAmortizationCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                recalculate(charge.getLoan(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.WAIVE);
            }
        }
    }

    private final class ChargeAdjustmentListener implements BusinessEventListener<LoanChargeAdjustmentPostBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanChargeAdjustmentPostBusinessEvent event) {
            final LoanTransaction transaction = event.get();
            if (isEffectiveRateChargeAdjustment(transaction)) {
                recalculate(transaction.getLoan(), transaction.getTransactionDate(), LoanEffectiveRateCalculationTrigger.CHARGE_ADJUSTMENT);
            }
        }
    }

    private final class ChargeRefundListener implements BusinessEventListener<LoanChargeRefundBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanChargeRefundBusinessEvent event) {
            final LoanTransaction transaction = event.get();
            if (transaction != null && transaction.getUnrecognizedIncomePortion() != null) {
                recalculate(transaction.getLoan(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.CHARGE_REFUND);
            }
        }
    }

    private final class FeeRefundListener implements BusinessEventListener<LoanTransactionFeeRefundPostBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanTransactionFeeRefundPostBusinessEvent event) {
            final LoanTransaction transaction = event.get();
            if (transaction != null && transaction.getUnrecognizedIncomePortion() != null) {
                recalculate(transaction.getLoan(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.FEE_REFUND);
            }
        }
    }

    private final class ChargeDeletedListener implements BusinessEventListener<LoanDeleteChargeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanDeleteChargeBusinessEvent event) {
            final LoanCharge charge = event.get();
            if (charge.getAmortizationCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                recalculate(charge.getLoan(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.CHARGE_DELETED);
            }
        }
    }

    private final class RepaymentAdjustPreListener implements BusinessEventListener<LoanAdjustTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanAdjustTransactionBusinessEvent event) {
            undonePrepaymentTransactionId.remove();
            final LoanTransaction transaction = event.get().getTransactionToAdjust();
            if (!isPrepaymentRepayment(transaction)) {
                return;
            }
            undonePrepaymentTransactionId.set(transaction.getId());
        }
    }

    private final class TransactionAdjustListener implements BusinessEventListener<LoanAdjustTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanAdjustTransactionBusinessEvent event) {
            try {
                final LoanTransaction oldTransaction = event.get().getTransactionToAdjust();
                if (oldTransaction == null) {
                    return;
                }
                if (changesSplitFeeRefund(oldTransaction, event.get().getNewTransactionDetail())) {
                    recalculate(oldTransaction.getLoan(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.FEE_REFUND);
                    return;
                }
                if (!oldTransaction.isManuallyAdjustedOrReversed()) {
                    return;
                }
                if (oldTransaction.getTypeOf().isChargeAdjustment() && isEffectiveRateChargeAdjustment(oldTransaction)) {
                    recalculate(oldTransaction.getLoan(), DateUtils.getBusinessLocalDate(),
                            LoanEffectiveRateCalculationTrigger.CHARGE_ADJUSTMENT);
                    return;
                }
                if (oldTransaction.getTypeOf().isChargeRefund() && oldTransaction.getUnrecognizedIncomePortion() != null) {
                    recalculate(oldTransaction.getLoan(), DateUtils.getBusinessLocalDate(),
                            LoanEffectiveRateCalculationTrigger.CHARGE_REFUND);
                    return;
                }
                final LoanTransaction replacement = event.get().getNewTransactionDetail();
                if (isPrepaymentRepayment(replacement)) {
                    recalculate(replacement.getLoan(), replacement.getTransactionDate(), LoanEffectiveRateCalculationTrigger.PREPAYMENT);
                    return;
                }
                final Long undonePrepaymentId = undonePrepaymentTransactionId.get();
                if (undonePrepaymentId != null && undonePrepaymentId.equals(oldTransaction.getId())) {
                    recalculate(oldTransaction.getLoan(), DateUtils.getBusinessLocalDate(),
                            LoanEffectiveRateCalculationTrigger.UNDO_PREPAYMENT);
                }
            } finally {
                final LoanTransaction adjusted = event.get() == null ? null : event.get().getTransactionToAdjust();
                final Long capturedId = undonePrepaymentTransactionId.get();
                if (capturedId != null && adjusted != null && capturedId.equals(adjusted.getId())) {
                    undonePrepaymentTransactionId.remove();
                }
            }
        }
    }

    /**
     * True for a fee refund that was undone, or that a replay reversed or gave a new amount. A fee refund undone
     * together with its refund counts on the event of the refund, because the loan is reprocessed only after its own
     * event.
     */
    private static boolean changesSplitFeeRefund(final LoanTransaction oldTransaction, final LoanTransaction newTransaction) {
        if (oldTransaction.getTypeOf().isFeeRefund()) {
            return oldTransaction.getUnrecognizedIncomePortion() != null
                    && oldTransaction.getLoanTransactionRelations().stream()
                            .noneMatch(LoanDeferredChargeEffectiveRateEventService::isUndoneRefund)
                    && (newTransaction == null || newTransaction.getAmount().compareTo(oldTransaction.getAmount()) != 0);
        }
        if (!oldTransaction.isManuallyAdjustedOrReversed()
                || !(oldTransaction.getTypeOf().isMerchantIssuedRefund() || oldTransaction.getTypeOf().isPayoutRefund())) {
            return false;
        }
        return oldTransaction.getLoan().getLoanTransactions().stream()
                .filter(transaction -> transaction.isFeeRefund() && transaction.getUnrecognizedIncomePortion() != null)
                .flatMap(feeRefund -> feeRefund.getLoanTransactionRelations().stream())
                .anyMatch(relation -> LoanTransactionRelationTypeEnum.RELATED.equals(relation.getRelationType())
                        && oldTransaction.equals(relation.getToTransaction()));
    }

    private static boolean isUndoneRefund(final LoanTransactionRelation relation) {
        return LoanTransactionRelationTypeEnum.RELATED.equals(relation.getRelationType()) && relation.getToTransaction() != null
                && relation.getToTransaction().isManuallyAdjustedOrReversed();
    }

    private static boolean isEffectiveRateChargeAdjustment(final LoanTransaction transaction) {
        if (transaction == null || transaction.getLoanChargesPaid() == null) {
            return false;
        }
        for (final LoanChargePaidBy paidBy : transaction.getLoanChargesPaid()) {
            if (paidBy.getLoanCharge() != null
                    && paidBy.getLoanCharge().getAmortizationCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                return true;
            }
        }
        return false;
    }

    private final class PrepaymentListener<T extends LoanTransactionBusinessEvent> implements BusinessEventListener<T> {

        @Override
        public void onBusinessEvent(final T event) {
            final LoanTransaction repayment = event.get();
            if (!isPrepaymentRepayment(repayment)) {
                return;
            }
            recalculate(repayment.getLoan(), repayment.getTransactionDate(), LoanEffectiveRateCalculationTrigger.PREPAYMENT);
        }
    }

    /**
     * A prepayment allocates principal to an installment that is not yet due, and only when interest recalculation can
     * change future interest. Payment on the due date or a late catch-up of an overdue installment is not a prepayment.
     */
    private static boolean isPrepaymentRepayment(final LoanTransaction repayment) {
        if (repayment == null || repayment.getTypeOf() == null || !canPrepayPrincipal(repayment.getTypeOf())) {
            return false;
        }
        final Loan loan = repayment.getLoan();
        final LocalDate repaymentDate = repayment.getTransactionDate();
        if (loan == null || repaymentDate == null || !loan.isInterestBearingAndInterestRecalculationEnabled()) {
            return false;
        }
        if (repayment.getLoanTransactionToRepaymentScheduleMappings() == null) {
            return false;
        }
        for (final LoanTransactionToRepaymentScheduleMapping mapping : repayment.getLoanTransactionToRepaymentScheduleMappings()) {
            final LoanRepaymentScheduleInstallment installment = mapping.getLoanRepaymentScheduleInstallment();
            if (installment == null || installment.isDownPayment() || installment.getDueDate() == null) {
                continue;
            }
            if (MathUtil.isGreaterThanZero(mapping.getPrincipalPortion()) && repaymentDate.isBefore(installment.getDueDate())) {
                return true;
            }
        }
        return false;
    }

    private static boolean canPrepayPrincipal(final LoanTransactionType type) {
        return type.isRepayment() || type.isMerchantIssuedRefund() || type.isPayoutRefund() || type.isGoodwillCredit()
                || type.isInterestPaymentWaiver();
    }

    private final class HolidayListener implements BusinessEventListener<LoanRescheduledDueHolidayBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanRescheduledDueHolidayBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.MATURITY_CHANGE);
        }
    }

    private final class CalendarChangeListener implements BusinessEventListener<LoanRescheduledDueCalendarChangeBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanRescheduledDueCalendarChangeBusinessEvent event) {
            recalculate(event.get(), DateUtils.getBusinessLocalDate(), LoanEffectiveRateCalculationTrigger.MATURITY_CHANGE);
        }
    }

    private static LocalDate disbursementAsOfDate(final Loan loan) {
        LocalDate asOfDate = loan.getDisbursementDate();
        if (loan.getDisbursementDetails() == null) {
            return asOfDate;
        }
        for (final LoanDisbursementDetails detail : loan.getDisbursementDetails()) {
            if (detail.actualDisbursementDate() != null && (asOfDate == null || detail.actualDisbursementDate().isAfter(asOfDate))) {
                asOfDate = detail.actualDisbursementDate();
            }
        }
        return asOfDate;
    }
}
