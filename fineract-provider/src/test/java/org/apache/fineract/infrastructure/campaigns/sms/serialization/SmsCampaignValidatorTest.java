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
package org.apache.fineract.infrastructure.campaigns.sms.serialization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.campaigns.sms.constants.SmsCampaignTriggerType;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for SMS campaign request and transition date validation.
 */
class SmsCampaignValidatorTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 15);
    private static final LocalDate FUTURE_ACTIVATION_DATE = BUSINESS_DATE.plusDays(1);
    private static final LocalDate FUTURE_SUBMITTED_ON_DATE = BUSINESS_DATE.plusDays(2);

    private SmsCampaignValidator validator;

    @BeforeEach
    void setUp() {
        validator = new SmsCampaignValidator(new FromJsonHelper());
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void activationReportsDateErrorCodesInOriginalOrder() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateActivationDates(FUTURE_SUBMITTED_ON_DATE, FUTURE_ACTIVATION_DATE));

        assertEquals(List.of("error.msg.campaign.submittedOnDate.in.the.future", "error.msg.campaign.submittedOnDate.after.activation.date",
                "error.msg.campaign.activationDate.in.the.future"), errorCodes(exception));
    }

    @Test
    void reactivationReportsDateErrorCodesInOriginalOrder() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateReactivationDates(FUTURE_SUBMITTED_ON_DATE, FUTURE_ACTIVATION_DATE));

        assertEquals(List.of("error.msg.campaign.activationDate.in.the.future", "error.msg.campaign.submittedOnDate.after.activation.date",
                "error.msg.campaign.submittedOnDate.in.the.future"), errorCodes(exception));
    }

    @Test
    void closureReportsFutureDateErrorCode() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClosureDate(BUSINESS_DATE.plusDays(1)));

        assertEquals(List.of("error.msg.campaign.closureDate.in.the.future"), errorCodes(exception));
    }

    private static List<String> errorCodes(final PlatformApiDataValidationException exception) {
        return exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList();
    }

    @Test
    void validateCreateWithoutTriggerTypeReportsValidationErrorInsteadOfNpe() {
        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateCreate("{}"));

        assertTrue(ex.getErrors().stream().anyMatch(e -> SmsCampaignValidator.triggerType.equals(e.getParameterName())),
                "Expected validation error for parameter 'triggerType'");
    }

    @Test
    void validateForUpdateWithoutTriggerTypeReportsValidationErrorInsteadOfNpe() {
        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate("{}"));

        assertTrue(ex.getErrors().stream().anyMatch(e -> SmsCampaignValidator.triggerType.equals(e.getParameterName())),
                "Expected validation error for parameter 'triggerType'");
    }

    @Test
    void validateCreateWithScheduleTriggerTypeStillRequiresRecurrenceDetails() {
        String json = """
                {
                  "campaignName": "Repayment reminders",
                  "campaignType": 1,
                  "triggerType": TRIGGER_TYPE,
                  "runReportId": 1,
                  "message": "Your repayment is due",
                  "locale": "en"
                }
                """.replace("TRIGGER_TYPE", String.valueOf(SmsCampaignTriggerType.SCHEDULE.getValue()));

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateCreate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> SmsCampaignValidator.recurrenceStartDate.equals(e.getParameterName())),
                "Expected validation error for parameter 'recurrenceStartDate'");
    }
}
