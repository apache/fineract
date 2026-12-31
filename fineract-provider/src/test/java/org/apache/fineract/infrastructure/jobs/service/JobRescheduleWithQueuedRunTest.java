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
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.infrastructure.jobs.data.JobParameterDTO;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.junit.jupiter.api.Test;

/**
 * A run started through executeJob can wait for a thread of its scheduler group. When its job is registered again in
 * the meantime, the run has to stay in the queue: its caller waits for a final status.
 */
class JobRescheduleWithQueuedRunTest {

    private static final JobName BLOCKING_JOB = JobName.LOAN_COB;
    private static final JobName JOB = JobName.UPDATE_LOAN_ARREARS_AGEING;
    private static final String EVERY_SECOND = "* * * * * ?";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Set<JobParameterDTO> PARAMETERS = Set.of(new JobParameterDTO("name", "value"));
    /** A scheduler group has one thread. */
    private static final int GROUP = 1;

    @Test
    void aQueuedRunSurvivesANewCronExpressionAndKeepsItsParameters() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = bootWithOccupiedGroup(fixture, release);
            final ScheduledJobRunHistory run = queueRun(fixture, job);
            final Instant formerNextRunTime = job.getNextRunTime();

            job.updateCronExpression("0 0 0 1 1 ? 2099");
            fixture.asRequest(() -> fixture.jobRegisterService.rescheduleJob(job.getId()));

            assertThat(job.getErrorLog()).isNull();
            assertThat(job.getNextRunTime()).isAfter(formerNextRunTime);
            assertThat(run.getStatus()).isEqualTo("pending");
            release.countDown();
            awaitSuccess(run);
            assertThat(fixture.executionParameters.get(JOB.toString())).containsExactly(PARAMETERS);
        } finally {
            release.countDown();
        }
    }

    @Test
    void theCronRunsOfAJobDoNotGetTheParametersOfAManualRun() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = bootWithOccupiedGroup(fixture, release);
            // No cron run can start before the group is released, so the manual run is always accepted
            job.updateCronExpression(EVERY_SECOND);
            fixture.asRequest(() -> fixture.jobRegisterService.rescheduleJob(job.getId()));
            final ScheduledJobRunHistory run = queueRun(fixture, job);

            release.countDown();

            awaitSuccess(run);
            final List<Set<JobParameterDTO>> parameters = fixture.executionParameters.get(JOB.toString());
            await().atMost(TIMEOUT).until(() -> parameters.size() > parameters.indexOf(PARAMETERS) + 1);
            assertThat(List.copyOf(parameters)).as("one manual run, all others are cron runs").containsOnlyOnce(PARAMETERS)
                    .containsOnly(PARAMETERS, Set.of());
        } finally {
            release.countDown();
        }
    }

    @Test
    void aQueuedRunSurvivesTheDeactivationOfItsJobAndDoesNotDelayLaterRuns() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = bootWithOccupiedGroup(fixture, release);
            final ScheduledJobRunHistory queuedRun = queueRun(fixture, job);

            job.updateActive(false);
            fixture.asRequest(() -> fixture.jobRegisterService.rescheduleJob(job.getId()));

            assertThat(job.getNextRunTime()).isNull();
            // An inactive job runs on a scheduler of its own, not in the group
            final ScheduledJobRunHistory laterRun = executeJob(fixture, job, Set.of());
            awaitSuccess(laterRun);
            assertThat(queuedRun.getStatus()).isEqualTo("pending");
            release.countDown();
            awaitSuccess(queuedRun);
            assertThat(fixture.executionParameters.get(JOB.toString())).containsExactly(Set.of(), PARAMETERS);
        } finally {
            release.countDown();
        }
    }

    @Test
    void aQueuedRunSurvivesTheReplayOfMissedRuns() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            final ScheduledJobDetail job = bootWithOccupiedGroup(fixture, release);
            final ScheduledJobRunHistory run = queueRun(fixture, job);
            fixture.schedulerDetail.setSuspended(true);
            job.setNextRunTime(midnightDaysAgo(1).toInstant());

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            assertThat(run.getStatus()).isEqualTo("pending");
            release.countDown();
            awaitSuccess(run);
            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.executionParameters.get(JOB.toString()))
                    .as("the manual run and one replayed cron run").containsExactlyInAnyOrder(PARAMETERS, Set.of()));
        } finally {
            release.countDown();
        }
    }

    @Test
    void resumeAcceptsAnInactiveJobWithAQueuedRun() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = bootWithOccupiedGroup(fixture, release);
            final ScheduledJobRunHistory run = queueRun(fixture, job);
            job.updateActive(false);
            fixture.asRequest(() -> fixture.jobRegisterService.rescheduleJob(job.getId()));
            fixture.schedulerDetail.setSuspended(true);
            fixture.schedulerDetail.setExecuteInstructionForMisfiredJobs(true);
            job.setTriggerMisfired(true);

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            assertThat(job.isTriggerMisfired()).isFalse();
            assertThat(job.getNextRunTime()).isNull();
            release.countDown();
            awaitSuccess(run);
        } finally {
            release.countDown();
        }
    }

    @Test
    void aQueuedRunThatIsMarkedAsInterruptedHasNoEndTimeAndNoErrorWhileItRuns() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch finish = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = bootWithOccupiedGroup(fixture, release);
            fixture.jobBody = fixture.jobBody.andThen(running -> {
                if (JOB.toString().equals(running.getJobName())) {
                    awaitLatch(finish);
                }
            });
            final ScheduledJobRunHistory run = queueRun(fixture, job);

            // For example another server that boots. This also registers the jobs again, with a cron run at midnight
            fixture.boot();

            assertThat(run.getStatus()).isEqualTo("failed");
            assertThat(run.getErrorMessage()).isEqualTo("Run was interrupted by a server restart");
            assertThat(run.getEndTime()).isNotNull();
            assertThat(fixture.executionCount(JOB)).as("the run still waits").isZero();

            release.countDown();

            await().atMost(TIMEOUT).until(() -> fixture.executionCount(JOB) == 1);
            assertThat(run.getStatus()).isEqualTo("running");
            assertThat(run.getEndTime()).isNull();
            assertThat(run.getErrorMessage()).isNull();

            finish.countDown();

            awaitSuccess(run);
            assertThat(run.getErrorMessage()).isNull();
            assertThat(fixture.runs).as("one row for the blocking run and one for the queued run").hasSize(2);
            assertThat(fixture.executionParameters.get(JOB.toString())).containsExactly(PARAMETERS);
        } finally {
            release.countDown();
            finish.countDown();
        }
    }

    @Test
    void theFormerCronExpressionNoLongerFires() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = fixture.addJob(JOB, EVERY_SECOND, inOneHour(), 5, GROUP);
            fixture.boot();
            await().atMost(TIMEOUT).until(() -> fixture.executionCount(JOB) > 0);

            job.updateActive(false);
            fixture.asRequest(() -> fixture.jobRegisterService.rescheduleJob(job.getId()));

            // A run that had already started may still end
            await().pollDelay(Duration.ofMillis(500)).atMost(TIMEOUT).until(() -> fixture.concurrentExecutions.get() == 0);
            final int executions = fixture.executionCount(JOB);
            await().during(Duration.ofSeconds(2)).atMost(TIMEOUT).until(() -> fixture.executionCount(JOB) == executions);
        }
    }

    /** The job is active and in the same group as another job, which runs until the latch is released. */
    private static ScheduledJobDetail bootWithOccupiedGroup(final MissedRunsFixture fixture, final CountDownLatch release) {
        fixture.jobBody = running -> {
            if (BLOCKING_JOB.toString().equals(running.getJobName())) {
                awaitLatch(release);
            }
        };
        final ScheduledJobDetail blockingJob = fixture.addJob(BLOCKING_JOB, DAILY_AT_MIDNIGHT, inOneHour(), 5, GROUP);
        final ScheduledJobDetail job = fixture.addJob(JOB, DAILY_AT_MIDNIGHT, inOneHour(), 5, GROUP);
        fixture.boot();
        executeJob(fixture, blockingJob, Set.of());
        await().atMost(TIMEOUT).until(() -> fixture.executionCount(BLOCKING_JOB) == 1);
        return job;
    }

    private static ScheduledJobRunHistory queueRun(final MissedRunsFixture fixture, final ScheduledJobDetail job) {
        final ScheduledJobRunHistory run = executeJob(fixture, job, PARAMETERS);
        assertThat(run.getStatus()).isEqualTo("pending");
        return run;
    }

    private static ScheduledJobRunHistory executeJob(final MissedRunsFixture fixture, final ScheduledJobDetail job,
            final Set<JobParameterDTO> parameters) {
        final AtomicReference<Long> runId = new AtomicReference<>();
        fixture.asRequest(() -> runId.set(fixture.jobRegisterService.executeJobWithParameters(job.getId(), parameters)));
        return fixture.runs.stream().filter(run -> run.getId().equals(runId.get())).findFirst().orElseThrow();
    }

    private static void awaitSuccess(final ScheduledJobRunHistory run) {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(run.getStatus()).isEqualTo("success"));
        assertThat(run.getEndTime()).isNotNull();
    }

    private static Date inOneHour() {
        return Date.from(Instant.now().plusSeconds(3600));
    }

    private static void awaitLatch(final CountDownLatch latch) {
        try {
            latch.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
