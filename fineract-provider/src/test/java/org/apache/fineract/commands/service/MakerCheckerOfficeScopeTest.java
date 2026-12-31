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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.domain.CommandSourceRepository;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.jobs.service.SchedulerJobRunnerReadService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * A checker may only approve, reject or delete a request made in the checker's own office or an office below it.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MakerCheckerOfficeScopeTest {

    private static final Long COMMAND_ID = 55L;
    private static final String MAKER_OFFICE_HIERARCHY = ".2.";
    private static final String PERMISSION = "UPDATE_CLIENT";

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CommandSourceRepository commandSourceRepository;
    @Mock
    private FromJsonHelper fromApiJsonHelper;
    @Mock
    private CommandProcessingService processAndLogCommandService;
    @Mock
    private SchedulerJobRunnerReadService schedulerJobRunnerReadService;
    @Mock
    private ConfigurationDomainService configurationService;

    @InjectMocks
    private PortfolioCommandSourceWritePlatformServiceImpl underTest;

    private final AppUser checker = mock(AppUser.class);
    private final CommandSource pendingCommand = mock(CommandSource.class);

    @BeforeEach
    void setUp() {
        final Office makerOffice = mock(Office.class);
        when(makerOffice.getHierarchy()).thenReturn(MAKER_OFFICE_HIERARCHY);
        final AppUser maker = mock(AppUser.class);
        when(maker.getId()).thenReturn(1L);
        when(maker.getOffice()).thenReturn(makerOffice);

        when(checker.getId()).thenReturn(2L);
        when(context.authenticatedUser()).thenReturn(checker);

        when(pendingCommand.getId()).thenReturn(COMMAND_ID);
        when(pendingCommand.isAwaitingApproval()).thenReturn(true);
        when(pendingCommand.getPermissionCode()).thenReturn(PERMISSION);
        when(pendingCommand.getMaker()).thenReturn(maker);
        when(pendingCommand.getCommandAsJson()).thenReturn("{}");
        when(commandSourceRepository.findById(COMMAND_ID)).thenReturn(Optional.of(pendingCommand));
    }

    @Test
    void checkerInTheMakersOfficeOrAboveApproves() {
        underTest.approveEntry(COMMAND_ID);

        verify(context).validateAccessRights(MAKER_OFFICE_HIERARCHY);
        verify(processAndLogCommandService).executeCommand(any(), any(), eq(true));
    }

    @Test
    void checkerOutsideTheMakersOfficeCannotApprove() {
        givenCheckerOutsideTheMakersOffice();

        assertThrows(NoAuthorizationException.class, () -> underTest.approveEntry(COMMAND_ID));

        verify(processAndLogCommandService, never()).executeCommand(any(), any(), anyBoolean());
    }

    @Test
    void checkerOutsideTheMakersOfficeCannotReject() {
        givenCheckerOutsideTheMakersOffice();

        assertThrows(NoAuthorizationException.class, () -> underTest.rejectEntry(COMMAND_ID));

        verify(pendingCommand, never()).markAsRejected(any());
        verify(commandSourceRepository, never()).save(any());
    }

    @Test
    void checkerOutsideTheMakersOfficeCannotDelete() {
        givenCheckerOutsideTheMakersOffice();

        assertThrows(NoAuthorizationException.class, () -> underTest.deleteEntry(COMMAND_ID));

        verify(commandSourceRepository, never()).deleteById(any());
    }

    @Test
    void checkerWithoutTheCheckerPermissionIsRefusedBeforeTheOfficeIsChecked() {
        doThrow(new NoAuthorizationException("no checker permission")).when(checker).validateHasCheckerPermissionTo(PERMISSION);

        assertThrows(NoAuthorizationException.class, () -> underTest.approveEntry(COMMAND_ID));

        verify(context, never()).validateAccessRights(any());
    }

    private void givenCheckerOutsideTheMakersOffice() {
        doThrow(new NoAuthorizationException("The user doesn't have enough permissions to access the resource.")).when(context)
                .validateAccessRights(MAKER_OFFICE_HIERARCHY);
    }
}
