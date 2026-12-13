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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class LoanTransactionDateCalculatorTest {

    @Test
    void shouldReturnLatestUserTransactionDateAfterDisbursement() {
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);
        LoanTransaction earlier = userTransaction(LocalDate.of(2026, 1, 15), false);
        LoanTransaction latest = userTransaction(LocalDate.of(2026, 2, 10), false);

        assertEquals(LocalDate.of(2026, 2, 10),
                LoanTransactionDateCalculator.calculateLastUserTransactionDate(disbursementDate, List.of(earlier, latest)));
    }

    @Test
    void shouldExcludeNonUserTransactionsAndFallbackToDisbursementDate() {
        LocalDate disbursementDate = LocalDate.of(2026, 2, 1);

        LoanTransaction onDisbursement = userTransaction(disbursementDate, false);
        LoanTransaction reversed = mock(LoanTransaction.class);
        when(reversed.isReversed()).thenReturn(true);

        LoanTransaction accrual = mock(LoanTransaction.class);
        when(accrual.isAccrualRelated()).thenReturn(true);

        LoanTransaction incomePosting = mock(LoanTransaction.class);
        when(incomePosting.isIncomePosting()).thenReturn(true);

        LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.isDeferredCharge()).thenReturn(true);

        assertEquals(disbursementDate, LoanTransactionDateCalculator.calculateLastUserTransactionDate(disbursementDate,
                List.of(onDisbursement, reversed, accrual, incomePosting, deferredCharge)));
    }

    @Test
    void shouldExcludeAmortizationTransactionsWhenRequested() {
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);
        LoanTransaction repayment = userTransaction(LocalDate.of(2026, 2, 1), false);
        LoanTransaction amortization = userTransaction(LocalDate.of(2026, 3, 1), true);

        assertEquals(LocalDate.of(2026, 2, 1), LoanTransactionDateCalculator
                .calculateLastUserTransactionDateExcludingAmortization(disbursementDate, List.of(repayment, amortization)));
        assertEquals(disbursementDate, LoanTransactionDateCalculator.calculateLastUserTransactionDateExcludingAmortization(disbursementDate,
                List.of(amortization)));
    }

    @Test
    void shouldCheckIfTransactionIsOnOrAfterLastNonReversedRepayment() {
        LoanTransaction activeRepayment = mock(LoanTransaction.class);
        when(activeRepayment.isRepaymentLikeType()).thenReturn(true);
        when(activeRepayment.isNotReversed()).thenReturn(true);
        when(activeRepayment.getTransactionDate()).thenReturn(LocalDate.of(2026, 2, 15));

        LoanTransaction reversedLaterRepayment = mock(LoanTransaction.class);
        when(reversedLaterRepayment.isRepaymentLikeType()).thenReturn(true);
        when(reversedLaterRepayment.isNotReversed()).thenReturn(false);

        LoanTransaction nonRepaymentLater = mock(LoanTransaction.class);
        when(nonRepaymentLater.isRepaymentLikeType()).thenReturn(false);

        LoanTransaction beforeRepayment = mock(LoanTransaction.class);
        when(beforeRepayment.getTransactionDate()).thenReturn(LocalDate.of(2026, 2, 14));

        LoanTransaction onRepayment = mock(LoanTransaction.class);
        when(onRepayment.getTransactionDate()).thenReturn(LocalDate.of(2026, 2, 15));

        LoanTransaction afterRepayment = mock(LoanTransaction.class);
        when(afterRepayment.getTransactionDate()).thenReturn(LocalDate.of(2026, 2, 16));

        List<LoanTransaction> history = List.of(activeRepayment, reversedLaterRepayment, nonRepaymentLater);

        assertFalse(LoanTransactionDateCalculator.isAfterLastRepayment(beforeRepayment, history));
        assertTrue(LoanTransactionDateCalculator.isAfterLastRepayment(onRepayment, history));
        assertTrue(LoanTransactionDateCalculator.isAfterLastRepayment(afterRepayment, history));
    }

    private LoanTransaction userTransaction(LocalDate date, boolean amortizationRelated) {
        LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getTransactionDate()).thenReturn(date);
        when(transaction.isAmortizationRelated()).thenReturn(amortizationRelated);
        return transaction;
    }
}
