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
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobConfigurationData;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobConfigurationNotFoundException;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link ReportMailingJobConfigurationReadPlatformService} methods through the Spring proxy against a real
 * database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the service is not
 * transactional, and checks that the QueryDSL queries return the same rows as an independent native SQL reference
 * query.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ReportMailingJobConfigurationReadPlatformServiceImpl.class)
class ReportMailingJobConfigurationReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final int SMTP_PORT_ID = 990_601;
    private static final String SMTP_PORT_NAME = "TEST_SMTP_PORT";
    private static final String SMTP_PORT_VALUE = "5870";
    private static final int SMTP_USER_ID = 990_602;
    private static final String SMTP_USER_NAME = "TEST_SMTP_USERNAME";
    private static final String SMTP_USER_VALUE = "test-user";

    private final ReportMailingJobConfigurationReadPlatformService service;
    private final JdbcTemplate jdbcTemplate;

    @BeforeEach
    void insertConfigurations() {
        insertConfiguration(SMTP_PORT_ID, SMTP_PORT_NAME, SMTP_PORT_VALUE);
        insertConfiguration(SMTP_USER_ID, SMTP_USER_NAME, SMTP_USER_VALUE);
    }

    @AfterEach
    void deleteConfigurations() {
        jdbcTemplate.update("delete from m_report_mailing_job_configuration where id in (?, ?)", SMTP_PORT_ID, SMTP_USER_ID);
    }

    @Test
    void retrievesTheConfigurationByName() {
        final ReportMailingJobConfigurationData configuration = service.retrieveReportMailingJobConfiguration(SMTP_PORT_NAME);

        assertThat(List.of(configuration)).extracting(ReportMailingJobConfigurationData::getId, ReportMailingJobConfigurationData::getName,
                ReportMailingJobConfigurationData::getValue).containsExactly(tuple(SMTP_PORT_ID, SMTP_PORT_NAME, SMTP_PORT_VALUE));
    }

    @Test
    void retrievesAllConfigurationsMatchingNativeSqlReference() {
        final List<ReportMailingJobConfigurationData> expected = jdbcTemplate.query(
                "select rmjc.id, rmjc.name, rmjc.value from m_report_mailing_job_configuration rmjc",
                (rs, rowNum) -> ReportMailingJobConfigurationData.newInstance(rs.getInt("id"), rs.getString("name"),
                        rs.getString("value")));

        final Collection<ReportMailingJobConfigurationData> actual = service.retrieveAllReportMailingJobConfigurations();

        assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(actual)
                .extracting(ReportMailingJobConfigurationData::getId, ReportMailingJobConfigurationData::getName,
                        ReportMailingJobConfigurationData::getValue)
                .contains(tuple(SMTP_PORT_ID, SMTP_PORT_NAME, SMTP_PORT_VALUE), tuple(SMTP_USER_ID, SMTP_USER_NAME, SMTP_USER_VALUE));
    }

    @Test
    void throwsNotFoundForAMissingName() {
        final ReportMailingJobConfigurationNotFoundException exception = assertThrowsExactly(
                ReportMailingJobConfigurationNotFoundException.class,
                () -> service.retrieveReportMailingJobConfiguration("TEST_NOT_THERE"));

        assertEquals("error.msg.report.mailing.job.configuration.name.invalid", exception.getGlobalisationMessageCode());
    }

    private void insertConfiguration(final int id, final String name, final String value) {
        jdbcTemplate.update("insert into m_report_mailing_job_configuration (id, name, value) values (?, ?, ?)", id, name, value);
    }
}
