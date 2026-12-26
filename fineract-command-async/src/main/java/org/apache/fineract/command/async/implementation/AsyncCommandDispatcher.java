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
package org.apache.fineract.command.async.implementation;

import static java.util.Objects.requireNonNull;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.apache.fineract.command.async.AsyncCommandConstants.COMMAND_ASYNC_PROPERTY_ENABLED;
import static org.apache.fineract.command.core.CommandState.PROCESSED;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.command.async.AsyncCommandProperties;
import org.apache.fineract.command.core.Command;
import org.apache.fineract.command.core.CommandContext;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.command.core.CommandHandlerManager;
import org.apache.fineract.command.core.CommandHookManager;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// TODO: WIP - not ready yet for prime time
@Slf4j
@RequiredArgsConstructor
@Component
@ConditionalOnProperty(value = COMMAND_ASYNC_PROPERTY_ENABLED, havingValue = "true")
public class AsyncCommandDispatcher implements CommandDispatcher {

    private final CommandHandlerManager handlerManager;
    private final CommandHookManager hookManager;
    private final AsyncCommandProperties properties;

    @Override
    public <REQ, RES> Supplier<RES> dispatch(final Command<REQ> command) {
        requireNonNull(command, "Command must not be null");

        final var ctx = CommandContext.<REQ, RES>builder().command(command).build();

        CompletableFuture<RES> future = CompletableFuture.supplyAsync(() -> {
            hookManager.before(ctx);

            if (ctx.isSkipExecution()) {
                return ctx.getResponse();
            }

            ctx.setHandlerInvoked(true);

            RES response = handlerManager.handle(command);

            ctx.setResponse(response);
            ctx.setState(PROCESSED);

            hookManager.after(ctx);

            return ctx.getResponse();
        }).whenComplete((response, t) -> {
            if (t != null) {
                // whenComplete sees the failure wrapped; the hooks get the exception the handler threw, as they do
                // from the synchronous dispatcher
                ctx.setError(t instanceof CompletionException && t.getCause() != null ? t.getCause() : t);

                hookManager.error(ctx);
            }
        });

        return () -> {
            try {
                return future.get(properties.getTimeout().toMillis(), MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            } catch (ExecutionException e) {
                throw unwrap(e);
            } catch (TimeoutException e) {
                throw new RuntimeException(e);
            }
        };
    }

    private static RuntimeException unwrap(ExecutionException e) {
        if (e.getCause() instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        if (e.getCause() instanceof Error error) {
            throw error;
        }
        return new RuntimeException(e.getCause() != null ? e.getCause() : e);
    }
}
