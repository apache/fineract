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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetJobsResponse;
import org.apache.fineract.client.models.JobDetailHistoryDataSwagger;
import org.apache.fineract.client.models.JobExecuteRequest;
import org.apache.fineract.client.models.JobExecuteResponse;
import org.apache.fineract.client.models.JobUpdateRequest;
import org.apache.fineract.client.models.JobUpdateResponse;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.infrastructure.jobs.service.JobName;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGlobalConfigurationHelper;
import org.apache.fineract.integrationtests.common.ParallelExecutionHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;

@Order(1)
public class SchedulerJobsTest extends FeignIntegrationTest {

    private final Map<Integer, Boolean> originalJobStatus = new ConcurrentHashMap<>();
    private Boolean originalSchedulerStatus;
    private FeignGlobalConfigurationHelper globalConfigurationHelper;

    @BeforeEach
    public void setup() {
        originalSchedulerStatus = SchedulerJobHelper.getSchedulerStatus();
        ParallelExecutionHelper.runInParallel(SchedulerJobHelper.getAllSchedulerJobIds(), (jobId) -> {
            GetJobsResponse schedulerJob = SchedulerJobHelper.getSchedulerJobById(jobId);
            originalJobStatus.put(jobId, schedulerJob.getActive());
        });
        globalConfigurationHelper = new FeignGlobalConfigurationHelper(fineractClient());
    }

    @AfterEach
    public void tearDown() {
        SchedulerJobHelper.updateSchedulerStatus(originalSchedulerStatus);
        ParallelExecutionHelper.runInParallel(SchedulerJobHelper.getAllSchedulerJobIds(),
                (jobId) -> SchedulerJobHelper.updateSchedulerJob(jobId, originalJobStatus.get(jobId)));
    }

    @Test // FINERACT-926
    public void testDateFormat() {
        // must start scheduler and make job active to have nextRunTime (which
        // is a
        // java.util.Date)
        SchedulerJobHelper.updateSchedulerStatus(true);
        int minJobId = SchedulerJobHelper.getAllSchedulerJobIds().stream().mapToInt(number -> number).min().orElse(Integer.MAX_VALUE);
        SchedulerJobHelper.updateSchedulerJob(minJobId, true);
        // Feign already deserializes nextRunTime into a typed OffsetDateTime, so a malformed date would fail here
        // with a deserialization error rather than needing to be manually parsed.
        await().until(() -> SchedulerJobHelper.getSchedulerJobById(minJobId).getNextRunTime(), Objects::nonNull);
    }

    @Test
    public void testFlippingSchedulerStatus() {
        SchedulerJobHelper.updateSchedulerStatus(true);
        assertEquals(true, SchedulerJobHelper.getSchedulerStatus(), "Verifying Scheduler Status after start");

        SchedulerJobHelper.updateSchedulerStatus(false);
        assertEquals(false, SchedulerJobHelper.getSchedulerStatus(), "Verifying Scheduler Status after stop");
    }

    @Test
    public void testNumberOfJobs() {
        List<Integer> jobIds = SchedulerJobHelper.getAllSchedulerJobIds();
        assertEquals(JobName.values().length, jobIds.size(), "Number of jobs in database and code do not match: " + jobIds);
    }

    @Test
    public void testFlippingJobsActiveStatus() throws InterruptedException {
        // Stop the Scheduler while we test flapping jobs' active on/off, to
        // avoid side
        // effects
        SchedulerJobHelper.updateSchedulerStatus(false);

        // For each retrieved scheduled job (by ID)...
        ParallelExecutionHelper.runInParallel(SchedulerJobHelper.getAllSchedulerJobIds(), this::updateJobStatus);
    }

    private void updateJobStatus(Integer jobId) {
        GetJobsResponse schedulerJob = SchedulerJobHelper.getSchedulerJobById(jobId);
        boolean active = !schedulerJob.getActive();
        JobUpdateResponse response = SchedulerJobHelper.updateSchedulerJob(jobId, active);
        // Verifying Scheduler Job updates
        assertEquals(active, response.getChanges().get("active"), "Verifying Scheduler Job Updates");
    }

    @Test
    public void testUpdateJobWithEmptyBodyFails() {
        int jobId = anySchedulerJobId();
        CallFailedRuntimeException exception = fail(
                () -> fineractClient().schedulerJob().updateJobDetail((long) jobId, new JobUpdateRequest()));
        assertEquals(400, exception.getStatus());
    }

    @Test
    public void testUpdateJobWithInvalidCronExpressionFails() {
        int jobId = anySchedulerJobId();
        CallFailedRuntimeException exception = fail(() -> fineractClient().schedulerJob().updateJobDetail((long) jobId,
                new JobUpdateRequest().cronExpression("not a valid cron expression")));
        assertEquals(400, exception.getStatus());
    }

    @Test
    public void testUpdateJobWithBlankDisplayNameFails() {
        int jobId = anySchedulerJobId();
        CallFailedRuntimeException exception = fail(
                () -> fineractClient().schedulerJob().updateJobDetail((long) jobId, new JobUpdateRequest().displayName("   ")));
        assertEquals(400, exception.getStatus());
    }

    @Test
    public void testUpdateJobWithValidCronExpressionReschedulesJob() {
        int jobId = anySchedulerJobId();
        String originalCron = SchedulerJobHelper.getSchedulerJobById(jobId).getCronExpression();
        String newCron = "0 0 0 1/1 * ? *";
        try {
            SchedulerJobHelper.updateSchedulerStatus(true);
            // an inactive job has no nextRunTime, so make sure it is active (tearDown restores the original status)
            SchedulerJobHelper.updateSchedulerJob(jobId, true);
            var originalNextRunTime = SchedulerJobHelper.getSchedulerJobById(jobId).getNextRunTime();
            JobUpdateResponse response = SchedulerJobHelper.updateSchedulerJob(jobId, new JobUpdateRequest().cronExpression(newCron));
            assertEquals(newCron, response.getChanges().get("cronExpression"), "Verifying Scheduler Job Updates");
            await().until(() -> SchedulerJobHelper.getSchedulerJobById(jobId).getNextRunTime(),
                    nextRunTime -> nextRunTime != null && !nextRunTime.equals(originalNextRunTime));
        } finally {
            SchedulerJobHelper.updateSchedulerJob(jobId, new JobUpdateRequest().cronExpression(originalCron));
        }
    }

    @Test
    public void testExecuteJobReturnsTheIdOfItsRun() {
        // the job must not be running already because of its cron expression
        SchedulerJobHelper.updateSchedulerStatus(false);
        long jobId = SchedulerJobHelper.getSchedulerJobIdByName(JobName.UPDATE_LOAN_ARREARS_AGEING.toString());

        JobExecuteResponse response = ok(() -> fineractClient().schedulerJob().executeJob(jobId, "executeJob", new JobExecuteRequest()));

        assertEquals(jobId, response.getResourceId());
        Long runId = response.getRunId();
        assertNotNull(runId);
        JobDetailHistoryDataSwagger run = await().atMost(Duration.ofMinutes(2)).until(
                () -> ok(() -> fineractClient().schedulerJob().retrieveOneJobRun(jobId, runId)),
                jobRun -> jobRun.getJobRunEndTime() != null);
        assertEquals(runId, run.getId());
        assertEquals("success", run.getStatus());
        assertEquals("application", run.getTriggerType());
        assertNull(run.getJobRunErrorMessage());
        assertNull(run.getJobRunErrorLog());

        long otherJobId = SchedulerJobHelper.getAllSchedulerJobIds().stream().filter(id -> id != jobId).findFirst().orElseThrow();
        CallFailedRuntimeException exception = fail(() -> fineractClient().schedulerJob().retrieveOneJobRun(otherJobId, runId));
        assertEquals(404, exception.getStatus());
    }

    private int anySchedulerJobId() {
        return SchedulerJobHelper.getAllSchedulerJobIds().stream().mapToInt(number -> number).min().orElseThrow();
    }

    @Test
    public void testTriggeringManualExecutionOfAllSchedulerJobs() {
        try {
            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                    new PutGlobalConfigurationsRequest().enabled(true));

            // Both date jobs write m_business_date: they race to insert the initial row while none exists yet, and
            // the business date job also writes the COB date row when COB date adjustment is enabled. Running them
            // next to each other makes one of them fail, so keep them out of the parallel batch.
            List<String> dateJobs = List.of(JobName.INCREASE_BUSINESS_DATE_BY_1_DAY.toString(),
                    JobName.INCREASE_COB_DATE_BY_1_DAY.toString());
            List<String> allJobs = SchedulerJobHelper.getAllSchedulerJobNames();
            assertTrue(allJobs.containsAll(dateJobs), "Date jobs are no longer named as expected, they would run in parallel: " + allJobs);

            ParallelExecutionHelper.runInParallel(allJobs.stream().filter(jobName -> !dateJobs.contains(jobName)).toList(),
                    SchedulerJobHelper::executeAndAwaitJob);
            dateJobs.forEach(SchedulerJobHelper::executeAndAwaitJob);
        } finally {
            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                    new PutGlobalConfigurationsRequest().enabled(false));
        }
    }
}
