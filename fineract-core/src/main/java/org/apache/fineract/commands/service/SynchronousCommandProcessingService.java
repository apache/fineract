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
package org.apache.fineract.commands.service;

import static org.apache.fineract.commands.domain.CommandProcessingResultType.ERROR;
import static org.apache.fineract.commands.domain.CommandProcessingResultType.PROCESSED;
import static org.apache.http.HttpStatus.SC_OK;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.batch.exception.ErrorInfo;
import org.apache.fineract.commands.configuration.RetryConfigurationAssembler;
import org.apache.fineract.commands.domain.CommandProcessingResultType;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.exception.RollbackTransactionNotApprovedException;
import org.apache.fineract.commands.exception.UnsupportedCommandException;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.commands.provider.CommandHandlerProvider;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.BatchRequestContextHolder;
import org.apache.fineract.infrastructure.core.domain.FineractRequestContextHolder;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessAbandonedException;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessFailedException;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessSucceedException;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessUnderProcessingException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.TransactionBoundApplicationEventPublisher;
import org.apache.fineract.infrastructure.hooks.event.HookEvent;
import org.apache.fineract.infrastructure.hooks.event.HookEventSource;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Slf4j
@RequiredArgsConstructor
public class SynchronousCommandProcessingService implements CommandProcessingService {

    public static final String IDEMPOTENCY_KEY_STORE_FLAG = "idempotencyKeyStoreFlag";

    public static final String IDEMPOTENCY_KEY_ATTRIBUTE = "IdempotencyKeyAttribute";
    public static final String COMMAND_SOURCE_ID = "commandSourceId";
    private final PlatformSecurityContext context;
    private final ApplicationContext applicationContext;
    private final TransactionBoundApplicationEventPublisher eventPublisher;
    private final ToApiJsonSerializer<Map<String, Object>> toApiJsonSerializer;
    private final ToApiJsonSerializer<CommandProcessingResult> toApiResultJsonSerializer;
    private final ConfigurationDomainService configurationDomainService;
    private final CommandHandlerProvider commandHandlerProvider;
    private final IdempotencyKeyResolver idempotencyKeyResolver;
    private final CommandSourceService commandSourceService;
    private final RetryConfigurationAssembler retryConfigurationAssembler;
    private final RecoverableErrorClassifier recoverableErrorClassifier;
    private final FineractProperties fineractProperties;

    private final FineractRequestContextHolder fineractRequestContextHolder;
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    private CommandProcessingResult executeWithRetry(CommandExecutionContext executionContext) {
        try {
            if (!BatchRequestContextHolder.isEnclosingTransaction()) {
                return retryConfigurationAssembler.getRetryConfigurationForExecuteCommand()
                        .executeSupplier(() -> executeRecordingFailure(executionContext));
            }
            return executeCommandAttempt(executionContext);
        } catch (RollbackTransactionNotApprovedException e) {
            throw e;
        } catch (RuntimeException e) {
            RuntimeException mappable = ErrorHandler.getMappable(e);
            persistFinalErrorResult(executionContext, mappable);
            throw mappable;
        }
    }

    @Override
    public CommandProcessingResult executeCommand(final CommandWrapper wrapper, final JsonCommand command,
            final boolean isApprovedByChecker) {
        return executeWithRetry(new CommandExecutionContext(wrapper, command, isApprovedByChecker));
    }

    private CommandProcessingResult executeRecordingFailure(CommandExecutionContext executionContext) {
        try {
            return executeCommandAttempt(executionContext);
        } catch (RuntimeException e) {
            executionContext.setLastAttemptFailure(e.getClass());
            throw e;
        }
    }

    private CommandProcessingResult executeCommandAttempt(CommandExecutionContext executionContext) {
        executionContext.setProcessedResult(null);
        // Do not store the idempotency key because of the exception handling
        setIdempotencyKeyStoreFlag(false);

        CommandWrapper wrapper = executionContext.wrapper();
        JsonCommand command = executionContext.command();
        Long commandId = (Long) fineractRequestContextHolder.getAttribute(COMMAND_SOURCE_ID, null);
        if (commandId == null) {
            commandId = executionContext.savedCommandSourceId();
        }
        boolean isRetry = commandId != null;
        boolean isEnclosingTransaction = BatchRequestContextHolder.isEnclosingTransaction();
        executionContext.setEnclosingTransaction(isEnclosingTransaction);

        CommandSource commandSource = null;
        String idempotencyKey;
        if (isRetry) {
            commandSource = commandSourceService.getCommandSource(commandId);
            idempotencyKey = commandSource.getIdempotencyKey();
        } else if ((commandId = command.commandId()) != null) { // action on the command itself
            commandSource = commandSourceService.getCommandSource(commandId);
            idempotencyKey = commandSource.getIdempotencyKey();
        } else {
            idempotencyKey = idempotencyKeyResolver.resolve(wrapper);
        }
        exceptionWhenTheRequestAlreadyProcessed(wrapper, idempotencyKey, isRetry, executionContext.lastAttemptFailure());

        AppUser user = context.authenticatedUser(wrapper);
        if (commandSource == null) {
            if (isEnclosingTransaction) {
                commandSource = commandSourceService.getInitialCommandSource(wrapper, command, user, idempotencyKey);
            } else {
                commandSource = commandSourceService.saveInitial(wrapper, command, user, idempotencyKey);
                commandId = commandSource.getId();
            }
        }
        executionContext.setCommandSource(commandSource);
        if (commandId != null) {
            storeCommandIdInContext(commandSource); // Store command id as a request attribute
        }

        setIdempotencyKeyStoreFlag(true);

        return executeCommandInTransaction(executionContext, commandSource, user, isEnclosingTransaction);
    }

    private CommandProcessingResult executeCommandInTransaction(CommandExecutionContext executionContext, CommandSource commandSource,
            AppUser user, boolean isEnclosingTransaction) {

        final CommandSourceService.CommandExecutionResult commandExecutionResult;
        try {
            commandExecutionResult = commandSourceService.processCommandAndSaveResult(findCommandHandler(executionContext.wrapper()),
                    executionContext.command(), commandSource, user, executionContext.approvedByChecker(), (source, result) -> {
                        updateSuccessfulResult(source, result);
                        keepResultOnceCommitting(executionContext, result);
                    });
        } catch (RollbackTransactionNotApprovedException e) {
            ErrorInfo errorInfo = commandSourceService.generateErrorInfo(e);
            commandSource.setResultStatusCode(errorInfo.getStatusCode());
            commandSource.setResult(errorInfo.getMessage());
            if (!isEnclosingTransaction) { // TODO: temporary solution
                commandSourceService.saveResult(commandSource);
            }
            publishHookErrorEvent(executionContext.wrapper(), executionContext.command(), errorInfo);
            throw e;
        }

        CommandProcessingResult result = commandExecutionResult.result();
        storeCommandIdInContext(commandExecutionResult.commandSource());

        result.setRollbackTransaction(null);

        // When running inside an enclosing batch transaction, defer hook publication
        // until after the transaction commits. This prevents webhooks from firing for
        // commands that are subsequently rolled back when a later command in the batch
        // fails (e.g. a withdrawal succeeds but its fee charge fails, rolling back both).
        if (isEnclosingTransaction && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    publishHookEvent(executionContext.wrapper().entityName(), executionContext.wrapper().actionName(),
                            executionContext.command(), result);
                }
            });
        } else {
            publishHookEvent(executionContext.wrapper().entityName(), executionContext.wrapper().actionName(), executionContext.command(),
                    result);
        }

        return result;
    }

    private void updateSuccessfulResult(CommandSource commandSource, CommandProcessingResult result) {
        commandSource.setResultStatusCode(SC_OK);
        commandSource.updateForAudit(result);
        commandSource.setResult(toApiResultJsonSerializer.serializeResult(result));
        commandSource.setStatus(PROCESSED);
    }

    /**
     * Keeps the result for {@link #throwIfCommitted} only once the transaction reaches its COMMIT, that is, after the
     * command row was flushed with this request's version. A transaction that fails before then is rolled back, and its
     * result must never be published: another request may have processed the row meanwhile. A transaction that reaches
     * its COMMIT holds the lock on the command row until the commit ends, so when that commit fails and the row turns
     * out processed, it is this transaction's commit that processed it.
     */
    private static void keepResultOnceCommitting(CommandExecutionContext executionContext, CommandProcessingResult result) {
        // Inside an enclosing transaction nothing is stored on failure, so the result is never needed
        if (executionContext.enclosingTransaction() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void beforeCommit(boolean readOnly) {
                executionContext.setProcessedResult(result);
            }
        });
    }

    private void persistFinalErrorResult(CommandExecutionContext executionContext, RuntimeException mappable) {
        CommandSource commandSource = executionContext.commandSource();
        if (commandSource == null) {
            return;
        }
        ErrorInfo errorInfo = commandSourceService.generateErrorInfo(mappable);
        if (!executionContext.enclosingTransaction()) {
            try {
                storeErrorResult(executionContext, mappable, errorInfo);
            } catch (RuntimeException e) {
                if (!isOptimisticLockFailure(e)) {
                    publishHookErrorEvent(executionContext.wrapper(), executionContext.command(), errorInfo);
                    throw e;
                }
                throwIfCommitted(executionContext, e);
            }
        }
        publishHookErrorEvent(executionContext.wrapper(), executionContext.command(), errorInfo);
    }

    private void storeErrorResult(CommandExecutionContext executionContext, RuntimeException mappable, ErrorInfo errorInfo) {
        CommandSource commandSource = executionContext.commandSource();
        Integer statusCode = errorInfo.getStatusCode();
        commandSource.setResultStatusCode(statusCode);
        commandSource.setResult(errorInfo.getMessage());
        if (statusCode != SC_OK) {
            commandSource.setStatus(ERROR);
        }
        if (!saveAsRecoverableError(executionContext, mappable)) {
            commandSourceService.saveResult(commandSource);
        }
    }

    /**
     * The command row is versioned, and the failure is stored with the version this request read. A version conflict
     * means the row was written since: when the commit of the command's transaction failed, the transaction may have
     * committed anyway (for example, the acknowledgement of a successful COMMIT was lost with the connection). If the
     * row is processed, the command did run: answer with its stored result, as a retry with the same idempotency key
     * would, instead of reporting a failure.
     * <p>
     * Only the hook event is published again. The other {@code afterCommit} callbacks of the failed transaction (for
     * example, notifications and cache eviction) do not run.
     */
    private void throwIfCommitted(CommandExecutionContext executionContext, RuntimeException conflict) {
        CommandSource current = commandSourceService.getCommandSource(executionContext.commandSource().getId());
        if (!current.isProcessed()) {
            log.warn("Command source {} changed while its failure was being stored, leaving it as {}", current.getId(),
                    current.getStatusEnum(), conflict);
            return;
        }
        log.warn("Command source {} was committed although its transaction reported a failure, returning its stored result",
                current.getId(), conflict);
        CommandProcessingResult processedResult = executionContext.processedResult();
        if (processedResult != null) {
            processedResult.setRollbackTransaction(null);
            publishHookEvent(executionContext.wrapper().entityName(), executionContext.wrapper().actionName(), executionContext.command(),
                    processedResult);
        }
        throw new IdempotentCommandProcessSucceedException(executionContext.wrapper(), current.getIdempotencyKey(), current);
    }

    private boolean saveAsRecoverableError(CommandExecutionContext executionContext, RuntimeException mappable) {
        CommandSource commandSource = executionContext.commandSource();
        try {
            if (recoverableErrorClassifier.isRecoverable(mappable)) {
                commandSourceService.saveRecoverableErrorResult(commandSource);
                return true;
            }
        } catch (RuntimeException e) {
            if (isOptimisticLockFailure(e)) {
                throw e;
            }
            log.warn("Could not free idempotency key {} after a recoverable error, storing the failure under the original key",
                    commandSource.getIdempotencyKey(), e);
        }
        return false;
    }

    private static boolean isOptimisticLockFailure(Throwable throwable) {
        return ExceptionUtils.getThrowableList(throwable).stream()
                .anyMatch(t -> t instanceof OptimisticLockingFailureException || t instanceof jakarta.persistence.OptimisticLockException
                        || t instanceof org.eclipse.persistence.exceptions.OptimisticLockException);
    }

    private void storeCommandIdInContext(CommandSource savedCommandSource) {
        if (savedCommandSource.getId() == null) {
            throw new IllegalStateException("Command source not saved");
        }
        // Idempotency filters and retry need this
        fineractRequestContextHolder.setAttribute(COMMAND_SOURCE_ID, savedCommandSource.getId());
    }

    private void publishHookErrorEvent(CommandWrapper wrapper, JsonCommand command, ErrorInfo errorInfo) {
        try {
            publishHookEvent(wrapper.entityName(), wrapper.actionName(), command, errorInfo);
        } catch (Exception e) {
            log.error("Failed to publish hook error event for entity: {}, action: {}", wrapper.entityName(), wrapper.actionName(), e);
        }
    }

    private void exceptionWhenTheRequestAlreadyProcessed(CommandWrapper wrapper, String idempotencyKey, boolean retry,
            Class<?> lastAttemptFailure) {
        CommandSource command = commandSourceService.findCommandSource(wrapper, idempotencyKey);
        if (command == null) {
            return;
        }
        CommandProcessingResultType status = CommandProcessingResultType.fromInt(command.getStatus());
        switch (status) {
            case UNDER_PROCESSING -> {
                Class<?> lastExecutionExceptionClass = retryConfigurationAssembler.getLastException();
                if (lastExecutionExceptionClass == null) {
                    lastExecutionExceptionClass = lastAttemptFailure;
                }
                if (lastExecutionExceptionClass == null
                        || IdempotentCommandProcessUnderProcessingException.class.isAssignableFrom(lastExecutionExceptionClass)) {
                    if (isAbandoned(command)) {
                        log.error(
                                "Idempotency key {} has been under processing since {}, longer than the {} it is given; the command "
                                        + "that claimed it never recorded an outcome",
                                idempotencyKey, command.getMadeOnDate(), claimTimeout());
                        throw new IdempotentCommandProcessAbandonedException(wrapper, idempotencyKey);
                    }
                    throw new IdempotentCommandProcessUnderProcessingException(wrapper, idempotencyKey);
                }
            }
            case PROCESSED -> throw new IdempotentCommandProcessSucceedException(wrapper, idempotencyKey, command);
            case ERROR -> {
                if (!retry) {
                    throw new IdempotentCommandProcessFailedException(wrapper, idempotencyKey, command);
                }
            }
            default -> {
            }
        }
    }

    /**
     * Whether a command of another request has been under processing for longer than the claim timeout.
     * <p>
     * A command row stays under processing for good when nothing records how the command ended: the process died after
     * the row was written, or the acknowledgement of that write was lost and the request gave up. A repeat with the
     * same idempotency key would then be told to come back later for ever. Nothing in the row tells such a command from
     * one that is still running, so its age decides, as in the new command processing, and with the same setting
     * ({@code fineract.command.idempotency.claim-timeout}). The key is refused, not released: the command may have
     * reached the database before whatever stopped it.
     * <p>
     * With no timeout configured (zero or empty) no command is treated as abandoned.
     */
    private boolean isAbandoned(CommandSource command) {
        Duration timeout = claimTimeout();
        OffsetDateTime claimedAt = command.getMadeOnDate();
        if (timeout == null || timeout.isZero() || timeout.isNegative() || claimedAt == null) {
            return false;
        }
        return claimedAt.isBefore(DateUtils.getAuditOffsetDateTime().minus(timeout));
    }

    private Duration claimTimeout() {
        FineractProperties.FineractCommandProperties command = fineractProperties.getCommand();
        if (command == null || command.getIdempotency() == null) {
            return null;
        }
        return command.getIdempotency().getClaimTimeout();
    }

    private void setIdempotencyKeyStoreFlag(boolean flag) {
        fineractRequestContextHolder.setAttribute(IDEMPOTENCY_KEY_STORE_FLAG, flag);
    }

    private static final class CommandExecutionContext {

        private final CommandWrapper wrapper;
        private final JsonCommand command;
        private final boolean approvedByChecker;
        private CommandSource commandSource;
        private boolean enclosingTransaction;
        private Class<?> lastAttemptFailure;
        private CommandProcessingResult processedResult;

        private CommandExecutionContext(CommandWrapper wrapper, JsonCommand command, boolean approvedByChecker) {
            this.wrapper = wrapper;
            this.command = command;
            this.approvedByChecker = approvedByChecker;
        }

        Long savedCommandSourceId() {
            return commandSource == null ? null : commandSource.getId();
        }

        Class<?> lastAttemptFailure() {
            return lastAttemptFailure;
        }

        void setLastAttemptFailure(Class<?> lastAttemptFailure) {
            this.lastAttemptFailure = lastAttemptFailure;
        }

        /**
         * The result of the current attempt, set once its transaction reaches its COMMIT. It is published if that
         * commit failed and the transaction turns out to have committed anyway.
         */
        CommandProcessingResult processedResult() {
            return processedResult;
        }

        void setProcessedResult(CommandProcessingResult processedResult) {
            this.processedResult = processedResult;
        }

        CommandWrapper wrapper() {
            return wrapper;
        }

        JsonCommand command() {
            return command;
        }

        boolean approvedByChecker() {
            return approvedByChecker;
        }

        CommandSource commandSource() {
            return commandSource;
        }

        void setCommandSource(CommandSource commandSource) {
            this.commandSource = commandSource;
        }

        boolean enclosingTransaction() {
            return enclosingTransaction;
        }

        void setEnclosingTransaction(boolean enclosingTransaction) {
            this.enclosingTransaction = enclosingTransaction;
        }
    }

    private NewCommandSourceHandler findCommandHandler(final CommandWrapper wrapper) {
        NewCommandSourceHandler handler;

        if (wrapper.isDatatableResource()) {
            if (wrapper.isCreateDatatable()) {
                handler = applicationContext.getBean("createDatatableCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isDeleteDatatable()) {
                handler = applicationContext.getBean("deleteDatatableCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isUpdateDatatable()) {
                handler = applicationContext.getBean("updateDatatableCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isCreate()) {
                handler = applicationContext.getBean("createDatatableEntryCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isUpdateMultiple()) {
                handler = applicationContext.getBean("updateOneToManyDatatableEntryCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isUpdateOneToOne()) {
                handler = applicationContext.getBean("updateOneToOneDatatableEntryCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isDeleteMultiple()) {
                handler = applicationContext.getBean("deleteOneToManyDatatableEntryCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isDeleteOneToOne()) {
                handler = applicationContext.getBean("deleteOneToOneDatatableEntryCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isRegisterDatatable()) {
                handler = applicationContext.getBean("registerDatatableCommandHandler", NewCommandSourceHandler.class);
            } else {
                throw new UnsupportedCommandException(wrapper.commandName());
            }
        } else if (wrapper.isNoteResource()) {
            if (wrapper.isCreate()) {
                handler = applicationContext.getBean("createNoteCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isUpdate()) {
                handler = applicationContext.getBean("updateNoteCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isDelete()) {
                handler = applicationContext.getBean("deleteNoteCommandHandler", NewCommandSourceHandler.class);
            } else {
                throw new UnsupportedCommandException(wrapper.commandName());
            }
        } else if (wrapper.isSurveyResource()) {
            if (wrapper.isRegisterSurvey()) {
                handler = applicationContext.getBean("registerSurveyCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isFullFilSurvey()) {
                handler = applicationContext.getBean("fullFilSurveyCommandHandler", NewCommandSourceHandler.class);
            } else {
                throw new UnsupportedCommandException(wrapper.commandName());
            }
        } else if (wrapper.isLoanDisburseDetailResource()) {
            if (wrapper.isUpdateDisbursementDate()) {
                handler = applicationContext.getBean("updateLoanDisburseDateCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.addAndDeleteDisbursementDetails()) {
                handler = applicationContext.getBean("addAndDeleteLoanDisburseDetailsCommandHandler", NewCommandSourceHandler.class);
            } else {
                throw new UnsupportedCommandException(wrapper.commandName());
            }
        } else if (wrapper.isInterestPauseResource()) {
            if (wrapper.isInterestPauseCreateResource()) {
                handler = applicationContext.getBean("createInterestPauseCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isInterestPauseUpdateResource()) {
                handler = applicationContext.getBean("updateInterestPauseCommandHandler", NewCommandSourceHandler.class);
            } else if (wrapper.isInterestPauseDeleteResource()) {
                handler = applicationContext.getBean("deleteInterestPauseCommandHandler", NewCommandSourceHandler.class);
            } else {
                throw new UnsupportedCommandException(wrapper.commandName());
            }
        } else {
            handler = commandHandlerProvider.getHandler(wrapper.entityName(), wrapper.actionName());
        }

        return handler;
    }

    @Override
    public boolean validateRollbackCommand(final CommandWrapper commandWrapper, final AppUser user) {
        user.validateHasPermissionTo(commandWrapper.getTaskPermissionName());
        boolean isMakerChecker = configurationDomainService.isMakerCheckerEnabledForTask(commandWrapper.taskPermissionName());
        return isMakerChecker && !user.isCheckerSuperUser();
    }

    protected void publishHookEvent(final String entityName, final String actionName, JsonCommand command, final Object result) {
        try {
            final AppUser appUser = context.authenticatedUser(CommandWrapper.wrap(actionName, entityName, null, null));

            final HookEventSource hookEventSource = new HookEventSource(entityName, actionName);

            // TODO: Add support for publishing array events
            if (command.json() != null) {
                Type type = new TypeToken<Map<String, Object>>() {

                }.getType();

                Map<String, Object> myMap;

                try {
                    myMap = gson.fromJson(command.json(), type);
                } catch (Exception e) {
                    throw new PlatformApiDataValidationException("error.msg.invalid.json", "The provided JSON is invalid.",
                            new ArrayList<>(), e);
                }

                Map<String, Object> reqmap = new HashMap<>();
                reqmap.put("entityName", entityName);
                reqmap.put("actionName", actionName);
                reqmap.put("createdBy", context.authenticatedUser().getId());
                reqmap.put("createdByName", context.authenticatedUser().getUsername());
                reqmap.put("createdByFullName", context.authenticatedUser().getDisplayName());

                reqmap.put("request", myMap);
                if (result instanceof CommandProcessingResult) {
                    CommandProcessingResult resultCopy = CommandProcessingResult
                            .fromCommandProcessingResult((CommandProcessingResult) result);

                    reqmap.put("officeId", resultCopy.getOfficeId());
                    reqmap.put("clientId", resultCopy.getClientId());
                    resultCopy.setOfficeId(null);
                    reqmap.put("response", resultCopy);
                } else if (result instanceof ErrorInfo ex) {
                    reqmap.put("status", "Exception");

                    Map<String, Object> errorMap = null;

                    try {
                        errorMap = gson.fromJson(ex.getMessage(), type);
                    } catch (Exception e) {
                        log.debug("Error message is not a JSON object, sending it as is", e);
                    }

                    if (errorMap == null) {
                        errorMap = new HashMap<>();
                        errorMap.put("errorMessage", ex.getMessage());
                    }

                    errorMap.put("errorCode", ex.getErrorCode());
                    errorMap.put("statusCode", ex.getStatusCode());

                    reqmap.put("response", errorMap);
                }

                reqmap.put("timestamp", Instant.now().toString());

                final String serializedResult = toApiJsonSerializer.serialize(reqmap);

                final HookEvent applicationEvent = new HookEvent(hookEventSource, serializedResult, appUser,
                        ThreadLocalContextUtil.getContext());

                eventPublisher.publishEvent(applicationEvent);
            }
        } catch (Exception e) {
            log.error("Failed to publish hook event for entity: {}, action: {}", entityName, actionName, e);
        }
    }
}
