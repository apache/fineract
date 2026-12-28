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
package org.apache.fineract.portfolio.interestratechart.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InterestRateChartFieldsTest {

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 6, 1))));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void openEndedChartStartingAfterCurrentChartDoesNotOverlap() {
        InterestRateChartFields current = chart(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        InterestRateChartFields next = chart(LocalDate.of(2027, 1, 1), null);

        assertFalse(current.isOverlapping(next));
        assertFalse(next.isOverlapping(current));
    }

    @Test
    void openEndedChartsStartingInTheFutureOverlap() {
        InterestRateChartFields existing = chart(LocalDate.of(2027, 1, 1), null);
        InterestRateChartFields added = chart(LocalDate.of(2026, 12, 1), null);

        assertTrue(existing.isOverlapping(added));
        assertTrue(added.isOverlapping(existing));
    }

    @Test
    void closedChartsSharingDatesOverlap() {
        InterestRateChartFields first = chart(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        InterestRateChartFields second = chart(LocalDate.of(2026, 6, 1), LocalDate.of(2027, 6, 30));

        assertTrue(first.isOverlapping(second));
    }

    private static InterestRateChartFields chart(LocalDate fromDate, LocalDate endDate) {
        return InterestRateChartFields.createNew("chart", "chart", fromDate, endDate, false);
    }
}
