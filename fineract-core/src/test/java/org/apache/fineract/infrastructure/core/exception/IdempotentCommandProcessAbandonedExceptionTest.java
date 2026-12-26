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
package org.apache.fineract.infrastructure.core.exception;

import static org.apache.fineract.infrastructure.core.exception.AbstractIdempotentCommandException.IDEMPOTENT_CACHE_HEADER;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jakarta.ws.rs.core.Response;
import org.apache.fineract.command.core.exception.CommandIdempotencyConflictException;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.infrastructure.core.exceptionmapper.IdempotentCommandExceptionMapper;
import org.junit.jupiter.api.Test;

public class IdempotentCommandProcessAbandonedExceptionTest {

    @Test
    public void repeatOfAnAbandonedCommandIsAnsweredWithConflictAndTheReason() {
        CommandWrapper command = new CommandWrapper(null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);

        Response result = new IdempotentCommandExceptionMapper()
                .toResponse(new IdempotentCommandProcessAbandonedException(command, "dummy-key"));

        assertEquals(409, result.getStatus());
        assertEquals("true", result.getHeaderString(IDEMPOTENT_CACHE_HEADER));
        JsonObject body = JsonParser.parseString((String) result.getEntity()).getAsJsonObject();
        assertEquals("dummy-key", body.get("idempotencyKey").getAsString());
        assertEquals(CommandIdempotencyConflictException.CLAIM_NEVER_FINISHED, body.get("error").getAsString());
    }
}
