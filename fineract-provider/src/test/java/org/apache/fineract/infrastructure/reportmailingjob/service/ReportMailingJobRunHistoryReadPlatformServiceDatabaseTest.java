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
package org.apache.fineract.infrastructure.reportmailingjob.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobRunHistoryData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ReportMailingJobRunHistoryReadPlatformServiceDatabaseTest.TestConfig.class)
class ReportMailingJobRunHistoryReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long JOB_1_ID = 35_241L;
    private static final long JOB_2_ID = 35_242L;
    private static final long HISTORY_1_ID = 35_241L;
    private static final long HISTORY_2_ID = 35_242L;
    private static final long HISTORY_3_ID = 35_243L;

    private static final String NATIVE_SQL = "select rmjrh.id, rmjrh.job_id as reportMailingJobId, rmjrh.start_datetime as startDateTime, "
            + "rmjrh.end_datetime as endDateTime, rmjrh.status, rmjrh.error_message as errorMessage, rmjrh.error_log as errorLog "
            + "from m_report_mailing_job_run_history rmjrh where rmjrh.job_id = ? order by rmjrh.start_datetime desc";

    private final JdbcTemplate jdbcTemplate;
    private final ReportMailingJobRunHistoryReadPlatformService service;

    @Configuration
    static class TestConfig {

        @Bean
        ReportMailingJobRunHistoryReadPlatformService reportMailingJobRunHistoryReadPlatformService(final SQLQueryFactory queryFactory) {
            return new ReportMailingJobRunHistoryReadPlatformServiceImpl(queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        jdbcTemplate.update("delete from m_report_mailing_job_run_history where id in (?, ?, ?)", HISTORY_1_ID, HISTORY_2_ID, HISTORY_3_ID);
        jdbcTemplate.update("delete from m_report_mailing_job where id in (?, ?)", JOB_1_ID, JOB_2_ID);
    }

    @Test
    void retrievesRunHistoryMatchingNativeQueryWithOrderingAndPagination() {
        insertSampleData();

        final List<ReportMailingJobRunHistoryData> expected = jdbcTemplate.query(NATIVE_SQL,
                (rs, rowNum) -> ReportMailingJobRunHistoryData.newInstance(JdbcSupport.getLong(rs, "id"),
                        JdbcSupport.getLong(rs, "reportMailingJobId"), JdbcSupport.getDateTime(rs, "startDateTime"),
                        JdbcSupport.getDateTime(rs, "endDateTime"), rs.getString("status"), rs.getString("errorMessage"),
                        rs.getString("errorLog")),
                JOB_1_ID);

        final SearchParameters orderedParams = SearchParameters.builder().orderBy("startDateTime").sortOrder("DESC").build();
        final Page<ReportMailingJobRunHistoryData> page = service.retrieveRunHistoryByJobId(JOB_1_ID, orderedParams);

        assertEquals(2, page.getTotalFilteredRecords());
        assertThat(page.getPageItems()).usingRecursiveFieldByFieldElementComparator().containsExactlyElementsOf(expected);

        final SearchParameters pagedParams = SearchParameters.builder().orderBy("id").sortOrder("ASC").limit(1).offset(1).build();
        final Page<ReportMailingJobRunHistoryData> paged = service.retrieveRunHistoryByJobId(JOB_1_ID, pagedParams);
        assertEquals(2, paged.getTotalFilteredRecords());
        assertThat(paged.getPageItems()).extracting(ReportMailingJobRunHistoryData::getId).containsExactly(HISTORY_2_ID);
    }

    @Test
    void retrievesAllRunHistoryWhenJobIdIsNull() {
        insertSampleData();

        final SearchParameters params = SearchParameters.builder().orderBy("id").sortOrder("ASC").build();
        final Page<ReportMailingJobRunHistoryData> page = service.retrieveRunHistoryByJobId(null, params);

        assertThat(page.getTotalFilteredRecords()).isGreaterThanOrEqualTo(3);
        assertThat(page.getPageItems()).extracting(ReportMailingJobRunHistoryData::getId).contains(HISTORY_1_ID, HISTORY_2_ID,
                HISTORY_3_ID);
    }

    @Test
    void rejectsUnsupportedOrderBy() {
        final SearchParameters badOrderBy = SearchParameters.builder().orderBy("unknownColumn").build();
        assertThatThrownBy(() -> service.retrieveRunHistoryByJobId(JOB_1_ID, badOrderBy))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    private void insertSampleData() {
        final Long userId = jdbcTemplate.queryForObject("select id from m_appuser order by id limit 1", Long.class);
        final Integer reportId = jdbcTemplate.queryForObject("select id from stretchy_report order by id limit 1", Integer.class);

        insertJob(JOB_1_ID, "Mailing Job 3524 A", userId, reportId);
        insertJob(JOB_2_ID, "Mailing Job 3524 B", userId, reportId);

        jdbcTemplate.update(
                "insert into m_report_mailing_job_run_history (id, job_id, start_datetime, end_datetime, status, error_message, error_log)"
                        + " values (?, ?, ?, ?, ?, ?, ?)",
                HISTORY_1_ID, JOB_1_ID, Timestamp.valueOf("2026-01-01 08:00:00"), Timestamp.valueOf("2026-01-01 08:01:00"), "success", null,
                null);
        jdbcTemplate.update(
                "insert into m_report_mailing_job_run_history (id, job_id, start_datetime, end_datetime, status, error_message, error_log)"
                        + " values (?, ?, ?, ?, ?, ?, ?)",
                HISTORY_2_ID, JOB_1_ID, Timestamp.valueOf("2026-01-02 09:00:00"), Timestamp.valueOf("2026-01-02 09:02:00"), "error",
                "SMTP timeout", "stacktrace");
        jdbcTemplate.update(
                "insert into m_report_mailing_job_run_history (id, job_id, start_datetime, end_datetime, status, error_message, error_log)"
                        + " values (?, ?, ?, ?, ?, ?, ?)",
                HISTORY_3_ID, JOB_2_ID, Timestamp.valueOf("2026-01-03 10:00:00"), Timestamp.valueOf("2026-01-03 10:00:30"), "success", null,
                null);
    }

    private void insertJob(final long id, final String name, final Long userId, final Integer reportId) {
        jdbcTemplate.update(
                "insert into m_report_mailing_job (id, name, start_datetime, created_date, createdby_id, email_recipients,"
                        + " email_subject, email_message, email_attachment_file_format, stretchy_report_id, number_of_runs,"
                        + " is_active, is_deleted, run_as_userid) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, Timestamp.valueOf("2026-01-01 00:00:00"), Date.valueOf("2026-01-01"), userId, "test@example.org", "Subject",
                "Body", "XLS", reportId, 1, true, false, userId);
    }
}
