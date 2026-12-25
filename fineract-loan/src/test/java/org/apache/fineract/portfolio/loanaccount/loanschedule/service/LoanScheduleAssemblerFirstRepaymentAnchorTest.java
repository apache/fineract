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
package org.apache.fineract.portfolio.loanaccount.loanschedule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.DefaultScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.ScheduledDateGenerator;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.loanproduct.domain.RepaymentStartDateType;
import org.junit.jupiter.api.Test;

/**
 * A variable schedule is anchored at the first due date before any non-working-day move, so applying installment edits
 * does not re-seed every later due date from the moved day.
 */
class LoanScheduleAssemblerFirstRepaymentAnchorTest {

    private static final ScheduledDateGenerator DATES = new DefaultScheduledDateGenerator();

    @Test
    void aFirstDueDateMovedOffAWeekendIsAnchoredAtTheDateItWasMovedFrom() {
        // disbursed 20 Nov, monthly: the first due date 20 Dec (Sunday) was stored as Monday 21 Dec
        final Loan loan = loan("2026-11-20", "2026-12-21", PeriodFrequencyType.MONTHS, 1);

        assertThat(LoanScheduleAssembler.firstRepaymentAnchor(loan, null, DATES)).isEqualTo(LocalDate.parse("2026-12-20"));
    }

    @Test
    void aQuarterlyFirstDueDateOnAWorkingDayIsKept() {
        final Loan loan = loan("2026-11-22", "2027-02-22", PeriodFrequencyType.MONTHS, 3);

        assertThat(LoanScheduleAssembler.firstRepaymentAnchor(loan, null, DATES)).isEqualTo(LocalDate.parse("2027-02-22"));
    }

    @Test
    void aFirstDueDateFarFromTheNaturalOneIsKeptAsSet() {
        final Loan loan = loan("2026-11-20", "2027-01-15", PeriodFrequencyType.MONTHS, 1);

        assertThat(LoanScheduleAssembler.firstRepaymentAnchor(loan, null, DATES)).isEqualTo(LocalDate.parse("2027-01-15"));
    }

    @Test
    void aCalendarLoanKeepsItsStoredFirstDueDate() {
        final Loan loan = loan("2026-11-20", "2026-12-21", PeriodFrequencyType.MONTHS, 1);

        assertThat(LoanScheduleAssembler.firstRepaymentAnchor(loan, mock(Calendar.class), DATES)).isEqualTo(LocalDate.parse("2026-12-21"));
    }

    @Test
    void aSemiMonthlyLoanKeepsItsStoredFirstDueDate() {
        // semi-monthly due dates are fixed days of the month, and a period length cannot derive one
        final Loan loan = loan("2026-11-20", "2026-12-01", PeriodFrequencyType.SEMI_MONTHLY, 1);

        assertThat(LoanScheduleAssembler.firstRepaymentAnchor(loan, null, DATES)).isEqualTo(LocalDate.parse("2026-12-01"));
    }

    private static Loan loan(final String disbursement, final String firstDue, final PeriodFrequencyType frequency, final int every) {
        final Loan loan = mock(Loan.class);
        final LoanRepaymentScheduleInstallment first = mock(LoanRepaymentScheduleInstallment.class);
        when(first.getDueDate()).thenReturn(LocalDate.parse(firstDue));
        when(loan.fetchRepaymentScheduleInstallment(1)).thenReturn(first);
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(detail.getRepaymentPeriodFrequencyType()).thenReturn(frequency);
        when(detail.getRepayEvery()).thenReturn(every);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(detail);
        when(loan.getRepaymentStartDateType()).thenReturn(RepaymentStartDateType.DISBURSEMENT_DATE);
        when(loan.getExpectedDisbursedOnLocalDate()).thenReturn(LocalDate.parse(disbursement));
        return loan;
    }
}
