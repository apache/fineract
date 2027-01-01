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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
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
    private static final long OTHER_CAMPAIGN_ID = 990_806L;
    private static final long FIRST_OF_JUNE_ID = 990_809L;
    private static final long SECOND_OF_JUNE_ID = 990_808L;
    private static final long THIRD_OF_JUNE_ID = 990_807L;
    private static final long ALSO_THIRD_OF_JUNE_ID = 990_810L;
    private static final long OTHER_STATUS_ID = 990_811L;
    private static final long OTHER_CAMPAIGN_MESSAGE_ID = 990_812L;
    private static final LocalDate FIRST_OF_JUNE = LocalDate.of(2026, 6, 1);
    private static final Integer FAILED = SmsMessageStatusType.FAILED.getValue();

    private final JdbcTemplate jdbcTemplate;
    private final SmsReadPlatformService service;

    @Configuration
    static class TestConfig {

        @Bean
        SmsReadPlatformService smsReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            return new SmsReadPlatformServiceImpl(jdbcTemplate, mock(DatabaseSpecificSQLGenerator.class), queryFactory);
        }
    }

    @BeforeEach
    void insertCampaigns() {
        insertCampaign(CAMPAIGN_ID, "Payment reminders");
        insertCampaign(OTHER_CAMPAIGN_ID, "Welcome messages");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from sms_messages_outbound where id between ? and ?", SENT_ID, OTHER_CAMPAIGN_MESSAGE_ID);
        jdbcTemplate.update("delete from sms_campaign where id in (?, ?)", CAMPAIGN_ID, OTHER_CAMPAIGN_ID);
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

    @Test
    void retrieveSmsByStatusReturnsTheMessagesOfTheCampaignInDateOrder() {
        insertJuneMessages();

        final Page<SmsData> page = service.retrieveSmsByStatus(CAMPAIGN_ID, SearchParameters.builder().build(), FAILED, null, null);

        assertThat(page.getPageItems()).extracting(SmsData::getId).containsExactly(FIRST_OF_JUNE_ID, SECOND_OF_JUNE_ID, THIRD_OF_JUNE_ID,
                ALSO_THIRD_OF_JUNE_ID);
        assertThat(page.getTotalFilteredRecords()).isEqualTo(4);
        assertThat(page.getPageItems().get(0)).satisfies(sms -> {
            assertThat(sms.getStatus().getCode()).isEqualTo(SmsMessageStatusType.FAILED.getCode());
            assertThat(sms.getMobileNo()).isEqualTo("5551234");
            assertThat(sms.getMessage()).isEqualTo("Payment due");
            assertThat(sms.getCampaignName()).isEqualTo("Payment reminders");
            assertThat(sms.getProviderId()).isEqualTo(7L);
        });
    }

    @Test
    void retrieveSmsByStatusIncludesBothEndsOfTheDateRange() {
        insertJuneMessages();

        assertThat(messagesBetween(FAILED, FIRST_OF_JUNE, FIRST_OF_JUNE.plusDays(1))).containsExactly(FIRST_OF_JUNE_ID, SECOND_OF_JUNE_ID);
        assertThat(messagesBetween(FAILED, FIRST_OF_JUNE.plusDays(3), FIRST_OF_JUNE.plusDays(9))).isEmpty();
        // as before, the range is ignored unless both ends are given
        assertThat(messagesBetween(FAILED, FIRST_OF_JUNE.plusDays(1), null)).hasSize(4);
        assertThat(messagesBetween(FAILED, null, FIRST_OF_JUNE)).hasSize(4);
    }

    @Test
    void retrieveSmsByStatusStaysInTheCampaignWithoutAStatus() {
        insertJuneMessages();

        assertThat(messagesBetween(null, FIRST_OF_JUNE, FIRST_OF_JUNE)).containsExactly(FIRST_OF_JUNE_ID, OTHER_STATUS_ID);
        assertThat(messagesBetween(null, null, null)).hasSize(5).doesNotContain(OTHER_CAMPAIGN_MESSAGE_ID);
    }

    @Test
    void retrieveSmsByStatusReturnsOnePageAndTheTotal() {
        insertJuneMessages();

        assertPage(SearchParameters.builder().limit(2).build(), FIRST_OF_JUNE_ID, SECOND_OF_JUNE_ID);
        assertPage(SearchParameters.builder().limit(2).offset(1).build(), SECOND_OF_JUNE_ID, THIRD_OF_JUNE_ID);
        assertPage(SearchParameters.builder().limit(2).offset(9).build());
    }

    @Test
    void retrieveSmsByStatusSortsByTheRequestedColumns() {
        insertJuneMessages();

        assertPage(SearchParameters.builder().orderBy("id").build(), THIRD_OF_JUNE_ID, SECOND_OF_JUNE_ID, FIRST_OF_JUNE_ID,
                ALSO_THIRD_OF_JUNE_ID);
        assertPage(SearchParameters.builder().orderBy("smo.ID").sortOrder("desc").build(), ALSO_THIRD_OF_JUNE_ID, FIRST_OF_JUNE_ID,
                SECOND_OF_JUNE_ID, THIRD_OF_JUNE_ID);
        // the sort order applies to the last column
        assertPage(SearchParameters.builder().orderBy("smo.submittedon_date, id").sortOrder("DESC").build(), FIRST_OF_JUNE_ID,
                SECOND_OF_JUNE_ID, ALSO_THIRD_OF_JUNE_ID, THIRD_OF_JUNE_ID);
        assertPage(SearchParameters.builder().orderBy("campaignName,id").build(), THIRD_OF_JUNE_ID, SECOND_OF_JUNE_ID, FIRST_OF_JUNE_ID,
                ALSO_THIRD_OF_JUNE_ID);
    }

    @Test
    void retrieveSmsByStatusRejectsAnUnknownOrderBy() {
        final SearchParameters searchParameters = SearchParameters.builder().orderBy("password").build();

        assertThatThrownBy(() -> service.retrieveSmsByStatus(CAMPAIGN_ID, searchParameters, FAILED, null, null))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    private void insertJuneMessages() {
        insertMessage(FIRST_OF_JUNE_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID, FIRST_OF_JUNE);
        insertMessage(SECOND_OF_JUNE_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID, FIRST_OF_JUNE.plusDays(1));
        insertMessage(THIRD_OF_JUNE_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID, FIRST_OF_JUNE.plusDays(2));
        insertMessage(ALSO_THIRD_OF_JUNE_ID, SmsMessageStatusType.FAILED, CAMPAIGN_ID, FIRST_OF_JUNE.plusDays(2));
        insertMessage(OTHER_STATUS_ID, SmsMessageStatusType.SENT, CAMPAIGN_ID, FIRST_OF_JUNE);
        insertMessage(OTHER_CAMPAIGN_MESSAGE_ID, SmsMessageStatusType.FAILED, OTHER_CAMPAIGN_ID, FIRST_OF_JUNE);
    }

    private List<Long> messagesBetween(final Integer status, final LocalDate dateFrom, final LocalDate dateTo) {
        return service.retrieveSmsByStatus(CAMPAIGN_ID, SearchParameters.builder().build(), status, dateFrom, dateTo).getPageItems()
                .stream().map(SmsData::getId).toList();
    }

    private void assertPage(final SearchParameters searchParameters, final Long... expectedIds) {
        final Page<SmsData> page = service.retrieveSmsByStatus(CAMPAIGN_ID, searchParameters, FAILED, null, null);

        assertThat(page.getPageItems()).extracting(SmsData::getId).containsExactly(expectedIds);
        assertThat(page.getTotalFilteredRecords()).isEqualTo(4);
    }

    private void insertCampaign(final long id, final String name) {
        jdbcTemplate.update("""
                insert into sms_campaign
                    (id, campaign_name, campaign_type, campaign_trigger_type, report_id, provider_id, status_enum, message)
                values (?, ?, 1, 1, 1, 7, 1, 'Payment due')
                """, id, name);
    }

    private void insertMessage(final long id, final SmsMessageStatusType status, final Long campaignId) {
        insertMessage(id, status, campaignId, null);
    }

    private void insertMessage(final long id, final SmsMessageStatusType status, final Long campaignId, final LocalDate submittedOn) {
        jdbcTemplate.update("""
                insert into sms_messages_outbound (id, status_enum, campaign_id, mobile_no, message, submittedon_date)
                values (?, ?, ?, ?, ?, ?)
                """, id, status.getValue(), campaignId, "5551234", "Payment due", submittedOn == null ? null : Date.valueOf(submittedOn));
    }
}
