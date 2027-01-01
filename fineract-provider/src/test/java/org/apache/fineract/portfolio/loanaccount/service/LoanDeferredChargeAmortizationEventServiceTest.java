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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanCloseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeUndoBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeOffPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeOffPreBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionContractTerminationPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionFeeRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanUndoChargeOffBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanUndoContractTerminationBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransfer;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferLoanMapping;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferLoanMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeAmortizationEventServiceTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 3);
    private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 1, 2);

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanDeferredChargeAmortizationProcessingService processingService;
    @Mock
    private LoanDeferredChargeBalanceRepository balanceRepository;
    @Mock
    private ExternalAssetOwnerTransferLoanMappingRepository transferLoanMappingRepository;
    @Mock
    private LoanDeferredChargeWritePlatformService writePlatformService;
    @Mock
    private Loan loan;
    @Mock
    private LoanProductRelatedDetail productDetail;
    @Mock
    private LoanTransaction chargeOffTransaction;

    private LoanDeferredChargeAmortizationEventService underTest;
    private BusinessEventListener<LoanCloseBusinessEvent> closeListener;
    private BusinessEventListener<LoanBalanceChangedBusinessEvent> balanceChangedListener;
    private BusinessEventListener<LoanChargeOffPreBusinessEvent> chargeOffPreListener;
    private BusinessEventListener<LoanChargeOffPostBusinessEvent> chargeOffPostListener;
    private BusinessEventListener<LoanUndoChargeOffBusinessEvent> undoChargeOffListener;
    private BusinessEventListener<LoanAdjustTransactionBusinessEvent> adjustTransactionListener;
    private BusinessEventListener<LoanWaiveChargeUndoBusinessEvent> waiveChargeUndoListener;
    private BusinessEventListener<LoanTransactionContractTerminationPostBusinessEvent> contractTerminationListener;
    private BusinessEventListener<LoanUndoContractTerminationBusinessEvent> undoContractTerminationListener;
    private BusinessEventListener<LoanTransactionFeeRefundPostBusinessEvent> feeRefundListener;
    private FineractPlatformTenant originalTenant;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(
                Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE, BusinessDateType.COB_DATE, BUSINESS_DATE.minusDays(1))));

        underTest = new LoanDeferredChargeAmortizationEventService(businessEventNotifierService, processingService, balanceRepository,
                transferLoanMappingRepository, writePlatformService);
        underTest.addListeners();

        final ArgumentCaptor<BusinessEventListener> preListenerCaptor = ArgumentCaptor.forClass(BusinessEventListener.class);
        verify(businessEventNotifierService).addPreBusinessEventListener(eq(LoanChargeOffPreBusinessEvent.class),
                preListenerCaptor.capture());
        chargeOffPreListener = preListenerCaptor.getValue();

        final ArgumentCaptor<Class> postClassCaptor = ArgumentCaptor.forClass(Class.class);
        final ArgumentCaptor<BusinessEventListener> postListenerCaptor = ArgumentCaptor.forClass(BusinessEventListener.class);
        verify(businessEventNotifierService, org.mockito.Mockito.times(9)).addPostBusinessEventListener(postClassCaptor.capture(),
                postListenerCaptor.capture());
        final List<Class> postClasses = postClassCaptor.getAllValues();
        final List<BusinessEventListener> postListeners = postListenerCaptor.getAllValues();
        for (int i = 0; i < postClasses.size(); i++) {
            if (postClasses.get(i) == LoanCloseBusinessEvent.class) {
                closeListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanBalanceChangedBusinessEvent.class) {
                balanceChangedListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanChargeOffPostBusinessEvent.class) {
                chargeOffPostListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanUndoChargeOffBusinessEvent.class) {
                undoChargeOffListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanAdjustTransactionBusinessEvent.class) {
                adjustTransactionListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanWaiveChargeUndoBusinessEvent.class) {
                waiveChargeUndoListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanTransactionContractTerminationPostBusinessEvent.class) {
                contractTerminationListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanUndoContractTerminationBusinessEvent.class) {
                undoContractTerminationListener = postListeners.get(i);
            } else if (postClasses.get(i) == LoanTransactionFeeRefundPostBusinessEvent.class) {
                feeRefundListener = postListeners.get(i);
            }
        }

        lenient().when(loan.getId()).thenReturn(1L);
        lenient().when(loan.getLoanProductRelatedDetail()).thenReturn(productDetail);
        lenient().when(transferLoanMappingRepository.findByLoanId(1L)).thenReturn(Optional.empty());
        lenient().when(chargeOffTransaction.getLoan()).thenReturn(loan);
        lenient().when(chargeOffTransaction.isChargeOff()).thenReturn(true);
        lenient().when(chargeOffTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_OFF);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
    }

    @Test
    void closeListener_releasesWhenClosedWithoutOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);

        closeListener.onBusinessEvent(new LoanCloseBusinessEvent(loan));

        verify(processingService).processDeferredChargeAmortizationOnLoanClosure(loan, true);
    }

    @Test
    void closeListener_skipsWhileLoanStillActive_asPreCloseWouldSee() {
        // closeLoan notifies Pre LoanCloseBusinessEvent before status changes; a pre listener would see ACTIVE and
        // skip. This post listener must only release after the loan is already closed.
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);

        closeListener.onBusinessEvent(new LoanCloseBusinessEvent(loan));

        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(true));
        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(false));
    }

    @Test
    void balanceChangedListener_releasesWhenOverpaidWithoutOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.OVERPAID);

        balanceChangedListener.onBusinessEvent(new LoanBalanceChangedBusinessEvent(loan));

        verify(processingService).processDeferredChargeAmortizationOnLoanClosure(loan, true);
    }

    @Test
    void listeners_skipWhenChargeAmortizationDisabled() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(false);

        closeListener.onBusinessEvent(new LoanCloseBusinessEvent(loan));
        balanceChangedListener.onBusinessEvent(new LoanBalanceChangedBusinessEvent(loan));
        chargeOffPreListener.onBusinessEvent(new LoanChargeOffPreBusinessEvent(loan));
        chargeOffPostListener.onBusinessEvent(new LoanChargeOffPostBusinessEvent(chargeOffTransaction));
        undoChargeOffListener.onBusinessEvent(new LoanUndoChargeOffBusinessEvent(chargeOffTransaction));
        final LoanTransaction replayedChargeOff = org.mockito.Mockito.mock(LoanTransaction.class);
        final LoanAdjustTransactionBusinessEvent.Data adjustData = new LoanAdjustTransactionBusinessEvent.Data(chargeOffTransaction);
        adjustData.setNewTransactionDetail(replayedChargeOff);
        adjustTransactionListener.onBusinessEvent(new LoanAdjustTransactionBusinessEvent(adjustData));

        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(false));
        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(true));
        verify(processingService, never()).processDeferredChargeAmortizationBeforeChargeOff(any(), any());
        verify(processingService, never()).processDeferredChargeAmortizationOnLoanChargeOff(any(), any());
        verify(processingService, never()).processDeferredChargeAmortizationOnLoanUndoChargeOff(any());
        verify(processingService, never()).processDeferredChargeAmortizationOnChargeOffReplay(any(), any());
    }

    @Test
    void feeRefundListener_splitsTheNewFeeRefundBeforeTheChargeOffIsSettledAgain() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        final LoanTransaction feeRefund = org.mockito.Mockito.mock(LoanTransaction.class);
        when(feeRefund.getLoan()).thenReturn(loan);

        feeRefundListener.onBusinessEvent(new LoanTransactionFeeRefundPostBusinessEvent(feeRefund));

        final InOrder order = org.mockito.Mockito.inOrder(writePlatformService, processingService);
        order.verify(writePlatformService).applyFeeRefund(feeRefund);
        order.verify(processingService).processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(feeRefund);
    }

    @Test
    void adjustTransaction_splitsTheReplayedFeeRefundAgain() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        final LoanTransaction oldFeeRefund = org.mockito.Mockito.mock(LoanTransaction.class);
        final LoanTransaction newFeeRefund = org.mockito.Mockito.mock(LoanTransaction.class);
        when(oldFeeRefund.getLoan()).thenReturn(loan);
        when(oldFeeRefund.isFeeRefund()).thenReturn(true);
        final LoanAdjustTransactionBusinessEvent.Data adjustData = new LoanAdjustTransactionBusinessEvent.Data(oldFeeRefund);
        adjustData.setNewTransactionDetail(newFeeRefund);

        adjustTransactionListener.onBusinessEvent(new LoanAdjustTransactionBusinessEvent(adjustData));

        verify(writePlatformService).reapplyFeeRefund(oldFeeRefund, newFeeRefund);
    }

    @Test
    void adjustTransaction_replaysDeferredAmortizationWhenChargeOffIsReplayed() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        final LoanTransaction replayedChargeOff = org.mockito.Mockito.mock(LoanTransaction.class);
        when(replayedChargeOff.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_OFF);
        when(replayedChargeOff.isReversed()).thenReturn(false);
        final LoanAdjustTransactionBusinessEvent.Data adjustData = new LoanAdjustTransactionBusinessEvent.Data(chargeOffTransaction);
        adjustData.setNewTransactionDetail(replayedChargeOff);

        adjustTransactionListener.onBusinessEvent(new LoanAdjustTransactionBusinessEvent(adjustData));

        verify(processingService).processDeferredChargeAmortizationOnChargeOffReplay(chargeOffTransaction, replayedChargeOff);
    }

    @Test
    void adjustTransaction_skipsWhenNewTransactionMissingWhileStillChargedOff() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(true);
        final LoanAdjustTransactionBusinessEvent.Data adjustData = new LoanAdjustTransactionBusinessEvent.Data(chargeOffTransaction);

        adjustTransactionListener.onBusinessEvent(new LoanAdjustTransactionBusinessEvent(adjustData));

        verify(processingService, never()).processDeferredChargeAmortizationOnChargeOffReplay(any(), any());
        verify(processingService, never()).processDeferredChargeAmortizationOnChargeOffLift(any());
    }

    @Test
    void adjustTransaction_liftsDeferredReleaseWhenReplayLeavesNothingToChargeOff() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(false);

        adjustTransactionListener.onBusinessEvent(
                new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(chargeOffTransaction)));

        verify(processingService).processDeferredChargeAmortizationOnChargeOffLift(chargeOffTransaction);
        verify(processingService, never()).processDeferredChargeAmortizationOnChargeOffReplay(any(), any());
    }

    @Test
    void chargeOffPost_skipsWhenNoOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(true);
        when(balanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of());

        chargeOffPostListener.onBusinessEvent(new LoanChargeOffPostBusinessEvent(chargeOffTransaction));

        verify(processingService, never()).processDeferredChargeAmortizationOnLoanChargeOff(any(), any());
    }

    @Test
    void chargeOffPre_runsBeforeChargeOffThroughChargeOffDate() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        final LocalDate chargeOffDate = BUSINESS_DATE.minusDays(2);

        chargeOffPreListener.onBusinessEvent(new LoanChargeOffPreBusinessEvent(loan, chargeOffDate));

        verify(processingService).processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);
    }

    @Test
    void chargeOffPre_fallsBackToBusinessDateWhenChargeOffDateMissing() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);

        chargeOffPreListener.onBusinessEvent(new LoanChargeOffPreBusinessEvent(loan));

        verify(processingService).processDeferredChargeAmortizationBeforeChargeOff(loan, BUSINESS_DATE);
    }

    @Test
    void chargeOffPost_releasesWhenChargedOffWithOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(true);
        when(balanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(new LoanDeferredChargeBalance()));

        chargeOffPostListener.onBusinessEvent(new LoanChargeOffPostBusinessEvent(chargeOffTransaction));

        verify(processingService).processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTransaction);
    }

    @Test
    void undoChargeOff_restoresWhenLoanActiveAgain() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);

        undoChargeOffListener.onBusinessEvent(new LoanUndoChargeOffBusinessEvent(chargeOffTransaction));

        verify(processingService).processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTransaction);
        verify(processingService, never()).processDeferredChargeAmortizationAfterLoanSale(any(), any(), any(), anyBoolean());
    }

    @Test
    void undoChargeOff_rereleasesRemainderWhenLoanIsSold() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        mockSoldLoan();

        undoChargeOffListener.onBusinessEvent(new LoanUndoChargeOffBusinessEvent(chargeOffTransaction));

        verify(processingService).processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTransaction);
        verify(processingService).processDeferredChargeAmortizationAfterLoanSale(loan, SETTLEMENT_DATE, BUSINESS_DATE, true);
        verify(processingService, never()).processDeferredChargeAmortizationOnLoanSale(any(), any(), anyBoolean());
    }

    @ParameterizedTest
    @EnumSource(value = LoanTransactionType.class, names = { "WAIVE_CHARGES", "CHARGE_ADJUSTMENT", "CHARGE_REFUND" })
    void manualUndoOfLifecycleTransaction_releasesRestoredIncomeWhenLoanIsSold(final LoanTransactionType type) {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        mockSoldLoan();

        adjustTransactionListener.onBusinessEvent(undoEvent(type, true));

        verify(processingService).processDeferredChargeAmortizationAfterLoanSale(loan, SETTLEMENT_DATE, BUSINESS_DATE, true);
    }

    @Test
    void manualUndoOfChargeAdjustment_releasesNothingWhenLoanIsNotSold() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);

        adjustTransactionListener.onBusinessEvent(undoEvent(LoanTransactionType.CHARGE_ADJUSTMENT, true));

        verify(processingService, never()).processDeferredChargeAmortizationAfterLoanSale(any(), any(), any(), anyBoolean());
    }

    @Test
    void replayOfChargeAdjustment_releasesNothingOnSoldLoan() {
        adjustTransactionListener.onBusinessEvent(undoEvent(LoanTransactionType.CHARGE_ADJUSTMENT, false));

        verifyNoInteractions(processingService, transferLoanMappingRepository);
    }

    @Test
    void manualUndoOfChargeAdjustment_releasesNothingWhileChargedOff() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(true);

        adjustTransactionListener.onBusinessEvent(undoEvent(LoanTransactionType.CHARGE_ADJUSTMENT, true));

        verifyNoInteractions(processingService, transferLoanMappingRepository);
    }

    @Test
    void undoWaive_releasesRestoredIncomeWhenLoanIsSold() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        mockSoldLoan();
        final LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanCharge.getLoan()).thenReturn(loan);

        waiveChargeUndoListener.onBusinessEvent(new LoanWaiveChargeUndoBusinessEvent(loanCharge));

        verify(processingService).processDeferredChargeAmortizationAfterLoanSale(loan, SETTLEMENT_DATE, BUSINESS_DATE, true);
    }

    private void mockSoldLoan() {
        final ExternalAssetOwnerTransfer transfer = new ExternalAssetOwnerTransfer();
        transfer.setSettlementDate(SETTLEMENT_DATE);
        final ExternalAssetOwnerTransferLoanMapping mapping = new ExternalAssetOwnerTransferLoanMapping();
        mapping.setOwnerTransfer(transfer);
        when(transferLoanMappingRepository.findByLoanId(1L)).thenReturn(Optional.of(mapping));
    }

    private LoanAdjustTransactionBusinessEvent undoEvent(final LoanTransactionType type, final boolean manual) {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        lenient().when(transaction.getLoan()).thenReturn(loan);
        lenient().when(transaction.getTypeOf()).thenReturn(type);
        when(transaction.isManuallyAdjustedOrReversed()).thenReturn(manual);
        return new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(transaction));
    }

    @Test
    void undoChargeOff_skipsWhenStillChargedOff() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);

        undoChargeOffListener.onBusinessEvent(new LoanUndoChargeOffBusinessEvent(chargeOffTransaction));

        verify(processingService, never()).processDeferredChargeAmortizationOnLoanUndoChargeOff(any());
    }

    @Test
    void contractTermination_releasesWhenTerminatedOnOrBeforeBusinessDate() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isContractTermination()).thenReturn(true);
        when(chargeOffTransaction.getTypeOf()).thenReturn(LoanTransactionType.CONTRACT_TERMINATION);
        when(chargeOffTransaction.getTransactionDate()).thenReturn(BUSINESS_DATE);

        contractTerminationListener.onBusinessEvent(new LoanTransactionContractTerminationPostBusinessEvent(chargeOffTransaction));

        verify(processingService).processDeferredChargeAmortizationOnContractTermination(loan, chargeOffTransaction);
    }

    @Test
    void contractTermination_skipsReleaseWhenTerminationDateIsAfterBusinessDate() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isContractTermination()).thenReturn(true);
        when(chargeOffTransaction.getTypeOf()).thenReturn(LoanTransactionType.CONTRACT_TERMINATION);
        when(chargeOffTransaction.getTransactionDate()).thenReturn(BUSINESS_DATE.plusDays(10));

        contractTerminationListener.onBusinessEvent(new LoanTransactionContractTerminationPostBusinessEvent(chargeOffTransaction));

        verify(processingService, never()).processDeferredChargeAmortizationOnContractTermination(any(), any());
    }

    @Test
    void undoContractTermination_restoresWhenLoanActiveAgain() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isContractTermination()).thenReturn(false);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(chargeOffTransaction.getTypeOf()).thenReturn(LoanTransactionType.CONTRACT_TERMINATION);

        undoContractTerminationListener.onBusinessEvent(new LoanUndoContractTerminationBusinessEvent(chargeOffTransaction));

        verify(processingService).processDeferredChargeAmortizationOnUndoContractTermination(chargeOffTransaction);
        verify(processingService, never()).processDeferredChargeAmortizationAfterLoanSale(any(), any(), any(), anyBoolean());
    }

    @Test
    void undoContractTermination_rereleasesRestoredIncomeWhenLoanIsSold() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isContractTermination()).thenReturn(false);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(chargeOffTransaction.getTypeOf()).thenReturn(LoanTransactionType.CONTRACT_TERMINATION);
        mockSoldLoan();

        undoContractTerminationListener.onBusinessEvent(new LoanUndoContractTerminationBusinessEvent(chargeOffTransaction));

        final InOrder inOrder = inOrder(processingService);
        inOrder.verify(processingService).processDeferredChargeAmortizationOnUndoContractTermination(chargeOffTransaction);
        inOrder.verify(processingService).processDeferredChargeAmortizationAfterLoanSale(loan, SETTLEMENT_DATE, BUSINESS_DATE, true);
    }
}
