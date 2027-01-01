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
import static org.apache.fineract.infrastructure.jobs.service.MissedRunsFixture.missedDailyRuns;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Set;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.exception.JobAlreadyRunningException;
import org.junit.jupiter.api.Test;

class JobRegisterServiceImplTest {

    private static final int DAYS_DOWN = 3;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Test
    void resumeReplaysTheRunsSkippedWhileSuspendedWhenEnabled() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            final ScheduledJobDetail job = fixture.addJob(JobName.INCREASE_BUSINESS_DATE_BY_1_DAY, DAILY_AT_MIDNIGHT,
                    new Date(System.currentTimeMillis() + 3_600_000));
            fixture.boot();
            fixture.asRequest(fixture.jobRegisterService::pauseScheduler);
            // what the fires vetoed during the suspension leave behind (see the restart test for the veto itself)
            job.setNextRunTime(midnightDaysAgo(DAYS_DOWN).toInstant());
            job.setTriggerMisfired(true);

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.executionCount(JobName.INCREASE_BUSINESS_DATE_BY_1_DAY))
                    .isEqualTo(missedDailyRuns(DAYS_DOWN)));
            assertThat(job.isTriggerMisfired()).isFalse();
            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(job.getNextRunTime()).isAfter(Instant.now()));
        }
    }

    @Test
    void restartWhileSuspendedKeepsTheMissedRunsPendingUntilResume() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            fixture.schedulerDetail.setSuspended(true);
            fixture.schedulerDetail.setResetSchedulerOnBootup(false);
            final Date missedSince = midnightDaysAgo(DAYS_DOWN);
            final ScheduledJobDetail job = fixture.addJob(JobName.INCREASE_BUSINESS_DATE_BY_1_DAY, DAILY_AT_MIDNIGHT, missedSince);
            fixture.addJob(JobName.UPDATE_LOAN_ARREARS_AGEING, DAILY_AT_MIDNIGHT, missedSince);

            fixture.boot();

            await().atMost(TIMEOUT).until(job::isTriggerMisfired);
            await().during(Duration.ofSeconds(1)).atMost(TIMEOUT)
                    .untilAsserted(() -> assertThat(fixture.executions).as("everything is vetoed while suspended").isEmpty());
            assertThat(job.getNextRunTime()).as("a vetoed fire does not advance next_run_time").isEqualTo(missedSince.toInstant());

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            await().atMost(TIMEOUT).untilAsserted(() -> {
                assertThat(fixture.executionCount(JobName.INCREASE_BUSINESS_DATE_BY_1_DAY)).isEqualTo(missedDailyRuns(DAYS_DOWN));
                assertThat(fixture.executionCount(JobName.UPDATE_LOAN_ARREARS_AGEING)).isEqualTo(1);
            });
            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(job.getNextRunTime()).isAfter(Instant.now()));
            assertThat(job.isTriggerMisfired()).isFalse();
        }
    }

    @Test
    void resumeDoesNotRegisterAJobAgainThatHasNothingMissed() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            fixture.schedulerDetail.setSuspended(true);
            final ScheduledJobDetail job = fixture.addJob(JobName.UPDATE_LOAN_ARREARS_AGEING, DAILY_AT_MIDNIGHT,
                    new Date(System.currentTimeMillis() + 3_600_000));
            fixture.boot();
            final Instant nextRunTime = job.getNextRunTime();

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            await().during(Duration.ofSeconds(1)).atMost(TIMEOUT)
                    .untilAsserted(() -> assertThat(fixture.executionCount(JobName.UPDATE_LOAN_ARREARS_AGEING)).isZero());
            assertThat(job.getNextRunTime()).isEqualTo(nextRunTime);
        }
    }

    @Test
    void resumeKeepsTheLegacyMisfiredReplayWhenDisabled() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            fixture.schedulerDetail.setExecuteInstructionForMisfiredJobs(true);
            final ScheduledJobDetail job = fixture.addJob(JobName.UPDATE_LOAN_ARREARS_AGEING, DAILY_AT_MIDNIGHT,
                    midnightDaysAgo(DAYS_DOWN));
            fixture.boot();
            fixture.schedulerDetail.setSuspended(true);
            job.setNextRunTime(midnightDaysAgo(DAYS_DOWN).toInstant());
            job.setTriggerMisfired(true);

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            assertThat(fixture.schedulerDetail.isSuspended()).isFalse();
            assertThat(job.isTriggerMisfired()).isFalse();
            assertThat(job.getNextRunTime()).as("legacy resume takes the trigger's next fire time").isAfter(Instant.now());
            // The legacy replay is fired asynchronously, then next_run_time is moved to the future on the same,
            // synchronous call above - a "cron" fire would be vetoed by that future next_run_time on whichever
            // thread processes it (FINERACT-2918). Firing it as "misfire" bypasses that veto, so the replay runs
            // reliably instead of racing the veto check.
            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.executionCount(JobName.UPDATE_LOAN_ARREARS_AGEING)).isOne());
        }
    }

    @Test
    void legacyResumeUpdatesOnlyTheMisfireColumnsOfAJob() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            fixture.schedulerDetail.setExecuteInstructionForMisfiredJobs(true);
            final ScheduledJobDetail job = fixture.addJob(JobName.UPDATE_LOAN_ARREARS_AGEING, DAILY_AT_MIDNIGHT,
                    midnightDaysAgo(DAYS_DOWN));
            // not in Quartz, so the resume starts no run, and a save can only come from startScheduler() itself
            job.setActiveSchedular(false);
            fixture.boot();
            fixture.schedulerDetail.setSuspended(true);
            job.setTriggerMisfired(true);
            // a manual run is still going when the scheduler is resumed
            job.setCurrentlyRunning(true);
            clearInvocations(fixture.jobRepository);

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            verify(fixture.jobRepository).updateMisfireState(job.getId(), job.getNextRunTime(), false, false);
            verify(fixture.jobRepository, never()).save(any(ScheduledJobDetail.class));
        }
    }

    @Test
    void resumeWithMissedRunsEnabledUpdatesOnlyTheReplayColumnsOfAJob() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            // nothing missed and the next fire is an hour away, so the resume starts no run that would save the job
            final ScheduledJobDetail job = fixture.addJob(JobName.UPDATE_LOAN_ARREARS_AGEING, DAILY_AT_MIDNIGHT,
                    new Date(System.currentTimeMillis() + 3_600_000));
            fixture.boot();
            fixture.schedulerDetail.setSuspended(true);
            // a manual run is still going when the scheduler is resumed
            job.setCurrentlyRunning(true);
            clearInvocations(fixture.jobRepository);

            fixture.asRequest(fixture.jobRegisterService::startScheduler);

            verify(fixture.jobRepository).updateReplayMissedRunsState(job.getId(), job.getNextRunTime(), null, false);
            verify(fixture.jobRepository, never()).save(any(ScheduledJobDetail.class));
        }
    }

    @Test
    void executeJobWithParametersRefusesAJobThatIsAlreadyRunning() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(true)) {
            final ScheduledJobDetail job = fixture.addJob(JobName.LOAN_COB, DAILY_AT_MIDNIGHT,
                    new Date(System.currentTimeMillis() + 3_600_000));
            fixture.boot();
            job.setCurrentlyRunning(true);
            assertThatThrownBy(() -> fixture.asRequest(() -> fixture.jobRegisterService.executeJobWithParameters(job.getId(), Set.of())))
                    .isInstanceOf(JobAlreadyRunningException.class)
                    .hasMessage("Job Loan COB is already running. Wait for it to finish before starting it again.");
            assertThat(fixture.executionCount(JobName.LOAN_COB)).isZero();
        }
    }
}
