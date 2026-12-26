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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CapitalizedIncomeAmortizationBusinessStepTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 15);

    @Mock
    private LoanCapitalizedIncomeAmortizationProcessingService loanCapitalizedIncomeAmortizationProcessingService;

    @InjectMocks
    private CapitalizedIncomeAmortizationBusinessStep underTest;

    @Test
    void doesNothingWhenIncomeCapitalizationIsDisabled() {
        final Loan loan = loanWithIncomeCapitalization(false);

        underTest.execute(loan);

        verify(loanCapitalizedIncomeAmortizationProcessingService, never()).processCapitalizedIncomeAmortizationTillDate(any(), any(),
                anyBoolean());
    }

    @Test
    void amortizesTillBusinessDateWhenIncomeCapitalizationIsEnabled() {
        final Loan loan = loanWithIncomeCapitalization(true);

        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class, CALLS_REAL_METHODS)) {
            dateUtils.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);

            underTest.execute(loan);
        }

        verify(loanCapitalizedIncomeAmortizationProcessingService).processCapitalizedIncomeAmortizationTillDate(loan, BUSINESS_DATE, true);
    }

    private static Loan loanWithIncomeCapitalization(boolean enabled) {
        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableIncomeCapitalization()).thenReturn(enabled);
        return loan;
    }
}
