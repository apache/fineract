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
package org.apache.fineract.test.initializer.suite;

import static org.apache.fineract.client.feign.util.FeignCalls.executeVoid;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.GetJobsResponse;
import org.apache.fineract.client.models.JobExecuteRequest;
import org.apache.fineract.client.models.JobUpdateRequest;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JobSuiteInitializerStep implements FineractSuiteInitializerStep {

    public static final String SEND_ASYNCHRONOUS_EVENTS_JOB_NAME = "Send Asynchronous Events";
    public static final String EVERY_1_SECONDS = "0/1 * * * * ?";
    public static final String EVERY_60_SECONDS = "0 0/1 * * * ?";

    private final FineractFeignClient fineractClient;
    private List<Long> deactivatedJobIds = List.of();

    public JobSuiteInitializerStep(FineractFeignClient fineractClient) {
        log.debug("=== JobSuiteInitializerStep: Constructor called - bean is being created ===");
        this.fineractClient = fineractClient;
        log.debug("=== JobSuiteInitializerStep: FineractFeignClient injected successfully ===");
    }

    @Override
    public void initializeForSuite() throws InterruptedException {
        log.debug("=== JobSuiteInitializerStep.initializeForSuite() - START ===");
        deactivateOtherJobs();
        enableAndExecuteEventJob();
        log.debug("=== JobSuiteInitializerStep.initializeForSuite() - COMPLETED successfully ===");
    }

    /**
     * The event job needs a started scheduler, but a started scheduler also runs all the other active jobs on the real
     * clock. After midnight in the tenant time zone, those jobs add transactions to the loans of the scenario in
     * progress. Thus only the event job stays active. A scenario can start an inactive job through the API.
     */
    private void deactivateOtherJobs() {
        deactivatedJobIds = ok(() -> fineractClient.schedulerJob().retrieveAllSchedulerJobs()).stream()
                .filter(job -> Boolean.TRUE.equals(job.getActive()))
                .filter(job -> !SEND_ASYNCHRONOUS_EVENTS_JOB_NAME.equals(job.getDisplayName())).map(GetJobsResponse::getJobId).toList();
        deactivatedJobIds.forEach(jobId -> updateJobActive(jobId, false));
        log.debug("Deactivated {} jobs for the suite", deactivatedJobIds.size());
    }

    private void updateJobActive(Long jobId, boolean active) {
        executeVoid(() -> fineractClient.schedulerJob().updateJobDetail(jobId, new JobUpdateRequest().active(active)));
    }

    private void enableAndExecuteEventJob() throws InterruptedException {
        log.debug("=== Initializing Send Asynchronous Events job ===");
        Long jobId = updateExternalEventJobFrequency(EVERY_1_SECONDS);
        log.debug("=== Updated cron expression to EVERY_1_SECONDS ===");

        // Manually execute once immediately to publish any queued events from initialization
        log.debug("Manually executing '{}' job once to publish queued events...", SEND_ASYNCHRONOUS_EVENTS_JOB_NAME);
        Long runId = ok(() -> fineractClient.schedulerJob().executeJob(jobId, new JobExecuteRequest(), Map.of("command", "executeJob")))
                .getRunId();
        log.debug("Started job run {}", runId);

        boolean jobRan = false;
        for (int i = 0; i < 30; i++) {
            Thread.sleep(200);
            if (isRunFinished(jobId, runId)) {
                jobRan = true;
                break;
            }
        }

        if (!jobRan) {
            log.warn("WARNING: Job execution could not be confirmed: run {} has not finished", runId);
        }

        // SchedulerGlobalInitializerStep stops the scheduler globally, so start it here to run the job every 1 second.
        // Start it only after the manual run has finished: startScheduler() saves the job row it read earlier, and if
        // the run ends in between, that save sets currentlyRunning back to true and every cron run is vetoed.
        log.debug("Starting scheduler to enable automatic job execution every 1 second...");
        executeVoid(() -> fineractClient.scheduler().handleCommandsScheduler("start", Map.of()));
        log.debug("Scheduler started successfully");

        // Wait for events to propagate to ActiveMQ
        log.debug("Waiting 1 second for event propagation to ActiveMQ...");
        Thread.sleep(1000);
        log.debug("Scheduler is now running - job will execute every 1 second automatically");
    }

    private boolean isRunFinished(Long jobId, Long runId) {
        try {
            // The run is in the history from the start, but it only has an end time once it has finished
            var run = ok(() -> fineractClient.schedulerJob().retrieveOneJobRun(jobId, runId));
            log.debug("Job run {} has the status {}", runId, run.getStatus());
            return run.getJobRunEndTime() != null;
        } catch (Exception e) {
            log.warn("Failed to retrieve job run {}: {}", runId, e.getMessage());
            return false;
        }
    }

    @Override
    public void resetAfterSuite() {
        log.debug("=== JobSuiteInitializerStep.resetAfterSuite() - START ===");

        // Stop the scheduler to prevent jobs from running between test suites
        log.debug("Stopping scheduler...");
        try {
            executeVoid(() -> fineractClient.scheduler().handleCommandsScheduler(Map.of("command", "stop")));
            log.debug("Scheduler stopped successfully");
        } catch (Exception e) {
            log.warn("Failed to stop scheduler: {}", e.getMessage());
        }

        // Reset cron expression to default
        updateExternalEventJobFrequency(EVERY_60_SECONDS);

        // The scheduler is stopped, thus these jobs do not run before the next suite deactivates them again
        deactivatedJobIds.forEach(jobId -> updateJobActive(jobId, true));
        deactivatedJobIds = List.of();
        log.debug("=== JobSuiteInitializerStep.resetAfterSuite() - COMPLETED ===");
    }

    private Long updateExternalEventJobFrequency(String cronExpression) {
        GetJobsResponse externalEventJobResponse = ok(() -> fineractClient.schedulerJob().retrieveAllSchedulerJobs()).stream()
                .filter(r -> r.getDisplayName().equals(SEND_ASYNCHRONOUS_EVENTS_JOB_NAME)).findAny()
                .orElseThrow(() -> new IllegalStateException(SEND_ASYNCHRONOUS_EVENTS_JOB_NAME + " is not found"));
        Long jobId = externalEventJobResponse.getJobId();
        executeVoid(() -> fineractClient.schedulerJob().updateJobDetail(jobId, new JobUpdateRequest().cronExpression(cronExpression)));
        return jobId;
    }
}
