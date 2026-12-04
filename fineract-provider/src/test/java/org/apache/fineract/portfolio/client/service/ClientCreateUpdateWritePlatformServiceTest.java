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

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientNonPerson;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClientCreateUpdateWritePlatformServiceTest {

    @Mock
    private FromJsonHelper fromApiJsonHelper;

    @Mock
    private ClientDataValidator fromApiJsonDeserializer;

    @Mock
    private ClientNonPersonRepositoryWrapper clientNonPersonRepository;

    @InjectMocks
    private ClientCreateUpdateWritePlatformService service;

    @Test
    void extractAndCreateClientNonPersonSkipsCreationAndSaveWhenValidationFails() {
        LocalDate incorporationDate = LocalDate.of(2026, 1, 2);
        JsonObject details = new JsonObject();
        details.addProperty(ClientApiConstants.incorpNumberParamName, "12345");
        String detailsJson = details.toString();

        Client client = mock(Client.class);
        JsonCommand command = mock(JsonCommand.class);
        when(client.getDateOfBirth()).thenReturn(incorporationDate);
        when(command.jsonFragment(ClientApiConstants.clientNonPersonDetailsParamName)).thenReturn(detailsJson);
        when(fromApiJsonHelper.parse(detailsJson)).thenReturn(details);
        when(fromApiJsonHelper.extractLongNamed(ClientApiConstants.constitutionIdParamName, details)).thenReturn(null);
        when(fromApiJsonHelper.extractLongNamed(ClientApiConstants.mainBusinessLineIdParamName, details)).thenReturn(null);

        var validationError = new PlatformApiDataValidationException(List.of());
        doThrow(validationError).when(fromApiJsonDeserializer)
                .validateClientNonPersonForCreate(incorporationDate, null, null);

        try (MockedStatic<ClientNonPerson> factory = mockStatic(ClientNonPerson.class)) {
            var thrown = assertThrows(PlatformApiDataValidationException.class,
                    () -> service.extractAndCreateClientNonPerson(client, command));

            assertSame(validationError, thrown);
            factory.verifyNoInteractions();
            verifyNoInteractions(clientNonPersonRepository);
        }
    }
}
