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
package org.apache.fineract.cob.loan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeferredChargeAmortizationBusinessStepTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 15);

    @Mock
    private LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    @Mock
    private LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService;

    @InjectMocks
    private DeferredChargeAmortizationBusinessStep underTest;

    @Test
    void productFlagDisabled_noop() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(false);

        underTest.execute(loan);

        verify(loanDeferredChargeWritePlatformService, never()).createDueSpecifiedDueDateDeferrals(any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
        verify(loanDeferredChargeAmortizationProcessingService, never()).processDeferredChargeAmortizationTillDate(any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void chargedOffLoan_noop() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(true);

        underTest.execute(loan);

        verify(loanDeferredChargeWritePlatformService, never()).createDueSpecifiedDueDateDeferrals(any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
        verify(loanDeferredChargeAmortizationProcessingService, never()).processDeferredChargeAmortizationTillDate(any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void futureDatedContractTerminationKeepsDailyAmortization() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        final LoanTransaction termination = org.mockito.Mockito.mock(LoanTransaction.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.isContractTermination()).thenReturn(true);
        when(loan.findContractTerminationTransaction()).thenReturn(termination);
        when(termination.getTransactionDate()).thenReturn(BUSINESS_DATE.plusDays(5));

        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
            dateUtils.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);

            underTest.execute(loan);
        }

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, false);
        verify(loanDeferredChargeAmortizationProcessingService, never()).processDeferredChargeAmortizationOnContractTermination(any(),
                any());
        verify(loanDeferredChargeAmortizationProcessingService).processDeferredChargeAmortizationTillDate(loan, BUSINESS_DATE, true);
    }

    @Test
    void contractTerminationOnOrAfterTheTerminationDateReleasesRemainingIncome() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        final LoanTransaction termination = org.mockito.Mockito.mock(LoanTransaction.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.isContractTermination()).thenReturn(true);
        when(loan.findContractTerminationTransaction()).thenReturn(termination);
        when(termination.getTransactionDate()).thenReturn(BUSINESS_DATE);

        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
            dateUtils.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);

            underTest.execute(loan);
        }

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, false);
        verify(loanDeferredChargeAmortizationProcessingService).processDeferredChargeAmortizationOnContractTermination(loan, termination);
        verify(loanDeferredChargeAmortizationProcessingService).processDeferredChargeAmortizationTillDate(loan, BUSINESS_DATE, true);
    }

    @Test
    void createsDueSpecifiedDueDateThenAmortizes() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.isContractTermination()).thenReturn(false);

        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
            dateUtils.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);

            underTest.execute(loan);
        }

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, false);
        verify(loanDeferredChargeAmortizationProcessingService).processDeferredChargeAmortizationTillDate(loan, BUSINESS_DATE, true);
    }
}
