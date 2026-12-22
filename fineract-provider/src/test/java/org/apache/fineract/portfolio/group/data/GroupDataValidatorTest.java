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
package org.apache.fineract.portfolio.group.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.office.domain.Office;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GroupDataValidatorTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 1);

    private final GroupDataValidator validator = new GroupDataValidator();
    private final Office office = Office.headOffice("Head Office", LocalDate.of(2025, 12, 20), ExternalId.empty());

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void validateActivationDatesAcceptsValidDates() {
        assertDoesNotThrow(() -> validator.validateActivationDates(BUSINESS_DATE, BUSINESS_DATE.minusDays(1), office));
    }

    @ParameterizedTest(name = "{3}")
    @CsvSource({ ", 2026-01-02, submittedOnDate, error.msg.group.submittedOnDate.in.the.future",
            "2025-12-29, 2025-12-30, submittedOnDate, error.msg.group.submittedOnDate.after.activation.date",
            "2026-01-02, 2026-01-01, activationDate, error.msg.group.activationDate.in.the.future",
            "2025-12-19, 2025-12-18, activationDate, error.msg.group.activationDate.cannot.be.before.office.activation.date" })
    void validateActivationDatesRejectsInvalidDates(LocalDate activationDate, LocalDate submittedOnDate, String expectedParameter,
            String expectedCode) {
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateActivationDates(activationDate, submittedOnDate, office));

        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().getFirst();
        assertEquals(expectedParameter, error.getParameterName());
        assertEquals(expectedCode, error.getUserMessageGlobalisationCode());
    }
}
