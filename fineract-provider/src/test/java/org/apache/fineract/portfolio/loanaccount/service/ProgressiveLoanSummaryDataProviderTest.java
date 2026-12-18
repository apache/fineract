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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.ProgressiveLoanModel;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.ProgressiveTransactionCtx;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculator;
import org.apache.fineract.portfolio.loanproduct.calc.data.OutstandingDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class ProgressiveLoanSummaryDataProviderTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 3, 10);

    @Test
    void computeTotalUnpaidPayableNotDueInterest_withOutdatedSavedModel_doesNotUpdateInstallments() {
        final AdvancedPaymentScheduleTransactionProcessor processor = mock(AdvancedPaymentScheduleTransactionProcessor.class);
        final InterestScheduleModelRepositoryWrapperImpl modelRepository = spy(
                new InterestScheduleModelRepositoryWrapperImpl(null, null, processor, null, null));
        final EMICalculator emiCalculator = mock(EMICalculator.class);
        final ProgressiveLoanSummaryDataProvider provider = new ProgressiveLoanSummaryDataProvider(emiCalculator,
                mock(LoanRepositoryWrapper.class), modelRepository, mock(LoanDeferredChargeReadPlatformService.class));

        final LoanRepaymentScheduleInstallment currentInstallment = mock(LoanRepaymentScheduleInstallment.class);
        when(currentInstallment.getFromDate()).thenReturn(LocalDate.of(2024, 3, 1));
        when(currentInstallment.getDueDate()).thenReturn(LocalDate.of(2024, 4, 1));

        final LoanProductRelatedDetail scheduleDetail = mock(LoanProductRelatedDetail.class);
        when(scheduleDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.TEN);

        final Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(1L);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(scheduleDetail);
        when(loan.isInterestRecalculationEnabled()).thenReturn(true);
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, 0));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(currentInstallment));

        final ProgressiveLoanModel savedEntity = mock(ProgressiveLoanModel.class);
        when(savedEntity.getBusinessDate()).thenReturn(LocalDate.of(2024, 3, 1));
        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        doReturn(Optional.of(savedEntity)).when(modelRepository).findOneByLoanId(1L);
        doReturn(Optional.of(model)).when(modelRepository).extractModel(Optional.of(savedEntity));

        final Money outstandingInterest = mock(Money.class);
        when(outstandingInterest.getAmount()).thenReturn(new BigDecimal("5"));
        final OutstandingDetails outstandingDetails = mock(OutstandingDetails.class);
        when(outstandingDetails.getOutstandingInterest()).thenReturn(outstandingInterest);
        when(emiCalculator.getOutstandingAmountsTillDate(model, BUSINESS_DATE, true)).thenReturn(outstandingDetails);

        try (MockedStatic<MoneyHelper> moneyHelper = Mockito.mockStatic(MoneyHelper.class)) {
            moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
            moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);

            final BigDecimal result = provider.computeTotalUnpaidPayableNotDueInterestAmountOnActualPeriod(loan, List.of(), BUSINESS_DATE,
                    null, BigDecimal.ONE);

            assertEquals(new BigDecimal("4"), result);
        }

        verify(processor).recalculateInterestForDate(eq(BUSINESS_DATE), any(ProgressiveTransactionCtx.class), eq(false));
        verify(processor, never()).recalculateInterestForDate(eq(BUSINESS_DATE), any(ProgressiveTransactionCtx.class));
    }
}
