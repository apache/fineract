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
package org.apache.fineract.infrastructure.springbatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.repository.JobRepository;

class NextJobParametersResolverTest {

    private static final String JOB = "SEND_ASYNCHRONOUS_EVENTS";

    private final JobRepository repository = mock(JobRepository.class);
    private final Job job = mock(Job.class);

    @BeforeEach
    void setUp() {
        when(job.getName()).thenReturn(JOB);
    }

    @Test
    void noHistoryStartsAtRunIdOne() {
        when(repository.getJobInstances(eq(JOB), eq(0), anyInt())).thenReturn(List.of());

        assertThat(runId(NextJobParametersResolver.resolve(repository, job))).isEqualTo(1L);
    }

    @Test
    void theNextRunIdFollowsTheNewestExecution() {
        final JobInstance newest = instanceWithRun(41L);
        when(repository.getJobInstances(eq(JOB), eq(0), anyInt())).thenReturn(List.of(newest));

        assertThat(runId(NextJobParametersResolver.resolve(repository, job))).isEqualTo(42L);
    }

    @Test
    void anInstanceWithoutAnExecutionDoesNotResetTheRunId() {
        final JobInstance orphan = mock(JobInstance.class);
        when(repository.getLastJobExecution(orphan)).thenReturn(null);
        final JobInstance previous = instanceWithRun(41L);
        when(repository.getJobInstances(eq(JOB), eq(0), anyInt())).thenReturn(List.of(orphan, previous));

        assertThat(runId(NextJobParametersResolver.resolve(repository, job))).isEqualTo(42L);
    }

    @Test
    void anExecutionWithoutARunIdIsPassedOver() {
        final JobInstance noRunId = mock(JobInstance.class);
        final JobExecution noRunIdExecution = mock(JobExecution.class);
        when(noRunIdExecution.getJobParameters()).thenReturn(new JobParameters());
        when(repository.getLastJobExecution(noRunId)).thenReturn(noRunIdExecution);
        final JobInstance previous = instanceWithRun(7L);
        when(repository.getJobInstances(eq(JOB), eq(0), anyInt())).thenReturn(List.of(noRunId, previous));

        assertThat(runId(NextJobParametersResolver.resolve(repository, job))).isEqualTo(8L);
    }

    @Test
    void aRunIdAnInstanceAlreadyHoldsIsSkipped() {
        when(repository.getJobInstances(eq(JOB), eq(0), anyInt())).thenReturn(List.of());
        final JobInstance taken = mock(JobInstance.class);
        when(repository.getJobInstance(eq(JOB), any(JobParameters.class)))
                .thenAnswer(invocation -> runId(invocation.getArgument(1)) <= 2L ? taken : null);

        assertThat(runId(NextJobParametersResolver.resolve(repository, job))).isEqualTo(3L);
    }

    private JobInstance instanceWithRun(final long runId) {
        final JobInstance instance = mock(JobInstance.class);
        final JobExecution execution = mock(JobExecution.class);
        when(execution.getJobParameters()).thenReturn(new JobParametersBuilder().addLong("run.id", runId).toJobParameters());
        when(repository.getLastJobExecution(instance)).thenReturn(execution);
        return instance;
    }

    private static long runId(final JobParameters parameters) {
        return ((Number) parameters.getParameter("run.id").value()).longValue();
    }
}
