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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanCloseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeAmortizationEventServiceTest {

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanDeferredChargeAmortizationProcessingService processingService;
    @Mock
    private LoanDeferredChargeBalanceRepository balanceRepository;
    @Mock
    private Loan loan;
    @Mock
    private LoanProductRelatedDetail productDetail;

    private LoanDeferredChargeAmortizationEventService underTest;
    private BusinessEventListener<LoanCloseBusinessEvent> closeListener;
    private BusinessEventListener<LoanBalanceChangedBusinessEvent> balanceChangedListener;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        underTest = new LoanDeferredChargeAmortizationEventService(businessEventNotifierService, processingService, balanceRepository);
        underTest.addListeners();

        final ArgumentCaptor<BusinessEventListener> closeCaptor = ArgumentCaptor.forClass(BusinessEventListener.class);
        verify(businessEventNotifierService).addPostBusinessEventListener(eq(LoanCloseBusinessEvent.class), closeCaptor.capture());
        closeListener = closeCaptor.getValue();

        final ArgumentCaptor<BusinessEventListener> balanceCaptor = ArgumentCaptor.forClass(BusinessEventListener.class);
        verify(businessEventNotifierService).addPostBusinessEventListener(eq(LoanBalanceChangedBusinessEvent.class),
                balanceCaptor.capture());
        balanceChangedListener = balanceCaptor.getValue();

        lenient().when(loan.getId()).thenReturn(1L);
        lenient().when(loan.getLoanProductRelatedDetail()).thenReturn(productDetail);
    }

    @Test
    void closeListener_releasesWithJournalWhenClosedWithOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(balanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(new LoanDeferredChargeBalance()));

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
    void balanceChangedListener_releasesWithJournalWhenOverpaidWithOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.OVERPAID);
        when(balanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(new LoanDeferredChargeBalance()));

        balanceChangedListener.onBusinessEvent(new LoanBalanceChangedBusinessEvent(loan));

        verify(processingService).processDeferredChargeAmortizationOnLoanClosure(loan, true);
    }

    @Test
    void listeners_skipWhenChargeAmortizationDisabled() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(false);

        closeListener.onBusinessEvent(new LoanCloseBusinessEvent(loan));
        balanceChangedListener.onBusinessEvent(new LoanBalanceChangedBusinessEvent(loan));

        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(false));
        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(true));
    }

    @Test
    void listeners_skipWhenNoOpenBalances() {
        when(productDetail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(balanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of());

        closeListener.onBusinessEvent(new LoanCloseBusinessEvent(loan));

        verify(processingService, never()).processDeferredChargeAmortizationOnLoanClosure(eq(loan), eq(true));
    }
}
