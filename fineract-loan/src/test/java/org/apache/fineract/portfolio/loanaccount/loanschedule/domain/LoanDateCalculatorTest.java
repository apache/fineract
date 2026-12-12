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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.junit.jupiter.api.Test;

class LoanDateCalculatorTest {

    @Test
    void shouldReturnLatestEligibleRepaymentDate() {
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);
        LoanRepaymentScheduleInstallment first = installment(LocalDate.of(2026, 2, 1), false);
        LoanRepaymentScheduleInstallment second = installment(LocalDate.of(2026, 3, 1), false);

        assertEquals(LocalDate.of(2026, 3, 1),
                LoanDateCalculator.calculateLastRepaymentPeriodDueDate(disbursementDate, List.of(first, second), false));
    }

    @Test
    void shouldExcludeRecalculatedInterestInstallmentsWhenFlagIsFalse() {
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);
        LoanRepaymentScheduleInstallment regular = installment(LocalDate.of(2026, 2, 1), false);
        LoanRepaymentScheduleInstallment recalculated = installment(LocalDate.of(2026, 4, 1), true);

        assertEquals(LocalDate.of(2026, 2, 1),
                LoanDateCalculator.calculateLastRepaymentPeriodDueDate(disbursementDate, List.of(regular, recalculated), false));
    }

    @Test
    void shouldIncludeRecalculatedInterestInstallmentsWhenFlagIsTrue() {
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);
        LoanRepaymentScheduleInstallment regular = installment(LocalDate.of(2026, 2, 1), false);
        LoanRepaymentScheduleInstallment recalculated = installment(LocalDate.of(2026, 4, 1), true);

        assertEquals(LocalDate.of(2026, 4, 1),
                LoanDateCalculator.calculateLastRepaymentPeriodDueDate(disbursementDate, List.of(regular, recalculated), true));
    }

    @Test
    void shouldReturnDisbursementDateWhenNoEligibleInstallmentsExist() {
        LocalDate disbursementDate = LocalDate.of(2026, 3, 1);
        LoanRepaymentScheduleInstallment earlier = installment(LocalDate.of(2026, 2, 1), false);
        LoanRepaymentScheduleInstallment recalculated = installment(LocalDate.of(2026, 4, 1), true);

        assertEquals(disbursementDate,
                LoanDateCalculator.calculateLastRepaymentPeriodDueDate(disbursementDate, List.of(earlier, recalculated), false));
    }

    @Test
    void shouldUseInterestRecalculatedOnWhenPresent() {
        LocalDate interestRecalculatedOn = LocalDate.of(2026, 2, 15);
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);

        assertEquals(interestRecalculatedOn,
                LoanDateCalculator.calculateInterestRecalculateFromDate(interestRecalculatedOn, disbursementDate));
    }

    @Test
    void shouldFallbackToDisbursementDateWhenInterestRecalculatedOnIsNull() {
        LocalDate disbursementDate = LocalDate.of(2026, 1, 1);

        assertEquals(disbursementDate, LoanDateCalculator.calculateInterestRecalculateFromDate(null, disbursementDate));
    }

    @Test
    void shouldReturnFalseWhenMaturityDateIsNull() {
        assertFalse(LoanDateCalculator.isMatured(null, LocalDate.of(2026, 3, 1)));
    }

    @Test
    void shouldReturnTrueOnOrAfterMaturityDateAndFalseBeforeIt() {
        LocalDate maturityDate = LocalDate.of(2026, 3, 1);

        assertFalse(LoanDateCalculator.isMatured(maturityDate, LocalDate.of(2026, 2, 28)));
        assertTrue(LoanDateCalculator.isMatured(maturityDate, LocalDate.of(2026, 3, 1)));
        assertTrue(LoanDateCalculator.isMatured(maturityDate, LocalDate.of(2026, 3, 2)));
    }

    private LoanRepaymentScheduleInstallment installment(LocalDate dueDate, boolean recalculatedInterest) {
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(dueDate);
        when(installment.isRecalculatedInterestComponent()).thenReturn(recalculatedInterest);
        return installment;
    }
}
