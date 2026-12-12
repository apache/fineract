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
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class LoanBalanceCalculatorTest {

    private final MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 1);
    private MockedStatic<MoneyHelper> moneyHelperMock;

    @BeforeEach
    void setUp() {
        moneyHelperMock = Mockito.mockStatic(MoneyHelper.class);
        moneyHelperMock.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelperMock.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterEach
    void tearDown() {
        moneyHelperMock.close();
    }

    @Test
    void shouldSumOnlyChargesDueAtDisbursement() {
        LoanCharge dueAtDisbursement1 = mock(LoanCharge.class);
        when(dueAtDisbursement1.isDueAtDisbursement()).thenReturn(true);
        when(dueAtDisbursement1.amount()).thenReturn(BigDecimal.valueOf(25));

        LoanCharge dueAtDisbursement2 = mock(LoanCharge.class);
        when(dueAtDisbursement2.isDueAtDisbursement()).thenReturn(true);
        when(dueAtDisbursement2.amount()).thenReturn(BigDecimal.valueOf(15));

        LoanCharge installmentCharge = mock(LoanCharge.class);
        when(installmentCharge.isDueAtDisbursement()).thenReturn(false);

        BigDecimal result = LoanBalanceCalculator
                .calculateChargesDueAtDisbursement(List.of(dueAtDisbursement1, installmentCharge, dueAtDisbursement2));

        assertEquals(BigDecimal.valueOf(40), result);
    }

    @Test
    void shouldDelegateTotalInterestChargedToLoanSummary() {
        LoanSummary summary = mock(LoanSummary.class);
        List<LoanRepaymentScheduleInstallment> installments = List.of(mock(LoanRepaymentScheduleInstallment.class));
        Money expectedInterest = Money.of(currency, BigDecimal.valueOf(123.45));
        when(summary.calculateTotalInterestCharged(installments, currency)).thenReturn(expectedInterest);

        BigDecimal result = LoanBalanceCalculator.calculateTotalInterestCharged(summary, installments, currency);

        assertEquals(0, BigDecimal.valueOf(123.45).compareTo(result));
        verify(summary).calculateTotalInterestCharged(installments, currency);
    }

    @Test
    void shouldExcludeReversedAndNonRepaymentTransactionsFromTotalPaidInRepayments() {
        Money repaymentAmount = Money.of(currency, BigDecimal.valueOf(100));
        LoanTransaction validRepayment = mock(LoanTransaction.class);
        when(validRepayment.isRepaymentLikeType()).thenReturn(true);
        when(validRepayment.isReversed()).thenReturn(false);
        when(validRepayment.getAmount(currency)).thenReturn(repaymentAmount);

        LoanTransaction reversedRepayment = mock(LoanTransaction.class);
        when(reversedRepayment.isRepaymentLikeType()).thenReturn(true);
        when(reversedRepayment.isReversed()).thenReturn(true);

        LoanTransaction disbursement = mock(LoanTransaction.class);
        when(disbursement.isRepaymentLikeType()).thenReturn(false);

        Money result = LoanBalanceCalculator.calculateTotalPaidInRepayments(List.of(validRepayment, reversedRepayment, disbursement),
                currency);

        assertEquals(0, BigDecimal.valueOf(100).compareTo(result.getAmount()));
    }

    @Test
    void shouldIncludePrincipalInstallmentsDueOnOrBeforeSuppliedDateAndExcludeAfter() {
        LocalDate targetDate = LocalDate.of(2026, 3, 1);
        Money beforeAmount = Money.of(currency, BigDecimal.valueOf(200));
        Money onDateAmount = Money.of(currency, BigDecimal.valueOf(300));

        LoanRepaymentScheduleInstallment beforeDate = mock(LoanRepaymentScheduleInstallment.class);
        when(beforeDate.getDueDate()).thenReturn(LocalDate.of(2026, 2, 1));
        when(beforeDate.getPrincipalOutstanding(currency)).thenReturn(beforeAmount);

        LoanRepaymentScheduleInstallment onDate = mock(LoanRepaymentScheduleInstallment.class);
        when(onDate.getDueDate()).thenReturn(targetDate);
        when(onDate.getPrincipalOutstanding(currency)).thenReturn(onDateAmount);

        LoanRepaymentScheduleInstallment afterDate = mock(LoanRepaymentScheduleInstallment.class);
        when(afterDate.getDueDate()).thenReturn(LocalDate.of(2026, 4, 1));

        Money result = LoanBalanceCalculator.calculateTotalPrincipalOutstandingUntil(List.of(beforeDate, onDate, afterDate), currency,
                targetDate);

        assertEquals(0, BigDecimal.valueOf(500).compareTo(result.getAmount()));
    }

    @Test
    void shouldSumInterestOutstandingAcrossAllInstallments() {
        Money firstInterest = Money.of(currency, BigDecimal.valueOf(12.50));
        Money secondInterest = Money.of(currency, BigDecimal.valueOf(7.50));

        LoanRepaymentScheduleInstallment first = mock(LoanRepaymentScheduleInstallment.class);
        when(first.getInterestOutstanding(currency)).thenReturn(firstInterest);

        LoanRepaymentScheduleInstallment second = mock(LoanRepaymentScheduleInstallment.class);
        when(second.getInterestOutstanding(currency)).thenReturn(secondInterest);

        Money result = LoanBalanceCalculator.calculateTotalInterestOutstanding(List.of(first, second), currency);

        assertEquals(0, BigDecimal.valueOf(20.00).compareTo(result.getAmount()));
    }
}
