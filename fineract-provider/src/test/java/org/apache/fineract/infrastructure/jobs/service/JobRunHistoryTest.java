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

import static org.apache.fineract.infrastructure.jobs.service.MissedRunsFixture.DAILY_AT_MIDNIGHT;
import static org.apache.fineract.infrastructure.jobs.service.MissedRunsFixture.midnightDaysAgo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.infrastructure.core.exception.PlatformInternalServerException;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.quartz.JobDataMap;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.scheduling.quartz.SchedulerFactoryBean;

/**
 * A job started through executeJob has one run history row from the start, and that same row gets the result of the
 * run.
 */
class JobRunHistoryTest {

    private static final JobName JOB = JobName.UPDATE_LOAN_ARREARS_AGEING;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Test
    void aJobThatEndsAtOnceUsesOneRowFromPendingToSuccess() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addJob(fixture);
            final AtomicReference<String> statusDuringTheRun = new AtomicReference<>();
            fixture.jobBody = running -> statusDuringTheRun.set(fixture.runs.getFirst().getStatus());

            final Long runId = executeJob(fixture, job);

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("pending", "running", "success"));
            assertThat(statusDuringTheRun).hasValue("running");
            assertThat(fixture.runs).hasSize(1);
            final ScheduledJobRunHistory run = fixture.runs.getFirst();
            assertThat(run.getId()).isEqualTo(runId);
            assertThat(run.getTriggerType()).isEqualTo("application");
            assertThat(run.getStartTime()).as("the job finds its last run by this time").isEqualTo(job.getPreviousRunStartTime());
            assertThat(run.getEndTime()).isNotNull();
            assertThat(run.getErrorMessage()).isNull();
        }
    }

    @Test
    void aJobThatThrowsEndsAsFailedWithTheErrorOfTheJob() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addJob(fixture);
            fixture.jobBody = running -> {
                throw new IllegalStateException("something went wrong in the job");
            };

            final Long runId = executeJob(fixture, job);

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("pending", "running", "failed"));
            assertThat(fixture.runs).hasSize(1);
            final ScheduledJobRunHistory run = fixture.runs.getFirst();
            assertThat(run.getId()).isEqualTo(runId);
            assertThat(run.getEndTime()).isNotNull();
            assertThat(run.getErrorMessage()).isEqualTo("something went wrong in the job");
            assertThat(run.getErrorLog()).contains("IllegalStateException");
        }
    }

    @Test
    void aJobThatQuartzRefusesEndsAsFailed() throws Exception {
        assertRunFailsWhenTriggerFails(new SchedulerException("trigger failed"), PlatformInternalServerException.class);
    }

    @Test
    void aJobThatCannotStartBecauseOfAnErrorEndsAsFailed() throws Exception {
        assertRunFailsWhenTriggerFails(new NoClassDefFoundError("trigger failed"), NoClassDefFoundError.class);
    }

    @Test
    void aVetoedRunEndsAsSkippedAndTheJobDoesNotRun() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addJob(fixture);
            final Long runId = 3219L;
            final ScheduledJobRunHistory run = addRun(fixture, runId, "pending");
            // Another call started the job after this call had passed the check in executeJobWithParameters
            job.setCurrentlyRunning(true);

            fixture.asRequest(() -> fixture.jobRegisterService.executeJob(job, null, Set.of(), runId));

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("skipped"));
            assertThat(fixture.runs).containsExactly(run);
            assertThat(run.getEndTime()).isNotNull();
            assertThat(run.getErrorMessage()).startsWith("Job was not started");
            assertThat(fixture.executionCount(JOB)).isZero();
        }
    }

    @Test
    void aCronRunStillGetsItsOnlyRowWhenItEnds() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            fixture.addJob(JOB, DAILY_AT_MIDNIGHT, midnightDaysAgo(1));

            fixture.boot();

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("success"));
            assertThat(fixture.runs).hasSize(1);
            assertThat(fixture.runs.getFirst().getTriggerType()).isEqualTo("cron");
        }
    }

    @Test
    void theJobRunsAlthoughItsRunCannotBeMarkedAsRunning() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addJob(fixture);
            fixture.beforeRunIsSaved = run -> {
                if ("running".equals(run.getStatus())) {
                    throw new IllegalStateException("database is not available");
                }
            };

            executeJob(fixture, job);

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("pending", "success"));
            assertThat(fixture.executionCount(JOB)).isOne();
            assertThat(job.isCurrentlyRunning()).isFalse();
        }
    }

    @Test
    void aRestartEndsTheRunsThatWereNotFinished() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobRunHistory pending = addRun(fixture, 1L, "pending");
            final ScheduledJobRunHistory running = addRun(fixture, 2L, "running");
            final ScheduledJobRunHistory success = addRun(fixture, 3L, "success");

            fixture.boot();

            assertThat(List.of(pending, running)).allSatisfy(run -> {
                assertThat(run.getStatus()).isEqualTo("failed");
                assertThat(run.getErrorMessage()).isEqualTo("Run was interrupted by a server restart");
                assertThat(run.getEndTime()).isNotNull();
            });
            assertThat(success.getStatus()).isEqualTo("success");
            assertThat(success.getErrorMessage()).isNull();
            assertThat(fixture.savedStatuses).as("only the two unfinished runs are saved").containsExactly("failed", "failed");
        }
    }

    @Test
    void aRunThatIsMarkedAsInterruptedWhileItIsInProgressEndsWithItsRealStatus() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            fixture.jobBody = running -> awaitLatch(release);
            final ScheduledJobDetail job = addJob(fixture);
            final Long runId = executeJob(fixture, job);
            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("pending", "running"));

            // For example another server that boots while the job is still in progress on this one
            fixture.boot();

            final ScheduledJobRunHistory run = fixture.runs.getFirst();
            assertThat(run.getStatus()).isEqualTo("failed");
            assertThat(run.getErrorMessage()).isEqualTo("Run was interrupted by a server restart");
            final Instant interruptedAt = run.getEndTime();
            assertThat(interruptedAt).isNotNull();

            release.countDown();

            await().atMost(TIMEOUT)
                    .untilAsserted(() -> assertThat(fixture.savedStatuses).containsExactly("pending", "running", "failed", "success"));
            assertThat(fixture.runs).containsExactly(run);
            assertThat(run.getId()).isEqualTo(runId);
            assertThat(run.getStatus()).isEqualTo("success");
            assertThat(run.getErrorMessage()).isNull();
            assertThat(run.getEndTime()).isAfterOrEqualTo(interruptedAt.truncatedTo(ChronoUnit.MILLIS));
        } finally {
            release.countDown();
        }
    }

    private static void assertRunFailsWhenTriggerFails(final Throwable failure, final Class<? extends Throwable> expected)
            throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addJob(fixture);
            final Scheduler scheduler = mock(Scheduler.class);
            doThrow(failure).when(scheduler).triggerJob(any(JobKey.class), any(JobDataMap.class));

            try (MockedConstruction<SchedulerFactoryBean> factories = mockConstruction(SchedulerFactoryBean.class,
                    (factory, context) -> when(factory.getScheduler()).thenReturn(scheduler))) {
                assertThatThrownBy(() -> executeJob(fixture, job)).isInstanceOf(expected);
                assertThat(factories.constructed()).hasSize(1);
            }

            assertThat(fixture.savedStatuses).containsExactly("pending", "failed");
            assertThat(fixture.runs).hasSize(1);
            final ScheduledJobRunHistory run = fixture.runs.getFirst();
            assertThat(run.getEndTime()).isNotNull();
            assertThat(run.getErrorMessage()).isEqualTo("Job could not be started");
        }
    }

    /** The job is inactive, so it only runs when a test calls executeJob. */
    private static ScheduledJobDetail addJob(final MissedRunsFixture fixture) {
        final ScheduledJobDetail job = fixture.addJob(JOB, DAILY_AT_MIDNIGHT, new Date(System.currentTimeMillis() + 3_600_000));
        job.setActiveSchedular(false);
        fixture.boot();
        return job;
    }

    /** Adds a row that is already in the table before the test. */
    private static ScheduledJobRunHistory addRun(final MissedRunsFixture fixture, final Long runId, final String status) {
        final ScheduledJobRunHistory run = new ScheduledJobRunHistory().setStatus(status);
        run.setId(runId);
        fixture.runs.add(run);
        return run;
    }

    private static Long executeJob(final MissedRunsFixture fixture, final ScheduledJobDetail job) {
        final AtomicReference<Long> runId = new AtomicReference<>();
        fixture.asRequest(() -> runId.set(fixture.jobRegisterService.executeJobWithParameters(job.getId(), Set.of())));
        return runId.get();
    }

    private static void awaitLatch(final CountDownLatch latch) {
        try {
            latch.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
