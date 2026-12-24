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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.organisation.workingdays.api.WorkingDaysApiConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkingDaysUpdateRequestValidatorTest {

    private static final String VALID_RECURRENCE = "FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR";

    private final WorkingDaysUpdateRequestValidator validator = new WorkingDaysUpdateRequestValidator();

    @Test
    void validateForUpdatePassesWithAllOptionalFields() {
        final WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence(VALID_RECURRENCE).repaymentRescheduleType(2)
                .extendTermForDailyRepayments(true).extendTermForRepaymentsOnHolidays(false).build();

        assertThatCode(() -> validator.validateForUpdate(request)).doesNotThrowAnyException();
    }

    @Test
    void validateForUpdatePassesWithOnlyMandatoryRecurrence() {
        final WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence(VALID_RECURRENCE).build();

        assertThatCode(() -> validator.validateForUpdate(request)).doesNotThrowAnyException();
    }

    @Test
    void validateForUpdateFailsWhenRecurrenceIsNull() {
        final WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence(null).repaymentRescheduleType(2)
                .extendTermForDailyRepayments(false).extendTermForRepaymentsOnHolidays(true).build();

        final PlatformApiDataValidationException exception = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(request));

        assertThat(exception).isNotNull();
        assertThat(exception.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getParameterName()).isEqualTo(WorkingDaysApiConstants.recurrence);
            assertThat(error.getUserMessageGlobalisationCode()).isEqualTo("validation.msg.workingdays.recurrence.cannot.be.blank");
        });
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3, 4 })
    void validateForUpdatePassesForValidRepaymentRescheduleTypeRange(final int repaymentRescheduleType) {
        final WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence(VALID_RECURRENCE)
                .repaymentRescheduleType(repaymentRescheduleType).build();

        assertThatCode(() -> validator.validateForUpdate(request)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 5 })
    void validateForUpdateFailsForOutOfRangeRepaymentRescheduleType(final int repaymentRescheduleType) {
        final WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence(VALID_RECURRENCE)
                .repaymentRescheduleType(repaymentRescheduleType).build();

        final PlatformApiDataValidationException exception = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(request));

        assertThat(exception).isNotNull();
        assertThat(exception.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getParameterName()).isEqualTo(WorkingDaysApiConstants.repayment_rescheduling_enum);
            assertThat(error.getUserMessageGlobalisationCode())
                    .isEqualTo("validation.msg.workingdays.repaymentRescheduleType.is.not.within.expected.range");
        });
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 5 })
    void validateForUpdateAccumulatesMultipleValidationErrors(final int invalidRepaymentRescheduleType) {
        final WorkingDaysUpdateRequest request = WorkingDaysUpdateRequest.builder().recurrence(null)
                .repaymentRescheduleType(invalidRepaymentRescheduleType).build();

        final PlatformApiDataValidationException exception = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(request));

        assertThat(exception).isNotNull();
        assertThat(exception.getErrors())
                .extracting(ApiParameterError::getParameterName, ApiParameterError::getUserMessageGlobalisationCode)
                .containsExactly(tuple(WorkingDaysApiConstants.recurrence, "validation.msg.workingdays.recurrence.cannot.be.blank"),
                        tuple(WorkingDaysApiConstants.repayment_rescheduling_enum,
                                "validation.msg.workingdays.repaymentRescheduleType.is.not.within.expected.range"));
    }
}
