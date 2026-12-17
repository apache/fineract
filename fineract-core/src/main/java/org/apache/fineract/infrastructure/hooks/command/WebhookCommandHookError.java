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
package org.apache.fineract.infrastructure.hooks.command;

import static org.apache.fineract.command.core.CommandState.PROCESSED;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.command.core.CommandContext;
import org.apache.fineract.command.core.CommandHookError;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes the {@link org.apache.fineract.infrastructure.hooks.event.HookEvent} with {@code status: Exception} for a
 * failed command processed by the new command processing, as the legacy command processing publishes a failure event
 * for every command.
 *
 * <p>
 * Runs before the audit error hook, which marks the command as failed: whether the handler had finished is read from
 * the state the dispatcher left.
 */
@RequiredArgsConstructor
@Component
@Order(WebhookCommandEventPublisher.WEBHOOK_COMMAND_HOOK_ORDER)
final class WebhookCommandHookError implements CommandHookError<Object, Object> {

    private final WebhookCommandEventPublisher publisher;

    @Override
    public void onError(CommandContext<Object, Object> ctx) {
        var command = ctx.getCommand();

        // The handler never ran when a before hook failed (e.g. storing the audit record, claiming the idempotency key)
        // or skipped the execution (a refused repeat of an idempotency key): the error is about the request, not about
        // a change to announce. The legacy command processing stays quiet there too.
        if (!ctx.isHandlerInvoked()) {
            return;
        }

        // The handler finished and an after hook failed. Outside an enclosing transaction the change is saved and the
        // webhook after hook, which runs first, has announced it, so there is no failure to report. Inside one (e.g. a
        // batch) the error rolls the change back, so the failure is what happened.
        if (PROCESSED.equals(ctx.getState()) && !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }

        // Publish right away, as in the legacy command processing: the handler's work is rolled back, so there is no
        // commit to wait for.
        publisher.publishError(command, command.getPayload(), ctx.getError());
    }
}
