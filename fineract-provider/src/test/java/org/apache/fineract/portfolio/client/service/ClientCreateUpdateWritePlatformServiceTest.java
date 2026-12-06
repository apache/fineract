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
package org.apache.fineract.portfolio.client.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientNonPerson;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClientCreateUpdateWritePlatformServiceTest {

    private static final Long CLIENT_ID = 1L;
    private static final Long CONSTITUTION_ID = 2L;
    private static final Long MAIN_BUSINESS_LINE_ID = 3L;
    private static final LocalDate STORED_INCORPORATION_DATE = LocalDate.of(2020, 1, 1);
    private static final LocalDate STORED_VALIDITY_DATE = LocalDate.of(2021, 1, 1);
    private static final String VALIDITY_DATE_ERROR = "error.msg.clients.incorpValidityTill.after.incorp.date";

    @Spy
    private FromJsonHelper fromApiJsonHelper = new FromJsonHelper();

    @Spy
    private ClientDataValidator fromApiJsonDeserializer = new ClientDataValidator(new FromJsonHelper(), null, null, null);

    @Mock
    private ClientRepositoryWrapper clientRepository;

    @Mock
    private ClientNonPersonRepositoryWrapper clientNonPersonRepository;

    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private ExternalIdFactory externalIdFactory;

    @Mock
    private Client client;

    @InjectMocks
    private ClientCreateUpdateWritePlatformService service;

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void updateRejectsIncorporationDateAfterStoredValidityDateBeforeEitherSave() {
        existingNonPerson();

        final ApiParameterError error = assertInvalidUpdate("""
                {"dateOfBirth":"2022-01-01","dateFormat":"yyyy-MM-dd","locale":"en"}
                """, ClientApiConstants.incorpValidityTillParamName);

        assertEquals(VALIDITY_DATE_ERROR, error.getUserMessageGlobalisationCode());
        assertEquals(STORED_VALIDITY_DATE.toString(), error.getArgs().getFirst().getValue());
        verify(fromApiJsonDeserializer).validateClientNonPerson(LocalDate.of(2022, 1, 1), STORED_VALIDITY_DATE, CONSTITUTION_ID);
        verify(client, never()).setDateOfBirth(any());
    }

    @Test
    void updateRejectsValidityDateBeforeStoredIncorporationDateBeforeEitherSave() {
        existingNonPerson();
        when(client.dateOfBirthLocalDate()).thenReturn(STORED_INCORPORATION_DATE);

        final ApiParameterError error = assertInvalidUpdate("""
                {"clientNonPersonDetails":{"incorpValidityTillDate":"2019-01-01","dateFormat":"yyyy-MM-dd","locale":"en"}}
                """, ClientApiConstants.incorpValidityTillParamName);

        assertEquals(VALIDITY_DATE_ERROR, error.getUserMessageGlobalisationCode());
        assertEquals("2019-01-01", error.getArgs().getFirst().getValue());
    }

    @Test
    void updateAcceptsBothProposedDatesAndRetainsOmittedConstitution() {
        final ClientNonPerson nonPerson = existingNonPerson();
        when(client.getExternalId()).thenReturn(ExternalId.empty());
        when(client.getDateOfBirth()).thenReturn(STORED_INCORPORATION_DATE);

        final var result = service.updateClient(CLIENT_ID, command("""
                {
                  "dateOfBirth":"2022-01-01","dateFormat":"yyyy-MM-dd","locale":"en",
                  "clientNonPersonDetails":{"incorpValidityTillDate":"2023-01-01","dateFormat":"yyyy-MM-dd","locale":"en"}
                }
                """));

        verify(client).setDateOfBirth(LocalDate.of(2022, 1, 1));
        verify(clientRepository).saveAndFlush(client);
        verify(clientNonPersonRepository).saveAndFlush(nonPerson);
        assertEquals(LocalDate.of(2023, 1, 1), nonPerson.getIncorpValidityTillLocalDate());
        assertEquals(CONSTITUTION_ID, nonPerson.constitutionId());
        assertEquals("2023-01-01", result.getChanges().get(ClientApiConstants.incorpValidityTillParamName));
    }

    @Test
    void updateStillAppliesMainBusinessLineWithoutChangingOtherDetails() {
        final ClientNonPerson nonPerson = existingNonPerson();
        when(client.getExternalId()).thenReturn(ExternalId.empty());
        final CodeValue mainBusinessLine = mock(CodeValue.class);
        when(codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CLIENT_NON_PERSON_MAIN_BUSINESS_LINE,
                MAIN_BUSINESS_LINE_ID)).thenReturn(mainBusinessLine);

        final var result = service.updateClient(CLIENT_ID, command("""
                {"clientNonPersonDetails":{"mainBusinessLineId":3}}
                """));

        assertEquals(mainBusinessLine, nonPerson.getMainBusinessLine());
        assertEquals(STORED_VALIDITY_DATE, nonPerson.getIncorpValidityTillLocalDate());
        assertEquals(Map.of(ClientApiConstants.mainBusinessLineIdParamName, MAIN_BUSINESS_LINE_ID), result.getChanges());
        verify(clientRepository, never()).saveAndFlush(any());
        verify(clientNonPersonRepository).saveAndFlush(nonPerson);
    }

    @Test
    void updateRejectsExplicitNullConstitutionBeforeFindingOrSavingRecords() {
        assertInvalidUpdate("""
                {"clientNonPersonDetails":{"constitutionId":null}}
                """, ClientApiConstants.constitutionIdParamName);

        verifyNoInteractions(clientRepository, clientNonPersonRepository, codeValueRepository);
    }

    @Test
    void creationRejectsMissingConstitutionBeforeLookingUpCodesOrSaving() {
        final JsonCommand request = command("""
                {"clientNonPersonDetails":{"mainBusinessLineId":3}}
                """);

        final var exception = assertThrows(PlatformApiDataValidationException.class,
                () -> service.extractAndCreateClientNonPerson(client, request));

        assertEquals("error.msg.clients.constitutionid.is.null", exception.getErrors().getFirst().getUserMessageGlobalisationCode());
        verifyNoInteractions(codeValueRepository, clientNonPersonRepository);
    }

    private ClientNonPerson existingNonPerson() {
        final CodeValue constitution = mock(CodeValue.class);
        when(constitution.getId()).thenReturn(CONSTITUTION_ID);
        final ClientNonPerson nonPerson = ClientNonPerson.createNew(client, constitution, null, "R-123", STORED_VALIDITY_DATE, "Original");
        when(client.getOffice()).thenReturn(mock(Office.class));
        when(clientRepository.findOneWithNotFoundDetection(CLIENT_ID)).thenReturn(client);
        when(clientNonPersonRepository.findOneByClientId(CLIENT_ID)).thenReturn(nonPerson);
        return nonPerson;
    }

    private ApiParameterError assertInvalidUpdate(final String json, final String parameter) {
        final var exception = assertThrows(PlatformApiDataValidationException.class, () -> service.updateClient(CLIENT_ID, command(json)));
        assertEquals(1, exception.getErrors().size());
        final ApiParameterError error = exception.getErrors().getFirst();
        assertEquals(parameter, error.getParameterName());
        verify(clientRepository, never()).saveAndFlush(any());
        verify(clientNonPersonRepository, never()).saveAndFlush(any());
        return error;
    }

    private JsonCommand command(final String json) {
        return JsonCommand.from(json, fromApiJsonHelper.parse(json), fromApiJsonHelper, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }
}
