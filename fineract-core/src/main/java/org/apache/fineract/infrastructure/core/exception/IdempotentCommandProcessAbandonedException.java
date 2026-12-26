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

import com.google.gson.JsonObject;
import org.apache.fineract.command.core.exception.CommandIdempotencyConflictException;
import org.apache.fineract.commands.domain.CommandWrapper;

/**
 * Exception thrown when a command is sent with the same action, entity and idempotency key as a command that has been
 * under processing for longer than the claim timeout. That command never recorded an outcome and never will, so the
 * repeat is refused instead of being told to come back later. The key is not released: the first command may have
 * reached the database before whatever stopped it.
 */
public class IdempotentCommandProcessAbandonedException extends AbstractIdempotentCommandException {

    public IdempotentCommandProcessAbandonedException(CommandWrapper wrapper, String idempotencyKey) {
        super(wrapper.actionName(), wrapper.entityName(), idempotencyKey, response(idempotencyKey));
    }

    /** The same body as the new command processing answers with: the key, and why it cannot be used. */
    private static String response(String idempotencyKey) {
        JsonObject body = new JsonObject();
        body.addProperty("idempotencyKey", idempotencyKey);
        body.addProperty("error", CommandIdempotencyConflictException.CLAIM_NEVER_FINISHED);
        return body.toString();
    }
}
