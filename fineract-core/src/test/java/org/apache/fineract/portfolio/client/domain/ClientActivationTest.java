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
package org.apache.fineract.portfolio.client.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;

class ClientActivationTest {

    @Test
    void activateRejectsAlreadyActiveClientAndPreservesOriginalActivation() {
        Client client = new Client();
        client.setStatus(ClientStatus.PENDING.getValue());
        AppUser originalUser = mock(AppUser.class);
        LocalDate originalDate = LocalDate.of(2026, 1, 8);
        LocalDate requestedDate = originalDate.plusDays(1);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        client.activate(originalUser, formatter, originalDate);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> client.activate(null, formatter, requestedDate));

        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().get(0);
        assertEquals("error.msg.clients.already.active", error.getUserMessageGlobalisationCode());
        assertEquals("Cannot activate client. Client is already active.", error.getDeveloperMessage());
        // The legacy four-string overload uses the formatted date as the parameter name.
        assertEquals(ClientApiConstants.activationDateParamName, error.getDefaultUserMessage());
        assertEquals("09/01/2026", error.getParameterName());
        assertEquals(0, error.getArgs().size());
        assertEquals(originalDate, client.getActivationDate());
        assertEquals(originalDate, client.getOfficeJoiningDate());
        assertSame(originalUser, client.activatedBy());
    }
}
