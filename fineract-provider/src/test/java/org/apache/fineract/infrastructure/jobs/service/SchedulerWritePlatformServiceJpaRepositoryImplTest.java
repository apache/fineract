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
package org.apache.fineract.infrastructure.jobs.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.spring6.retry.configure.RetryConfiguration;
import io.github.resilience4j.spring6.retry.configure.RetryConfigurationProperties;
import jakarta.persistence.OptimisticLockException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.data.JobDetailDataValidator;
import org.apache.fineract.infrastructure.jobs.data.JobUpdateRequest;
import org.apache.fineract.infrastructure.jobs.data.JobUpdateResponse;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistoryRepository;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetailRepository;
import org.apache.fineract.infrastructure.jobs.exception.JobNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.dao.ConcurrencyFailureException;

/**
 * Covers the job update through {@code PUT /jobs/short-name/{shortName}}, which still uses the legacy command pipeline,
 * and through {@code PUT /jobs/{jobId}}, which uses the typed {@link JobUpdateRequest}.
 */
@ExtendWith(MockitoExtension.class)
class SchedulerWritePlatformServiceJpaRepositoryImplTest {

    private static final Long JOB_ID = 4L;
    private static final String CRON = "0 0 1 * * ?";
    private static final String NEVER_FIRES = "0 0 0 30 2 ?";
    private static final FromJsonHelper JSON_HELPER = new FromJsonHelper();

    @Mock
    private ScheduledJobDetailRepository scheduledJobDetailsRepository;
    @Mock
    private ScheduledJobReadService scheduledJobReadService;
    @Mock
    private JobDetailDataValidator dataValidator;

    @InjectMocks
    private SchedulerWritePlatformServiceJpaRepositoryImpl service;

    @BeforeEach
    void setTenant() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
    }

    @AfterEach
    void clearTenant() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void shortNameUpdateRejectsCronWithoutAFutureFireBeforeChangingTheJob() {
        final ScheduledJobDetail job = existing();

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.updateJobDetail(JOB_ID, command("{\"displayName\":\"Renamed\",\"cronExpression\":\"" + NEVER_FIRES + "\"}")));

        assertEquals(CRON, job.getCronExpression());
        assertEquals("Job", job.getJobDisplayName());
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    @Test
    void typedUpdateRejectsCronWithoutAFutureFireBeforeChangingTheJob() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setJobDisplayName("Job").setCronExpression(CRON);
        when(scheduledJobDetailsRepository.findByJobId(JOB_ID)).thenReturn(job);
        final JobUpdateRequest request = JobUpdateRequest.builder().jobId(JOB_ID).displayName("Renamed").cronExpression(NEVER_FIRES)
                .build();

        assertThrows(PlatformApiDataValidationException.class, () -> service.updateJobDetail(request));

        assertEquals(CRON, job.getCronExpression());
        assertEquals("Job", job.getJobDisplayName());
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    @Test
    void shortNameActivationRejectsStoredCronWithoutAFutureFire() {
        final ScheduledJobDetail job = existing().setActiveSchedular(false).setCronExpression(NEVER_FIRES);

        assertThrows(PlatformApiDataValidationException.class, () -> service.updateJobDetail(JOB_ID, command("{\"active\":true}")));

        assertFalse(job.isActiveSchedular());
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    @Test
    void typedActivationRejectsStoredCronWithoutAFutureFire() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setActiveSchedular(false).setCronExpression(NEVER_FIRES);
        when(scheduledJobDetailsRepository.findByJobId(JOB_ID)).thenReturn(job);
        final JobUpdateRequest request = JobUpdateRequest.builder().jobId(JOB_ID).active(true).build();

        assertThrows(PlatformApiDataValidationException.class, () -> service.updateJobDetail(request));

        assertFalse(job.isActiveSchedular());
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    @Test
    void activationUsesTheReplacementCron() {
        final ScheduledJobDetail job = existing().setActiveSchedular(false).setCronExpression(NEVER_FIRES);

        service.updateJobDetail(JOB_ID, command("{\"active\":true,\"cronExpression\":\"" + CRON + "\"}"));

        assertTrue(job.isActiveSchedular());
        assertEquals(CRON, job.getCronExpression());
        verify(scheduledJobDetailsRepository).saveAndFlush(job);
    }

    @Test
    void deactivationDoesNotRequireAFutureFire() {
        final ScheduledJobDetail job = existing().setCronExpression(NEVER_FIRES);

        service.updateJobDetail(JOB_ID, command("{\"active\":false}"));

        assertFalse(job.isActiveSchedular());
        verify(scheduledJobDetailsRepository).saveAndFlush(job);
    }

    @Test
    void updateReportsTheChangedValuesInOrderAndStoresThemTrimmed() {
        final ScheduledJobDetail job = existing();
        final String json = "{\"active\":false,\"cronExpression\":\" 0 30 2 * * ? \",\"displayName\":\" Renamed job \"}";

        final CommandProcessingResult result = service.updateJobDetail(JOB_ID, command(json));

        assertEquals(List.of("displayName", "cronExpression", "active"), new ArrayList<>(result.getChanges().keySet()));
        assertEquals(Map.of("displayName", "Renamed job", "cronExpression", "0 30 2 * * ?", "active", false), result.getChanges());
        assertEquals("Renamed job", job.getJobDisplayName());
        assertEquals("0 30 2 * * ?", job.getCronExpression());
        assertFalse(job.isActiveSchedular());
        assertEquals(JOB_ID, result.getResourceId());
        verify(dataValidator).validateForUpdate(json);
        verify(scheduledJobDetailsRepository).saveAndFlush(job);
    }

    @Test
    void updateOfOnlyTheActiveFlagReportsOnlyThatFlag() {
        final ScheduledJobDetail job = existing();

        final CommandProcessingResult result = service.updateJobDetail(JOB_ID, command("{\"active\":false}"));

        assertEquals(Map.of("active", false), result.getChanges());
        assertEquals("Job", job.getJobDisplayName());
        assertEquals(CRON, job.getCronExpression());
        assertFalse(job.isActiveSchedular());
    }

    @Test
    void updateWithoutAChangeSavesNothing() {
        existing();

        final CommandProcessingResult result = service.updateJobDetail(JOB_ID,
                command("{\"displayName\":\"Job\",\"cronExpression\":\"" + CRON + "\",\"active\":true}"));

        assertTrue(result.getChanges() == null || result.getChanges().isEmpty());
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    /**
     * Documents a known inconsistency, not intended behaviour: the value sent is compared before it is trimmed, so a
     * cron expression that only differs by surrounding spaces is reported as a change (and the job is rescheduled),
     * although the stored value stays the same. The typed {@code PUT /jobs/{jobId}} compares the trimmed value and
     * reports no change. This test must change when both behave the same.
     */
    @Test
    void updateReportsAValueThatOnlyDiffersBySpacesAsAChange() {
        final ScheduledJobDetail job = existing();

        final CommandProcessingResult result = service.updateJobDetail(JOB_ID, command("{\"cronExpression\":\"" + CRON + "  \"}"));

        assertEquals(Map.of("cronExpression", CRON), result.getChanges());
        assertEquals(CRON, job.getCronExpression());
        verify(scheduledJobDetailsRepository).saveAndFlush(job);
    }

    @Test
    void updateOfAnUnknownJobFails() {
        when(scheduledJobReadService.findByJobId(JOB_ID)).thenReturn(null);

        assertThrows(JobNotFoundException.class, () -> service.updateJobDetail(JOB_ID, command("{\"active\":false}")));
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateKeepsAnUnchangedDisplayNameWhenOnlyTheCronExpressionChanges() {
        final ScheduledJobDetail job = existing();

        final CommandProcessingResult result = service.updateJobDetail(JOB_ID, command("{\"cronExpression\":\"0 0 3 * * ?\"}"));

        assertEquals(Map.of("cronExpression", "0 0 3 * * ?"), result.getChanges());
        assertEquals("Job", job.getJobDisplayName());
        assertNull(result.getChanges().get("displayName"));
    }

    @Test
    void typedUpdateReportsAndStoresTheTrimmedValues() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setJobDisplayName("Job").setCronExpression(CRON).setActiveSchedular(true);
        when(scheduledJobDetailsRepository.findByJobId(JOB_ID)).thenReturn(job);

        final JobUpdateResponse response = service.updateJobDetail(JobUpdateRequest.builder().jobId(JOB_ID).displayName(" Renamed job ")
                .cronExpression(" 0 30 2 * * ? ").active(false).build());

        assertEquals(List.of("displayName", "cronExpression", "active"), new ArrayList<>(response.getChanges().keySet()));
        assertEquals(Map.of("displayName", "Renamed job", "cronExpression", "0 30 2 * * ?", "active", false), response.getChanges());
        assertEquals("Renamed job", job.getJobDisplayName());
        assertEquals("0 30 2 * * ?", job.getCronExpression());
        assertFalse(job.isActiveSchedular());
        verify(scheduledJobDetailsRepository).saveAndFlush(job);
    }

    @Test
    void typedUpdateIgnoresAValueThatOnlyDiffersBySpaces() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setJobDisplayName("Job").setCronExpression(CRON).setActiveSchedular(true);
        when(scheduledJobDetailsRepository.findByJobId(JOB_ID)).thenReturn(job);

        final JobUpdateResponse response = service
                .updateJobDetail(JobUpdateRequest.builder().jobId(JOB_ID).cronExpression(CRON + "  ").build());

        assertTrue(response.getChanges().isEmpty());
        verify(scheduledJobDetailsRepository, never()).saveAndFlush(any());
    }

    private ScheduledJobDetail existing() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setJobDisplayName("Job").setCronExpression(CRON).setActiveSchedular(true);
        when(scheduledJobReadService.findByJobId(JOB_ID)).thenReturn(job);
        return job;
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json, JSON_HELPER.parse(json), JSON_HELPER, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null);
    }

    @Test
    void processJobDetailForExecutionVetoesWhenLockRetriesAreExhausted() {
        final ScheduledJobDetailRepository jobDetailRepository = mock(ScheduledJobDetailRepository.class);
        final ScheduledJobRunHistoryRepository runHistoryRepository = mock(ScheduledJobRunHistoryRepository.class);
        final SchedulerDetailRepository schedulerDetailRepository = mock(SchedulerDetailRepository.class);
        final ScheduledJobReadService readService = mock(ScheduledJobReadService.class);
        final JobDetailDataValidator validator = mock(JobDetailDataValidator.class);

        final String jobKey = "Add Accrual TransactionsJobDetail1 _ DEFAULT";
        when(jobDetailRepository.findByJobKeyWithLock(jobKey))
                .thenThrow(new OptimisticLockException("Simulated lock contention across nodes"));

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(SchedulerWritePlatformService.class,
                    () -> new SchedulerWritePlatformServiceJpaRepositoryImpl(jobDetailRepository, runHistoryRepository,
                            schedulerDetailRepository, readService, validator));
            context.register(RetryTestConfig.class, RetryConfiguration.class);
            context.refresh();

            final SchedulerWritePlatformService proxiedService = context.getBean(SchedulerWritePlatformService.class);
            final boolean isStopExecution = proxiedService.processJobDetailForExecution(jobKey,
                    SchedulerServiceConstants.TRIGGER_TYPE_CRON);

            verify(jobDetailRepository, times(3)).findByJobKeyWithLock(jobKey);
            assertTrue(isStopExecution, "Exhausted lock contention retries must fail closed and veto execution (true)");
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class RetryTestConfig {

        @Bean
        RetryConfigurationProperties retryConfigurationProperties() {
            return new RetryConfigurationProperties();
        }

        @Bean
        RetryRegistry retryRegistry() {
            final RetryConfig retryConfig = RetryConfig.custom().maxAttempts(3).waitDuration(Duration.ofMillis(10))
                    .retryExceptions(OptimisticLockException.class, ConcurrencyFailureException.class).build();
            return RetryRegistry.of(retryConfig);
        }
    }
}
