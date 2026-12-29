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
package org.apache.fineract.infrastructure.core.exceptionmapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.LockedException;

class LockedExceptionMapperTest {

    @Test
    void shouldReturnUnauthorizedWithAccountLockedCode() {
        try (Response response = new LockedExceptionMapper().toResponse(new LockedException("User account is locked"))) {
            assertEquals(401, response.getStatus());
            assertEquals(MediaType.APPLICATION_JSON_TYPE, response.getMediaType());
            ApiGlobalErrorResponse error = (ApiGlobalErrorResponse) response.getEntity();
            assertEquals("401", error.getHttpStatusCode());
            assertEquals("error.msg.user.account.locked", error.getUserMessageGlobalisationCode());
        }
    }
}
