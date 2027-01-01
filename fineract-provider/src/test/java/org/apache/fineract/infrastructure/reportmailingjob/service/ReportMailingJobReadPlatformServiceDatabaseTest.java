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

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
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
@Import(ReportMailingJobReadPlatformServiceDatabaseTest.TestConfig.class)
class ReportMailingJobReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final ZoneId TENANT_ZONE = ZoneId.of("Asia/Kolkata");
    private static final long REPORT_ID = 990_101L;
    private static final long SECOND_BY_NAME = 990_201L;
    private static final long FIRST_BY_NAME = 990_202L;
    private static final long INACTIVE = 990_203L;
    private static final long ACTIVE_BUT_DELETED = 990_204L;
    private static final long MIFOS_USER_ID = 1L;
    private static final LocalDateTime START = LocalDateTime.of(2026, 3, 1, 8, 30);
    private static final LocalDateTime NEXT_RUN = LocalDateTime.of(2026, 3, 3, 9, 0);

    private final JdbcTemplate jdbcTemplate;
    private final ReportMailingJobReadPlatformService service;

    @Configuration
    static class TestConfig {

        @Bean
        ReportMailingJobReadPlatformService reportMailingJobReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new ReportMailingJobReadPlatformServiceImpl(jdbcTemplate, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", TENANT_ZONE.getId(), null));
        jdbcTemplate.update("insert into stretchy_report (id, report_name, report_type) values (?, ?, ?)", REPORT_ID,
                "Mailing job report fixture", "Table");
        insertJob(SECOND_BY_NAME, "Mailing job fixture B", true, false);
        insertJob(FIRST_BY_NAME, "Mailing job fixture A", true, false);
        insertJob(INACTIVE, "Mailing job fixture C", false, false);
        insertJob(ACTIVE_BUT_DELETED, "Mailing job fixture D", true, true);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_report_mailing_job where id in (?, ?, ?, ?)", SECOND_BY_NAME, FIRST_BY_NAME, INACTIVE,
                ACTIVE_BUT_DELETED);
        jdbcTemplate.update("delete from stretchy_report where id = ?", REPORT_ID);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void retrievesOnlyActiveJobsThatAreNotDeletedOrderedByName() {
        assertThat(service.retrieveAllActiveReportMailingJobs()).extracting(ReportMailingJobData::getId).containsExactly(FIRST_BY_NAME,
                SECOND_BY_NAME);
    }

    @Test
    void mapsTheJobWithItsJoinedUserAndReport() {
        final ReportMailingJobData job = List.copyOf(service.retrieveAllActiveReportMailingJobs()).getFirst();

        assertThat(job.getName()).isEqualTo("Mailing job fixture A");
        assertThat(job.isActive()).isTrue();
        assertThat(job.getStartDateTime()).isEqualTo(START.atZone(TENANT_ZONE));
        assertThat(job.getNextRunDateTime()).isEqualTo(NEXT_RUN.atZone(TENANT_ZONE));
        assertThat(job.getPreviousRunDateTime()).isNull();
        assertThat(job.getEmailRecipients()).isEqualTo("ops@example.com");
        assertThat(job.getEmailAttachmentFileFormat().getId()).isEqualTo(ReportMailingJobEmailAttachmentFileFormat.CSV.getId().longValue());
        assertThat(job.getNumberOfRuns()).isEqualTo(3);
        assertThat(job.getRunAsUserId()).isEqualTo(MIFOS_USER_ID);
        assertThat(job.getTimeline().getCreatedOnDate()).isEqualTo(LocalDate.of(2026, 1, 10));
        assertThat(job.getTimeline().getCreatedByUsername()).isEqualTo("mifos");
        assertThat(job.getTimeline().getUpdatedByUsername()).isNull();
        assertThat(job.getStretchyReport().getId()).isEqualTo(REPORT_ID);
        assertThat(job.getStretchyReport().getReportName()).isEqualTo("Mailing job report fixture");
    }

    private void insertJob(final long id, final String name, final boolean active, final boolean deleted) {
        jdbcTemplate.update(
                "insert into m_report_mailing_job (id, name, start_datetime, created_date, createdby_id, email_recipients, "
                        + "email_subject, email_message, email_attachment_file_format, stretchy_report_id, next_run_datetime, "
                        + "number_of_runs, is_active, is_deleted, run_as_userid) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, Timestamp.valueOf(START), Date.valueOf(LocalDate.of(2026, 1, 10)), MIFOS_USER_ID, "ops@example.com",
                "Fixture subject", "Fixture message", "CSV", REPORT_ID, Timestamp.valueOf(NEXT_RUN), 3, active, deleted, MIFOS_USER_ID);
    }
}
