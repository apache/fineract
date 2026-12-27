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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.text.ParseException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.JobIsNotFoundOrNotEnabledException;
import org.apache.fineract.infrastructure.core.exception.PlatformInternalServerException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.data.JobParameterDTO;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetail;
import org.apache.fineract.infrastructure.jobs.exception.JobAlreadyRunningException;
import org.apache.fineract.infrastructure.jobs.exception.JobNodeIdMismatchingException;
import org.apache.fineract.infrastructure.jobs.exception.JobNotFoundException;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameData;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameService;
import org.quartz.CronTrigger;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.JobListener;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;
import org.quartz.TriggerKey;
import org.quartz.TriggerListener;
import org.springframework.batch.core.configuration.JobRegistry;
import org.springframework.batch.core.job.Job;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.scheduling.quartz.CronTriggerFactoryBean;
import org.springframework.scheduling.quartz.MethodInvokingJobDetailFactoryBean;
import org.springframework.scheduling.quartz.SchedulerFactoryBean;
import org.springframework.stereotype.Service;

/**
 * Service class to create and load batch jobs to Scheduler using {@link SchedulerFactoryBean}
 * ,{@link MethodInvokingJobDetailFactoryBean} and {@link CronTriggerFactoryBean}
 */
@RequiredArgsConstructor
@Service
@Slf4j
public class JobRegisterServiceImpl implements JobRegisterService, ApplicationListener<ContextClosedEvent> {

    private static final String JOB_EXECUTION_FAILED_MESSAGE = "Job execution failed for job with name: ";

    private static final Map<String, Scheduler> SCHEDULERS = new ConcurrentHashMap<>(4);

    private final SchedulerWritePlatformService schedulerWritePlatformService;
    private final SchedulerJobListener schedulerJobListener;
    private final SchedulerTriggerListener globalSchedulerTriggerListener;
    private final FineractProperties fineractProperties;
    private final JobRegistry jobRegistry;
    private final JobStarter jobStarter;
    private final JobNameService jobNameService;
    private final ScheduledJobReadService scheduledJobReadService;

    private static final String JOB_STARTER_METHOD_NAME = "run";

    @SuppressFBWarnings("SLF4J_SIGN_ONLY_FORMAT")
    public void executeJob(final ScheduledJobDetail scheduledJobDetail, String triggerType, Set<JobParameterDTO> jobParameterDTOSet,
            final Long runId) {
        try {
            final JobDataMap jobDataMap = new JobDataMap();
            if (triggerType == null) {
                triggerType = SchedulerServiceConstants.TRIGGER_TYPE_APPLICATION;
            }
            jobDataMap.put(SchedulerServiceConstants.TRIGGER_TYPE_REFERENCE, triggerType);
            jobDataMap.put(SchedulerServiceConstants.TENANT_IDENTIFIER, ThreadLocalContextUtil.getTenant().getTenantIdentifier());
            if (runId != null) {
                jobDataMap.put(SchedulerServiceConstants.RUN_ID, runId);
            }
            final String schedulerName = getSchedulerName(scheduledJobDetail);
            final Scheduler scheduler = SCHEDULERS.get(schedulerName);
            final JobDetail jobDetail = createJobDetail(scheduledJobDetail, jobParameterDTOSet);
            JobKey jobKey = jobDetail.getKey();
            // An inactive job has no cron trigger. Its job detail can still be in the scheduler: see removeCronTrigger
            if (scheduler == null || !scheduler.checkExists(getTriggerKey(scheduledJobDetail))) {
                executeOnTemporaryScheduler(scheduledJobDetail, jobDetail, jobDataMap);
            } else {
                // Values of the trigger have precedence over those of the job detail, thus only this run gets its
                // parameters. The job detail in the scheduler stays as it is, because the cron runs use it.
                jobDataMap.putAll(jobDetail.getJobDataMap());
                scheduler.triggerJob(jobKey, jobDataMap);
            }
        } catch (JobIsNotFoundOrNotEnabledException e) {
            final String msg = "Job is not found or it is disabled with job ID: " + scheduledJobDetail.getId();
            log.error("{}", msg, e);
            markRunAsNotStarted(runId);
            throw e;
        } catch (final Exception e) {
            final String msg = "Job execution failed for job with id:" + scheduledJobDetail.getId();
            log.error("{}", msg, e);
            markRunAsNotStarted(runId);
            throw new PlatformInternalServerException("error.msg.scheduler.job.execution.failed", msg, scheduledJobDetail.getId(), e);
        } catch (final Error e) {
            // The job did not start, so nothing else would end its run
            markRunAsNotStarted(runId);
            throw e;
        }

    }

    private void markRunAsNotStarted(final Long runId) {
        if (runId == null) {
            return;
        }
        try {
            this.schedulerWritePlatformService.finishRunHistory(runId, SchedulerServiceConstants.STATUS_FAILED, "Job could not be started");
        } catch (final RuntimeException e) {
            // The caller has to get the reason why the job did not start, not this error
            log.error("Could not mark job run {} as failed", runId, e);
        }
    }

    private void executeOnTemporaryScheduler(final ScheduledJobDetail scheduledJobDetail, final JobDetail jobDetail,
            final JobDataMap jobDataMap) throws Exception {
        final String tempSchedulerName = getTemporarySchedulerName(scheduledJobDetail);
        // Quartz does not call the subsequent listeners when a listener throws an exception. Thus the stop listener is
        // the first one: the scheduler stops although schedulerJobListener cannot save the run history.
        final Scheduler tempScheduler = createScheduler(tempSchedulerName, 1, new SchedulerStopListener(this), schedulerJobListener);
        jobDataMap.put(SchedulerServiceConstants.SCHEDULER_NAME, tempSchedulerName);
        SCHEDULERS.put(tempSchedulerName, tempScheduler);
        try {
            tempScheduler.addJob(jobDetail, true);
            tempScheduler.triggerJob(jobDetail.getKey(), jobDataMap);
        } catch (final Throwable e) {
            // Also an Error: no listener stops a scheduler that did not start the job
            stopScheduler(tempSchedulerName);
            throw e;
        }
    }

    public void rescheduleJob(final ScheduledJobDetail scheduledJobDetail) {
        try {
            removeCronTrigger(scheduledJobDetail);
            scheduleJob(scheduledJobDetail, false);
            this.schedulerWritePlatformService.saveOrUpdate(scheduledJobDetail);
        } catch (final Exception throwable) {
            final String stackTrace = getStackTraceAsString(throwable);
            scheduledJobDetail.setErrorLog(stackTrace);
            this.schedulerWritePlatformService.saveOrUpdate(scheduledJobDetail);
        }
    }

    @Override
    public void pauseScheduler() {
        final SchedulerDetail schedulerDetail = this.scheduledJobReadService.retrieveSchedulerDetail();
        if (!schedulerDetail.isSuspended()) {
            schedulerDetail.setSuspended(true);
            this.schedulerWritePlatformService.updateSchedulerDetail(schedulerDetail);
        }
    }

    @Override
    public void startScheduler() {
        final SchedulerDetail schedulerDetail = this.scheduledJobReadService.retrieveSchedulerDetail();
        if (schedulerDetail.isSuspended()) {
            schedulerDetail.setSuspended(false);
            this.schedulerWritePlatformService.updateSchedulerDetail(schedulerDetail);
            if (fineractProperties.getJob().isExecuteMissedRuns()) {
                replayMissedRuns();
            } else if (schedulerDetail.isExecuteInstructionForMisfiredJobs()) {
                final List<ScheduledJobDetail> scheduledJobDetails = this.scheduledJobReadService
                        .retrieveAllJobs(fineractProperties.getNodeId());
                for (final ScheduledJobDetail jobDetail : scheduledJobDetails) {
                    if (jobDetail.isTriggerMisfired()) {
                        if (jobDetail.isActiveSchedular()) {
                            // Fire the misfire replay as a "misfire" trigger, not "cron":
                            // processJobDetailForExecution()
                            // vetoes a "cron" fire whose nextRunTime is in the future, and nextRunTime is advanced to
                            // the future by this very method right below, racing the async veto check on another
                            // thread. Any non-cron trigger type bypasses that specific veto condition without
                            // weakening it for genuinely-not-due cron fires; "misfire" (rather than reusing
                            // "application", the manual /jobs/{id}?command=executeJob API's type) keeps the two
                            // distinguishable in job run history.
                            executeJob(jobDetail, SchedulerServiceConstants.TRIGGER_TYPE_MISFIRE, Collections.emptySet(), null);
                            jobDetail.setMismatchedJob(false);
                        }
                        final String schedulerName = getSchedulerName(jobDetail);
                        final Scheduler scheduler = SCHEDULERS.get(schedulerName);
                        if (scheduler != null) {
                            try {
                                // Only the cron trigger: a manual run can still wait for a thread, also when the job
                                // is inactive and thus has no next run time
                                final Trigger trigger = scheduler.getTrigger(getTriggerKey(jobDetail));
                                if (trigger != null && trigger.getNextFireTime() != null
                                        && trigger.getNextFireTime().toInstant().isAfter(jobDetail.getNextRunTime())) {
                                    jobDetail.setNextRunTime(trigger.getNextFireTime().toInstant());
                                }
                            } catch (final SchedulerException e) {
                                log.error("Error occurred.", e);
                            }
                        }
                        jobDetail.setTriggerMisfired(false);
                        this.schedulerWritePlatformService.saveOrUpdate(jobDetail);
                    }
                }
            }
        }
    }

    /**
     * A fire that was vetoed because the scheduler was suspended never advanced next_run_time, so it still names the
     * first run that did not happen. Registering the job again with that time as the trigger's start makes Quartz
     * replay what was missed, in the same way as on boot.
     */
    private void replayMissedRuns() {
        for (final ScheduledJobDetail jobDetail : this.scheduledJobReadService.retrieveAllJobs(fineractProperties.getNodeId())) {
            if (jobDetail.isActiveSchedular() && isInThePast(jobDetail.getNextRunTime())) {
                final boolean currentlyRunning = jobDetail.isCurrentlyRunning();
                try {
                    removeCronTrigger(jobDetail);
                } catch (final SchedulerException e) {
                    log.error("Error occurred.", e);
                }
                scheduleJob(jobDetail, true);
                // a manually started run may be in progress: keep the veto that stops a second one
                jobDetail.setCurrentlyRunning(currentlyRunning);
            }
            jobDetail.setTriggerMisfired(false);
            this.schedulerWritePlatformService.saveOrUpdate(jobDetail);
        }
    }

    /**
     * Stops the cron runs of the job. The job itself stays in the scheduler: deleting it would also delete the triggers
     * of runs that were started through executeJob and still wait for a thread. Quartz calls no listener for these, so
     * their rows in the run history would stay pending.
     */
    private void removeCronTrigger(final ScheduledJobDetail scheduledJobDetail) throws SchedulerException {
        final Scheduler scheduler = SCHEDULERS.get(getSchedulerName(scheduledJobDetail));
        if (scheduler != null) {
            scheduler.unscheduleJob(getTriggerKey(scheduledJobDetail));
        }
    }

    @Override
    public void rescheduleJob(final Long jobId) {
        final ScheduledJobDetail scheduledJobDetail = this.scheduledJobReadService.findByJobId(jobId);
        final String nodeIdStored = scheduledJobDetail.getNodeId().toString();
        if (nodeIdStored.equals(fineractProperties.getNodeId()) || nodeIdStored.equals("0")) {
            rescheduleJob(scheduledJobDetail);
        } else {
            scheduledJobDetail.setMismatchedJob(true);
            this.schedulerWritePlatformService.saveOrUpdate(scheduledJobDetail);
            throw new JobNodeIdMismatchingException(nodeIdStored, fineractProperties.getNodeId());
        }
    }

    @Override
    public Long executeJobWithParameters(final Long jobId, Set<JobParameterDTO> jobParameterDTOSet) {
        final ScheduledJobDetail scheduledJobDetail = this.scheduledJobReadService.findByJobId(jobId);
        if (scheduledJobDetail == null) {
            throw new JobNotFoundException(String.valueOf(jobId));
        }
        if (scheduledJobDetail.isCurrentlyRunning()) {
            throw new JobAlreadyRunningException(scheduledJobDetail.getJobName());
        }
        final String nodeIdStored = scheduledJobDetail.getNodeId().toString();

        if (nodeIdStored.equals(fineractProperties.getNodeId()) || nodeIdStored.equals("0")) {
            final Long runId = this.schedulerWritePlatformService.createPendingRunHistory(scheduledJobDetail,
                    SchedulerServiceConstants.TRIGGER_TYPE_APPLICATION);
            executeJob(scheduledJobDetail, null, jobParameterDTOSet, runId);
            return runId;
        } else {
            scheduledJobDetail.setMismatchedJob(true);
            this.schedulerWritePlatformService.saveOrUpdate(scheduledJobDetail);
            throw new JobNodeIdMismatchingException(nodeIdStored, fineractProperties.getNodeId());
        }
    }

    @Override
    public boolean isSchedulerRunning() {
        return !this.scheduledJobReadService.retrieveSchedulerDetail().isSuspended();
    }

    /**
     * Need to use ContextClosedEvent instead of ContextStoppedEvent because in case Spring Boot fails to start-up (e.g.
     * because Tomcat port is already in use) then org.springframework.boot.SpringApplication.run(String...) does a
     * context.close(); and not a context.stop();
     */
    @Override
    public void onApplicationEvent(@SuppressWarnings("unused") ContextClosedEvent event) {
        this.stopAllSchedulers();
    }

    @Override
    public void scheduleJob(final ScheduledJobDetail scheduledJobDetails) {
        scheduleJob(scheduledJobDetails, fineractProperties.getJob().isExecuteMissedRuns());
    }

    private void scheduleJob(final ScheduledJobDetail scheduledJobDetails, final boolean replayMissedRuns) {
        try {
            final JobDetail jobDetail = createJobDetail(scheduledJobDetails, Collections.emptySet());
            scheduledJobDetails.setJobKey(getJobKeyAsString(jobDetail.getKey()));
            if (!scheduledJobDetails.isActiveSchedular()) {
                scheduledJobDetails.setNextRunTime(null);
                scheduledJobDetails.setCurrentlyRunning(false);
                return;
            }

            final Trigger trigger = createTrigger(scheduledJobDetails, jobDetail, replayMissedRuns);
            final Scheduler scheduler = getScheduler(scheduledJobDetails);
            // The job is already in the scheduler when it is scheduled again
            scheduler.scheduleJob(jobDetail, Set.of(trigger), true);
            scheduledJobDetails.setNextRunTime(trigger.getNextFireTime().toInstant());
            scheduledJobDetails.setErrorLog(null);
        } catch (final Exception throwable) {
            scheduledJobDetails.setNextRunTime(null);
            final String stackTrace = getStackTraceAsString(throwable);
            scheduledJobDetails.setErrorLog(stackTrace);
            log.warn("Could not schedule job: {}", scheduledJobDetails.getJobName(), throwable);
        }
        scheduledJobDetails.setCurrentlyRunning(false);
    }

    @Override
    public void stopAllSchedulers() {
        for (Scheduler scheduler : SCHEDULERS.values()) {
            try {
                scheduler.shutdown();
            } catch (final SchedulerException e) {
                log.error("Error occurred.", e);
            }
        }
    }

    private Scheduler getScheduler(final ScheduledJobDetail scheduledJobDetail) throws Exception {
        final String schedulername = getSchedulerName(scheduledJobDetail);
        Scheduler scheduler = SCHEDULERS.get(schedulername);
        if (scheduler == null) {
            int noOfThreads = SchedulerServiceConstants.DEFAULT_THREAD_COUNT;
            if (scheduledJobDetail.getSchedulerGroup() > 0) {
                noOfThreads = SchedulerServiceConstants.GROUP_THREAD_COUNT;
            }
            scheduler = createScheduler(schedulername, noOfThreads, schedulerJobListener);
            SCHEDULERS.put(schedulername, scheduler);
        }
        return scheduler;
    }

    @Override
    public void stopScheduler(final String name) {
        final Scheduler scheduler = SCHEDULERS.remove(name);
        if (scheduler == null) {
            log.debug("Scheduler {} is not in the list of schedulers. It is unknown or it was stopped before.", name);
            return;
        }
        try {
            scheduler.shutdown();
        } catch (final SchedulerException e) {
            log.error("Error occurred.", e);
        }
    }

    private String getSchedulerName(final ScheduledJobDetail scheduledJobDetail) {
        final StringBuilder sb = new StringBuilder(20);
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        sb.append(SchedulerServiceConstants.SCHEDULER).append(tenant.getId());
        if (scheduledJobDetail.getSchedulerGroup() > 0) {
            sb.append(SchedulerServiceConstants.SCHEDULER_GROUP).append(scheduledJobDetail.getSchedulerGroup());
        }
        return sb.toString();
    }

    /**
     * The name is different for each call. The scheduler stops by its name, and a job id is unique only in one tenant.
     * With a shared name, the end of one run stops the scheduler of a different run.
     */
    private String getTemporarySchedulerName(final ScheduledJobDetail scheduledJobDetail) {
        return "temp" + ThreadLocalContextUtil.getTenant().getId() + "-" + scheduledJobDetail.getId() + "-" + UUID.randomUUID();
    }

    private Scheduler createScheduler(final String name, final int noOfThreads, JobListener... jobListeners) throws Exception {
        final SchedulerFactoryBean schedulerFactoryBean = new SchedulerFactoryBean();
        schedulerFactoryBean.setSchedulerName(name);
        schedulerFactoryBean.setGlobalJobListeners(jobListeners);
        final TriggerListener[] globalTriggerListeners = { globalSchedulerTriggerListener };
        schedulerFactoryBean.setGlobalTriggerListeners(globalTriggerListeners);
        final Properties quartzProperties = new Properties();
        quartzProperties.put(SchedulerFactoryBean.PROP_THREAD_COUNT, Integer.toString(noOfThreads));
        schedulerFactoryBean.setQuartzProperties(quartzProperties);
        schedulerFactoryBean.afterPropertiesSet();
        schedulerFactoryBean.start();
        return schedulerFactoryBean.getScheduler();
    }

    private JobDetail createJobDetail(final ScheduledJobDetail scheduledJobDetail, Set<JobParameterDTO> jobParameterDTOSet)
            throws Exception {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();

        JobNameData jobName = jobNameService.getJobByHumanReadableName(scheduledJobDetail.getJobName());
        Job job = jobRegistry.getJob(jobName.getEnumStyleName());
        if (job == null) {
            throw new JobIsNotFoundOrNotEnabledException(jobName.getEnumStyleName());
        }

        final MethodInvokingJobDetailFactoryBean jobDetailFactoryBean = new MethodInvokingJobDetailFactoryBean();
        jobDetailFactoryBean.setName(scheduledJobDetail.getJobName() + "JobDetail" + tenant.getId());
        jobDetailFactoryBean.setTargetObject(jobStarter);
        jobDetailFactoryBean.setTargetMethod(JOB_STARTER_METHOD_NAME);
        jobDetailFactoryBean.setGroup(scheduledJobDetail.getGroupName());
        jobDetailFactoryBean.setConcurrent(false);

        jobDetailFactoryBean.setArguments(job, scheduledJobDetail, jobParameterDTOSet, tenant.getTenantIdentifier());
        jobDetailFactoryBean.afterPropertiesSet();
        return jobDetailFactoryBean.getObject();
    }

    private Trigger createTrigger(final ScheduledJobDetail scheduledJobDetails, final JobDetail jobDetail, final boolean replayMissedRuns)
            throws ParseException {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        final CronTriggerFactoryBean cronTriggerFactoryBean = new CronTriggerFactoryBean();
        final TriggerKey triggerKey = getTriggerKey(scheduledJobDetails);
        cronTriggerFactoryBean.setName(triggerKey.getName());
        cronTriggerFactoryBean.setJobDetail(jobDetail);
        final JobDataMap jobDataMap = new JobDataMap();
        jobDataMap.put(SchedulerServiceConstants.TENANT_IDENTIFIER, tenant.getTenantIdentifier());
        cronTriggerFactoryBean.setJobDataMap(jobDataMap);
        final TimeZone timeZone = TimeZone.getTimeZone(tenant.getTimezoneId());
        cronTriggerFactoryBean.setTimeZone(timeZone);
        cronTriggerFactoryBean.setGroup(triggerKey.getGroup());
        cronTriggerFactoryBean.setCronExpression(scheduledJobDetails.getCronExpression());
        cronTriggerFactoryBean.setPriority(scheduledJobDetails.getTaskPriority());
        // Other jobs keep Quartz's default (fire once, now). The business date has to move one day per missed run.
        if (fineractProperties.getJob().isExecuteMissedRuns() && JobName.INCREASE_BUSINESS_DATE_BY_1_DAY.name()
                .equals(jobNameService.getJobByHumanReadableName(scheduledJobDetails.getJobName()).getEnumStyleName())) {
            cronTriggerFactoryBean.setMisfireInstruction(CronTrigger.MISFIRE_INSTRUCTION_IGNORE_MISFIRE_POLICY);
        }
        if (replayMissedRuns && isInThePast(scheduledJobDetails.getNextRunTime())) {
            // The first run that never happened: Quartz applies the misfire instruction to it and what follows.
            // The cron itself is still evaluated in the tenant's time zone.
            cronTriggerFactoryBean.setStartTime(Date.from(scheduledJobDetails.getNextRunTime()));
        }
        cronTriggerFactoryBean.afterPropertiesSet();
        return cronTriggerFactoryBean.getObject();
    }

    /**
     * next_run_time is represented as an Instant, which identifies an absolute point on the timeline. It is compared as
     * an instant. Neither the tenant's nor the system default zone takes part in it.
     */
    private static boolean isInThePast(final Instant nextRunTime) {
        return nextRunTime != null
                && DateUtils.isBefore(OffsetDateTime.ofInstant(nextRunTime, ZoneOffset.UTC), DateUtils.getAuditOffsetDateTime());
    }

    private String getStackTraceAsString(final Throwable throwable) {
        final StackTraceElement[] stackTraceElements = throwable.getStackTrace();
        final StringBuilder sb = new StringBuilder(throwable.toString());
        for (final StackTraceElement element : stackTraceElements) {
            sb.append("\n \t at ").append(element.getClassName()).append(".").append(element.getMethodName()).append("(")
                    .append(element.getLineNumber()).append(")");
        }
        return sb.toString();
    }

    private TriggerKey getTriggerKey(final ScheduledJobDetail scheduledJobDetail) {
        return new TriggerKey(scheduledJobDetail.getJobName() + "Trigger" + ThreadLocalContextUtil.getTenant().getId(),
                scheduledJobDetail.getGroupName());
    }

    private String getJobKeyAsString(final JobKey jobKey) {
        return jobKey.getName() + SchedulerServiceConstants.JOB_KEY_SEPERATOR + jobKey.getGroup();
    }
}
