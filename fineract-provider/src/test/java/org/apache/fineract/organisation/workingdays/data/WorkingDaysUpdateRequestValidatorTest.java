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
package org.apache.fineract.organisation.workingdays.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkingDaysUpdateRequestValidatorTest {

    private final WorkingDaysUpdateRequestValidator validator = new WorkingDaysUpdateRequestValidator();

    @Test
    void validateForUpdateAcceptsAllValidFields() {
        WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR")
                .repaymentRescheduleType(2).extendTermForDailyRepayments(true).extendTermForRepaymentsOnHolidays(false).build();

        assertDoesNotThrow(() -> validator.validateForUpdate(request));
    }

    @Test
    void validateForUpdateAcceptsOnlyMandatoryRecurrence() {
        WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR")
                .build();

        assertDoesNotThrow(() -> validator.validateForUpdate(request));
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3, 4 })
    void validateForUpdateAcceptsValidRepaymentRescheduleTypeRange(int rescheduleType) {
        WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR")
                .repaymentRescheduleType(rescheduleType).build();

        assertDoesNotThrow(() -> validator.validateForUpdate(request));
    }

    @Test
    void validateForUpdateRejectsNullRecurrence() {
        WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().build();

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(request));

        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().getFirst();
        assertEquals("recurrence", error.getParameterName());
        assertEquals("validation.msg.workingdays.recurrence.cannot.be.blank", error.getUserMessageGlobalisationCode());
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1, 5 })
    void validateForUpdateRejectsOutOfRangeRepaymentRescheduleType(int invalidRescheduleType) {
        WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR")
                .repaymentRescheduleType(invalidRescheduleType).build();

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(request));

        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().getFirst();
        assertEquals("repaymentRescheduleType", error.getParameterName());
        assertEquals("validation.msg.workingdays.repaymentRescheduleType.is.not.within.expected.range",
                error.getUserMessageGlobalisationCode());
    }

    @Test
    void validateForUpdateAccumulatesMultipleValidationErrors() {
        WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().repaymentRescheduleType(99).build();

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(request));

        List<ApiParameterError> errors = exception.getErrors();
        assertEquals(2, errors.size());
        assertEquals("recurrence", errors.get(0).getParameterName());
        assertEquals("repaymentRescheduleType", errors.get(1).getParameterName());
    }
}
