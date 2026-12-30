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
package org.apache.fineract.portfolio.client.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.validator.PhoneNumberValidationService;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.contract.ClientDatatableChecksReadService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClientDataValidatorTest {

    @Mock
    private ConfigurationReadPlatformService configurationReadPlatformService;

    @Mock
    private ClientDatatableChecksReadService clientDatatableChecksReadService;

    @Mock
    private PhoneNumberValidationService phoneNumberValidationService;

    private ClientDataValidator validator;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 12))));
        FromJsonHelper fromApiJsonHelper = new FromJsonHelper();
        when(configurationReadPlatformService.retrieveGlobalConfiguration(anyString()))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(false));
        when(phoneNumberValidationService.getRegex()).thenReturn("^\\+?[0-9]{7,15}$");
        validator = new ClientDataValidator(fromApiJsonHelper, configurationReadPlatformService, clientDatatableChecksReadService,
                phoneNumberValidationService);
    }

    @AfterEach
    void clearBusinessDate() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void validateClientReportsNameErrorBeforeDateError() {
        LocalDate submittedOnDate = LocalDate.of(2026, 1, 10);
        LocalDate activationDate = LocalDate.of(2026, 1, 9);
        Office office = mock(Office.class);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClient(null, null, null, "Doe", submittedOnDate, activationDate, null, office));

        assertEquals(2, exception.getErrors().size());
        assertEquals("validation.msg.client.firstname.cannot.be.blank", exception.getErrors().get(0).getUserMessageGlobalisationCode());
        assertEquals("error.msg.clients.submittedOnDate.after.activation.date",
                exception.getErrors().get(1).getUserMessageGlobalisationCode());
    }

    @Test
    void validateClientRejectsNamePartsWhenFullNameIsProvided() {
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClient("John Q Doe", "John", "Q", "Doe", null, null, null, mock(Office.class)));

        assertEquals(List.of("firstname", "middlename", "lastname"),
                exception.getErrors().stream().map(ApiParameterError::getParameterName).toList());
        assertEquals(
                List.of("validation.msg.client.firstname.cannot.also.be.provided.when.fullname.is.populated",
                        "validation.msg.client.middlename.cannot.also.be.provided.when.fullname.is.populated",
                        "validation.msg.client.lastname.cannot.also.be.provided.when.fullname.is.populated"),
                exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }

    @Test
    void validateClientRequiresFirstAndLastNamesWithoutFullName() {
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClient(null, null, null, null, null, null, null, mock(Office.class)));

        assertEquals(List.of("firstname", "lastname"), exception.getErrors().stream().map(ApiParameterError::getParameterName).toList());
        assertEquals(List.of("validation.msg.client.firstname.cannot.be.blank", "validation.msg.client.lastname.cannot.be.blank"),
                exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }

    @Test
    void validateClientRejectsOverlongNameParts() {
        String overlongName = "x".repeat(51);
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClient(null, overlongName, overlongName, overlongName, null, null, null, mock(Office.class)));

        assertEquals(List.of("firstname", "middlename", "lastname"),
                exception.getErrors().stream().map(ApiParameterError::getParameterName).toList());
        assertEquals(
                List.of("validation.msg.client.firstname.exceeds.max.length", "validation.msg.client.middlename.exceeds.max.length",
                        "validation.msg.client.lastname.exceeds.max.length"),
                exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }

    @Test
    void validateUpdateRejectsFutureSubmissionDate() {
        Office office = mock(Office.class);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateUpdate(LocalDate.of(2026, 1, 13), null, null, office));

        assertSingleError(exception, "submittedOnDate", "error.msg.clients.submittedOnDate.in.the.future");
    }

    @Test
    void validateUpdateRejectsSubmissionAfterActivation() {
        Office office = mock(Office.class);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateUpdate(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 9), null, office));

        assertSingleError(exception, "submittedOnDate", "error.msg.clients.submittedOnDate.after.activation.date");
    }

    @Test
    void validateUpdateRejectsReopeningAfterActivation() {
        Office office = mock(Office.class);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateUpdate(LocalDate.of(2026, 1, 8), LocalDate.of(2026, 1, 9), LocalDate.of(2026, 1, 10), office));

        // Preserve the current API error code for this rule.
        assertSingleError(exception, "reopenedDate", "error.msg.clients.submittedOnDate.after.reopened.date");
    }

    @Test
    void validateUpdateRejectsFutureActivationDate() {
        Office office = mock(Office.class);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateUpdate(LocalDate.of(2026, 1, 8), LocalDate.of(2026, 1, 13), null, office));

        assertSingleError(exception, "activationDate", "error.msg.clients.activationDate.in.the.future");
    }

    @Test
    void validateUpdateRejectsActivationBeforeOfficeOpening() {
        Office office = mock(Office.class);
        LocalDate activationDate = LocalDate.of(2026, 1, 9);
        when(office.isOpeningDateAfter(activationDate)).thenReturn(true);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateUpdate(LocalDate.of(2026, 1, 8), activationDate, null, office));

        assertSingleError(exception, "activationDate", "error.msg.clients.activationDate.cannot.be.before.office.activation.date");
    }

    private static void assertSingleError(PlatformApiDataValidationException exception, String parameter, String code) {
        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().get(0);
        assertEquals(parameter, error.getParameterName());
        assertEquals(code, error.getUserMessageGlobalisationCode());
    }

    private static String validMinimalCreateJson(String dateFormat) {
        return """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "%s"
                }
                """.formatted(dateFormat);
    }

    @Test
    void validateClientNonPersonReportsBothErrorsInOrder() {
        final LocalDate incorporationDate = LocalDate.of(2020, 1, 2);
        final LocalDate validityDate = LocalDate.of(2020, 1, 1);

        final var exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClientNonPerson(incorporationDate, validityDate, null));

        assertEquals(List.of(ClientApiConstants.incorpValidityTillParamName, ClientApiConstants.constitutionIdParamName),
                exception.getErrors().stream().map(ApiParameterError::getParameterName).toList());
    }

    @Test
    void validateClientNonPersonAllowsEqualOrOmittedDates() {
        final LocalDate date = LocalDate.of(2020, 1, 1);

        assertDoesNotThrow(() -> validator.validateClientNonPerson(date, date, 1L));
        assertDoesNotThrow(() -> validator.validateClientNonPerson(date, null, 1L));
        assertDoesNotThrow(() -> validator.validateClientNonPerson(null, date, 1L));
    }

    @Test
    void validateForCreate_withInvalidDateFormat_throwsPlatformApiDataValidationException() {
        String json = validMinimalCreateJson("02 February 2026");

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        boolean hasDateFormatError = ex.getErrors().stream()
                .anyMatch(e -> ClientApiConstants.dateFormatParamName.equals(e.getParameterName()));
        assertTrue(hasDateFormatError, "Expected validation error for parameter 'dateFormat'");
        assertTrue(
                ex.getErrors().stream().filter(e -> ClientApiConstants.dateFormatParamName.equals(e.getParameterName()))
                        .anyMatch(e -> e.getDefaultUserMessage().contains("Invalid dateFormat")
                                || "validation.msg.invalid.dateFormat.format".equals(e.getDeveloperMessage())),
                "Expected dateFormat error to mention invalid dateFormat or use validation.msg.invalid.dateFormat.format");
    }

    @Test
    void validateForCreate_withValidDateFormat_doesNotThrow() {
        String json = validMinimalCreateJson("dd MMMM yyyy");

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForCreate_withAnotherInvalidDateFormat_throwsPlatformApiDataValidationException() {
        String json = validMinimalCreateJson("dd bbb yyyy");

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.dateFormatParamName.equals(e.getParameterName())));
    }

    private static String validMinimalUpdateJson(String dateFormat) {
        return """
                {
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "locale": "en",
                  "dateFormat": "%s"
                }
                """.formatted(dateFormat);
    }

    @Test
    void validateForUpdate_withInvalidDateFormat_throwsPlatformApiDataValidationException() {
        String json = validMinimalUpdateJson("02 February 2026");

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.dateFormatParamName.equals(e.getParameterName())));
    }

    @Test
    void validateForUpdate_withValidDateFormat_doesNotThrow() {
        String json = validMinimalUpdateJson("yyyy-MM-dd");

        assertDoesNotThrow(() -> validator.validateForUpdate(json));
    }

    @Test
    void validateForUpdate_withOnlyIsStaff_doesNotThrow() {
        String json = """
                {
                  "isStaff": true
                }
                """;

        assertDoesNotThrow(() -> validator.validateForUpdate(json));
    }

    @Test
    void validateForUpdate_withNullIsStaff_reportsIsStaffError() {
        String json = """
                {
                  "isStaff": null
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> "isStaff".equals(e.getParameterName())));
    }

    @Test
    void validateForCreate_withInvalidMobileNumber_throwsPlatformApiDataValidationException() {
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "mobileNo": "phone123"
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.mobileNoParamName.equals(e.getParameterName())));
    }

    @Test
    void validateForCreate_withValidMobileNumber_doesNotThrow() {
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "mobileNo": "+919876543210"
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForUpdate_withInvalidMobileNumber_throwsPlatformApiDataValidationException() {
        String json = """
                {
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "mobileNo": "phone123"
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.mobileNoParamName.equals(e.getParameterName())));
    }

    @Test
    void validateForUpdate_withValidMobileNumber_doesNotThrow() {
        String json = """
                {
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "mobileNo": "+14155552671"
                }
                """;

        assertDoesNotThrow(() -> validator.validateForUpdate(json));
    }

    @Test
    void validateForCreate_withEmptyDatatables_whenNoneRequiredForLegalForm_doesNotThrow() {
        when(clientDatatableChecksReadService.hasDatatableChecks(anyString(), any(), anyString())).thenReturn(false);
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 2,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "datatables": []
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForCreate_withEmptyDatatables_whenRequiredForLegalForm_throwsPlatformApiDataValidationException() {
        when(clientDatatableChecksReadService.hasDatatableChecks(anyString(), any(), anyString())).thenReturn(true);
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "datatables": []
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.datatables.equals(e.getParameterName())));
    }

    @Test
    void validateClientNonPerson_withValidityDateBeforeIncorporationDate_reportsDateError() {
        LocalDate incorporationDate = LocalDate.of(2026, 1, 2);
        LocalDate validityDate = incorporationDate.minusDays(1);

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClientNonPerson(incorporationDate, validityDate, 1L));

        assertEquals(1, ex.getErrors().size());
        assertDateError(ex.getErrors().get(0), validityDate);
    }

    @Test
    void validateClientNonPerson_withoutConstitution_reportsConstitutionError() {
        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClientNonPerson(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), null));

        assertEquals(1, ex.getErrors().size());
        assertConstitutionError(ex.getErrors().get(0));
    }

    @Test
    void validateClientNonPerson_withBothInvalidValues_reportsBothErrorsInOrder() {
        LocalDate incorporationDate = LocalDate.of(2026, 1, 2);
        LocalDate validityDate = incorporationDate.minusDays(1);

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateClientNonPerson(incorporationDate, validityDate, null));

        assertEquals(2, ex.getErrors().size());
        assertDateError(ex.getErrors().get(0), validityDate);
        assertConstitutionError(ex.getErrors().get(1));
    }

    @Test
    void validateClientNonPerson_withValidDates_andConstitution_doesNotThrow() {
        Long constitutionId = 1L;
        LocalDate incorporationDate = LocalDate.of(2026, 1, 1);

        assertDoesNotThrow(() -> validator.validateClientNonPerson(incorporationDate, incorporationDate, constitutionId));
        assertDoesNotThrow(() -> validator.validateClientNonPerson(incorporationDate, null, constitutionId));
        assertDoesNotThrow(() -> validator.validateClientNonPerson(null, incorporationDate, constitutionId));
    }

    private static void assertDateError(ApiParameterError error, LocalDate validityDate) {
        assertEquals("error.msg.clients.incorpValidityTill.after.incorp.date", error.getUserMessageGlobalisationCode());
        assertEquals("The incorporation validity date cannot be before the incorporation date.", error.getDefaultUserMessage());
        assertEquals(ClientApiConstants.incorpValidityTillParamName, error.getParameterName());
        assertEquals(1, error.getArgs().size());
        assertEquals(validityDate.toString(), error.getArgs().get(0).getValue());
    }

    private static void assertConstitutionError(ApiParameterError error) {
        assertEquals("error.msg.clients.constitutionid.is.null", error.getUserMessageGlobalisationCode());
        assertEquals("Constitution ID may not be null", error.getDefaultUserMessage());
        assertEquals(ClientApiConstants.constitutionIdParamName, error.getParameterName());
    }
}
