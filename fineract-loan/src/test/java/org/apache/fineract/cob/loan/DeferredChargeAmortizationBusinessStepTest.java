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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Set;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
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

        verify(loanDeferredChargeWritePlatformService, never()).createForEffectiveCharge(any(), any(), any());
        verify(loanDeferredChargeAmortizationProcessingService, never()).processDeferredChargeAmortizationTillDate(any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void createsDueSpecifiedDueDateThenAmortizes() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        final LoanCharge dueCharge = org.mockito.Mockito.mock(LoanCharge.class);
        final LoanCharge futureCharge = org.mockito.Mockito.mock(LoanCharge.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(true);
        when(loan.getCharges()).thenReturn(Set.of(dueCharge, futureCharge));

        when(dueCharge.isActive()).thenReturn(true);
        when(dueCharge.isAmortized()).thenReturn(true);
        when(dueCharge.isSpecifiedDueDate()).thenReturn(true);
        when(dueCharge.isWaived()).thenReturn(false);
        when(dueCharge.getDueLocalDate()).thenReturn(BUSINESS_DATE.minusDays(1));

        when(futureCharge.isActive()).thenReturn(true);
        when(futureCharge.isAmortized()).thenReturn(true);
        when(futureCharge.isSpecifiedDueDate()).thenReturn(true);
        when(futureCharge.isWaived()).thenReturn(false);
        when(futureCharge.getDueLocalDate()).thenReturn(BUSINESS_DATE.plusDays(5));

        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
            dateUtils.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);

            underTest.execute(loan);
        }

        verify(loanDeferredChargeWritePlatformService).createForEffectiveCharge(loan, dueCharge, BUSINESS_DATE.minusDays(1));
        verify(loanDeferredChargeWritePlatformService, never()).createForEffectiveCharge(eq(loan), eq(futureCharge), any());
        verify(loanDeferredChargeAmortizationProcessingService).processDeferredChargeAmortizationTillDate(loan, BUSINESS_DATE, true);
    }
}
