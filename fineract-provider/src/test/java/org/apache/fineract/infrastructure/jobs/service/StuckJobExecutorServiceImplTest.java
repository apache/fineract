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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.fineract.cob.loan.LoanCOBConstant;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.jobs.domain.JobExecutionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.InOrder;
import org.springframework.batch.core.configuration.support.MapJobRegistry;
import org.springframework.batch.core.job.DefaultJobKeyGenerator;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.launch.support.JobOperatorFactoryBean;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.repository.support.JobRepositoryFactoryBean;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs stuck job recovery against a real Spring Batch schema: a COB worker killed mid-partition leaves its step STARTED
 * forever and the manager must not wait for it, and stale tasklet jobs are recovered before restart.
 */
@Testcontainers(disabledWithoutDocker = true)
public class StuckJobExecutorServiceImplTest {

    private static final String JOB_NAME = "LOAN_COB";
    private static final String TASKLET_JOB_NAME = "TEST_TASKLET_JOB";
    private static final String PARTITIONER_STEP = LoanCOBConstant.LOAN_COB_PARTITIONER_STEP;
    private static final Duration STUCK_PARTITION_TIMEOUT = Duration.ofMinutes(10);

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private HikariDataSource pool;
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager transactionManager;
    private JobOperator jobOperator;
    private JobRepository jobRepository;
    private JobExecutionRepository jobExecutionRepository;
    private StuckJobExecutorServiceImpl service;
    private FineractProperties fineractProperties;
    private final AtomicLong nextId = new AtomicLong(1000);

    @BeforeEach
    public void setUp() {
        pool = new HikariDataSource();
        pool.setJdbcUrl(POSTGRES.getJdbcUrl());
        pool.setUsername(POSTGRES.getUsername());
        pool.setPassword(POSTGRES.getPassword());
        jdbc = new JdbcTemplate(pool);
        jdbc.execute("DROP SCHEMA public CASCADE");
        jdbc.execute("CREATE SCHEMA public");
        new ResourceDatabasePopulator(new ClassPathResource("org/springframework/batch/core/schema-postgresql.sql")).execute(pool);
        transactionManager = new DataSourceTransactionManager(pool);

        FineractProperties.FineractJobProperties jobProperties = new FineractProperties.FineractJobProperties();
        jobProperties.setStuckRetryThreshold(5);
        jobProperties.setStuckPartitionTimeout(STUCK_PARTITION_TIMEOUT);
        fineractProperties = mock(FineractProperties.class);
        when(fineractProperties.getJob()).thenReturn(jobProperties);

        jobExecutionRepository = new JobExecutionRepository(new NamedParameterJdbcTemplate(pool), fineractProperties,
                mock(DatabaseTypeResolver.class));
        jobOperator = mock(JobOperator.class);
        jobRepository = mock(JobRepository.class);
        when(jobRepository.getJobExecution(any(Long.class))).thenReturn(mock(JobExecution.class));
        service = new StuckJobExecutorServiceImpl(jobExecutionRepository, new TransactionTemplate(transactionManager), jobOperator,
                jobRepository, fineractProperties);
    }

    @AfterEach
    public void tearDown() {
        pool.close();
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void startedPartitionOfKilledWorkerIsFailedAndOnlyUnfinishedPartitionsAreLeftToRestart() throws Exception {
        long jobExecutionId = insertStartedJobExecution();
        long managerStep = insertStep(jobExecutionId, PARTITIONER_STEP, "STARTED", minutesAgo(30));
        long completedPartition = insertStep(jobExecutionId, "partition0", "COMPLETED", minutesAgo(25));
        long killedPartition = insertStep(jobExecutionId, "partition1", "STARTED", minutesAgo(20));

        service.resumeStuckJob(JOB_NAME);

        assertThat(statusOf(killedPartition)).isEqualTo("FAILED");
        assertThat(statusOf(completedPartition)).isEqualTo("COMPLETED");
        assertThat(statusOf(managerStep)).isEqualTo("FAILED");
        verify(jobOperator).restart(any(JobExecution.class));
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void failedPartitionDoesNotMakeTheJobWait() throws Exception {
        long jobExecutionId = insertStartedJobExecution();
        insertStep(jobExecutionId, PARTITIONER_STEP, "STARTED", minutesAgo(5));
        long failedPartition = insertStep(jobExecutionId, "partition0", "FAILED", minutesAgo(1));

        service.resumeStuckJob(JOB_NAME);

        assertThat(statusOf(failedPartition)).isEqualTo("FAILED");
        verify(jobOperator).restart(any(JobExecution.class));
    }

    @Test
    public void recentlyUpdatedPartitionBelongsToALiveWorkerAndIsNotFailed() {
        long jobExecutionId = insertStartedJobExecution();
        long liveWorker = insertStep(jobExecutionId, "partition0", "STARTED", minutesAgo(1));

        int failed = jobExecutionRepository.failStalePartitions(jobExecutionId, PARTITIONER_STEP,
                DateUtils.getLocalDateTimeOfSystem().minus(STUCK_PARTITION_TIMEOUT));

        assertThat(failed).isZero();
        assertThat(statusOf(liveWorker)).isEqualTo("STARTED");
        assertThat(jobExecutionRepository.getActivePartitionsCount(jobExecutionId, PARTITIONER_STEP)).isEqualTo(1L);
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void noStuckInstancesReturnsCleanlyWithoutRestart() {
        service.resumeStuckJob(JOB_NAME);

        verifyNoInteractions(jobOperator);
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void staleTaskletJobIsRecoveredAndRestarted() throws Exception {
        StuckJobExecutorServiceImpl realService = createServiceWithRealSpringBatch();
        long instanceId = nextId.getAndIncrement();
        long executionId = nextId.getAndIncrement();
        jdbc.update("INSERT INTO BATCH_JOB_INSTANCE (JOB_INSTANCE_ID, VERSION, JOB_NAME, JOB_KEY) VALUES (?, 0, ?, ?)", instanceId,
                TASKLET_JOB_NAME, new DefaultJobKeyGenerator().generateKey(new JobParameters()));
        jdbc.update("""
                INSERT INTO BATCH_JOB_EXECUTION (JOB_EXECUTION_ID, VERSION, JOB_INSTANCE_ID, CREATE_TIME, START_TIME, STATUS, LAST_UPDATED)
                VALUES (?, 0, ?, ?, ?, 'STARTED', ?)
                """, executionId, instanceId, minutesAgo(40), minutesAgo(40), minutesAgo(40));
        long stepId = insertStep(executionId, "taskletStep", "STARTED", minutesAgo(40));

        realService.resumeStuckJob(TASKLET_JOB_NAME);

        assertThat(jobStatusOf(executionId)).isEqualTo("FAILED");
        assertThat(statusOf(stepId)).isEqualTo("FAILED");
        List<Long> executionIds = jdbc.queryForList(
                "SELECT JOB_EXECUTION_ID FROM BATCH_JOB_EXECUTION WHERE JOB_INSTANCE_ID = ? ORDER BY JOB_EXECUTION_ID", Long.class,
                instanceId);
        assertThat(executionIds).hasSize(2);
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void twoStuckInstancesAreRecoveredInExecutionIdOrder() throws Exception {
        // Give the lower execution ID a newer timestamp so ordering proves SQL ORDER BY JOB_EXECUTION_ID
        long firstExecutionId = insertStartedJobExecution();
        long firstManagerStep = insertStep(firstExecutionId, PARTITIONER_STEP, "STARTED", minutesAgo(10));
        long secondExecutionId = insertStartedJobExecution();
        long secondManagerStep = insertStep(secondExecutionId, PARTITIONER_STEP, "STARTED", minutesAgo(30));

        JobExecution firstExecution = mock(JobExecution.class);
        JobExecution secondExecution = mock(JobExecution.class);
        when(jobRepository.getJobExecution(firstExecutionId)).thenReturn(firstExecution);
        when(jobRepository.getJobExecution(secondExecutionId)).thenReturn(secondExecution);

        service.resumeStuckJob(JOB_NAME);

        assertThat(statusOf(firstManagerStep)).isEqualTo("FAILED");
        assertThat(statusOf(secondManagerStep)).isEqualTo("FAILED");
        InOrder inOrder = inOrder(jobOperator);
        inOrder.verify(jobOperator).restart(firstExecution);
        inOrder.verify(jobOperator).restart(secondExecution);
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void alreadyFailedExecutionIsNotSelectedForRecovery() throws Exception {
        long jobExecutionId = insertStartedJobExecution();
        long managerStep = insertStep(jobExecutionId, PARTITIONER_STEP, "STARTED", minutesAgo(30));
        jdbc.update("UPDATE BATCH_JOB_EXECUTION SET STATUS = 'FAILED' WHERE JOB_EXECUTION_ID = ?", jobExecutionId);

        service.resumeStuckJob(JOB_NAME);

        assertThat(statusOf(managerStep)).isEqualTo("STARTED");
        verify(jobOperator, never()).restart(any(JobExecution.class));
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void casLoserSkipsRestartWhenAnotherNodeRecoversAfterIdFetch() throws Exception {
        long jobExecutionId = insertStartedJobExecution();
        long managerStep = insertStep(jobExecutionId, PARTITIONER_STEP, "STARTED", minutesAgo(30));

        JobExecutionRepository spyRepo = spy(jobExecutionRepository);
        AtomicInteger casResult = new AtomicInteger(-1);
        doAnswer(invocation -> {
            // Simulate another node marking the execution FAILED after getStuckJobIdsByJobName returned it
            jdbc.update("UPDATE BATCH_JOB_EXECUTION SET STATUS = 'FAILED' WHERE JOB_EXECUTION_ID = ?", jobExecutionId);
            int updated = (int) invocation.callRealMethod();
            casResult.set(updated);
            return updated;
        }).when(spyRepo).updateJobStatusToFailed(jobExecutionId, PARTITIONER_STEP);

        FineractProperties.FineractJobProperties jp = new FineractProperties.FineractJobProperties();
        jp.setStuckRetryThreshold(5);
        jp.setStuckPartitionTimeout(STUCK_PARTITION_TIMEOUT);
        FineractProperties props = mock(FineractProperties.class);
        when(props.getJob()).thenReturn(jp);

        StuckJobExecutorServiceImpl racingService = new StuckJobExecutorServiceImpl(spyRepo,
                new TransactionTemplate(new DataSourceTransactionManager(pool)), jobOperator, jobRepository, props);

        racingService.resumeStuckJob(JOB_NAME);

        assertThat(casResult.get()).isZero();
        assertThat(statusOf(managerStep)).isEqualTo("STARTED");
        verify(jobOperator, never()).restart(any(JobExecution.class));
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    public void recentlyUpdatedTaskletJobIsNotRecovered() throws Exception {
        StuckJobExecutorServiceImpl realService = createServiceWithRealSpringBatch();
        long instanceId = nextId.getAndIncrement();
        long executionId = nextId.getAndIncrement();
        jdbc.update("INSERT INTO BATCH_JOB_INSTANCE (JOB_INSTANCE_ID, VERSION, JOB_NAME, JOB_KEY) VALUES (?, 0, ?, ?)", instanceId,
                TASKLET_JOB_NAME, new DefaultJobKeyGenerator().generateKey(new JobParameters()));
        jdbc.update("""
                INSERT INTO BATCH_JOB_EXECUTION (JOB_EXECUTION_ID, VERSION, JOB_INSTANCE_ID, CREATE_TIME, START_TIME, STATUS, LAST_UPDATED)
                VALUES (?, 0, ?, ?, ?, 'STARTED', ?)
                """, executionId, instanceId, minutesAgo(1), minutesAgo(1), minutesAgo(1));
        long stepId = insertStep(executionId, "taskletStep", "STARTED", minutesAgo(1));

        realService.resumeStuckJob(TASKLET_JOB_NAME);

        assertThat(jobStatusOf(executionId)).isEqualTo("STARTED");
        assertThat(statusOf(stepId)).isEqualTo("STARTED");
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM BATCH_JOB_EXECUTION WHERE JOB_INSTANCE_ID = ?", Integer.class,
                instanceId);
        assertThat(count).isEqualTo(1);
    }

    private StuckJobExecutorServiceImpl createServiceWithRealSpringBatch() throws Exception {
        JobRepositoryFactoryBean repoFactory = new JobRepositoryFactoryBean();
        repoFactory.setDataSource(pool);
        repoFactory.setTransactionManager(transactionManager);
        repoFactory.afterPropertiesSet();
        JobRepository realJobRepository = repoFactory.getObject();

        Step taskletStep = new StepBuilder("taskletStep", realJobRepository)
                .tasklet((contribution, chunkContext) -> RepeatStatus.FINISHED, transactionManager).build();
        Job taskletJob = new JobBuilder(TASKLET_JOB_NAME, realJobRepository).start(taskletStep).build();

        MapJobRegistry jobRegistry = new MapJobRegistry();
        jobRegistry.register(taskletJob);

        JobOperatorFactoryBean operatorFactory = new JobOperatorFactoryBean();
        operatorFactory.setJobRepository(realJobRepository);
        operatorFactory.setJobRegistry(jobRegistry);
        operatorFactory.setTransactionManager(transactionManager);
        operatorFactory.afterPropertiesSet();
        JobOperator realJobOperator = operatorFactory.getObject();

        return new StuckJobExecutorServiceImpl(jobExecutionRepository, new TransactionTemplate(transactionManager), realJobOperator,
                realJobRepository, fineractProperties);
    }

    private LocalDateTime minutesAgo(long minutes) {
        return DateUtils.getLocalDateTimeOfSystem().minusMinutes(minutes);
    }

    private long insertStartedJobExecution() {
        long instanceId = nextId.getAndIncrement();
        long executionId = nextId.getAndIncrement();
        jdbc.update("INSERT INTO BATCH_JOB_INSTANCE (JOB_INSTANCE_ID, VERSION, JOB_NAME, JOB_KEY) VALUES (?, 0, ?, ?)", instanceId,
                JOB_NAME, "key" + instanceId);
        jdbc.update("""
                INSERT INTO BATCH_JOB_EXECUTION (JOB_EXECUTION_ID, VERSION, JOB_INSTANCE_ID, CREATE_TIME, START_TIME, STATUS, LAST_UPDATED)
                VALUES (?, 0, ?, ?, ?, 'STARTED', ?)
                """, executionId, instanceId, minutesAgo(40), minutesAgo(40), minutesAgo(40));
        return executionId;
    }

    private long insertStep(long jobExecutionId, String stepName, String status, LocalDateTime lastUpdated) {
        long stepId = nextId.getAndIncrement();
        jdbc.update(
                """
                        INSERT INTO BATCH_STEP_EXECUTION (STEP_EXECUTION_ID, VERSION, STEP_NAME, JOB_EXECUTION_ID, CREATE_TIME, START_TIME, STATUS, LAST_UPDATED)
                        VALUES (?, 0, ?, ?, ?, ?, ?, ?)
                        """,
                stepId, stepName, jobExecutionId, minutesAgo(40), minutesAgo(40), status, lastUpdated);
        return stepId;
    }

    private String statusOf(long stepId) {
        return jdbc.queryForObject("SELECT STATUS FROM BATCH_STEP_EXECUTION WHERE STEP_EXECUTION_ID = ?", String.class, stepId);
    }

    private String jobStatusOf(long jobExecutionId) {
        return jdbc.queryForObject("SELECT STATUS FROM BATCH_JOB_EXECUTION WHERE JOB_EXECUTION_ID = ?", String.class, jobExecutionId);
    }
}
