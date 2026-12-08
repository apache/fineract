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
package org.apache.fineract.portfolio.calendar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.calendar.exception.CalendarDateException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A new meeting start date is "in the past" relative to the business date, which is what the meetings written against
 * the calendar are judged against and what {@code DateUtils.isDateInTheFuture} means by the future. See FINERACT-3391.
 */
class CalendarStartDateValidationTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 2, 2);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    /**
     * The business date normally trails the system date. A start date on or after it is not in the past, however far
     * behind the system clock the business date has been set.
     */
    @Test
    void aStartDateOnTheBusinessDateIsNotInThePast() {
        final Calendar calendar = calendarStartingOn(BUSINESS_DATE.minusMonths(1));

        assertThatNoException().isThrownBy(() -> calendar.updateStartDateAndDerivedFeilds(BUSINESS_DATE));
        assertThat(calendar.getStartDateLocalDate()).isEqualTo(BUSINESS_DATE);
    }

    @Test
    void aStartDateAfterTheBusinessDateIsAccepted() {
        final Calendar calendar = calendarStartingOn(BUSINESS_DATE.minusMonths(1));

        assertThatNoException().isThrownBy(() -> calendar.updateStartDateAndDerivedFeilds(BUSINESS_DATE.plusDays(7)));
        assertThat(calendar.getStartDateLocalDate()).isEqualTo(BUSINESS_DATE.plusDays(7));
    }

    @Test
    void aStartDateBeforeTheBusinessDateIsRefused() {
        final Calendar calendar = calendarStartingOn(BUSINESS_DATE.minusMonths(1));

        assertThatThrownBy(() -> calendar.updateStartDateAndDerivedFeilds(BUSINESS_DATE.minusDays(1)))
                .isInstanceOf(CalendarDateException.class);
    }

    private Calendar calendarStartingOn(final LocalDate startDate) {
        return Calendar.createRepeatingCalendar("weekly meeting", startDate, CalendarType.COLLECTION.getValue(),
                "FREQ=WEEKLY;INTERVAL=1;BYDAY=MO");
    }
}
