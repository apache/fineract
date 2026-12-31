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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanRescheduledDueAdjustScheduleBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanRescheduledDueCalendarChangeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanRescheduledDueHolidayBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanScheduleVariationsDeletedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanStatusChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanDeleteChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeUndoBusinessEvent;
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
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionToRepaymentScheduleMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeEffectiveRateEventServiceTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate DUE = LocalDate.of(2026, 1, 31);
    private static final LocalDate SECOND_DUE = LocalDate.of(2026, 3, 2);

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanDeferredChargeEffectiveRateService effectiveRateService;

    private LoanDeferredChargeEffectiveRateEventService underTest;
    private FineractPlatformTenant originalTenant;
    private BusinessEventListener<LoanRescheduledDueAdjustScheduleBusinessEvent> rescheduleListener;
    private BusinessEventListener<LoanWaiveChargeBusinessEvent> waiveListener;
    private BusinessEventListener<LoanWaiveChargeUndoBusinessEvent> waiveUndoListener;
    private BusinessEventListener<LoanTransactionMakeRepaymentPostBusinessEvent> repaymentListener;
    private BusinessEventListener<LoanDisbursalBusinessEvent> disbursalListener;
    private BusinessEventListener<LoanDeferredChargeTransactionCreatedBusinessEvent> deferredChargeListener;
    private BusinessEventListener<LoanChargeAdjustmentPostBusinessEvent> adjustmentListener;
    private BusinessEventListener<LoanChargeRefundBusinessEvent> chargeRefundListener;
    private BusinessEventListener<LoanTransactionFeeRefundPostBusinessEvent> feeRefundListener;
    private BusinessEventListener<LoanDeleteChargeBusinessEvent> deleteChargeListener;
    private BusinessEventListener<LoanAdjustTransactionBusinessEvent> repaymentAdjustPreListener;
    private BusinessEventListener<LoanAdjustTransactionBusinessEvent> transactionAdjustListener;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START, BusinessDateType.COB_DATE, START.minusDays(1))));
        underTest = new LoanDeferredChargeEffectiveRateEventService(businessEventNotifierService, effectiveRateService);
        underTest.addListeners();
        rescheduleListener = listener(LoanRescheduledDueAdjustScheduleBusinessEvent.class);
        waiveListener = listener(LoanWaiveChargeBusinessEvent.class);
        waiveUndoListener = listener(LoanWaiveChargeUndoBusinessEvent.class);
        repaymentListener = listener(LoanTransactionMakeRepaymentPostBusinessEvent.class);
        disbursalListener = listener(LoanDisbursalBusinessEvent.class);
        deferredChargeListener = listener(LoanDeferredChargeTransactionCreatedBusinessEvent.class);
        adjustmentListener = listener(LoanChargeAdjustmentPostBusinessEvent.class);
        chargeRefundListener = listener(LoanChargeRefundBusinessEvent.class);
        feeRefundListener = listener(LoanTransactionFeeRefundPostBusinessEvent.class);
        deleteChargeListener = listener(LoanDeleteChargeBusinessEvent.class);
        repaymentAdjustPreListener = preListener(LoanAdjustTransactionBusinessEvent.class);
        transactionAdjustListener = listener(LoanAdjustTransactionBusinessEvent.class);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
    }

    @Test
    void rescheduleStoresAGoingForwardSolve() {
        final Loan loan = loan();
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanRescheduledDueAdjustScheduleBusinessEvent event = mock(LoanRescheduledDueAdjustScheduleBusinessEvent.class);
        when(event.get()).thenReturn(loan);

        rescheduleListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.RESCHEDULE);
    }

    @Test
    void holidayMaturityChangeStoresAGoingForwardSolve() {
        final Loan loan = loan();
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanRescheduledDueHolidayBusinessEvent event = mock(LoanRescheduledDueHolidayBusinessEvent.class);
        when(event.get()).thenReturn(loan);

        listener(LoanRescheduledDueHolidayBusinessEvent.class).onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.MATURITY_CHANGE);
    }

    @Test
    void calendarMaturityChangeStoresAGoingForwardSolve() {
        final Loan loan = loan();
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanRescheduledDueCalendarChangeBusinessEvent event = mock(LoanRescheduledDueCalendarChangeBusinessEvent.class);
        when(event.get()).thenReturn(loan);

        listener(LoanRescheduledDueCalendarChangeBusinessEvent.class).onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.MATURITY_CHANGE);
    }

    @Test
    void loanReopenIsNotATrigger() {
        verify(businessEventNotifierService, never()).addPostBusinessEventListener(eq(LoanStatusChangedBusinessEvent.class), any());
    }

    @Test
    void undoOfAChargeRefundStoresANewSolve() {
        final Loan loan = loan();
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanTransaction refund = mock(LoanTransaction.class);
        when(refund.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_REFUND);
        when(refund.getLoan()).thenReturn(loan);
        when(refund.isManuallyAdjustedOrReversed()).thenReturn(true);
        when(refund.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("3.83"));

        transactionAdjustListener.onBusinessEvent(adjustEvent(refund));

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.CHARGE_REFUND);
    }

    @Test
    void repaymentChangedIntoAPrepaymentStoresANewSolve() {
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanTransaction onSchedule = repaymentTransaction(DUE, true, DUE, "100.00", 21L);
        when(onSchedule.isManuallyAdjustedOrReversed()).thenReturn(true);
        final LoanTransaction prepayment = repaymentTransaction(DUE, true, SECOND_DUE, "100.00", 22L);

        final LoanAdjustTransactionBusinessEvent event = adjustEvent(onSchedule, prepayment);
        repaymentAdjustPreListener.onBusinessEvent(event);
        transactionAdjustListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(any(), eq(DUE), eq(LoanEffectiveRateCalculationTrigger.PREPAYMENT));
    }

    @Test
    void waiverStoresANewSolve() {
        final Loan loan = loan();
        final LoanCharge charge = mock(LoanCharge.class);
        when(charge.getAmortizationCalculationType()).thenReturn(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        when(charge.getLoan()).thenReturn(loan);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanWaiveChargeBusinessEvent event = mock(LoanWaiveChargeBusinessEvent.class);
        when(event.get()).thenReturn(charge);

        waiveListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.WAIVE);
    }

    @Test
    void waiveUndoStoresANewSolve() {
        final Loan loan = loan();
        final LoanCharge charge = mock(LoanCharge.class);
        when(charge.getAmortizationCalculationType()).thenReturn(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        when(charge.getLoan()).thenReturn(loan);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanWaiveChargeUndoBusinessEvent event = mock(LoanWaiveChargeUndoBusinessEvent.class);
        when(event.get()).thenReturn(charge);

        waiveUndoListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.WAIVE);
    }

    @Test
    void deferredChargeDoesNotSolveBeforeTheProgressiveModelIsSaved() {
        final Loan loan = loan();
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getLoan()).thenReturn(loan);
        when(effectiveRateService.isEffectiveRateDeferredCharge(transaction)).thenReturn(true);
        when(effectiveRateService.hasSavedScheduleModel(loan)).thenReturn(false);
        final LoanDeferredChargeTransactionCreatedBusinessEvent event = mock(LoanDeferredChargeTransactionCreatedBusinessEvent.class);
        when(event.get()).thenReturn(transaction);

        deferredChargeListener.onBusinessEvent(event);

        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());
    }

    @Test
    void deferredChargeStoresASolveWhenTheProgressiveModelExists() {
        final Loan loan = loan();
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getLoan()).thenReturn(loan);
        when(transaction.getTransactionDate()).thenReturn(START.plusDays(14));
        when(effectiveRateService.isEffectiveRateDeferredCharge(transaction)).thenReturn(true);
        when(effectiveRateService.hasSavedScheduleModel(loan)).thenReturn(true);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanDeferredChargeTransactionCreatedBusinessEvent event = mock(LoanDeferredChargeTransactionCreatedBusinessEvent.class);
        when(event.get()).thenReturn(transaction);

        deferredChargeListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START.plusDays(14), LoanEffectiveRateCalculationTrigger.DEFERRED_CHARGE);
    }

    @Test
    void laterTrancheStoresASolveOnTheTrancheDate() {
        final Loan loan = loan();
        final LocalDate trancheDate = START.plusDays(10);
        final LoanDisbursementDetails tranche = mock(LoanDisbursementDetails.class);
        when(loan.getDisbursementDate()).thenReturn(START);
        when(loan.getDisbursementDetails()).thenReturn(List.of(tranche));
        when(tranche.actualDisbursementDate()).thenReturn(trancheDate);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanDisbursalBusinessEvent event = mock(LoanDisbursalBusinessEvent.class);
        when(event.get()).thenReturn(loan);

        disbursalListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, trancheDate, LoanEffectiveRateCalculationTrigger.DISBURSEMENT);
    }

    @Test
    void repaymentOnTheDueDateDoesNotStoreANewSolve() {
        final LoanTransactionMakeRepaymentPostBusinessEvent event = repaymentEvent(DUE, true, DUE, DUE, "100.00");
        lenient().when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        repaymentListener.onBusinessEvent(event);

        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());
    }

    @Test
    void lateRepaymentDoesNotStoreANewSolve() {
        final LoanTransactionMakeRepaymentPostBusinessEvent event = repaymentEvent(DUE.plusDays(3), true, START, DUE, "100.00");
        lenient().when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        repaymentListener.onBusinessEvent(event);

        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());
    }

    @Test
    void interestOnlyRepaymentDoesNotStoreANewSolve() {
        final LoanTransactionMakeRepaymentPostBusinessEvent event = repaymentEvent(START.plusDays(10), true, START, DUE, "0.00");
        lenient().when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        repaymentListener.onBusinessEvent(event);

        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());
    }

    @Test
    void chargeAdjustmentStoresANewSolveOnTheAdjustmentDate() {
        final Loan loan = loan();
        final LoanCharge charge = mock(LoanCharge.class);
        when(charge.getAmortizationCalculationType()).thenReturn(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        final LoanChargePaidBy paidBy = mock(LoanChargePaidBy.class);
        when(paidBy.getLoanCharge()).thenReturn(charge);
        final LoanTransaction adjustment = mock(LoanTransaction.class);
        when(adjustment.getLoan()).thenReturn(loan);
        when(adjustment.getTransactionDate()).thenReturn(START.plusDays(15));
        when(adjustment.getLoanChargesPaid()).thenReturn(Set.of(paidBy));
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanChargeAdjustmentPostBusinessEvent event = mock(LoanChargeAdjustmentPostBusinessEvent.class);
        when(event.get()).thenReturn(adjustment);

        adjustmentListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START.plusDays(15), LoanEffectiveRateCalculationTrigger.CHARGE_ADJUSTMENT);
    }

    @Test
    void chargeRefundStoresANewSolveOnTheBusinessDate() {
        final Loan loan = loan();
        final LoanTransaction refund = mock(LoanTransaction.class);
        when(refund.getLoan()).thenReturn(loan);
        when(refund.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("1.00"));
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanChargeRefundBusinessEvent event = mock(LoanChargeRefundBusinessEvent.class);
        when(event.get()).thenReturn(refund);

        chargeRefundListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.CHARGE_REFUND);
    }

    @Test
    void feeRefundStoresANewSolveOnTheBusinessDate() {
        final Loan loan = loan();
        final LoanTransaction refund = mock(LoanTransaction.class);
        when(refund.getLoan()).thenReturn(loan);
        when(refund.getUnrecognizedIncomePortion()).thenReturn(BigDecimal.ZERO);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanTransactionFeeRefundPostBusinessEvent event = mock(LoanTransactionFeeRefundPostBusinessEvent.class);
        when(event.get()).thenReturn(refund);

        feeRefundListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.FEE_REFUND);
    }

    @Test
    void replayedFeeRefundStoresANewSolveOnlyWhenItsAmountChanged() {
        final Loan loan = loan();
        lenient().when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanTransaction oldFeeRefund = splitFeeRefund(loan, "10.00");

        transactionAdjustListener.onBusinessEvent(adjustEvent(oldFeeRefund, splitFeeRefund(loan, "10.00")));
        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());

        transactionAdjustListener.onBusinessEvent(adjustEvent(oldFeeRefund, splitFeeRefund(loan, "15.00")));
        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.FEE_REFUND);
    }

    private static LoanTransaction splitFeeRefund(final Loan loan, final String amount) {
        final LoanTransaction feeRefund = mock(LoanTransaction.class);
        lenient().when(feeRefund.getLoan()).thenReturn(loan);
        lenient().when(feeRefund.getTypeOf()).thenReturn(LoanTransactionType.FEE_REFUND);
        lenient().when(feeRefund.getAmount()).thenReturn(new BigDecimal(amount));
        lenient().when(feeRefund.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("4.00"));
        return feeRefund;
    }

    private static LoanAdjustTransactionBusinessEvent adjustEvent(final LoanTransaction oldTransaction,
            final LoanTransaction newTransaction) {
        final LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(oldTransaction);
        data.setNewTransactionDetail(newTransaction);
        return new LoanAdjustTransactionBusinessEvent(data);
    }

    @Test
    void chargeDeleteStoresANewSolveForTheRemainingCharges() {
        final Loan loan = loan();
        final LoanCharge charge = mock(LoanCharge.class);
        when(charge.getAmortizationCalculationType()).thenReturn(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        when(charge.getLoan()).thenReturn(loan);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanDeleteChargeBusinessEvent event = mock(LoanDeleteChargeBusinessEvent.class);
        when(event.get()).thenReturn(charge);

        deleteChargeListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.CHARGE_DELETED);
    }

    @Test
    void prepaymentStoresANewSolveWhenInterestRecalculationIsEnabled() {
        final LoanTransactionMakeRepaymentPostBusinessEvent event = repaymentEvent(START.plusDays(10), true, START, DUE, "100.00");
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        repaymentListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(event.get().getLoan(), START.plusDays(10),
                LoanEffectiveRateCalculationTrigger.PREPAYMENT);
    }

    @Test
    void prepaymentOfALaterInstallmentStoresANewSolve() {
        final LoanTransactionMakeRepaymentPostBusinessEvent event = repaymentEvent(START.plusDays(10), true, DUE, SECOND_DUE, "100.00");
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        repaymentListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(event.get().getLoan(), START.plusDays(10),
                LoanEffectiveRateCalculationTrigger.PREPAYMENT);
    }

    @Test
    void refundsAndCreditsThatPrepayPrincipalStoreANewSolve() {
        assertPrepaymentIsSolved(LoanTransactionMerchantIssuedRefundPostBusinessEvent.class, LoanTransactionType.MERCHANT_ISSUED_REFUND);
        assertPrepaymentIsSolved(LoanTransactionPayoutRefundPostBusinessEvent.class, LoanTransactionType.PAYOUT_REFUND);
        assertPrepaymentIsSolved(LoanTransactionGoodwillCreditPostBusinessEvent.class, LoanTransactionType.GOODWILL_CREDIT);
        assertPrepaymentIsSolved(LoanTransactionInterestPaymentWaiverPostBusinessEvent.class, LoanTransactionType.INTEREST_PAYMENT_WAIVER);
    }

    private <T extends LoanTransactionBusinessEvent> void assertPrepaymentIsSolved(final Class<T> eventClass,
            final LoanTransactionType type) {
        final LoanTransaction transaction = repaymentTransaction(START.plusDays(10), true, DUE, "100.00", 10L);
        when(transaction.getTypeOf()).thenReturn(type);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final T event = mock(eventClass);
        when(event.get()).thenReturn(transaction);

        listener(eventClass).onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(transaction.getLoan(), START.plusDays(10),
                LoanEffectiveRateCalculationTrigger.PREPAYMENT);
    }

    @Test
    void deletedInterestPauseStoresAGoingForwardSolve() {
        final Loan loan = loan();
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        final LoanScheduleVariationsDeletedBusinessEvent event = mock(LoanScheduleVariationsDeletedBusinessEvent.class);
        when(event.get()).thenReturn(loan);

        listener(LoanScheduleVariationsDeletedBusinessEvent.class).onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.INTEREST_RATE_CHANGE);
    }

    @Test
    void undoOfAPrepaymentStoresAGoingForwardSolveOnTheBusinessDate() {
        final LoanTransaction repayment = repaymentTransaction(START.plusDays(10), true, DUE, "100.00", 10L);
        final LoanAdjustTransactionBusinessEvent event = adjustEvent(repayment);
        repaymentAdjustPreListener.onBusinessEvent(event);
        when(repayment.isManuallyAdjustedOrReversed()).thenReturn(true);
        when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START.plusDays(20), BusinessDateType.COB_DATE, START.plusDays(19))));

        transactionAdjustListener.onBusinessEvent(event);

        verify(effectiveRateService).solveAndStore(repayment.getLoan(), START.plusDays(20),
                LoanEffectiveRateCalculationTrigger.UNDO_PREPAYMENT);
    }

    @Test
    void undoOfAnOnScheduleRepaymentDoesNotStoreANewSolve() {
        final LoanTransaction repayment = repaymentTransaction(DUE, true, DUE, "100.00", 11L);
        final LoanAdjustTransactionBusinessEvent event = adjustEvent(repayment);
        repaymentAdjustPreListener.onBusinessEvent(event);
        when(repayment.isManuallyAdjustedOrReversed()).thenReturn(true);
        lenient().when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        transactionAdjustListener.onBusinessEvent(event);

        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());
    }

    @Test
    void reverseReplayOfAPrepaymentDoesNotStoreAnUndoSolve() {
        final LoanTransaction repayment = repaymentTransaction(START.plusDays(10), true, DUE, "100.00", 12L);
        final LoanAdjustTransactionBusinessEvent event = adjustEvent(repayment);
        repaymentAdjustPreListener.onBusinessEvent(event);
        when(repayment.isManuallyAdjustedOrReversed()).thenReturn(false);
        lenient().when(effectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);

        transactionAdjustListener.onBusinessEvent(event);

        verify(effectiveRateService, never()).solveAndStore(any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private <T extends org.apache.fineract.infrastructure.event.business.domain.BusinessEvent<?>> BusinessEventListener<T> listener(
            final Class<T> eventClass) {
        final ArgumentCaptor<BusinessEventListener> captor = ArgumentCaptor.forClass(BusinessEventListener.class);
        verify(businessEventNotifierService).addPostBusinessEventListener(eq(eventClass), captor.capture());
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private <T extends org.apache.fineract.infrastructure.event.business.domain.BusinessEvent<?>> BusinessEventListener<T> preListener(
            final Class<T> eventClass) {
        final ArgumentCaptor<BusinessEventListener> captor = ArgumentCaptor.forClass(BusinessEventListener.class);
        verify(businessEventNotifierService).addPreBusinessEventListener(eq(eventClass), captor.capture());
        return captor.getValue();
    }

    private Loan loan() {
        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        lenient().when(loan.getId()).thenReturn(1L);
        lenient().when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        lenient().when(detail.isEnableChargeAmortization()).thenReturn(true);
        return loan;
    }

    private LoanTransactionMakeRepaymentPostBusinessEvent repaymentEvent(final LocalDate repaymentDate, final boolean interestRecalculation,
            final LocalDate paidFromDate, final LocalDate paidDueDate, final String principalPortion) {
        final Loan loan = loan();
        lenient().when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(interestRecalculation);
        final LoanRepaymentScheduleInstallment first = installment(START, DUE);
        final LoanRepaymentScheduleInstallment second = installment(DUE, SECOND_DUE);
        lenient().when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(first, second));
        final LoanRepaymentScheduleInstallment paid = paidDueDate.equals(DUE) ? first : second;
        lenient().when(paid.getFromDate()).thenReturn(paidFromDate);
        lenient().when(paid.getDueDate()).thenReturn(paidDueDate);
        final LoanTransactionToRepaymentScheduleMapping mapping = mock(LoanTransactionToRepaymentScheduleMapping.class);
        lenient().when(mapping.getLoanRepaymentScheduleInstallment()).thenReturn(paid);
        lenient().when(mapping.getPrincipalPortion()).thenReturn(new BigDecimal(principalPortion));
        final LoanTransaction repayment = mock(LoanTransaction.class);
        when(repayment.getLoan()).thenReturn(loan);
        when(repayment.getTransactionDate()).thenReturn(repaymentDate);
        when(repayment.getTypeOf()).thenReturn(LoanTransactionType.REPAYMENT);
        lenient().when(repayment.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(Set.of(mapping));
        final LoanTransactionMakeRepaymentPostBusinessEvent event = mock(LoanTransactionMakeRepaymentPostBusinessEvent.class);
        when(event.get()).thenReturn(repayment);
        return event;
    }

    private LoanTransaction repaymentTransaction(final LocalDate repaymentDate, final boolean interestRecalculation,
            final LocalDate paidDueDate, final String principalPortion, final Long transactionId) {
        final Loan loan = loan();
        lenient().when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(interestRecalculation);
        final LoanRepaymentScheduleInstallment paid = installment(paidDueDate.equals(DUE) ? START : DUE, paidDueDate);
        final LoanTransactionToRepaymentScheduleMapping mapping = mock(LoanTransactionToRepaymentScheduleMapping.class);
        when(mapping.getLoanRepaymentScheduleInstallment()).thenReturn(paid);
        when(mapping.getPrincipalPortion()).thenReturn(new BigDecimal(principalPortion));
        final LoanTransaction repayment = mock(LoanTransaction.class);
        lenient().when(repayment.getId()).thenReturn(transactionId);
        when(repayment.getLoan()).thenReturn(loan);
        when(repayment.getTransactionDate()).thenReturn(repaymentDate);
        when(repayment.getTypeOf()).thenReturn(LoanTransactionType.REPAYMENT);
        when(repayment.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(Set.of(mapping));
        return repayment;
    }

    private static LoanAdjustTransactionBusinessEvent adjustEvent(final LoanTransaction transaction) {
        return new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(transaction));
    }

    private static LoanRepaymentScheduleInstallment installment(final LocalDate fromDate, final LocalDate dueDate) {
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        lenient().when(installment.isDownPayment()).thenReturn(false);
        lenient().when(installment.getFromDate()).thenReturn(fromDate);
        lenient().when(installment.getDueDate()).thenReturn(dueDate);
        return installment;
    }
}
