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
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.TimeZone;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.loanproduct.domain.LoanPreCloseInterestCalculationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanPrepaymentCutoffTest {

    private final DefaultScheduledDateGenerator dateGenerator = new DefaultScheduledDateGenerator();

    @Mock
    private LoanApplicationTerms terms;
    @Mock
    private CalendarInstance restCalendar;

    private TimeZone systemTimeZone;

    @BeforeEach
    void setUp() {
        // ical4j works in the JVM time zone and Fineract in the tenant's, so pin both to UTC like CI
        systemTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        TimeZone.setDefault(systemTimeZone);
    }

    @ParameterizedTest
    @CsvSource({ "DAILY,FREQ=DAILY;INTERVAL=1,2026-01-06,2026-01-06", //
            "WEEKLY,FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,2026-01-06,2026-01-12", //
            "WEEKLY,FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,2026-01-12,2026-01-12", //
            "MONTHLY,FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=15,2026-01-06,2026-01-15" })
    void restDatePolicyUsesApplicableCalendarDate(RecalculationFrequencyType frequency, String recurrence, LocalDate transactionDate,
            LocalDate expectedCutoff) {
        when(terms.getPreClosureInterestCalculationStrategy()).thenReturn(LoanPreCloseInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
        when(terms.getRecalculationFrequencyType()).thenReturn(frequency);
        when(terms.getRestCalendarInstance()).thenReturn(restCalendar);
        when(restCalendar.getCalendar()).thenReturn(Calendar.createRepeatingCalendar("Rest", LocalDate.of(2026, 1, 5), 1, recurrence));

        assertEquals(expectedCutoff, dateGenerator.getPrepaymentInterestCalculationDate(transactionDate, terms, null));
    }

    @Test
    void sameAsRepaymentRestDatePolicyUsesNextRepaymentDueDate() {
        // the repayment schedule itself is covered elsewhere; here we only check that the cutoff is the next due date
        // after the day before the transaction, so a payment on a due date is still cut off on that due date
        DefaultScheduledDateGenerator generator = spy(dateGenerator);
        LocalDate transactionDate = LocalDate.of(2026, 1, 6);
        LocalDate nextDueDate = LocalDate.of(2026, 1, 19);
        when(terms.getPreClosureInterestCalculationStrategy()).thenReturn(LoanPreCloseInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
        when(terms.getRecalculationFrequencyType()).thenReturn(RecalculationFrequencyType.SAME_AS_REPAYMENT_PERIOD);
        doReturn(nextDueDate).when(generator).generateNextScheduleDateStartingFromDisburseDateOrRescheduleDate(LocalDate.of(2026, 1, 5),
                terms, null);

        assertEquals(nextDueDate, generator.getPrepaymentInterestCalculationDate(transactionDate, terms, null));
    }

    @Test
    void preClosureDatePolicyUsesTransactionDate() {
        when(terms.getPreClosureInterestCalculationStrategy()).thenReturn(LoanPreCloseInterestCalculationStrategy.TILL_PRE_CLOSURE_DATE);
        LocalDate transactionDate = LocalDate.of(2026, 1, 6);

        assertEquals(transactionDate, dateGenerator.getPrepaymentInterestCalculationDate(transactionDate, terms, null));
    }
}
