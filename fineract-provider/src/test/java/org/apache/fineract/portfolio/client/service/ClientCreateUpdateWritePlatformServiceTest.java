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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.address.service.AddressDomainService;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientNonPerson;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClientCreateUpdateWritePlatformServiceTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 12);
    @Spy
    private FromJsonHelper fromApiJsonHelper;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private ClientRepositoryWrapper clientRepository;
    @Mock
    private ClientDataValidator fromApiJsonDeserializer;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private AccountNumberGeneratorService accountNumberGenerator;
    @Mock
    private ClientActivationHelper clientActivationHelper;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;

    @Mock
    private ClientNonPersonRepositoryWrapper clientNonPersonRepository;
    @Mock
    private AddressDomainService addressDomainService;
    @Mock
    private ClientFamilyMembersWritePlatformService clientFamilyMembersWritePlatformService;
    @Mock
    private EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;

    @InjectMocks
    private ClientCreateUpdateWritePlatformService service;

    @BeforeEach
    void setUpBusinessDate() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void clearBusinessDate() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void createClientSkipsWritesWhenValidationFails() {
        Long officeId = 1L;
        Office office = mock(Office.class);
        JsonCommand command = mock(JsonCommand.class);
        when(command.longValueOfParameterNamed(anyString()))
                .thenAnswer(invocation -> ClientApiConstants.officeIdParamName.equals(invocation.getArgument(0)) ? officeId : null);
        when(officeRepositoryWrapper.findOneWithNotFoundDetection(officeId)).thenReturn(office);
        when(externalIdFactory.createFromCommand(command, ClientApiConstants.externalIdParamName)).thenReturn(ExternalId.empty());
        doThrow(new PlatformApiDataValidationException(List.of())).when(fromApiJsonDeserializer).validateClient(null, null, null, null,
                BUSINESS_DATE, null, null, office);

        assertThrows(PlatformApiDataValidationException.class, () -> service.createClient(command));

        verifyNoInteractions(clientRepository, accountNumberGenerator, clientActivationHelper, clientNonPersonRepository,
                addressDomainService, clientFamilyMembersWritePlatformService, entityDatatableChecksWritePlatformService,
                businessEventNotifierService);
    }

    @Test
    void updateClientSkipsWritesWhenValidationFails() {
        Long clientId = 1L;
        LocalDate activationDate = LocalDate.of(2026, 1, 9);
        LocalDate originalSubmittedOnDate = activationDate.minusDays(1);
        LocalDate newSubmittedOnDate = activationDate.plusDays(1);

        Office office = mock(Office.class);
        Client client = spy(Client.instance(null, ClientStatus.ACTIVE, office, null, "12345", "John", null, "Doe", null, activationDate,
                activationDate, ExternalId.empty(), null, null, null, originalSubmittedOnDate, null, null, null, null, null, null,
                LegalForm.PERSON.getValue(), false));
        JsonCommand command = mock(JsonCommand.class);

        when(clientRepository.findOneWithNotFoundDetection(clientId)).thenReturn(client);
        when(command.isChangeInLocalDateParameterNamed(anyString(), nullable(LocalDate.class)))
                .thenAnswer(invocation -> ClientApiConstants.submittedOnDateParamName.equals(invocation.getArgument(0))
                        && originalSubmittedOnDate.equals(invocation.getArgument(1)));
        when(command.localDateValueOfParameterNamed(ClientApiConstants.submittedOnDateParamName)).thenReturn(newSubmittedOnDate);

        doThrow(new PlatformApiDataValidationException(List.of())).when(fromApiJsonDeserializer).validateUpdate(newSubmittedOnDate,
                activationDate, null, office);

        assertThrows(PlatformApiDataValidationException.class, () -> service.updateClient(clientId, command));

        verify(client, never()).deriveDisplayName();
        verify(clientRepository, never()).saveAndFlush(any(Client.class));
        verifyNoInteractions(clientNonPersonRepository);
    }

    @Test
    void extractAndCreateClientNonPersonSkipsLookupsAndCreationWhenValidationFails() {
        LocalDate incorporationDate = LocalDate.of(2026, 1, 2);
        JsonObject details = new JsonObject();
        details.addProperty(ClientApiConstants.mainBusinessLineIdParamName, 12345L);
        String detailsJson = details.toString();

        Client client = mock(Client.class);
        JsonCommand command = mock(JsonCommand.class);
        when(client.getDateOfBirth()).thenReturn(incorporationDate);
        when(command.jsonFragment(ClientApiConstants.clientNonPersonDetailsParamName)).thenReturn(detailsJson);

        var validationError = new PlatformApiDataValidationException(List.of());
        doThrow(validationError).when(fromApiJsonDeserializer).validateClientNonPersonForCreate(incorporationDate, null, null);

        try (MockedStatic<ClientNonPerson> factory = mockStatic(ClientNonPerson.class)) {
            var thrown = assertThrows(PlatformApiDataValidationException.class,
                    () -> service.extractAndCreateClientNonPerson(client, command));

            assertSame(validationError, thrown);
            factory.verifyNoInteractions();
            verifyNoInteractions(codeValueRepository, clientNonPersonRepository);
        }
    }

    @Test
    void updateClientSavesIsStaffWhenItChanges() {
        Long clientId = 1L;
        LocalDate activationDate = LocalDate.of(2026, 1, 9);

        Office office = mock(Office.class);
        Client client = Client.instance(null, ClientStatus.ACTIVE, office, null, "12345", "John", null, "Doe", null, activationDate,
                activationDate, ExternalId.empty(), null, null, null, activationDate.minusDays(1), null, null, null, null, null, null,
                LegalForm.PERSON.getValue(), false);
        JsonCommand command = mock(JsonCommand.class);

        when(clientRepository.findOneWithNotFoundDetection(clientId)).thenReturn(client);
        when(command.isChangeInBooleanParameterNamed(ClientApiConstants.isStaffParamName, false)).thenReturn(true);
        when(command.booleanPrimitiveValueOfParameterNamed(ClientApiConstants.isStaffParamName)).thenReturn(true);

        CommandProcessingResult result = service.updateClient(clientId, command);

        assertTrue(client.isStaff());
        assertEquals(true, result.getChanges().get(ClientApiConstants.isStaffParamName));
        verify(clientRepository).saveAndFlush(client);
    }

    @Test
    void updateClientSavesIsStaffWhenTurnedOff() {
        Long clientId = 1L;
        LocalDate activationDate = LocalDate.of(2026, 1, 9);

        Office office = mock(Office.class);
        Client client = Client.instance(null, ClientStatus.ACTIVE, office, null, "12345", "John", null, "Doe", null, activationDate,
                activationDate, ExternalId.empty(), null, null, null, activationDate.minusDays(1), null, null, null, null, null, null,
                LegalForm.PERSON.getValue(), false);
        client.setStaff(true);
        JsonCommand command = mock(JsonCommand.class);

        when(clientRepository.findOneWithNotFoundDetection(clientId)).thenReturn(client);
        when(command.isChangeInBooleanParameterNamed(ClientApiConstants.isStaffParamName, true)).thenReturn(true);
        when(command.booleanPrimitiveValueOfParameterNamed(ClientApiConstants.isStaffParamName)).thenReturn(false);

        CommandProcessingResult result = service.updateClient(clientId, command);

        assertFalse(client.isStaff());
        assertEquals(false, result.getChanges().get(ClientApiConstants.isStaffParamName));
        verify(clientRepository).saveAndFlush(client);
    }
}
