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

import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.jobs.data.partitionedjobs.PartitionedJob;
import org.apache.fineract.infrastructure.jobs.domain.JobExecutionRepository;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.launch.NoSuchJobExecutionException;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Slf4j
@RequiredArgsConstructor
public class StuckJobExecutorServiceImpl implements StuckJobExecutorService {

    private final JobExecutionRepository jobExecutionRepository;
    @Qualifier("requiresNewTransactionJdbcTemplate")
    private final TransactionTemplate requiresNewTransactionJdbcTemplate;
    private final JobOperator jobOperator;
    private final JobRepository jobRepository;
    private final FineractProperties fineractProperties;

    @Override
    public void resumeStuckJob(String jobName) {
        List<Long> stuckJobIds = getStuckJobIds(jobName);
        if (stuckJobIds.isEmpty()) {
            return;
        }
        if (isPartitionedJob(jobName)) {
            restartPartitionedJobs(jobName, stuckJobIds);
        } else {
            restartTaskletJobs(stuckJobIds);
        }
    }

    private void restartTaskletJobs(List<Long> stuckJobIds) {
        stuckJobIds.forEach(this::handleStuckTaskletJob);
    }

    private void handleStuckTaskletJob(Long stuckJobId) {
        try {
            JobExecution jobExecution = getJobExecutionOrFail(stuckJobId);
            final Duration stuckTimeout = fineractProperties.getJob().getStuckPartitionTimeout();
            if (jobExecution.getLastUpdated() == null
                    || !jobExecution.getLastUpdated().isBefore(DateUtils.getLocalDateTimeOfSystem().minus(stuckTimeout))) {
                log.info("Skipping recovery for tasklet job {} (lastUpdated={}): not stale for more than {}", stuckJobId,
                        jobExecution.getLastUpdated(), stuckTimeout);
                return;
            }
            JobExecution recoveredExecution = jobOperator.recover(jobExecution);
            jobOperator.restart(recoveredExecution);
        } catch (Exception e) {
            log.error("Exception while handling stuck job execution {}", stuckJobId, e);
        }
    }

    /**
     * Batch 6 replaced {@code JobOperator.restart(long)} with {@code restart(JobExecution)}, but
     * {@code JobRepository.getJobExecution} is {@code @Nullable} and takes a primitive. Resolve both here so an unknown
     * or absent id surfaces as a meaningful error rather than an NPE.
     */
    private JobExecution getJobExecutionOrFail(Long stuckJobId) throws NoSuchJobExecutionException {
        if (stuckJobId == null) {
            throw new NoSuchJobExecutionException("Job execution id must not be null");
        }
        JobExecution jobExecution = jobRepository.getJobExecution(stuckJobId);
        if (jobExecution == null) {
            throw new NoSuchJobExecutionException("No job execution found for id " + stuckJobId);
        }
        return jobExecution;
    }

    private void restartPartitionedJobs(String jobName, List<Long> stuckJobIds) {
        stuckJobIds.forEach(stuckJobId -> handleStuckPartitionedJob(stuckJobId, getPartitionerStepName(jobName)));
    }

    private boolean isPartitionedJob(String jobName) {
        return PartitionedJob.existsByJobName(jobName);
    }

    private String getPartitionerStepName(String name) {
        return PartitionedJob.valueOf(name).getPartitionerStepName();
    }

    private List<Long> getStuckJobIds(String jobName) {
        return jobExecutionRepository.getStuckJobIdsByJobName(jobName);
    }

    private void handleStuckPartitionedJob(Long stuckJobId, String partitionerStepName) {
        try {
            waitUntilAllPartitionsFinished(stuckJobId, partitionerStepName);
            int updated = updateJobStatusToFailedInNewTransaction(stuckJobId, partitionerStepName);
            if (updated == 0) {
                log.info("Skipping restart for job execution {}: already recovered by another node", stuckJobId);
                return;
            }
            jobOperator.restart(getJobExecutionOrFail(stuckJobId));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while handling stuck job execution {}", stuckJobId, e);
        } catch (Exception e) {
            log.error("Exception while handling stuck job execution {}", stuckJobId, e);
        }
    }

    private int updateJobStatusToFailedInNewTransaction(Long stuckJobId, String partitionerStepName) {
        Integer updated = requiresNewTransactionJdbcTemplate
                .execute(status -> jobExecutionRepository.updateJobStatusToFailed(stuckJobId, partitionerStepName));
        return updated != null ? updated : 0;
    }

    private void waitUntilAllPartitionsFinished(Long stuckJobId, String partitionerStepName) throws InterruptedException {
        final Duration stuckPartitionTimeout = fineractProperties.getJob().getStuckPartitionTimeout();
        while (true) {
            int failedPartitions = jobExecutionRepository.failStalePartitions(stuckJobId, partitionerStepName,
                    DateUtils.getLocalDateTimeOfSystem().minus(stuckPartitionTimeout));
            if (failedPartitions > 0) {
                log.warn("Marked {} partition(s) of job {} as FAILED: not updated for more than {}", failedPartitions, stuckJobId,
                        stuckPartitionTimeout);
            }
            if (jobExecutionRepository.getActivePartitionsCount(stuckJobId, partitionerStepName) == 0L) {
                return;
            }
            log.info("Sleeping for a second to wait for the partitions to complete for job {}", stuckJobId);
            Thread.sleep(1000);
        }
    }
}
