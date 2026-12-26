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
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobNotFoundException;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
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

/**
 * Runs {@link ReportMailingJobReadPlatformService#retrieveReportMailingJob(Long)} through the Spring proxy against a
 * real database, verifying {@code @Transactional(readOnly = true)} execution with {@code SpringConnectionProvider},
 * joins, nullable relationships, and not-found handling for deleted, nonexistent, and null IDs.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ReportMailingJobReadPlatformServiceDatabaseTest.TestConfig.class)
class ReportMailingJobReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long SEEDED_USER_ID = 1L;
    private static final int TEST_REPORT_ID = 990_701;
    private static final int MINIMAL_REPORT_ID = 990_702;
    private static final long FULL_JOB_ID = 990_711L;
    private static final long MINIMAL_JOB_ID = 990_712L;
    private static final long DELETED_JOB_ID = 990_713L;

    private static final LocalDateTime START_DT = LocalDateTime.of(2026, 12, 1, 9, 30);
    private static final LocalDate CREATED_DATE = LocalDate.of(2026, 11, 20);
    private static final LocalDate UPDATED_DATE = LocalDate.of(2026, 11, 25);

    private final JdbcTemplate jdbcTemplate;
    private final ReportMailingJobReadPlatformService reportMailingJobReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it
    @Configuration
    static class TestConfig {

        @Bean
        ReportMailingJobReadPlatformService reportMailingJobReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new ReportMailingJobReadPlatformServiceImpl(jdbcTemplate, queryFactory, mock(ColumnValidator.class),
                    mock(DatabaseSpecificSQLGenerator.class), mock(PaginationHelper.class));
        }
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        jdbcTemplate.update(
                "insert into stretchy_report (id, report_name, report_type, report_subtype, report_category, report_sql, description, core_report, use_report) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                TEST_REPORT_ID, "QueryDSL Test Report", "Table", "NonPerson", "Client", "select 1", "Test report description", true, false);
        jdbcTemplate.update(
                "insert into m_report_mailing_job (id, name, description, start_datetime, recurrence, created_date, createdby_id, "
                        + "lastmodified_date, lastmodifiedby_id, email_recipients, email_subject, email_message, "
                        + "email_attachment_file_format, stretchy_report_id, stretchy_report_param_map, previous_run_status, "
                        + "number_of_runs, is_active, is_deleted, run_as_userid) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                FULL_JOB_ID, "QueryDSL Full Job", "Full test description", Timestamp.valueOf(START_DT), "FREQ=DAILY;INTERVAL=1",
                Date.valueOf(CREATED_DATE), SEEDED_USER_ID, Date.valueOf(UPDATED_DATE), SEEDED_USER_ID, "ops@example.org", "Daily Subject",
                "Daily Body", ReportMailingJobEmailAttachmentFileFormat.PDF.getValue(), TEST_REPORT_ID, "{\"officeId\":1}", "success", 3,
                true, false, SEEDED_USER_ID);
        jdbcTemplate.update(
                "insert into stretchy_report (id, report_name, report_type, report_subtype, report_category, report_sql, description, core_report, use_report) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                MINIMAL_REPORT_ID, "QueryDSL Minimal Report", "Table", null, null, null, null, false, true);
        jdbcTemplate.update(
                "insert into m_report_mailing_job (id, name, description, start_datetime, recurrence, created_date, createdby_id, "
                        + "lastmodified_date, lastmodifiedby_id, email_recipients, email_subject, email_message, "
                        + "email_attachment_file_format, stretchy_report_id, number_of_runs, is_active, is_deleted, run_as_userid) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                MINIMAL_JOB_ID, "QueryDSL Minimal Job", null, Timestamp.valueOf(START_DT), null, Date.valueOf(CREATED_DATE), SEEDED_USER_ID,
                null, null, "ops@example.org", "Minimal Subject", "Minimal Body", ReportMailingJobEmailAttachmentFileFormat.CSV.getValue(),
                MINIMAL_REPORT_ID, 0, false, false, SEEDED_USER_ID);
        jdbcTemplate.update(
                "insert into m_report_mailing_job (id, name, description, start_datetime, recurrence, created_date, createdby_id, "
                        + "lastmodified_date, lastmodifiedby_id, email_recipients, email_subject, email_message, "
                        + "email_attachment_file_format, stretchy_report_id, number_of_runs, is_active, is_deleted, run_as_userid) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                DELETED_JOB_ID, "QueryDSL Deleted Job", null, Timestamp.valueOf(START_DT), null, Date.valueOf(CREATED_DATE), SEEDED_USER_ID,
                null, null, "ops@example.org", "Deleted Subject", "Deleted Body", ReportMailingJobEmailAttachmentFileFormat.PDF.getValue(),
                TEST_REPORT_ID, 0, false, true, SEEDED_USER_ID);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_report_mailing_job where id in (?, ?, ?)", FULL_JOB_ID, MINIMAL_JOB_ID, DELETED_JOB_ID);
        jdbcTemplate.update("delete from stretchy_report where id in (?, ?)", TEST_REPORT_ID, MINIMAL_REPORT_ID);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void retrievesExistingReportMailingJobWithAllRelationshipsMapped() {
        ReportMailingJobData data = reportMailingJobReadPlatformService.retrieveReportMailingJob(FULL_JOB_ID);

        assertThat(data.getId()).isEqualTo(FULL_JOB_ID);
        assertThat(data.getName()).isEqualTo("QueryDSL Full Job");
        assertThat(data.getDescription()).isEqualTo("Full test description");
        assertThat(data.getEmailAttachmentFileFormat().getValue()).isEqualTo(ReportMailingJobEmailAttachmentFileFormat.PDF.getValue());
        assertThat(data.getNumberOfRuns()).isEqualTo(3);
        assertThat(data.isActive()).isTrue();
        assertThat(data.getRunAsUserId()).isEqualTo(SEEDED_USER_ID);
        assertThat(data.getTimeline().getCreatedOnDate()).isEqualTo(CREATED_DATE);
        assertThat(data.getTimeline().getCreatedByUsername()).isNotBlank();
        assertThat(data.getTimeline().getUpdatedOnDate()).isEqualTo(UPDATED_DATE);
        assertThat(data.getTimeline().getUpdatedByUsername()).isEqualTo(data.getTimeline().getCreatedByUsername());

        ReportData report = data.getStretchyReport();
        assertThat(report.getId()).isEqualTo((long) TEST_REPORT_ID);
        assertThat(report.getReportName()).isEqualTo("QueryDSL Test Report");
        assertThat(report.getReportType()).isEqualTo("Table");
        assertThat(report.getCoreReport()).isTrue();
        assertThat(report.getUseReport()).isFalse();
    }

    @Test
    void retrievesReportMailingJobWithNullUpdatedByAndNullableStretchyReportFields() {
        ReportMailingJobData data = reportMailingJobReadPlatformService.retrieveReportMailingJob(MINIMAL_JOB_ID);

        assertThat(data.getId()).isEqualTo(MINIMAL_JOB_ID);
        assertThat(data.getTimeline().getCreatedByUsername()).isNotBlank();
        assertThat(data.getTimeline().getUpdatedOnDate()).isNull();
        assertThat(data.getTimeline().getUpdatedByUsername()).isNull();
        assertThat(data.getTimeline().getUpdatedByFirstname()).isNull();
        assertThat(data.getTimeline().getUpdatedByLastname()).isNull();

        ReportData report = data.getStretchyReport();
        assertThat(report.getId()).isEqualTo((long) MINIMAL_REPORT_ID);
        assertThat(report.getReportName()).isEqualTo("QueryDSL Minimal Report");
        assertThat(report.getReportSubType()).isNull();
        assertThat(report.getReportCategory()).isNull();
        assertThat(report.getReportSql()).isNull();
        assertThat(report.getDescription()).isNull();
        assertThat(report.getCoreReport()).isFalse();
        assertThat(report.getUseReport()).isTrue();
    }

    @Test
    void throwsNotFoundExceptionForDeletedNonexistentAndNullIds() {
        assertThatThrownBy(() -> reportMailingJobReadPlatformService.retrieveReportMailingJob(DELETED_JOB_ID))
                .isInstanceOf(ReportMailingJobNotFoundException.class);
        assertThatThrownBy(() -> reportMailingJobReadPlatformService.retrieveReportMailingJob(999_999L))
                .isInstanceOf(ReportMailingJobNotFoundException.class);
        assertThatThrownBy(() -> reportMailingJobReadPlatformService.retrieveReportMailingJob(null))
                .isInstanceOf(ReportMailingJobNotFoundException.class);
    }
}
