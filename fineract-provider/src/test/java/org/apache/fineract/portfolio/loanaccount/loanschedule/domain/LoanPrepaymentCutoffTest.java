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
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import org.apache.fineract.junit.context.WithTenantContext;
import org.apache.fineract.junit.context.WithTenantContextExtension;
import org.apache.fineract.junit.timezone.WithSystemTimeZone;
import org.apache.fineract.junit.timezone.WithSystemTimeZoneExtension;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.loanproduct.domain.LoanPreCloseInterestCalculationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith({ MockitoExtension.class, WithTenantContextExtension.class, WithSystemTimeZoneExtension.class })
class LoanPrepaymentCutoffTest {

    private final DefaultScheduledDateGenerator dateGenerator = new DefaultScheduledDateGenerator();

    @Mock
    private LoanApplicationTerms terms;
    @Mock
    private CalendarInstance restCalendar;

    @WithTenantContext(tenantTimeZoneId = "UTC")
    @WithSystemTimeZone("UTC")
    @ParameterizedTest
    @CsvSource({
        "DAILY,FREQ=DAILY;INTERVAL=1,2026-01-06,2026-01-06",
        "WEEKLY,FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,2026-01-06,2026-01-12",
        "WEEKLY,FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,2026-01-12,2026-01-12",
        "MONTHLY,FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=15,2026-01-06,2026-01-15"
    })
    void restDatePolicyUsesApplicableCalendarDate(RecalculationFrequencyType frequency, String recurrence,
            LocalDate transactionDate, LocalDate expectedCutoff) {
        when(terms.getPreClosureInterestCalculationStrategy())
                .thenReturn(LoanPreCloseInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
        when(terms.getRecalculationFrequencyType()).thenReturn(frequency);
        when(terms.getRestCalendarInstance()).thenReturn(restCalendar);
        when(restCalendar.getCalendar()).thenReturn(Calendar.createRepeatingCalendar("Rest", LocalDate.of(2026, 1, 5), 1, recurrence));

        assertEquals(expectedCutoff, dateGenerator.getPrepaymentInterestCalculationDate(transactionDate, terms, null));
    }

    @WithTenantContext(tenantTimeZoneId = "UTC")
    @WithSystemTimeZone("UTC")
    @Test
    void preClosureDatePolicyUsesTransactionDate() {
        when(terms.getPreClosureInterestCalculationStrategy())
                .thenReturn(LoanPreCloseInterestCalculationStrategy.TILL_PRE_CLOSURE_DATE);
        LocalDate transactionDate = LocalDate.of(2026, 1, 6);

        assertEquals(transactionDate, dateGenerator.getPrepaymentInterestCalculationDate(transactionDate, terms, null));
    }
}
