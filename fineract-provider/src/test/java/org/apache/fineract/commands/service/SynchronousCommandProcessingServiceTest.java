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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.apache.fineract.batch.exception.ErrorInfo;
import org.apache.fineract.commands.configuration.RetryConfigurationAssembler;
import org.apache.fineract.commands.domain.CommandProcessingResultType;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.exception.RollbackTransactionNotApprovedException;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.commands.provider.CommandHandlerProvider;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.BatchRequestContextHolder;
import org.apache.fineract.infrastructure.core.domain.FineractRequestContextHolder;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessAbandonedException;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessSucceedException;
import org.apache.fineract.infrastructure.core.exception.IdempotentCommandProcessUnderProcessingException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.TransactionBoundApplicationEventPublisher;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.springframework.context.ApplicationContext;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.orm.jpa.JpaOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public class SynchronousCommandProcessingServiceTest {

    private static final String IDK = "idk";
    private CommandWrapper commandWrapper;
    private JsonCommand jsonCommand;
    private AppUser appUser;
    private NewCommandSourceHandler failingHandler;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private ApplicationContext applicationContext;
    @Mock
    private TransactionBoundApplicationEventPublisher eventPublisher;
    @Mock
    private ToApiJsonSerializer<Map<String, Object>> toApiJsonSerializer;
    @Mock
    private ToApiJsonSerializer<CommandProcessingResult> toApiResultJsonSerializer;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private CommandHandlerProvider commandHandlerProvider;
    @Mock
    private IdempotencyKeyResolver idempotencyKeyResolver;
    @Mock
    private CommandSourceService commandSourceService;

    @Mock
    private RetryRegistry retryRegistry;

    @Mock
    private FineractProperties fineractProperties;

    @Mock
    private RetryConfigurationAssembler retryConfigurationAssembler;

    @Mock
    private RecoverableErrorClassifier recoverableErrorClassifier;

    @Spy
    private FineractRequestContextHolder fineractRequestContextHolder;

    @InjectMocks
    private SynchronousCommandProcessingService underTest;

    @Mock
    private HttpServletRequest request;

    @BeforeEach
    public void setup() {
        MockitoAnnotations.openMocks(this);
        RequestContextHolder.resetRequestAttributes();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        ErrorInfo errorInfo = mock(ErrorInfo.class);
        when(errorInfo.getMessage()).thenReturn("Failed");
        when(errorInfo.getStatusCode()).thenReturn(500);
        when(commandSourceService.generateErrorInfo(any())).thenReturn(errorInfo);

        FineractProperties.RetryProperties settings = new FineractProperties.RetryProperties();
        settings.setInstances(new FineractProperties.RetryProperties.InstancesProperties());
        settings.getInstances().setExecuteCommand(new FineractProperties.RetryProperties.InstancesProperties.ExecuteCommandProperties());
        settings.getInstances().getExecuteCommand().setMaxAttempts(3);
        settings.getInstances().getExecuteCommand().setWaitDuration(Duration.ofMillis(1));
        settings.getInstances().getExecuteCommand().setEnableExponentialBackoff(false);
        settings.getInstances().getExecuteCommand()
                .setRetryExceptions(new Class[] { RetryException.class, IdempotentCommandProcessUnderProcessingException.class });
        when(fineractProperties.getRetry()).thenReturn(settings);
        when(retryRegistry.retry(anyString(), any(RetryConfig.class)))
                .thenAnswer(i -> Retry.of((String) i.getArgument(0), (RetryConfig) i.getArgument(1)));

        var impl = new RetryConfigurationAssembler(retryRegistry, fineractProperties, fineractRequestContextHolder);
        var retry = impl.getRetryConfigurationForExecuteCommand();
        when(retryConfigurationAssembler.getRetryConfigurationForExecuteCommand()).thenReturn(retry);

        when(commandSourceService.processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any())).thenAnswer(invocation -> {
                    NewCommandSourceHandler handler = invocation.getArgument(0);
                    JsonCommand command = invocation.getArgument(1);
                    CommandSource commandSource = invocation.getArgument(2);
                    BiConsumer<CommandSource, CommandProcessingResult> resultUpdater = invocation.getArgument(5);

                    CommandProcessingResult result = handler.processCommand(command);
                    resultUpdater.accept(commandSource, result);
                    return new CommandSourceService.CommandExecutionResult(result, commandSource);
                });
    }

    @AfterEach
    public void teardown() {
        reset(context);
        reset(applicationContext);
        reset(toApiJsonSerializer);
        reset(toApiResultJsonSerializer);
        reset(configurationDomainService);
        reset(commandHandlerProvider);
        reset(idempotencyKeyResolver);
        reset(commandSourceService);
        reset(retryConfigurationAssembler);
        ThreadLocalContextUtil.reset();
        reset(recoverableErrorClassifier);
    }

    @Test
    public void testExecuteCommandSuccessAfter2Fails() {
        CommandWrapper commandWrapper = getCommandWrapper();

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenThrow(new RetryException()).thenThrow(new RetryException())
                .thenReturn(commandProcessingResult);

        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(null);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);
        when(commandSource.getStatus()).thenReturn(CommandProcessingResultType.PROCESSED.getValue());
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        CommandProcessingResult actualCommandProcessingResult = underTest.executeCommand(commandWrapper, jsonCommand, false);

        verify(commandSource).setStatus(CommandProcessingResultType.PROCESSED);
        assertEquals(commandProcessingResult, actualCommandProcessingResult);
        verify(commandSourceService, never()).generateErrorInfo(any());
    }

    /**
     * Test that an instance picked up an already under processing command. We assume that during retry timeouts it
     * stays in the same status therefor it should fail after reaching max retry count.
     */
    @Test
    public void executeCommandShouldFailAfterRetriesWithIdempotentCommandProcessUnderProcessingException() {
        CommandWrapper commandWrapper = Mockito.mock(CommandWrapper.class);
        when(commandWrapper.isDatatableResource()).thenReturn(false);
        when(commandWrapper.isNoteResource()).thenReturn(false);
        when(commandWrapper.isSurveyResource()).thenReturn(false);
        when(commandWrapper.isLoanDisburseDetailResource()).thenReturn(false);

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenReturn(commandProcessingResult);

        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);

        when(commandSourceService.findCommandSource(any(), any())).thenReturn(commandSource);

        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);
        when(commandSourceService.saveResult(commandSource)).thenReturn(commandSource);
        when(commandSource.getStatus()).thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue());
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        when(retryConfigurationAssembler.getLastException()).thenReturn(null)
                .thenAnswer((i) -> IdempotentCommandProcessUnderProcessingException.class)
                .thenAnswer((i) -> IdempotentCommandProcessUnderProcessingException.class);

        assertThrows(IdempotentCommandProcessUnderProcessingException.class,
                () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        verify(commandSource, times(3)).getStatus();
        verify(commandSourceService, times(0)).generateErrorInfo(any());
        verify(commandSourceService, times(0)).saveResult(commandSource);
    }

    /**
     * Test that an instance picked up an already under processing command. We assume that during retry timeouts it is
     * moved out from retry and the process can pick it up. We expect 2 fails then the third time the command is
     * processable.
     */
    @Test
    public void executeCommandShouldPassAfter1retryFailsByIdempotentCommandProcessUnderProcessingException() {
        CommandWrapper commandWrapper = Mockito.mock(CommandWrapper.class);
        when(commandWrapper.isDatatableResource()).thenReturn(false);
        when(commandWrapper.isNoteResource()).thenReturn(false);
        when(commandWrapper.isSurveyResource()).thenReturn(false);
        when(commandWrapper.isLoanDisburseDetailResource()).thenReturn(false);

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenReturn(commandProcessingResult);

        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);

        when(commandSourceService.findCommandSource(any(), any())).thenReturn(commandSource);

        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);
        when(commandSource.getStatus()).thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue()) //
                .thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue()) //
                // Is it possible???
                .thenReturn(CommandProcessingResultType.AWAITING_APPROVAL.getValue()) //
        ;
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        when(retryConfigurationAssembler.getLastException()).thenReturn(null)
                .thenAnswer((i) -> IdempotentCommandProcessUnderProcessingException.class);

        CommandProcessingResult actualCommandProcessingResult = underTest.executeCommand(commandWrapper, jsonCommand, false);

        verify(commandSource, times(3)).getStatus();
        verify(commandSourceService, times(0)).generateErrorInfo(any());
        verify(commandSource).setStatus(CommandProcessingResultType.PROCESSED);
        assertEquals(actualCommandProcessingResult, commandProcessingResult);
    }

    /**
     * Test that an instance picked up a new command. During first processing, we expect a retryable exception to
     * happen, but commandSource should have already UNDER_PROCESSING status. We should try to reprocess. After 2nd time
     * fail, status should be still the same. On 3rd try it should result no error.
     */
    @Test
    public void executeCommandShouldPassAfter2RetriesOnRetryExceptionAndWithStuckStatus() {
        CommandWrapper commandWrapper = Mockito.mock(CommandWrapper.class);
        when(commandWrapper.isDatatableResource()).thenReturn(false);
        when(commandWrapper.isNoteResource()).thenReturn(false);
        when(commandWrapper.isSurveyResource()).thenReturn(false);
        when(commandWrapper.isLoanDisburseDetailResource()).thenReturn(false);

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand))
                // first time
                .thenThrow(new RetryException())
                // look like stuck and fails
                .thenThrow(new RetryException())
                // look like stuck and pass
                .thenReturn(commandProcessingResult);

        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);

        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);

        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        when(commandSourceService.findCommandSource(any(), any())).thenReturn(null) // simulate new Command
                .thenReturn(commandSource) // simulate stuck Command
                .thenReturn(commandSource); // simulate stuck Command

        when(commandSource.getStatus())
                // on first hit we don't have a command source because it is new.
                // on 2nd hit we have a stuck one
                .thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue()) //
                .thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue()); //

        when(retryConfigurationAssembler.getLastException()).thenAnswer((i) -> RetryException.class)
                .thenAnswer((i) -> RetryException.class);

        CommandProcessingResult actualCommandProcessingResult = underTest.executeCommand(commandWrapper, jsonCommand, false);

        verify(commandSource, times(2)).getStatus();
        verify(commandSourceService, never()).generateErrorInfo(any());
        verify(commandSource).setStatus(CommandProcessingResultType.PROCESSED);
        assertEquals(actualCommandProcessingResult, commandProcessingResult);
    }

    /**
     * Another request left its command under processing for longer than the claim timeout: it never recorded an outcome
     * and never will. A repeat with the same key is refused at once instead of being told to come back later, and the
     * row is left as it is.
     */
    @Test
    public void repeatOfACommandUnderProcessingLongerThanTheClaimTimeoutIsRefused() {
        claimTimeout(Duration.ofMinutes(10));
        CommandWrapper wrapper = mock(CommandWrapper.class);
        JsonCommand command = commandOfANewRequest();
        CommandSource abandoned = underProcessingSince(wrapper, OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(11));

        IdempotentCommandProcessAbandonedException exception = assertThrows(IdempotentCommandProcessAbandonedException.class,
                () -> underTest.executeCommand(wrapper, command, false));

        assertEquals(IDK, exception.getIdempotencyKey());
        assertTrue(exception.getResponse().contains("never finished"), "The answer has to say why the key cannot be used");
        verify(abandoned, times(1)).getStatus(); // answered on the first attempt, not retried
        verify(commandSourceService, never()).saveInitial(any(), any(), any(), any());
        verify(commandSourceService, never()).saveResult(any(CommandSource.class));
        verify(commandSourceService, never()).generateErrorInfo(any());
        verifyNoInteractions(commandHandlerProvider);
    }

    /** Within the claim timeout the other request may still be running, so the repeat is told to come back later. */
    @Test
    public void repeatOfACommandUnderProcessingWithinTheClaimTimeoutIsStillUnderProcessing() {
        claimTimeout(Duration.ofMinutes(10));
        CommandWrapper wrapper = mock(CommandWrapper.class);
        JsonCommand command = commandOfANewRequest();
        CommandSource running = underProcessingSince(wrapper, OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));

        assertThrows(IdempotentCommandProcessUnderProcessingException.class, () -> underTest.executeCommand(wrapper, command, false));

        verify(running, times(3)).getStatus(); // retried as before
        verify(commandSourceService, never()).saveInitial(any(), any(), any(), any());
        verifyNoInteractions(commandHandlerProvider);
    }

    /** Zero or an empty value switches the timeout off: however old the command is, the repeat is told to come back. */
    @Test
    public void withoutAClaimTimeoutAnOldCommandUnderProcessingIsNeverRefused() {
        for (Duration off : new Duration[] { Duration.ZERO, null }) {
            claimTimeout(off);
            CommandWrapper wrapper = mock(CommandWrapper.class);
            JsonCommand command = commandOfANewRequest();
            underProcessingSince(wrapper, OffsetDateTime.now(ZoneOffset.UTC).minusDays(1));

            assertThrows(IdempotentCommandProcessUnderProcessingException.class, () -> underTest.executeCommand(wrapper, command, false),
                    "claim timeout " + off);
        }
    }

    /**
     * The claim timeout is about commands of other requests. A request that retries its own command after a retryable
     * failure goes on, however long ago the command row was written.
     */
    @Test
    public void retryOfTheRequestsOwnCommandIsNotRefusedByTheClaimTimeout() {
        claimTimeout(Duration.ofMinutes(10));
        CommandWrapper wrapper = mock(CommandWrapper.class);
        JsonCommand command = commandOfANewRequest();
        long commandId = 1L;
        CommandProcessingResult result = mock(CommandProcessingResult.class);
        NewCommandSourceHandler handler = mock(NewCommandSourceHandler.class);
        when(handler.processCommand(command)).thenThrow(new RetryException()).thenReturn(result);
        when(commandHandlerProvider.getHandler(any(), any())).thenReturn(handler);
        when(idempotencyKeyResolver.resolve(wrapper)).thenReturn(IDK);
        AppUser user = mock(AppUser.class);
        when(context.authenticatedUser(any(CommandWrapper.class))).thenReturn(user);
        CommandSource own = mock(CommandSource.class);
        when(own.getId()).thenReturn(commandId);
        when(own.getIdempotencyKey()).thenReturn(IDK);
        when(own.getStatus()).thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue());
        when(own.getMadeOnDate()).thenReturn(OffsetDateTime.now(ZoneOffset.UTC).minusHours(1));
        when(commandSourceService.saveInitial(wrapper, command, user, IDK)).thenReturn(own);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(own);
        when(commandSourceService.findCommandSource(any(), any())).thenReturn(null).thenReturn(own);
        when(retryConfigurationAssembler.getLastException()).thenAnswer(i -> RetryException.class);

        CommandProcessingResult actual = underTest.executeCommand(wrapper, command, false);

        assertEquals(result, actual);
        verify(own).setStatus(CommandProcessingResultType.PROCESSED);
    }

    private void claimTimeout(Duration timeout) {
        FineractProperties.FineractCommandIdempotencyProperties idempotency = new FineractProperties.FineractCommandIdempotencyProperties();
        idempotency.setClaimTimeout(timeout);
        FineractProperties.FineractCommandProperties command = new FineractProperties.FineractCommandProperties();
        command.setIdempotency(idempotency);
        when(fineractProperties.getCommand()).thenReturn(command);
    }

    /** A command that does not refer to an existing command row, so its idempotency key comes from the request. */
    private static JsonCommand commandOfANewRequest() {
        JsonCommand command = mock(JsonCommand.class);
        when(command.commandId()).thenReturn(null);
        return command;
    }

    /** The command row that another request wrote under the same idempotency key at the given time and never finished. */
    private CommandSource underProcessingSince(CommandWrapper wrapper, OffsetDateTime claimedAt) {
        when(idempotencyKeyResolver.resolve(wrapper)).thenReturn(IDK);
        CommandSource other = mock(CommandSource.class);
        when(other.getStatus()).thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue());
        when(other.getMadeOnDate()).thenReturn(claimedAt);
        when(commandSourceService.findCommandSource(wrapper, IDK)).thenReturn(other);
        return other;
    }

    @Test
    public void testExecuteCommandSuccess() {
        CommandWrapper commandWrapper = getCommandWrapper();

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenReturn(commandProcessingResult);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(null);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);
        when(commandSource.getStatus()).thenReturn(CommandProcessingResultType.PROCESSED.getValue());
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        CommandProcessingResult actualCommandProcessingResult = underTest.executeCommand(commandWrapper, jsonCommand, false);

        verify(commandSourceService).getCommandSource(commandId);
        verify(commandSource).setStatus(CommandProcessingResultType.PROCESSED);

        assertEquals(commandProcessingResult, actualCommandProcessingResult);
    }

    @Test
    public void testExecuteCommandFails() {
        CommandWrapper commandWrapper = getCommandWrapper();
        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(1L);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        RuntimeException runtimeException = new RuntimeException("foo");
        when(commandHandler.processCommand(jsonCommand)).thenThrow(runtimeException);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(null);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(appUser.getId()).thenReturn(1L);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);

        CommandSource initialCommandSource = Mockito.mock(CommandSource.class);

        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(initialCommandSource);

        assertThrows(RuntimeException.class, () -> {
            underTest.executeCommand(commandWrapper, jsonCommand, false);
        });

        verify(commandSourceService).getCommandSource(commandId);
        verify(commandSourceService).generateErrorInfo(runtimeException);
    }

    @Test
    public void failedCommandPublishesHookEventWithExceptionStatusAndErrorResponse() {
        Map<?, ?> payload = failCommandAndCaptureHookPayload(
                new ErrorInfo(404, 4001, "{\"developerMessage\":\"Not found\",\"errors\":[]}", null));

        assertEquals("Exception", payload.get("status"));
        Map<?, ?> response = (Map<?, ?>) payload.get("response");
        assertEquals("Not found", response.get("developerMessage"));
        assertEquals(4001, response.get("errorCode"));
        assertEquals(404, response.get("statusCode"));
    }

    @Test
    public void failedCommandPublishesHookEventWithErrorMessageThatIsNotJsonAsIs() {
        Map<?, ?> payload = failCommandAndCaptureHookPayload(new ErrorInfo(500, null, "Failed", null));

        assertEquals("Exception", payload.get("status"));
        Map<?, ?> response = (Map<?, ?>) payload.get("response");
        assertEquals("Failed", response.get("errorMessage"));
        assertEquals(500, response.get("statusCode"));
    }

    @Test
    public void failedCommandPublishesHookEventWhenErrorHasNoBody() {
        // ErrorHandler serializes a response without an entity to the JSON literal null
        Map<?, ?> payload = failCommandAndCaptureHookPayload(new ErrorInfo(500, null, "null", null));

        assertEquals("Exception", payload.get("status"));
        assertEquals(500, ((Map<?, ?>) payload.get("response")).get("statusCode"));
    }

    private Map<?, ?> failCommandAndCaptureHookPayload(ErrorInfo errorInfo) {
        CommandWrapper commandWrapper = getCommandWrapper();
        when(commandWrapper.entityName()).thenReturn("CLIENT");
        when(commandWrapper.actionName()).thenReturn("CREATE");

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);
        when(jsonCommand.json()).thenReturn("{\"firstname\":\"John\"}");

        RuntimeException failure = new RuntimeException("foo");
        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        when(commandHandler.processCommand(jsonCommand)).thenThrow(failure);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);
        when(commandSourceService.generateErrorInfo(failure)).thenReturn(errorInfo);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(null);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);
        when(context.authenticatedUser()).thenReturn(appUser);
        // Both serializers have the same erasure, so the constructor injection can swap them
        ReflectionTestUtils.setField(underTest, "toApiJsonSerializer", toApiJsonSerializer);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));

        assertEquals(failure, assertThrows(RuntimeException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false)));

        return singlePublishedHook();
    }

    @NonNull
    private static CommandWrapper getCommandWrapper() {
        CommandWrapper commandWrapper = Mockito.mock(CommandWrapper.class);
        when(commandWrapper.isDatatableResource()).thenReturn(false);
        when(commandWrapper.isNoteResource()).thenReturn(false);
        when(commandWrapper.isSurveyResource()).thenReturn(false);
        when(commandWrapper.isLoanDisburseDetailResource()).thenReturn(false);
        return commandWrapper;
    }

    @Test
    public void publishHookEventHandlesInvalidJson() {
        String entityName = "entity";
        String actionName = "action";
        JsonCommand command = Mockito.mock(JsonCommand.class);
        String invalidJson = "{ invalidJson }";

        when(command.json()).thenReturn(invalidJson);

        // Test that no exception is thrown (exceptions are caught and logged)
        assertDoesNotThrow(() -> {
            underTest.publishHookEvent(entityName, actionName, command, Object.class);
        });
    }

    private static final class RetryException extends RuntimeException {}

    @Test
    public void testExecuteCommandWithRetry() {
        CommandWrapper commandWrapper = getCommandWrapper();
        when(commandWrapper.isInterestPauseResource()).thenReturn(false);

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenThrow(new RetryException()).thenReturn(commandProcessingResult);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idempotencyKey = "test-idempotency-key";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idempotencyKey);

        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idempotencyKey)).thenReturn(null);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(appUser.getId()).thenReturn(1L);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idempotencyKey)).thenReturn(commandSource);

        // When fetching the command source after failure, return the same mock
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        // Execute the command
        CommandProcessingResult result = underTest.executeCommand(commandWrapper, jsonCommand, false);

        verify(commandSource, atLeast(1)).setResultStatusCode(200);
        verify(commandSource, atLeast(1)).updateForAudit(commandProcessingResult);
        verify(commandSource, atLeast(1)).setResult(any());
        verify(commandSource, atLeast(1)).setStatus(CommandProcessingResultType.PROCESSED);
        verify(commandSourceService, times(2)).processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any());
        verify(commandSource).setStatus(CommandProcessingResultType.PROCESSED);
        verify(commandSourceService, never()).generateErrorInfo(any());

        assertEquals(commandProcessingResult, result);
    }

    @Test
    public void testRetryWithoutRequestReusesTheCommandSourceItSaved() {
        RequestContextHolder.resetRequestAttributes();
        CommandWrapper commandWrapper = getCommandWrapper();
        when(commandWrapper.isInterestPauseResource()).thenReturn(false);

        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(null);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandHandler.processCommand(jsonCommand)).thenThrow(new RetryException()).thenReturn(commandProcessingResult);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn("first-key").thenReturn("second-key");

        long commandId = 77L;
        CommandSource saved = Mockito.mock(CommandSource.class);
        when(saved.getId()).thenReturn(commandId);
        when(saved.getIdempotencyKey()).thenReturn("first-key");
        when(saved.getStatus()).thenReturn(CommandProcessingResultType.UNDER_PROCESSING.getValue());

        AppUser appUser = Mockito.mock(AppUser.class);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, "first-key")).thenReturn(saved);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(saved);
        when(commandSourceService.saveResult(saved)).thenReturn(saved);
        when(commandSourceService.findCommandSource(commandWrapper, "first-key")).thenReturn(null).thenReturn(saved);

        CommandProcessingResult result = underTest.executeCommand(commandWrapper, jsonCommand, false);

        assertEquals(commandProcessingResult, result);
        verify(commandSourceService, times(1)).saveInitial(any(CommandWrapper.class), any(JsonCommand.class), any(AppUser.class),
                anyString());
        verify(idempotencyKeyResolver, times(1)).resolve(commandWrapper);
        verify(commandSourceService).getCommandSource(commandId);
        verify(commandSourceService, times(2)).processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                Mockito.eq(saved), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any());
        verify(commandSourceService, never()).generateErrorInfo(any());
    }

    @Test
    public void testExecuteCommandWithMaxRetryFailureStoresFinalErrorResult() {
        CommandWrapper commandWrapper = getCommandWrapper();
        when(commandWrapper.isInterestPauseResource()).thenReturn(false);

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenReturn(commandProcessingResult);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idempotencyKey = "test-idempotency-key";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idempotencyKey);

        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idempotencyKey)).thenReturn(null);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(appUser.getId()).thenReturn(1L);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idempotencyKey)).thenReturn(commandSource);

        RetryException persistentException = new RetryException();
        when(commandHandler.processCommand(jsonCommand)).thenThrow(persistentException);

        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        RetryException exception = assertThrows(RetryException.class, () -> {
            underTest.executeCommand(commandWrapper, jsonCommand, false);
        });

        assertEquals(persistentException, exception);

        verify(commandSourceService, times(3)).processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any());
        verify(commandSourceService, times(3)).getCommandSource(commandId);
        verify(commandSourceService).generateErrorInfo(persistentException);
        verify(commandSource).setResultStatusCode(500);
        verify(commandSource).setResult("Failed");
        verify(commandSource).setStatus(CommandProcessingResultType.ERROR);
        verify(commandSourceService).saveResult(commandSource);
    }

    @Test
    public void testMakerCheckerRollbackStoresAuditResultOutsideRolledBackCommandTransaction() {
        CommandWrapper commandWrapper = getCommandWrapper();
        when(commandWrapper.isInterestPauseResource()).thenReturn(false);

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        String idempotencyKey = "test-idempotency-key";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idempotencyKey);

        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idempotencyKey)).thenReturn(null);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(appUser.getId()).thenReturn(1L);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);

        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idempotencyKey)).thenReturn(commandSource);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        RollbackTransactionNotApprovedException rollbackException = new RollbackTransactionNotApprovedException(commandId, 99L);
        ErrorInfo makerCheckerErrorInfo = mock(ErrorInfo.class);
        when(makerCheckerErrorInfo.getMessage()).thenReturn("maker-checker-result");
        when(makerCheckerErrorInfo.getStatusCode()).thenReturn(200);
        when(commandSourceService.processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any())).thenThrow(rollbackException);
        when(commandSourceService.generateErrorInfo(rollbackException)).thenReturn(makerCheckerErrorInfo);

        RollbackTransactionNotApprovedException actual = assertThrows(RollbackTransactionNotApprovedException.class,
                () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        assertEquals(rollbackException, actual);
        verify(commandSource).setResultStatusCode(200);
        verify(commandSource).setResult("maker-checker-result");
        verify(commandSourceService).saveResult(commandSource);
        verify(commandSourceService).generateErrorInfo(rollbackException);
    }

    /**
     * Test that when running inside an enclosing batch transaction, hook events are NOT published immediately but
     * deferred to afterCommit. This prevents webhooks (e.g. SMS notifications) from firing for commands that are
     * subsequently rolled back when a later command in the batch fails.
     */
    @Test
    public void testHookEventDeferredInEnclosingTransaction() {
        CommandWrapper commandWrapper = getCommandWrapper();

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenReturn(commandProcessingResult);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(null);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);
        when(commandSourceService.saveResult(commandSource)).thenReturn(commandSource);
        when(commandSource.getStatus()).thenReturn(CommandProcessingResultType.PROCESSED.getValue());

        // Simulate enclosing batch transaction with active synchronization
        BatchRequestContextHolder.setIsEnclosingTransaction(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            underTest.executeCommand(commandWrapper, jsonCommand, false);

            // The hook event should be deferred via TransactionSynchronization registered on the current transaction
            assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
            // Verify hook event was NOT published immediately (deferred to afterCommit)
            verify(eventPublisher, never()).publishEvent(any());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            BatchRequestContextHolder.resetIsEnclosingTransaction();
        }
    }

    /**
     * Test that when NOT in an enclosing transaction, no TransactionSynchronization is registered. The code takes the
     * immediate path (not the deferred path), preserving existing behaviour for non-batch single-request commands.
     */
    @Test
    public void testHookEventNotDeferredOutsideEnclosingTransaction() {
        CommandWrapper commandWrapper = getCommandWrapper();

        long commandId = 1L;
        JsonCommand jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(commandId);
        when(jsonCommand.json()).thenReturn(null); // null causes publishHookEvent to exit early; avoids mocking the
                                                   // full hook-serialisation chain

        NewCommandSourceHandler commandHandler = Mockito.mock(NewCommandSourceHandler.class);
        CommandProcessingResult commandProcessingResult = Mockito.mock(CommandProcessingResult.class);
        when(commandProcessingResult.isRollbackTransaction()).thenReturn(false);
        when(commandHandler.processCommand(jsonCommand)).thenReturn(commandProcessingResult);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(commandHandler);

        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        String idk = "idk";
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(idk);
        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(commandId);
        when(commandSourceService.findCommandSource(commandWrapper, idk)).thenReturn(null);
        when(commandSourceService.getCommandSource(commandId)).thenReturn(commandSource);

        AppUser appUser = Mockito.mock(AppUser.class);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, idk)).thenReturn(commandSource);
        when(commandSourceService.saveResult(commandSource)).thenReturn(commandSource);
        when(commandSource.getStatus()).thenReturn(CommandProcessingResultType.PROCESSED.getValue());

        // Not in enclosing transaction (default)
        BatchRequestContextHolder.resetIsEnclosingTransaction();

        underTest.executeCommand(commandWrapper, jsonCommand, false);

        // The deferred path was not taken: no TransactionSynchronization should have been registered.
        assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
    }

    @Test
    public void recoverableFailure_savesErrorThroughRenamingSave() {
        CommandSource commandSource = failingCommand(null);
        PlatformApiDataValidationException failure = activationInFuture();
        when(recoverableErrorClassifier.isRecoverable(failure)).thenReturn(true);

        assertThrows(PlatformApiDataValidationException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        verify(recoverableErrorClassifier).isRecoverable(failure);
        verify(commandSource).setResultStatusCode(400);
        verify(commandSource).setStatus(CommandProcessingResultType.ERROR);
        verify(commandSourceService).saveRecoverableErrorResult(commandSource);
        verify(commandSourceService, never()).saveResult(commandSource);
    }

    @Test
    public void nonRecoverableFailure_keepsKeyThroughPlainSave() {
        CommandSource commandSource = failingCommand(null);
        PlatformApiDataValidationException failure = activationInFuture();
        when(recoverableErrorClassifier.isRecoverable(failure)).thenReturn(false);

        assertThrows(PlatformApiDataValidationException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        verify(commandSource).setStatus(CommandProcessingResultType.ERROR);
        verify(commandSourceService).saveResult(commandSource);
        verify(commandSourceService, never()).saveRecoverableErrorResult(any());
        verify(commandSource, never()).setIdempotencyKey(anyString());
    }

    @Test
    public void recoverableFailureInsideEnclosingTransaction_savesNothing() {
        CommandSource commandSource = failingCommand(null);
        activationInFuture();
        when(recoverableErrorClassifier.isRecoverable(any())).thenReturn(true);
        when(commandSourceService.getInitialCommandSource(commandWrapper, jsonCommand, appUser, IDK)).thenReturn(commandSource);

        BatchRequestContextHolder.setIsEnclosingTransaction(true);
        try {
            assertThrows(PlatformApiDataValidationException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false));
        } finally {
            BatchRequestContextHolder.resetIsEnclosingTransaction();
        }

        verify(commandSourceService).getInitialCommandSource(commandWrapper, jsonCommand, appUser, IDK);
        verify(commandSourceService, never()).saveInitial(any(), any(), any(), anyString());
        verify(commandSourceService, never()).saveResult(any(CommandSource.class));
        verify(commandSourceService, never()).saveRecoverableErrorResult(any());
        verifyNoInteractions(recoverableErrorClassifier);
    }

    @Test
    public void recoverableFailureWhileApprovingMakerRow_renamesMakerKey() {
        long makerCommandId = 7L;
        CommandSource commandSource = failingCommand(makerCommandId);
        when(commandSourceService.getCommandSource(makerCommandId)).thenReturn(commandSource);
        activationInFuture();
        when(recoverableErrorClassifier.isRecoverable(any())).thenReturn(true);

        assertThrows(PlatformApiDataValidationException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, true));

        verify(commandSourceService, never()).saveInitial(any(), any(), any(), any());
        verify(commandSource).setStatus(CommandProcessingResultType.ERROR);
        verify(commandSourceService).saveRecoverableErrorResult(commandSource);
        verify(commandSourceService, never()).saveResult(any(CommandSource.class));
    }

    @Test
    public void classifierFailure_fallsBackToPlainSaveAndKeepsOriginalError() {
        CommandSource commandSource = failingCommand(null);
        PlatformApiDataValidationException failure = activationInFuture();
        when(recoverableErrorClassifier.isRecoverable(failure)).thenThrow(new IllegalStateException("config lookup failed"));

        PlatformApiDataValidationException thrown = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        assertEquals(failure, thrown);
        verify(commandSourceService).saveResult(commandSource);
        verify(commandSourceService, never()).saveRecoverableErrorResult(any());
    }

    @Test
    public void renameFailure_fallsBackToPlainSaveAndKeepsOriginalError() {
        CommandSource commandSource = failingCommand(null);
        PlatformApiDataValidationException failure = activationInFuture();
        when(recoverableErrorClassifier.isRecoverable(failure)).thenReturn(true);
        when(commandSourceService.saveRecoverableErrorResult(commandSource)).thenThrow(new IllegalStateException("rename failed"));

        PlatformApiDataValidationException thrown = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        assertEquals(failure, thrown);
        verify(commandSourceService).saveRecoverableErrorResult(commandSource);
        verify(commandSourceService).saveResult(commandSource);
    }

    @Test
    public void commitFailureOfCommittedCommand_returnsItsStoredResultAndPublishesSuccessHook() {
        CommandSource commandSource = failingCommand(null);
        CommandProcessingResult result = new CommandProcessingResultBuilder().withEntityId(5L).withClientId(5L).build();
        commitFailsAfterTheHandlerRan(result);
        when(commandSourceService.saveResult(commandSource))
                .thenThrow(new ObjectOptimisticLockingFailureException(CommandSource.class, 1L));
        rowReadAfterTheConflict(CommandProcessingResultType.PROCESSED);
        publishHooks();

        IdempotentCommandProcessSucceedException thrown = assertThrows(IdempotentCommandProcessSucceedException.class,
                () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        assertEquals(200, thrown.getStatusCode());
        assertEquals("{\"resourceId\":5}", thrown.getResponse());
        verify(commandSourceService).saveResult(commandSource);
        verify(commandSourceService).getCommandSource(1L);
        Map<?, ?> hook = singlePublishedHook();
        assertNull(hook.get("status"));
        assertEquals(5L, ((CommandProcessingResult) hook.get("response")).getResourceId());
    }

    @Test
    public void versionConflictOnRowThatWasNotProcessed_keepsTheOriginalFailure() {
        CommandSource commandSource = failingCommand(null);
        RuntimeException commitFailure = commitFailsAfterTheHandlerRan(new CommandProcessingResultBuilder().withEntityId(5L).build());
        when(commandSourceService.saveResult(commandSource))
                .thenThrow(new JpaOptimisticLockingFailureException(new jakarta.persistence.OptimisticLockException("stale")));
        rowReadAfterTheConflict(CommandProcessingResultType.ERROR);
        publishHooks();

        RuntimeException thrown = assertThrows(RuntimeException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        assertEquals(commitFailure, thrown);
        verify(commandSourceService).getCommandSource(1L);
        assertEquals("Exception", singlePublishedHook().get("status"));
    }

    @Test
    public void recoverableFailureWithVersionConflict_doesNotFallBackToPlainSave() {
        CommandSource commandSource = failingCommand(null);
        commitFailsAfterTheHandlerRan(new CommandProcessingResultBuilder().withEntityId(5L).build());
        when(recoverableErrorClassifier.isRecoverable(any())).thenReturn(true);
        when(commandSourceService.saveRecoverableErrorResult(commandSource))
                .thenThrow(new ObjectOptimisticLockingFailureException(CommandSource.class, 1L));
        rowReadAfterTheConflict(CommandProcessingResultType.PROCESSED);

        assertThrows(IdempotentCommandProcessSucceedException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        verify(commandSourceService).saveRecoverableErrorResult(commandSource);
        verify(commandSourceService, never()).saveResult(any(CommandSource.class));
    }

    @Test
    public void rolledBackAttemptThenRowProcessedByAnotherRequest_publishesNoSuccessHook() {
        CommandSource commandSource = failingCommand(null);
        when(failingHandler.processCommand(jsonCommand)).thenReturn(new CommandProcessingResultBuilder().withEntityId(5L).build());
        // The first attempt runs the handler, then rolls back on a retryable conflict: another request processed the
        // row
        when(commandSourceService.processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any())).thenAnswer(invocation -> {
                    NewCommandSourceHandler handler = invocation.getArgument(0);
                    BiConsumer<CommandSource, CommandProcessingResult> resultUpdater = invocation.getArgument(5);
                    inTransaction(() -> resultUpdater.accept(invocation.getArgument(2), handler.processCommand(invocation.getArgument(1))),
                            false);
                    throw new RetryException();
                });
        CommandSource processedByOther = mock(CommandSource.class);
        when(processedByOther.getId()).thenReturn(1L);
        when(processedByOther.getIdempotencyKey()).thenReturn(IDK);
        when(processedByOther.getStatus()).thenReturn(CommandProcessingResultType.PROCESSED.getValue());
        when(processedByOther.getStatusEnum()).thenReturn(CommandProcessingResultType.PROCESSED);
        when(processedByOther.isProcessed()).thenReturn(true);
        when(processedByOther.getResult()).thenReturn("{\"resourceId\":4}");
        when(processedByOther.getResultStatusCode()).thenReturn(200);
        // The second attempt finds the row processed, and so does the read after the version conflict
        when(commandSourceService.findCommandSource(commandWrapper, IDK)).thenReturn(null).thenReturn(processedByOther);
        when(commandSourceService.getCommandSource(1L)).thenReturn(processedByOther);
        when(commandSourceService.saveResult(commandSource))
                .thenThrow(new ObjectOptimisticLockingFailureException(CommandSource.class, 1L));
        publishHooks();

        IdempotentCommandProcessSucceedException thrown = assertThrows(IdempotentCommandProcessSucceedException.class,
                () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        assertEquals("{\"resourceId\":4}", thrown.getResponse());
        verify(toApiJsonSerializer, never()).serialize(any());
    }

    @Test
    public void lastAttemptFailsBeforeCommitWhileAnotherRequestProcessedTheRow_publishesNoSuccessHook() {
        CommandSource commandSource = failingCommand(null);
        when(failingHandler.processCommand(jsonCommand)).thenReturn(new CommandProcessingResultBuilder().withEntityId(5L).build());
        // The handler ran, then saving the row failed on its version: another request processed it. Not retried.
        RuntimeException conflict = new ObjectOptimisticLockingFailureException(CommandSource.class, 1L);
        when(commandSourceService.processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any())).thenAnswer(invocation -> {
                    NewCommandSourceHandler handler = invocation.getArgument(0);
                    BiConsumer<CommandSource, CommandProcessingResult> resultUpdater = invocation.getArgument(5);
                    inTransaction(() -> resultUpdater.accept(invocation.getArgument(2), handler.processCommand(invocation.getArgument(1))),
                            false);
                    throw conflict;
                });
        when(commandSourceService.saveResult(commandSource))
                .thenThrow(new ObjectOptimisticLockingFailureException(CommandSource.class, 1L));
        rowReadAfterTheConflict(CommandProcessingResultType.PROCESSED);
        publishHooks();

        assertThrows(IdempotentCommandProcessSucceedException.class, () -> underTest.executeCommand(commandWrapper, jsonCommand, false));

        verify(toApiJsonSerializer, never()).serialize(any());
    }

    /**
     * The command's transaction ran the handler and set the row to processed, then its commit threw, as it does when the
     * acknowledgement of a successful COMMIT is lost with the connection.
     */
    private RuntimeException commitFailsAfterTheHandlerRan(CommandProcessingResult result) {
        when(failingHandler.processCommand(jsonCommand)).thenReturn(result);
        RuntimeException commitFailure = new TransactionSystemException("JPA transaction rolled back during commit");
        when(commandSourceService.processCommandAndSaveResult(any(NewCommandSourceHandler.class), any(JsonCommand.class),
                any(CommandSource.class), any(AppUser.class), Mockito.anyBoolean(),
                Mockito.<BiConsumer<CommandSource, CommandProcessingResult>>any())).thenAnswer(invocation -> {
                    NewCommandSourceHandler handler = invocation.getArgument(0);
                    BiConsumer<CommandSource, CommandProcessingResult> resultUpdater = invocation.getArgument(5);
                    inTransaction(() -> resultUpdater.accept(invocation.getArgument(2), handler.processCommand(invocation.getArgument(1))),
                            true);
                    throw commitFailure;
                });
        return commitFailure;
    }

    /**
     * Runs the work as the body of a transaction, then, if the transaction reaches its COMMIT, the synchronizations
     * that run before the commit. The commit itself is left to the caller to fail.
     */
    private static void inTransaction(Runnable work, boolean reachesCommit) {
        TransactionSynchronizationManager.initSynchronization();
        try {
            work.run();
            if (reachesCommit) {
                TransactionSynchronizationUtils.triggerBeforeCommit(false);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private void rowReadAfterTheConflict(CommandProcessingResultType status) {
        CommandSource current = mock(CommandSource.class);
        when(current.getId()).thenReturn(1L);
        when(current.getIdempotencyKey()).thenReturn(IDK);
        when(current.getStatusEnum()).thenReturn(status);
        when(current.isProcessed()).thenReturn(status == CommandProcessingResultType.PROCESSED);
        when(current.getResult()).thenReturn("{\"resourceId\":5}");
        when(current.getResultStatusCode()).thenReturn(200);
        when(commandSourceService.getCommandSource(1L)).thenReturn(current);
    }

    private void publishHooks() {
        when(commandWrapper.entityName()).thenReturn("CLIENT");
        when(commandWrapper.actionName()).thenReturn("CREATE");
        when(jsonCommand.json()).thenReturn("{\"firstname\":\"John\"}");
        when(context.authenticatedUser()).thenReturn(appUser);
        // Both serializers have the same erasure, so the constructor injection can swap them
        ReflectionTestUtils.setField(underTest, "toApiJsonSerializer", toApiJsonSerializer);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));
    }

    private Map<?, ?> singlePublishedHook() {
        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(toApiJsonSerializer).serialize(payload.capture());
        return (Map<?, ?>) payload.getValue();
    }

    private CommandSource failingCommand(Long approvedCommandId) {
        commandWrapper = getCommandWrapper();
        jsonCommand = Mockito.mock(JsonCommand.class);
        when(jsonCommand.commandId()).thenReturn(approvedCommandId);
        failingHandler = Mockito.mock(NewCommandSourceHandler.class);
        when(commandHandlerProvider.getHandler(Mockito.any(), Mockito.any())).thenReturn(failingHandler);
        when(configurationDomainService.isMakerCheckerEnabledForTask(Mockito.any())).thenReturn(false);
        when(idempotencyKeyResolver.resolve(commandWrapper)).thenReturn(IDK);
        when(commandSourceService.findCommandSource(commandWrapper, IDK)).thenReturn(null);

        CommandSource commandSource = Mockito.mock(CommandSource.class);
        when(commandSource.getId()).thenReturn(1L);
        when(commandSource.getIdempotencyKey()).thenReturn(IDK);
        when(commandSourceService.getCommandSource(1L)).thenReturn(commandSource);

        appUser = Mockito.mock(AppUser.class);
        when(appUser.getId()).thenReturn(1L);
        when(context.authenticatedUser(Mockito.any(CommandWrapper.class))).thenReturn(appUser);
        when(commandSourceService.saveInitial(commandWrapper, jsonCommand, appUser, IDK)).thenReturn(commandSource);

        ErrorInfo validationErrorInfo = mock(ErrorInfo.class);
        when(validationErrorInfo.getMessage()).thenReturn("{\"httpStatusCode\":\"400\"}");
        when(validationErrorInfo.getStatusCode()).thenReturn(400);
        when(commandSourceService.generateErrorInfo(any())).thenReturn(validationErrorInfo);
        return commandSource;
    }

    private PlatformApiDataValidationException activationInFuture() {
        PlatformApiDataValidationException failure = new PlatformApiDataValidationException(List.of(ApiParameterError.parameterError(
                "error.msg.clients.activationDate.in.the.future", "Activation date cannot be in the future.", "activationDate")));
        when(failingHandler.processCommand(jsonCommand)).thenThrow(failure);
        return failure;
    }
}
