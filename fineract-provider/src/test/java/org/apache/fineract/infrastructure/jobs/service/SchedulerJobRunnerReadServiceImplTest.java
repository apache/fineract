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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.api.IdTypeResolver.IdType;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.jobs.data.JobDetailHistoryData;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistoryRepository;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetailRepository;
import org.apache.fineract.infrastructure.jobs.exception.JobNotFoundException;
import org.apache.fineract.infrastructure.jobs.exception.JobRunNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;

/**
 * Verifies the job run history query, its paging and sorting, and the result mapping through a real QueryDSL factory.
 */
@ExtendWith(MockitoExtension.class)
class SchedulerJobRunnerReadServiceImplTest {

    private static final Instant START = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant END = Instant.parse("2026-12-15T10:00:02Z");

    @Mock
    private ScheduledJobDetailRepository jobDetailRepository;
    @Mock
    private ScheduledJobRunHistoryRepository runHistoryRepository;
    @Mock
    private SchedulerDetailRepository schedulerDetailRepository;
    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;

    private final List<String> executedSql = new ArrayList<>();

    @ParameterizedTest
    @MethodSource("templates")
    void mapsTheRunsOfOnePageAndCountsAllRunsOfTheJob(SQLTemplates templates) throws SQLException {
        when(jobDetailRepository.existsById(34L)).thenReturn(true);
        SchedulerJobRunnerReadServiceImpl service = service(templates,
                new Object[] { 1222L, 3L, Timestamp.from(START), Timestamp.from(END), "success", null, "application", null },
                new Object[] { 1154L, 2L, Timestamp.from(START), Timestamp.from(END), "failed", "boom", "cron", "stack trace" });

        Page<JobDetailHistoryData> page = service.retrieveJobHistory(IdType.ID, "34",
                SearchParameters.builder().orderBy("id").sortOrder("DESC").limit(2).offset(0).build());

        assertThat(page.getTotalFilteredRecords()).isEqualTo(5);
        assertThat(page.getPageItems()).extracting(JobDetailHistoryData::getId).containsExactly(1222L, 1154L);
        JobDetailHistoryData first = page.getPageItems().getFirst();
        assertThat(first.getVersion()).isEqualTo(3L);
        assertThat(first.getJobRunStartTime()).isEqualTo(START);
        assertThat(first.getJobRunEndTime()).isEqualTo(END);
        assertThat(first.getStatus()).isEqualTo("success");
        assertThat(first.getTriggerType()).isEqualTo("application");
        assertThat(first.getJobRunErrorMessage()).isNull();
        JobDetailHistoryData second = page.getPageItems().get(1);
        assertThat(second.getJobRunErrorMessage()).isEqualTo("boom");
        assertThat(second.getJobRunErrorLog()).isEqualTo("stack trace");

        assertThat(executedSql).hasSize(2);
        assertThat(executedSql.get(0)).contains("job_run_history.job_id = job.id", "where job.id = ?",
                "order by job_run_history.id desc", "limit");
        assertThat(executedSql.get(1)).contains("count(job_run_history.id)", "where job.id = ?").doesNotContain("order by", "limit");
        verify(statement, atLeastOnce()).setLong(1, 34L);
    }

    @Test
    void filtersByShortName() throws SQLException {
        when(jobDetailRepository.existsByShortName("LA_ECOB")).thenReturn(true);
        SchedulerJobRunnerReadServiceImpl service = service(PostgreSQLTemplates.builder().build());

        Page<JobDetailHistoryData> page = service.retrieveJobHistory(IdType.SHORT_NAME, "LA_ECOB", SearchParameters.builder().build());

        assertThat(page.getPageItems()).isEmpty();
        assertThat(executedSql.get(0)).contains("where job.short_name = ?").doesNotContain("order by");
        verify(statement, atLeastOnce()).setString(1, "LA_ECOB");
    }

    @ParameterizedTest
    @ValueSource(strings = { "start_time", "runStartTime", "RUNSTARTTIME" })
    void acceptsTheColumnNameAndTheFormerAliasInAnyCase(String orderBy) throws SQLException {
        when(jobDetailRepository.existsById(34L)).thenReturn(true);
        SchedulerJobRunnerReadServiceImpl service = service(PostgreSQLTemplates.builder().build());

        service.retrieveJobHistory(IdType.ID, "34", SearchParameters.builder().orderBy(orderBy).build());

        assertThat(executedSql.get(0)).contains("order by job_run_history.start_time asc");
    }

    @Test
    void rejectsAnOrderByThatIsNotARunHistoryColumn() {
        when(jobDetailRepository.existsById(34L)).thenReturn(true);
        SchedulerJobRunnerReadServiceImpl service = serviceWithoutQueries();

        assertThatThrownBy(
                () -> service.retrieveJobHistory(IdType.ID, "34", SearchParameters.builder().orderBy("display_name").build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
        verifyNoInteractions(connection);
    }

    @Test
    void rejectsAnUnknownJobWithoutQueryingTheHistory() {
        when(jobDetailRepository.existsById(999L)).thenReturn(false);
        SchedulerJobRunnerReadServiceImpl service = serviceWithoutQueries();

        assertThatThrownBy(() -> service.retrieveJobHistory(IdType.ID, "999", SearchParameters.builder().build()))
                .isInstanceOf(JobNotFoundException.class);
        verifyNoInteractions(connection);
    }

    @Test
    void returnsOneRunThatIsStillRunning() throws SQLException {
        SchedulerJobRunnerReadServiceImpl service = service(PostgreSQLTemplates.builder().build(),
                new Object[] { 3158L, 17L, Timestamp.from(START), null, "running", null, "application", null });

        JobDetailHistoryData run = service.retrieveJobRun(34L, 3158L);

        assertThat(run.getId()).isEqualTo(3158L);
        assertThat(run.getStatus()).isEqualTo("running");
        assertThat(run.getJobRunStartTime()).isEqualTo(START);
        assertThat(run.getJobRunEndTime()).isNull();
        assertThat(executedSql).hasSize(1);
        assertThat(executedSql.get(0)).contains("where job.id = ? and job_run_history.id = ?");
        verify(statement).setLong(1, 34L);
        verify(statement).setLong(2, 3158L);
    }

    @Test
    void rejectsARunThatDoesNotBelongToTheJob() throws SQLException {
        SchedulerJobRunnerReadServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertThatThrownBy(() -> service.retrieveJobRun(1L, 3158L)).isInstanceOf(JobRunNotFoundException.class);
    }

    private static Stream<SQLTemplates> templates() {
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }

    /** The first query returns the given rows, the count query returns their number plus three. */
    private SchedulerJobRunnerReadServiceImpl service(SQLTemplates templates, Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        long total = rows.length == 0 ? 0 : rows.length + 3L;
        when(statement.executeQuery()).thenReturn(resultSet(rows), resultSet(new Object[] { total }));
        return new SchedulerJobRunnerReadServiceImpl(jobDetailRepository, runHistoryRepository, schedulerDetailRepository,
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    private SchedulerJobRunnerReadServiceImpl serviceWithoutQueries() {
        return new SchedulerJobRunnerReadServiceImpl(jobDetailRepository, runHistoryRepository, schedulerDetailRepository,
                new SQLQueryFactory(new Configuration(PostgreSQLTemplates.builder().build()), () -> connection));
    }

    private static ResultSet resultSet(Object[]... rows) {
        AtomicInteger current = new AtomicInteger(-1);
        AtomicInteger lastColumn = new AtomicInteger();
        Answer<Object> answer = invocation -> {
            String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };
        return mock(ResultSet.class, answer);
    }
}
