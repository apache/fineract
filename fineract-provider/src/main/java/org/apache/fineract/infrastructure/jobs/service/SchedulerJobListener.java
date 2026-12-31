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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.tenant.TenantDetailsService;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.JobListener;
import org.quartz.Trigger;
import org.springframework.stereotype.Component;

/**
 * Global job Listener class to set Tenant details to {@link ThreadLocalContextUtil} for batch Job and stores the batch
 * job status to database after the execution
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchedulerJobListener implements JobListener {

    private final TenantDetailsService tenantDetailsService;
    private final ScheduledJobReadService scheduledJobReadService;
    private final SchedulerWritePlatformService schedulerService;

    @Override
    public String getName() {
        return SchedulerServiceConstants.DEFAULT_LISTENER_NAME;
    }

    @Override
    public void jobToBeExecuted(final JobExecutionContext context) {
        try {
            withRunId(context, runId -> this.schedulerService.startRunHistory(runId, context.getFireTime().toInstant()));
        } catch (final RuntimeException e) {
            // Quartz does not run the job when a listener throws here, and the job would stay marked as currently
            // running
            log.error("Could not mark the run of job {} as running", context.getJobDetail().getKey(), e);
        }
    }

    @Override
    public void jobExecutionVetoed(final JobExecutionContext context) {
        withRunId(context, runId -> this.schedulerService.finishRunHistory(runId, SchedulerServiceConstants.STATUS_SKIPPED,
                "Job was not started: it is already running, or its status could not be checked"));
    }

    /**
     * Calls the action with the run id and with the tenant of the job set. Only runs started through executeJob have a
     * run id, for all others this does nothing.
     */
    private void withRunId(final JobExecutionContext context, final Consumer<Long> action) {
        final JobDataMap jobDataMap = context.getMergedJobDataMap();
        if (!jobDataMap.containsKey(SchedulerServiceConstants.RUN_ID)) {
            return;
        }
        final String tenantIdentifier = jobDataMap.getString(SchedulerServiceConstants.TENANT_IDENTIFIER);
        final FineractPlatformTenant existingTenant = ThreadLocalContextUtil.getTenant();
        boolean contextInitialized = false;

        try {
            if (existingTenant == null || !existingTenant.getTenantIdentifier().equals(tenantIdentifier)) {
                contextInitialized = true;
                ThreadLocalContextUtil.setTenant(tenantDetailsService.loadTenantById(tenantIdentifier));
            }
            action.accept(jobDataMap.getLong(SchedulerServiceConstants.RUN_ID));
        } finally {
            if (contextInitialized) {
                ThreadLocalContextUtil.reset();
            }
        }
    }

    @Override
    public void jobWasExecuted(final JobExecutionContext context, final JobExecutionException jobException) {
        final String tenantIdentifier = context.getMergedJobDataMap().getString(SchedulerServiceConstants.TENANT_IDENTIFIER);
        final FineractPlatformTenant existingTenant = ThreadLocalContextUtil.getTenant();
        boolean contextInitialized = false;

        try {
            if (existingTenant == null || !existingTenant.getTenantIdentifier().equals(tenantIdentifier)) {
                contextInitialized = true;
                final FineractPlatformTenant tenant = tenantDetailsService.loadTenantById(tenantIdentifier);
                ThreadLocalContextUtil.setTenant(tenant);
            }

            final Trigger trigger = context.getTrigger();

            final JobKey key = context.getJobDetail().getKey();
            final String jobKey = key.getName() + SchedulerServiceConstants.JOB_KEY_SEPERATOR + key.getGroup();
            final ScheduledJobDetail scheduledJobDetails = this.scheduledJobReadService.findByJobKey(jobKey);
            String status = SchedulerServiceConstants.STATUS_SUCCESS;
            String errorMessage = null;
            String errorLog = null;
            if (jobException != null) {
                status = SchedulerServiceConstants.STATUS_FAILED;
                final Throwable throwable = getCauseFromException(jobException, 0);
                StackTraceElement[] stackTraceElements = null;
                errorMessage = throwable.getMessage();
                stackTraceElements = throwable.getStackTrace();
                final StringBuilder sb = new StringBuilder(throwable.toString());
                for (final StackTraceElement element : stackTraceElements) {
                    sb.append("\n \t at ").append(element.getClassName()).append(".").append(element.getMethodName()).append("(")
                            .append(element.getLineNumber()).append(")");
                }
                errorLog = sb.toString();

            }
            String triggerType = SchedulerServiceConstants.TRIGGER_TYPE_CRON;
            if (context.getMergedJobDataMap().containsKey(SchedulerServiceConstants.TRIGGER_TYPE_REFERENCE)) {
                triggerType = context.getMergedJobDataMap().getString(SchedulerServiceConstants.TRIGGER_TYPE_REFERENCE);
            }
            if (SchedulerServiceConstants.TRIGGER_TYPE_CRON.equals(triggerType) && trigger.getNextFireTime() != null
                    && trigger.getNextFireTime().toInstant().isAfter(scheduledJobDetails.getNextRunTime())) {
                scheduledJobDetails.setNextRunTime(trigger.getNextFireTime().toInstant());
            }

            scheduledJobDetails.setPreviousRunStartTime(context.getFireTime().toInstant());
            scheduledJobDetails.setCurrentlyRunning(false);

            ScheduledJobRunHistory runHistory = null;
            if (context.getMergedJobDataMap().containsKey(SchedulerServiceConstants.RUN_ID)) {
                runHistory = this.scheduledJobReadService
                        .findRunHistoryById(context.getMergedJobDataMap().getLong(SchedulerServiceConstants.RUN_ID));
            }
            if (runHistory == null) {
                // Only runs started through executeJob have a row already, e.g. a cron run gets its row here
                final Long version = this.scheduledJobReadService.fetchMaxVersionBy(jobKey) + 1;
                runHistory = new ScheduledJobRunHistory().setScheduledJobDetail(scheduledJobDetails).setVersion(version)
                        .setTriggerType(triggerType);
            }
            // The job finds its last run by this start time, so it has to be equal to previousRunStartTime
            runHistory.setStartTime(context.getFireTime().toInstant()).setEndTime(Instant.now().truncatedTo(ChronoUnit.MILLIS))
                    .setStatus(status).setErrorMessage(errorMessage).setErrorLog(errorLog);

            this.schedulerService.saveOrUpdate(scheduledJobDetails, runHistory);
        } finally {
            if (contextInitialized) {
                ThreadLocalContextUtil.reset();
            }
        }
    }

    private Throwable getCauseFromException(final Throwable exception, final int stackTraceLevel) {
        if (stackTraceLevel <= SchedulerServiceConstants.STACK_TRACE_LEVEL && exception.getCause() != null
                && (exception.getCause().toString().contains(SchedulerServiceConstants.SCHEDULER_EXCEPTION)
                        || exception.getCause().toString().contains(SchedulerServiceConstants.JOB_EXECUTION_EXCEPTION)
                        || exception.getCause().toString().contains(SchedulerServiceConstants.JOB_METHOD_INVOCATION_FAILED_EXCEPTION))) {
            return getCauseFromException(exception.getCause(), stackTraceLevel + 1);
        } else if (exception.getCause() != null) {
            return exception.getCause();
        }
        return exception;
    }

}
