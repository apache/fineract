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
package org.apache.fineract.infrastructure.campaigns.email.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailBusinessRulesData;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailCampaignData;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignStatus;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignType;
import org.apache.fineract.infrastructure.campaigns.email.exception.EmailBusinessRuleNotFound;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(EmailCampaignReadPlatformServiceDatabaseTest.ServiceConfiguration.class)
class EmailCampaignReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long REPORT_WITH_PARAMETERS = 990_101L;
    private static final long REPORT_WITHOUT_PARAMETERS = 990_102L;
    private static final long NON_EMAIL_REPORT = 990_103L;
    private static final long VISIBLE_CAMPAIGN = 990_201L;
    private static final long HIDDEN_CAMPAIGN = 990_202L;
    private static final long UNCOMMITTED_CAMPAIGN = 990_203L;
    private static final Map<String, String> DATE_PARAMETERS = Map.of("startDate", "startDateSelect", "endDate", "endDateSelect");

    private final JdbcTemplate jdbcTemplate;
    private final EmailCampaignReadPlatformService service;
    private final PlatformTransactionManager transactionManager;

    @Configuration
    static class ServiceConfiguration {

        @Bean
        EmailCampaignReadPlatformService emailCampaignReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new EmailCampaignReadPlatformServiceImpl(jdbcTemplate, queryFactory);
        }
    }

    @AfterEach
    void deleteFixtures() {
        jdbcTemplate.update("delete from scheduled_email_campaign where id in (?, ?, ?)", VISIBLE_CAMPAIGN, HIDDEN_CAMPAIGN,
                UNCOMMITTED_CAMPAIGN);
        jdbcTemplate.update("delete from stretchy_report_parameter where report_id = ?", REPORT_WITH_PARAMETERS);
        jdbcTemplate.update("delete from stretchy_report where id in (?, ?, ?)", REPORT_WITH_PARAMETERS, REPORT_WITHOUT_PARAMETERS,
                NON_EMAIL_REPORT);
    }

    @Test
    void retrievesEmailTemplatesWithAndWithoutParameters() {
        insertReportFixtures();

        final List<EmailBusinessRulesData> reports = service.retrieveAll().stream()
                .filter(report -> report.getReportId() == REPORT_WITH_PARAMETERS || report.getReportId() == REPORT_WITHOUT_PARAMETERS
                        || report.getReportId() == NON_EMAIL_REPORT)
                .toList();
        assertThat(reports).extracting(EmailBusinessRulesData::getReportId).containsExactlyInAnyOrder(REPORT_WITH_PARAMETERS,
                REPORT_WITHOUT_PARAMETERS);
        assertThat(reports).filteredOn(report -> report.getReportId() == REPORT_WITH_PARAMETERS).singleElement()
                .satisfies(report -> assertThat(report.getReportParamName()).isEqualTo(DATE_PARAMETERS));
        assertThat(reports).filteredOn(report -> report.getReportId() == REPORT_WITHOUT_PARAMETERS).singleElement()
                .satisfies(report -> assertThat(report.getReportParamName()).isEmpty());
    }

    @Test
    void retrievesOneEmailTemplateWithItsParameters() {
        insertReportFixtures();

        final EmailBusinessRulesData report = service.retrieveOneTemplate(REPORT_WITH_PARAMETERS);
        assertThat(report.getReportId()).isEqualTo(REPORT_WITH_PARAMETERS);
        assertThat(report.getReportParamName()).isEqualTo(DATE_PARAMETERS);
        assertThrows(EmailBusinessRuleNotFound.class, () -> service.retrieveOneTemplate(NON_EMAIL_REPORT));
    }

    @Test
    void retrievesVisibleCampaignsOutsideAnExistingTransaction() {
        insertCampaign(VISIBLE_CAMPAIGN, true);
        insertCampaign(HIDDEN_CAMPAIGN, false);

        assertThat(service.retrieveAllCampaign()).extracting(EmailCampaignData::getId).contains(VISIBLE_CAMPAIGN)
                .doesNotContain(HIDDEN_CAMPAIGN);
    }

    @Test
    void scheduledCampaignReadJoinsTheCallerTransaction() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertCampaign(UNCOMMITTED_CAMPAIGN, true);
            assertThat(service.retrieveAllScheduleActiveCampaign()).extracting(EmailCampaignData::getId).contains(UNCOMMITTED_CAMPAIGN);
            status.setRollbackOnly();
        });

        assertThat(service.retrieveAllScheduleActiveCampaign()).extracting(EmailCampaignData::getId).doesNotContain(UNCOMMITTED_CAMPAIGN);
    }

    private void insertReportFixtures() {
        final String reportSql = "insert into stretchy_report (id, report_name, report_type) values (?, ?, ?)";
        jdbcTemplate.update(reportSql, REPORT_WITH_PARAMETERS, "Email template with parameters", "Email");
        jdbcTemplate.update(reportSql, REPORT_WITHOUT_PARAMETERS, "Email template without parameters", "Email");
        jdbcTemplate.update(reportSql, NON_EMAIL_REPORT, "Non-email template fixture", "Table");
        // The tenant seed data supplies the startDate and endDate parameters.
        jdbcTemplate.update("insert into stretchy_report_parameter (report_id, parameter_id) values (?, ?), (?, ?)", REPORT_WITH_PARAMETERS,
                1, REPORT_WITH_PARAMETERS, 2);
    }

    private void insertCampaign(final long id, final boolean visible) {
        jdbcTemplate.update(
                "insert into scheduled_email_campaign (id, campaign_name, campaign_type, business_rule_id, status_enum, "
                        + "email_subject, email_message, is_visible) values (?, ?, ?, ?, ?, ?, ?, ?)",
                id, "Scheduled email fixture " + id, EmailCampaignType.SCHEDULE.getValue(), 1, EmailCampaignStatus.ACTIVE.getValue(),
                "Fixture subject", "Fixture message", visible);
    }
}
