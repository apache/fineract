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
package org.apache.fineract.infrastructure.jobs.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.IdTypeResolver;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.data.JobExecuteRequest;
import org.apache.fineract.infrastructure.jobs.data.JobExecuteResponse;
import org.apache.fineract.infrastructure.jobs.service.JobRegisterService;
import org.apache.fineract.infrastructure.jobs.service.SchedulerJobRunnerReadService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;

class SchedulerJobApiResourceTest {

    private final SchedulerJobRunnerReadService schedulerJobRunnerReadService = mock(SchedulerJobRunnerReadService.class);
    private final JobRegisterService jobRegisterService = mock(JobRegisterService.class);
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService = mock(
            PortfolioCommandSourceWritePlatformService.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final CommandDispatcher dispatcher = mock(CommandDispatcher.class);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 11, 28))));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private SchedulerJobApiResource resourceWithBatchManagerEnabled(boolean enabled) {
        FineractProperties fineractProperties = new FineractProperties();
        FineractProperties.FineractModeProperties mode = new FineractProperties.FineractModeProperties();
        mode.setBatchManagerEnabled(enabled);
        fineractProperties.setMode(mode);
        return new SchedulerJobApiResource(schedulerJobRunnerReadService, jobRegisterService, commandsSourceWritePlatformService, context,
                fineractProperties, dispatcher);
    }

    private static AppUser appUserWith(Permission... permissions) {
        Role role = new Role("test-role", "test role");
        for (Permission permission : permissions) {
            role.updatePermission(permission, true);
        }
        User springUser = new User("importer", "pass", List.of());
        return new AppUser(null, springUser, new HashSet<>(Set.of(role)), "importer@example.org", "Import", "User", null, false, false);
    }

    @Test
    void executeJob_returns405_whenBatchManagerDisabled() {
        SchedulerJobApiResource resource = resourceWithBatchManagerEnabled(false);

        Response response = resource.executeJob(1L, "executeJob", JobExecuteRequest.builder().build());

        assertThat(response.getStatus()).isEqualTo(405);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void executeJob_throwsUnrecognizedQueryParamException_whenCommandIsNotExecuteJob() {
        SchedulerJobApiResource resource = resourceWithBatchManagerEnabled(true);

        assertThatThrownBy(() -> resource.executeJob(1L, "notExecuteJob", JobExecuteRequest.builder().build()))
                .isInstanceOf(UnrecognizedQueryParamException.class);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void executeJob_throwsUnrecognizedQueryParamException_whenCommandIsBlank() {
        SchedulerJobApiResource resource = resourceWithBatchManagerEnabled(true);

        assertThatThrownBy(() -> resource.executeJob(1L, "", JobExecuteRequest.builder().build()))
                .isInstanceOf(UnrecognizedQueryParamException.class);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void executeJobByShortName_returns405_whenBatchManagerDisabled() {
        when(schedulerJobRunnerReadService.retrieveId(IdTypeResolver.IdType.SHORT_NAME, "SA_AANF")).thenReturn(1L);
        SchedulerJobApiResource resource = resourceWithBatchManagerEnabled(false);

        Response response = resource.executeJobByShortName("SA_AANF", "executeJob", JobExecuteRequest.builder().build());

        assertThat(response.getStatus()).isEqualTo(405);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void executeJob_throwsNoAuthorizationException_whenUserLacksPermission() {
        SchedulerJobApiResource resource = resourceWithBatchManagerEnabled(true);
        when(context.authenticatedUser()).thenReturn(appUserWith()); // no permissions

        assertThatThrownBy(() -> resource.executeJob(1L, "executeJob", JobExecuteRequest.builder().build()))
                .isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void executeJob_returns202_whenUserHasAllFunctions() {
        SchedulerJobApiResource resource = resourceWithBatchManagerEnabled(true);
        when(context.authenticatedUser()).thenReturn(appUserWith(new Permission("special", "FUNCTIONS", "ALL")));
        when(dispatcher.dispatch(any())).thenReturn(() -> JobExecuteResponse.builder().resourceId(1L).build());

        Response response = resource.executeJob(1L, "executeJob", JobExecuteRequest.builder().build());

        assertThat(response.getStatus()).isEqualTo(202);
        verify(dispatcher).dispatch(any());
    }
}
