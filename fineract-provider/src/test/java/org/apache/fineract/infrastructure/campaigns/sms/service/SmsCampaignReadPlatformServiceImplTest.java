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
package org.apache.fineract.infrastructure.campaigns.sms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.campaigns.sms.data.SmsBusinessRulesData;
import org.apache.fineract.infrastructure.campaigns.sms.data.SmsCampaignData;
import org.apache.fineract.infrastructure.campaigns.sms.exception.SmsCampaignNotFound;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.portfolio.calendar.service.CalendarDropdownReadPlatformService;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class SmsCampaignReadPlatformServiceImplTest {

    private static final String SELECT_SQL = """
            select sc.id, sc.campaign_name, sc.campaign_type, sc.campaign_trigger_type, sc.report_id, sc.message, \
            sc.param_value, sc.status_enum, sc.recurrence, sc.recurrence_start_date, sc.next_trigger_date, sc.last_trigger_date, \
            sc.submittedon_date, sbu.username, sc.closedon_date, clu.username, acu.username, sc.approvedon_date, \
            sr.report_name, sc.provider_id, sc.is_notification
            from sms_campaign sc
            left join m_appuser sbu
            on sbu.id = sc.submittedon_userid
            left join m_appuser acu
            on acu.id = sc.approvedon_userid
            left join m_appuser clu
            on clu.id = sc.closedon_userid
            left join stretchy_report sr
            on sr.id = sc.report_id
            """;
    private static final String EXPECTED_SQL = SELECT_SQL + "where sc.id = ? and sc.is_visible = ?";
    private static final String EXPECTED_ALL_SQL = SELECT_SQL + "where sc.is_visible = ?";
    private static final String EXPECTED_COUNT_SQL = "select count(*) from sms_campaign sc where sc.is_visible = ?";
    private static final String EXPECTED_TEMPLATE_SQL = """
            select sr.id, sr.report_name, sr.report_type, sr.report_subtype, sr.description, sp.parameter_label, sp.parameter_name
            from stretchy_report sr
            left join stretchy_report_parameter srp
            on srp.report_id = sr.id
            left join stretchy_parameter sp
            on sp.id = srp.parameter_id
            where sr.report_type = ?
            """;

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final PreparedStatement countStatement = mock(PreparedStatement.class);
    private final List<String> executedSql = new ArrayList<>();

    @Test
    void retrieveOneMapsCampaignOnPostgreSQL() throws SQLException {
        assertCampaign(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveOneMapsCampaignOnMySQL() throws SQLException {
        assertCampaign(MySQLTemplates.builder().build());
    }

    private void assertCampaign(final SQLTemplates templates) throws SQLException {
        final Timestamp nextTrigger = Timestamp.valueOf("2026-11-29 10:30:00");
        final SmsCampaignReadPlatformServiceImpl service = service(templates, 0L, campaignRow(42L, "Reminder", nextTrigger));
        final ZoneId zone = ZoneId.of("Asia/Kolkata");

        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class)) {
            dateUtils.when(DateUtils::getDateTimeZoneOfTenant).thenReturn(zone);
            final SmsCampaignData data = service.retrieveOne(42L);
            assertEquals(42L, data.getId());
            assertEquals("Reminder", data.getCampaignName());
            assertEquals(7L, data.getRunReportId());
            assertEquals("SMS Report", data.getReportName());
            assertEquals("Payment due", data.getCampaignMessage());
            assertEquals(0L, data.getProviderId());
            assertFalse(data.isNotification());
            assertEquals(nextTrigger.toLocalDateTime().atZone(zone), data.getNextTriggerDate());
            assertEquals(nextTrigger.toLocalDateTime().atZone(zone), data.getRecurrenceStartDate());
            assertEquals(LocalDate.of(2026, 11, 28), data.getLastTriggerDate());
            assertEquals("maker", data.getSmsCampaignTimeLine().submittedByUsername());
            assertEquals("checker", data.getSmsCampaignTimeLine().activatedByUsername());
            assertNull(data.getSmsCampaignTimeLine().closedOnDate());
            assertNull(data.getSmsCampaignTimeLine().closedByUsername());
        }
        assertQuery(42L);
    }

    @Test
    void retrieveOneThrowsWhenNoVisibleCampaignMatches() throws SQLException {
        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        assertThrows(SmsCampaignNotFound.class, () -> service.retrieveOne(99L));
        assertQuery(99L);
    }

    @Test
    void retrieveOneThrowsForNullId() throws SQLException {
        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        assertThrows(SmsCampaignNotFound.class, () -> service.retrieveOne(null));
        assertEquals(0, executedSql.size());
    }

    @Test
    void retrieveAllAppliesLimitAndOffsetOnPostgreSQL() throws SQLException {
        assertPagedCampaigns(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllAppliesLimitAndOffsetOnMySQL() throws SQLException {
        assertPagedCampaigns(MySQLTemplates.builder().build());
    }

    private void assertPagedCampaigns(final SQLTemplates templates) throws SQLException {
        final Timestamp nextTrigger = Timestamp.valueOf("2026-11-29 10:30:00");
        final SmsCampaignReadPlatformServiceImpl service = service(templates, 25L, campaignRow(42L, "Reminder", nextTrigger),
                campaignRow(43L, "Follow up", null));

        final Page<SmsCampaignData> page;
        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class)) {
            dateUtils.when(DateUtils::getDateTimeZoneOfTenant).thenReturn(ZoneId.of("Asia/Kolkata"));
            page = service.retrieveAll(SearchParameters.builder().limit(10).offset(20).build());
        }

        assertEquals(25, page.getTotalFilteredRecords());
        assertEquals(2, page.getPageItems().size());
        assertEquals(42L, page.getPageItems().get(0).getId());
        assertEquals("Reminder", page.getPageItems().get(0).getCampaignName());
        assertEquals(43L, page.getPageItems().get(1).getId());
        assertEquals("Follow up", page.getPageItems().get(1).getCampaignName());
        assertNull(page.getPageItems().get(1).getNextTriggerDate());

        assertEquals(normalize(EXPECTED_ALL_SQL) + " limit ? offset ?", normalize(selectSql()));
        verify(statement).setBoolean(1, true);
        verify(statement).setLong(2, 10L);
        verify(statement).setLong(3, 20L);
        assertCountQuery();
    }

    @Test
    void retrieveAllAppliesLimitWithoutOffset() throws SQLException {
        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 1L,
                campaignRow(42L, "Reminder", null));

        final Page<SmsCampaignData> page = service.retrieveAll(SearchParameters.builder().limit(5).build());

        assertEquals(1, page.getTotalFilteredRecords());
        assertEquals(1, page.getPageItems().size());
        assertEquals(normalize(EXPECTED_ALL_SQL) + " limit ?", normalize(selectSql()));
        verify(statement).setBoolean(1, true);
        verify(statement).setLong(2, 5L);
        assertCountQuery();
    }

    @Test
    void retrieveAllIgnoresOffsetWithoutLimit() throws SQLException {
        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 2L,
                campaignRow(42L, "Reminder", null), campaignRow(43L, "Follow up", null));

        final Page<SmsCampaignData> page = service.retrieveAll(SearchParameters.builder().limit(0).offset(20).build());

        assertEquals(2, page.getTotalFilteredRecords());
        assertEquals(2, page.getPageItems().size());
        assertEquals(normalize(EXPECTED_ALL_SQL), normalize(selectSql()));
        verify(statement).setBoolean(1, true);
        verify(statement, never()).setLong(anyInt(), anyLong());
        assertCountQuery();
    }

    @Test
    void retrieveAllReturnsEmptyPage() throws SQLException {
        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);

        final Page<SmsCampaignData> page = service.retrieveAll(SearchParameters.builder().limit(10).offset(0).build());

        assertEquals(0, page.getTotalFilteredRecords());
        assertTrue(page.getPageItems().isEmpty());
        assertCountQuery();
    }

    @Test
    void retrieveTemplateMapsAllRules() throws SQLException {
        final Object[] row1 = { 1, "Client Listing", "SMS", null, "Individual Client Report", "Office", "OfficeIdSelectOne" };
        final Object[] row2 = { 166, "Active Clients", "SMS", "NonTriggered", "All clients with the status Active", "Office",
                "OfficeIdSelectOne" };
        final Object[] row3 = { 166, "Active Clients", "SMS", "NonTriggered", "All clients with the status Active", "Loan Officer",
                "loanOfficerIdSelectAll" };
        final Object[] row4 = { 167, "Prospective Clients", "SMS", "NonTriggered", "Active clients who never had a loan", null, null };

        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 1L, row1, row2, row3, row4);
        SmsCampaignData smsData = service.retrieveTemplate("SMS");

        List<SmsBusinessRulesData> rules = new ArrayList<>(smsData.getBusinessRulesOptions());

        assertEquals(3, rules.size());

        SmsBusinessRulesData rule1 = rules.get(0);
        assertEquals(1L, rule1.reportId());
        assertNull(rule1.reportSubType());
        assertEquals(Map.of("Office", "OfficeIdSelectOne"), rule1.reportParamName());

        SmsBusinessRulesData rule2 = rules.get(1);
        assertEquals(166L, rule2.reportId());
        assertEquals("Active Clients", rule2.reportName());
        assertEquals("SMS", rule2.reportType());
        assertEquals("NonTriggered", rule2.reportSubType());
        assertEquals("All clients with the status Active", rule2.reportDescription());
        assertEquals(Map.of("Office", "OfficeIdSelectOne", "Loan Officer", "loanOfficerIdSelectAll"), rule2.reportParamName());

        SmsBusinessRulesData rule3 = rules.get(2);
        assertEquals(167L, rule3.reportId());
        assertEquals(Collections.singletonMap(null, null), rule3.reportParamName());

        // Verify expected sql matches what the method generated
        assertEquals(1, executedSql.size());
        final String sql = normalize(executedSql.get(0));
        assertEquals(normalize(EXPECTED_TEMPLATE_SQL), sql);
        verify(statement).setString(1, "SMS");
    }

    @Test
    void retrieveTemplateReturnsAllReportsForNullReportType() throws SQLException {
        final SmsCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 1L);
        service.retrieveTemplate(null);

        assertFalse(executedSql.get(0).contains("where"));
        verify(statement, never()).setString(anyInt(), any());
    }

    private static Object[] campaignRow(final long id, final String name, final Timestamp nextTrigger) {
        return new Object[] { id, name, 1, 2, 7, "Payment due", "{}", 100, "FREQ=DAILY", nextTrigger, nextTrigger,
                Timestamp.valueOf("2026-11-28 10:30:00"), Date.valueOf("2026-11-27"), "maker", null, null, "checker",
                Date.valueOf("2026-11-28"), "SMS Report", null, null };
    }

    private void assertQuery(final long campaignId) throws SQLException {
        assertEquals(1, executedSql.size());
        final String sql = normalize(executedSql.get(0)).replaceFirst(" limit (?:2|\\?)$", "");
        assertEquals(normalize(EXPECTED_SQL), sql);
        verify(statement).setLong(1, campaignId);
        verify(statement).setBoolean(2, true);
    }

    private void assertCountQuery() throws SQLException {
        final List<String> countSql = executedSql.stream().filter(SmsCampaignReadPlatformServiceImplTest::isCountQuery).toList();
        assertEquals(1, countSql.size());
        assertEquals(EXPECTED_COUNT_SQL, normalize(countSql.get(0)).replaceFirst(" limit (?:2|\\?)$", ""));
        verify(countStatement).setBoolean(1, true);
    }

    private String selectSql() {
        final List<String> selects = executedSql.stream().filter(sql -> !isCountQuery(sql)).toList();
        assertEquals(1, selects.size());
        return selects.get(0);
    }

    private static boolean isCountQuery(final String sql) {
        return sql.trim().startsWith("select count(*)");
    }

    private static String normalize(final String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }

    private SmsCampaignReadPlatformServiceImpl service(final SQLTemplates templates, final long total, final Object[]... rows)
            throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            final String sql = invocation.getArgument(0);
            executedSql.add(sql);
            return isCountQuery(sql) ? countStatement : statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));
        when(countStatement.executeQuery()).thenReturn(resultSet(new Object[] { total }));
        final SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        return new SmsCampaignReadPlatformServiceImpl(mock(SmsCampaignDropdownReadPlatformService.class),
                mock(CalendarDropdownReadPlatformService.class), factory);
    }

    private static ResultSet resultSet(final Object[]... rows) {
        final AtomicInteger currentRow = new AtomicInteger(-1);
        final AtomicInteger lastColumn = new AtomicInteger();
        return mock(ResultSet.class, invocation -> {
            final String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return currentRow.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[currentRow.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                final Object value = rows[currentRow.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        });
    }
}
