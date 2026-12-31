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
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.apache.fineract.infrastructure.core.exception.PlatformInternalServerException;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.quartz.JobDataMap;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.scheduling.quartz.SchedulerFactoryBean;

/**
 * A job that the tenant scheduler does not know, for example an inactive job, runs on a temporary scheduler. These
 * tests make sure that no temporary scheduler stays alive after its one run.
 */
class JobRegisterServiceImplTemporarySchedulerTest {

    private static final JobName JOB = JobName.UPDATE_LOAN_ARREARS_AGEING;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Test
    void stopsTheTemporarySchedulerAfterTheRun() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addInactiveJob(fixture);

            execute(fixture, job);

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.executionCount(JOB)).isOne());
            assertNoTemporarySchedulerIsAlive();
        }
    }

    @Test
    void stopsTheTemporarySchedulerOfAVetoedRun() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addInactiveJob(fixture);
            job.setCurrentlyRunning(true);

            execute(fixture, job);

            assertNoTemporarySchedulerIsAlive();
            assertThat(fixture.executionCount(JOB)).as("the run is vetoed").isZero();
        }
    }

    @Test
    void stopsBothTemporarySchedulersWhenASecondCallIsVetoedDuringTheFirstRun() throws Exception {
        final CountDownLatch finishRun = new CountDownLatch(1);
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addInactiveJob(fixture);
            fixture.jobBody = running -> awaitLatch(finishRun);
            execute(fixture, job);
            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.executionCount(JOB)).isOne());

            execute(fixture, job);

            await().atMost(TIMEOUT)
                    .untilAsserted(() -> assertThat(temporarySchedulers()).as("only the scheduler of the active run is alive").hasSize(1));
            finishRun.countDown();
            assertNoTemporarySchedulerIsAlive();
            assertThat(fixture.executionCount(JOB)).isOne();
        } finally {
            finishRun.countDown();
        }
    }

    @Test
    void stopsOnlyItsOwnTemporarySchedulerWhenTwoTenantsRunTheSameJobId() throws Exception {
        final CountDownLatch finishFirst = new CountDownLatch(1);
        final CountDownLatch finishSecond = new CountDownLatch(1);
        try (MissedRunsFixture first = new MissedRunsFixture(false); MissedRunsFixture second = new MissedRunsFixture(false)) {
            final ScheduledJobDetail firstJob = addInactiveJob(first);
            final ScheduledJobDetail secondJob = addInactiveJob(second);
            secondJob.setId(firstJob.getId());
            first.jobBody = running -> awaitLatch(finishFirst);
            second.jobBody = running -> awaitLatch(finishSecond);
            execute(first, firstJob);
            execute(second, secondJob);
            await().atMost(TIMEOUT).untilAsserted(() -> {
                assertThat(first.executionCount(JOB)).isOne();
                assertThat(second.executionCount(JOB)).isOne();
            });
            final List<Thread> bothSchedulers = temporarySchedulers();
            assertThat(bothSchedulers).hasSize(2);
            assertThat(bothSchedulers).extracting(Thread::getName).doesNotHaveDuplicates();

            finishFirst.countDown();

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(temporarySchedulers()).hasSize(1));
            assertThat(temporarySchedulers().get(0).getName()).startsWith("temp" + second.tenant.getId() + "-");
            finishSecond.countDown();
            assertNoTemporarySchedulerIsAlive();
        } finally {
            finishFirst.countDown();
            finishSecond.countDown();
        }
    }

    @Test
    void stopsTheTemporarySchedulerWhenTheRunHistoryCannotBeSaved() throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addInactiveJob(fixture);
            // SchedulerJobListener cannot find the job after the run, so it throws an exception
            fixture.jobBody = running -> fixture.jobs.clear();

            execute(fixture, job);

            await().atMost(TIMEOUT).untilAsserted(() -> assertThat(fixture.executionCount(JOB)).isOne());
            assertNoTemporarySchedulerIsAlive();
        }
    }

    @Test
    void stopsTheTemporarySchedulerWhenTheJobCannotBeTriggered() throws Exception {
        assertTemporarySchedulerStopsWhenTriggerFails(new SchedulerException("trigger failed"), PlatformInternalServerException.class);
    }

    @Test
    void stopsTheTemporarySchedulerWhenTriggeringTheJobThrowsAnError() throws Exception {
        assertTemporarySchedulerStopsWhenTriggerFails(new NoClassDefFoundError("trigger failed"), NoClassDefFoundError.class);
    }

    private static void assertTemporarySchedulerStopsWhenTriggerFails(final Throwable failure, final Class<? extends Throwable> expected)
            throws Exception {
        try (MissedRunsFixture fixture = new MissedRunsFixture(false)) {
            final ScheduledJobDetail job = addInactiveJob(fixture);
            final Scheduler scheduler = mock(Scheduler.class);
            doThrow(failure).when(scheduler).triggerJob(any(JobKey.class), any(JobDataMap.class));

            try (MockedConstruction<SchedulerFactoryBean> factories = mockConstruction(SchedulerFactoryBean.class,
                    (factory, context) -> when(factory.getScheduler()).thenReturn(scheduler))) {
                assertThatThrownBy(() -> execute(fixture, job)).isInstanceOf(expected);
                assertThat(factories.constructed()).hasSize(1);
            }

            verify(scheduler).shutdown();
        }
    }

    /** {@code boot} gives the job its key, but does not register an inactive job with the tenant scheduler. */
    private static ScheduledJobDetail addInactiveJob(final MissedRunsFixture fixture) {
        final ScheduledJobDetail job = fixture.addJob(JOB, DAILY_AT_MIDNIGHT, new Date(System.currentTimeMillis() + 3_600_000));
        job.setActiveSchedular(false);
        fixture.boot();
        return job;
    }

    private static void execute(final MissedRunsFixture fixture, final ScheduledJobDetail job) {
        fixture.asRequest(() -> fixture.jobRegisterService.executeJob(job, null, Set.of(), null));
    }

    private static void assertNoTemporarySchedulerIsAlive() {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(temporarySchedulers()).isEmpty());
    }

    /** Each Quartz scheduler has one scheduler thread, and the name of the thread starts with the scheduler name. */
    private static List<Thread> temporarySchedulers() {
        return Thread.getAllStackTraces().keySet().stream().filter(Thread::isAlive)
                .filter(thread -> thread.getName().startsWith("temp") && thread.getName().endsWith("_QuartzSchedulerThread")).toList();
    }

    private static void awaitLatch(final CountDownLatch latch) {
        try {
            assertThat(latch.await(TIMEOUT.toSeconds() * 2, TimeUnit.SECONDS)).isTrue();
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
