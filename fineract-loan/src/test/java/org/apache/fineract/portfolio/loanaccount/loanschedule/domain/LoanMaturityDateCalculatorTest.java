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
package org.apache.fineract.portfolio.loanaccount.loanschedule.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.junit.jupiter.api.Test;

class LoanMaturityDateCalculatorTest {

    @Test
    void shouldReturnLastRegularInstallmentDueDate() {
        LoanRepaymentScheduleInstallment first = installment(LocalDate.of(2026, 2, 1), false, false, false);
        LoanRepaymentScheduleInstallment second = installment(LocalDate.of(2026, 3, 1), false, false, false);

        assertEquals(LocalDate.of(2026, 3, 1), LoanMaturityDateCalculator.calculateExpectedMaturityDate(List.of(first, second)));
    }

    @Test
    void shouldIgnoreDownPaymentAndAdditionalInstallments() {
        LoanRepaymentScheduleInstallment downPayment = installment(LocalDate.of(2026, 1, 1), true, false, false);
        LoanRepaymentScheduleInstallment regular = installment(LocalDate.of(2026, 3, 1), false, false, false);
        LoanRepaymentScheduleInstallment additional = installment(LocalDate.of(2026, 4, 1), false, true, false);

        assertEquals(LocalDate.of(2026, 3, 1),
                LoanMaturityDateCalculator.calculateExpectedMaturityDate(List.of(downPayment, regular, additional)));
    }

    @Test
    void shouldSkipTrailingRecalculatedInterestComponentInstallments() {
        LoanRepaymentScheduleInstallment first = installment(LocalDate.of(2026, 2, 1), false, false, false);
        LoanRepaymentScheduleInstallment second = installment(LocalDate.of(2026, 3, 1), false, false, false);
        LoanRepaymentScheduleInstallment recalculated = installment(LocalDate.of(2026, 4, 1), false, false, true);

        assertEquals(LocalDate.of(2026, 3, 1),
                LoanMaturityDateCalculator.calculateExpectedMaturityDate(List.of(first, second, recalculated)));
    }

    @Test
    void shouldFallbackToLastInstallmentWhenAllInstallmentsAreRecalculatedInterestComponents() {
        LoanRepaymentScheduleInstallment first = installment(LocalDate.of(2026, 2, 1), false, false, true);
        LoanRepaymentScheduleInstallment second = installment(LocalDate.of(2026, 3, 1), false, false, true);

        assertEquals(LocalDate.of(2026, 3, 1), LoanMaturityDateCalculator.calculateExpectedMaturityDate(List.of(first, second)));
    }

    @Test
    void shouldUpdateLoanScheduleDependentDerivedFieldsOnLoan() {
        Loan loan = new TestLoan();
        LoanRepaymentScheduleInstallment first = installment(LocalDate.of(2026, 2, 1), false, false, false);
        LoanRepaymentScheduleInstallment second = installment(LocalDate.of(2026, 3, 1), false, false, false);
        LoanRepaymentScheduleInstallment recalculated = installment(LocalDate.of(2026, 4, 1), false, false, true);
        loan.addLoanRepaymentScheduleInstallment(first);
        loan.addLoanRepaymentScheduleInstallment(second);
        loan.addLoanRepaymentScheduleInstallment(recalculated);

        loan.updateLoanScheduleDependentDerivedFields();

        assertEquals(LocalDate.of(2026, 3, 1), loan.getExpectedMaturityDate());
        assertEquals(LocalDate.of(2026, 3, 1), loan.getActualMaturityDate());
    }

    private LoanRepaymentScheduleInstallment installment(LocalDate dueDate, boolean downPayment, boolean additional,
            boolean recalculatedInterest) {
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(dueDate);
        when(installment.isDownPayment()).thenReturn(downPayment);
        when(installment.isAdditional()).thenReturn(additional);
        when(installment.isRecalculatedInterestComponent()).thenReturn(recalculatedInterest);
        return installment;
    }

    private static final class TestLoan extends Loan {

        private TestLoan() {
            super();
        }
    }
}
