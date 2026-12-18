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
package org.apache.fineract.organisation.holiday.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HolidayDataValidatorTest {

    private static final String RESCHEDULED_TO = "\"repaymentsRescheduledTo\": \"28 December 2026\",";

    private final HolidayDataValidator validator = new HolidayDataValidator(new FromJsonHelper());

    @Test
    void createWithoutReschedulingTypeIsRefused() {
        assertRefused(RESCHEDULED_TO, "reschedulingType", "validation.msg.holiday.reschedulingType.cannot.be.blank");
    }

    @Test
    void createWithoutReschedulingTypeAndDateNamesOnlyTheReschedulingType() {
        assertRefused("", "reschedulingType", "validation.msg.holiday.reschedulingType.cannot.be.blank");
    }

    @Test
    void createWithNullReschedulingTypeIsRefused() {
        assertRefused("\"reschedulingType\": null," + RESCHEDULED_TO, "reschedulingType",
                "validation.msg.holiday.reschedulingType.cannot.be.blank");
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 0, 3 })
    void createWithUnknownReschedulingTypeIsRefused(final int reschedulingType) {
        assertRefused("\"reschedulingType\": " + reschedulingType + "," + RESCHEDULED_TO, "reschedulingType",
                "validation.msg.holiday.reschedulingType.is.not.one.of.expected.enumerations");
    }

    @Test
    void createReschedulingToNextRepaymentDateNeedsNoDate() {
        assertThatCode(() -> validator.validateForCreate(holiday("\"reschedulingType\": 1,"))).doesNotThrowAnyException();
    }

    @Test
    void createReschedulingToSpecificDatePassesWithTheDate() {
        assertThatCode(() -> validator.validateForCreate(holiday("\"reschedulingType\": 2," + RESCHEDULED_TO))).doesNotThrowAnyException();
    }

    @Test
    void createReschedulingToSpecificDateWithoutTheDateIsRefused() {
        assertRefused("\"reschedulingType\": 2,", "repaymentsRescheduledTo",
                "validation.msg.holiday.repaymentsRescheduledTo.cannot.be.blank");
    }

    @Test
    void updateStillNeedsNoReschedulingType() {
        assertThatCode(() -> validator.validateForUpdate("{\"name\": \"Year end\"}")).doesNotThrowAnyException();
    }

    private void assertRefused(final String fields, final String parameterName, final String code) {
        final PlatformApiDataValidationException refused = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(holiday(fields)));

        assertThat(refused).isNotNull();
        assertThat(refused.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getParameterName()).isEqualTo(parameterName);
            assertThat(error).extracting(ApiParameterError::getUserMessageGlobalisationCode).isEqualTo(code);
        });
    }

    private static String holiday(final String fields) {
        return """
                {"name": "Christmas", "locale": "en", "dateFormat": "dd MMMM yyyy", "fromDate": "25 December 2026",
                 "toDate": "25 December 2026", %s "offices": [{"officeId": 1}]}
                """.formatted(fields);
    }
}
