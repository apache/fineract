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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.time.LocalDate;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembers;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembersRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.serialization.ClientFamilyMemberCommandFromApiJsonDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClientFamilyMembersWritePlatformServiceImplTest {

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CodeValueRepository codeValueRepository;
    @Mock
    private ClientFamilyMembersRepository clientFamilyRepository;
    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private ClientFamilyMemberCommandFromApiJsonDeserializer apiJsonDeserializer;

    @InjectMocks
    private ClientFamilyMembersWritePlatformServiceImpl service;

    @Test
    void shouldNotCarryOverOptionalFieldsBetweenFamilyMembers() {
        Client client = mock(Client.class);
        JsonCommand command = mock(JsonCommand.class);
        when(command.arrayOfParameterNamed("familyMembers")).thenReturn(JsonParser.parseString("""
                [
                    {
                        "firstName": "Ada", "middleName": "Jane", "lastName": "Smith",
                        "qualification": "Bachelor", "mobileNumber": "123456789", "age": 25,
                        "isDependent": true, "relationshipId": 1, "maritalStatusId": 2,
                        "genderId": 3, "professionId": 4, "dateOfBirth": "2000-01-02",
                        "dateFormat": "yyyy-MM-dd", "locale": "en"
                    },
                    {"firstName": "Ben", "relationshipId": 5}
                ]
                """).getAsJsonArray());
        CodeValue firstRelationship = mock(CodeValue.class);
        CodeValue maritalStatus = mock(CodeValue.class);
        CodeValue gender = mock(CodeValue.class);
        CodeValue profession = mock(CodeValue.class);
        CodeValue secondRelationship = mock(CodeValue.class);
        when(codeValueRepository.getReferenceById(1L)).thenReturn(firstRelationship);
        when(codeValueRepository.getReferenceById(2L)).thenReturn(maritalStatus);
        when(codeValueRepository.getReferenceById(3L)).thenReturn(gender);
        when(codeValueRepository.getReferenceById(4L)).thenReturn(profession);
        when(codeValueRepository.getReferenceById(5L)).thenReturn(secondRelationship);

        service.addClientFamilyMember(client, command);

        var saved = ArgumentCaptor.forClass(ClientFamilyMembers.class);
        verify(clientFamilyRepository, times(2)).saveAndFlush(saved.capture());
        var first = saved.getAllValues().getFirst();
        assertSame(client, first.getClient());
        assertEquals("Ada", first.getFirstName());
        assertSame(firstRelationship, first.getRelationship());
        assertEquals("Jane", first.getMiddleName());
        assertEquals("Smith", first.getLastName());
        assertEquals("Bachelor", first.getQualification());
        assertEquals("123456789", first.getMobileNumber());
        assertEquals(25L, first.getAge());
        assertTrue(first.getIsDependent());
        assertSame(maritalStatus, first.getMaritalStatus());
        assertSame(gender, first.getGender());
        assertSame(profession, first.getProfession());
        assertEquals(LocalDate.of(2000, 1, 2), first.getDateOfBirth());

        var second = saved.getAllValues().getLast();
        assertSame(client, second.getClient());
        assertEquals("Ben", second.getFirstName());
        assertSame(secondRelationship, second.getRelationship());
        assertEquals("", second.getMiddleName());
        assertEquals("", second.getLastName());
        assertEquals("", second.getQualification());
        assertEquals("", second.getMobileNumber());
        assertNull(second.getAge());
        assertFalse(second.getIsDependent());
        assertNull(second.getMaritalStatus());
        assertNull(second.getGender());
        assertNull(second.getProfession());
        assertNull(second.getDateOfBirth());
    }
}
