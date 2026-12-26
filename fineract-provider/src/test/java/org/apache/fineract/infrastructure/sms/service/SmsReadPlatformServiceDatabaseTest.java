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
package org.apache.fineract.infrastructure.sms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.infrastructure.sms.data.SmsData;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageStatusType;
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
@Import(SmsReadPlatformServiceDatabaseTest.TestConfig.class)
class SmsReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long CAMPAIGN_ID = 990_801L;
    private static final long SENT_ID = 990_802L;
    private static final long NO_CAMPAIGN_ID = 990_803L;
    private static final long FAILED_ID = 990_804L;
    private static final long OTHER_FAILED_ID = 990_805L;

    private final JdbcTemplate jdbcTemplate;
    private final SmsReadPlatformService service;

    @Configuration
    static class TestConfig {

        @Bean
        SmsReadPlatformService smsReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            return new SmsReadPlatformServiceImpl(jdbcTemplate, mock(DatabaseSpecificSQLGenerator.class), mock(PaginationHelper.class),
                    mock(ColumnValidator.class), mock(SqlValidator.class), queryFactory);
        }
    }

    @BeforeEach
    void insertCampaign() {
        jdbcTemplate.update("""
                insert into sms_campaign
                    (id, campaign_name, campaign_type, campaign_trigger_type, report_id, provider_id, status_enum, message)
                values (?, 'Payment reminders', 1, 1, 1, 7, 1, 'Payment due')
                """, CAMPAIGN_ID);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from sms_messages_outbound where id in (?, ?, ?, ?)", SENT_ID, NO_CAMPAIGN_ID, FAILED_ID,
                OTHER_FAILED_ID);
        jdbcTemplate.update("delete from sms_campaign where id = ?", CAMPAIGN_ID);
    }

    @Test
    void retrieveAllFailedFiltersByStatusAndRequiresAMatchingCampaign() {
        insertMessage(SENT_ID, SmsMessageStatusType.SENT, CAMPAIGN_ID);
        insertMessage(NO_CAMPAIGN_ID, SmsMessageStatusType.FAILED, null);
        assertThat(service.retrieveAllFailed(10)).isEmpty();

        insertMessage(FAILED_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID);
        assertThat(service.retrieveAllFailed(10)).singleElement().satisfies(sms -> {
            assertThat(sms.getId()).isEqualTo(FAILED_ID);
            assertThat(sms.getStatus().getCode()).isEqualTo(SmsMessageStatusType.FAILED.getCode());
            assertThat(sms.getMessage()).isEqualTo("Payment due");
            assertThat(sms.getMobileNo()).isEqualTo("5551234");
            assertThat(sms.getClientId()).isNull();
            assertThat(sms.getCampaignName()).isEqualTo("Payment reminders");
            assertThat(sms.getProviderId()).isEqualTo(7L);
        });
    }

    @Test
    void retrieveAllFailedLimitsResultsOnlyWhenPositive() {
        insertMessage(FAILED_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID);
        insertMessage(OTHER_FAILED_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID);

        assertThat(service.retrieveAllFailed(1)).hasSize(1);
        assertThat(service.retrieveAllFailed(0)).extracting(SmsData::getId).containsExactlyInAnyOrder(FAILED_ID, OTHER_FAILED_ID);
        assertThat(service.retrieveAllFailed(-1)).hasSize(2);
    }

    private void insertMessage(final long id, final SmsMessageStatusType status, final Long campaignId) {
        jdbcTemplate.update("insert into sms_messages_outbound (id, status_enum, campaign_id, mobile_no, message) values (?, ?, ?, ?, ?)",
                id, status.getValue(), campaignId, "5551234", "Payment due");
    }
}
