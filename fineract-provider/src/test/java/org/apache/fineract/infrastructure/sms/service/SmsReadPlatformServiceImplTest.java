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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.infrastructure.sms.data.SmsData;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageStatusType;
import org.apache.fineract.infrastructure.sms.exception.SmsNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class SmsReadPlatformServiceImplTest {

    private static final String EXPECTED_ALL_SQL = """
            select smo.id, smo.group_id, smo.client_id, smo.staff_id, smo.status_enum, smo.mobile_no, smo.message, \
            smc.provider_id, smc.campaign_name
            from sms_messages_outbound smo
            inner join sms_campaign smc
            on smc.id = smo.campaign_id
            """;

    private static final String EXPECTED_PENDING_EXTERNAL_IDS_SQL = """
            select smo.external_id
            from sms_messages_outbound smo
            where smo.status_enum = ?
            """;

    private static final String EXPECTED_PENDING_EXTERNAL_IDS_WITH_LIMIT_SQL = """
            select smo.external_id
            from sms_messages_outbound smo
            where smo.status_enum = ?
            limit ?
            """;

    private static final String EXPECTED_WAITING_FOR_DELIVERY_REPORT_IDS_SQL = """
            select smo.id
            from sms_messages_outbound smo
            where smo.status_enum = ?
            """;

    private static final String EXPECTED_WAITING_FOR_DELIVERY_REPORT_IDS_WITH_LIMIT_SQL = """
            select smo.id
            from sms_messages_outbound smo
            where smo.status_enum = ?
            limit ?
            """;

    private static final String EXPECTED_WAITING_FOR_DELIVERY_REPORT_COUNT_SQL = """
            select count(smo.id)
            from sms_messages_outbound smo
            where smo.status_enum = ?
            """;

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final List<String> executedSql = new ArrayList<>();

    @Test
    void retrieveAllMapsMessagesOnPostgreSQL() throws SQLException {
        assertAllMessages(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllMapsMessagesOnMySQL() throws SQLException {
        assertAllMessages(MySQLTemplates.builder().build());
    }

    private void assertAllMessages(final SQLTemplates templates) throws SQLException {
        final SmsReadPlatformServiceImpl service = service(templates,
                messageRow(1L, 10L, 20L, 30L, SmsMessageStatusType.SENT, "5551234", "Payment due", 7L, "Reminder"),
                messageRow(2L, null, 21L, null, SmsMessageStatusType.PENDING, "5555678", "Welcome", null, "Onboarding"));

        final List<SmsData> messages = service.retrieveAll();

        assertEquals(2, messages.size());

        final SmsData first = messages.get(0);
        assertEquals(1L, first.getId());
        assertEquals(10L, first.getGroupId());
        assertEquals(20L, first.getClientId());
        assertEquals(30L, first.getStaffId());
        assertEquals(SmsMessageStatusType.SENT.getValue().longValue(), first.getStatus().getId());
        assertEquals(SmsMessageStatusType.SENT.getCode(), first.getStatus().getCode());
        assertEquals("5551234", first.getMobileNo());
        assertEquals("Payment due", first.getMessage());
        assertEquals(7L, first.getProviderId());
        assertEquals("Reminder", first.getCampaignName());

        final SmsData second = messages.get(1);
        assertEquals(2L, second.getId());
        assertNull(second.getGroupId());
        assertEquals(21L, second.getClientId());
        assertNull(second.getStaffId());
        assertEquals(SmsMessageStatusType.PENDING.getCode(), second.getStatus().getCode());
        assertNull(second.getProviderId());
        assertEquals("Onboarding", second.getCampaignName());

        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_ALL_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveAllReturnsEmptyListWhenThereAreNoMessages() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        final List<SmsData> messages = service.retrieveAll();

        assertTrue(messages.isEmpty());
        assertEquals(1, executedSql.size());
    }

    @Test
    void retrieveAllPendingMapsExternalIdsWithLimitOnPostgreSQL() throws SQLException {
        assertPendingExternalIdsWithLimit(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllPendingMapsExternalIdsWithLimitOnMySQL() throws SQLException {
        assertPendingExternalIdsWithLimit(MySQLTemplates.builder().build());
    }

    private void assertPendingExternalIdsWithLimit(final SQLTemplates templates) throws SQLException {
        final SmsReadPlatformServiceImpl service = service(templates, new Object[] { "101" }, new Object[] { null },
                new Object[] { "202" });

        final List<Long> externalIds = service.retrieveAllPending(5);

        assertEquals(3, externalIds.size());
        assertEquals(101L, externalIds.get(0));
        assertNull(externalIds.get(1));
        assertEquals(202L, externalIds.get(2));
        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_PENDING_EXTERNAL_IDS_WITH_LIMIT_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveAllPendingOmitsLimitWhenLimitIsNotPositive() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), new Object[] { "303" });

        final List<Long> externalIds = service.retrieveAllPending(0);

        assertEquals(List.of(303L), externalIds);
        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_PENDING_EXTERNAL_IDS_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveAllPendingOmitsLimitWhenLimitIsNull() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        final List<Long> externalIds = service.retrieveAllPending(null);

        assertTrue(externalIds.isEmpty());
        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_PENDING_EXTERNAL_IDS_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveOneReturnsMatchingMessage() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(),
                messageRow(42L, 10L, 20L, 30L, SmsMessageStatusType.SENT, "5551234", "Payment due", 7L, "Reminder"));

        final SmsData result = service.retrieveOne(42L);

        assertEquals(42L, result.getId());
        assertEquals(10L, result.getGroupId());
        assertEquals(20L, result.getClientId());
        assertEquals(30L, result.getStaffId());
        assertEquals(SmsMessageStatusType.SENT.getValue().longValue(), result.getStatus().getId());
        assertEquals("5551234", result.getMobileNo());
        assertEquals("Payment due", result.getMessage());
        assertEquals(7L, result.getProviderId());
        assertEquals("Reminder", result.getCampaignName());
    }

    @Test
    void retrieveOneThrowsWhenNotFound() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertThrows(SmsNotFoundException.class, () -> service.retrieveOne(999L));
    }

    @Test
    void retrieveAllSentFiltersStatusesAndAppliesPositiveLimit() throws SQLException {
        assertSentMessages(PostgreSQLTemplates.builder().build(), 2);
    }

    @Test
    void retrieveAllSentAllowsUnlimitedResultsOnMySQL() throws SQLException {
        assertSentMessages(MySQLTemplates.builder().build(), 0);
    }

    @Test
    void retrieveAllSentOmitsLimitWhenNull() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertTrue(service.retrieveAllSent(null).isEmpty());
        assertEquals(1, executedSql.size());
        assertTrue(!normalize(executedSql.get(0)).toLowerCase(java.util.Locale.ROOT).contains("limit "));
    }

    @Test
    void retrieveAllPendingByCampaignOmitsLimitWhenNull() {
        final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        final DatabaseSpecificSQLGenerator sqlGenerator = mock(DatabaseSpecificSQLGenerator.class);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        final SmsReadPlatformServiceImpl service = new SmsReadPlatformServiceImpl(jdbcTemplate, sqlGenerator, mock(PaginationHelper.class),
                mock(ColumnValidator.class), mock(SqlValidator.class),
                new SQLQueryFactory(new Configuration(PostgreSQLTemplates.builder().build()), () -> connection));
        service.init();

        assertTrue(service.retrieveAllPending(5L, null).isEmpty());

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(!sqlCaptor.getValue().toLowerCase(java.util.Locale.ROOT).contains("limit "));
        verify(sqlGenerator, never()).limit(anyInt());
    }

    private void assertSentMessages(final SQLTemplates templates, final int limit) throws SQLException {
        final SmsReadPlatformServiceImpl service = service(templates,
                messageRow(1L, null, 20L, null, SmsMessageStatusType.SENT, "5551234", "Reminder", 7L, "Campaign"));

        final List<SmsData> messages = service.retrieveAllSent(limit);

        assertEquals(1, messages.size());
        assertEquals(SmsMessageStatusType.SENT.getCode(), messages.get(0).getStatus().getCode());
        assertEquals("Reminder", messages.get(0).getMessage());
        assertEquals(1, executedSql.size());
        final String sql = normalize(executedSql.get(0)).toLowerCase(java.util.Locale.ROOT);
        assertTrue(sql.contains("join sms_campaign"));
        assertTrue(sql.contains("smo.status_enum in ("));
        assertEquals(limit > 0, sql.contains("limit "));
        Mockito.verify(statement).setInt(1, SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue());
        Mockito.verify(statement).setInt(2, SmsMessageStatusType.SENT.getValue());
    }

    @Test
    void retrieveAllWaitingForDeliveryReportCountsAllMatchingRowsWhenPageIsFullOnPostgreSQL() throws SQLException {
        assertWaitingForDeliveryReportFullPage(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllWaitingForDeliveryReportCountsAllMatchingRowsWhenPageIsFullOnMySQL() throws SQLException {
        assertWaitingForDeliveryReportFullPage(MySQLTemplates.builder().build());
    }

    private void assertWaitingForDeliveryReportFullPage(final SQLTemplates templates) throws SQLException {
        final SmsReadPlatformServiceImpl service = service(templates);
        when(statement.executeQuery()).thenReturn(resultSet(new Object[] { 11L }, new Object[] { 12L }), resultSet(new Object[] { 5L }));

        final Page<Long> page = service.retrieveAllWaitingForDeliveryReport(2);

        assertEquals(List.of(11L, 12L), page.getPageItems());
        assertEquals(5, page.getTotalFilteredRecords());
        assertEquals(2, executedSql.size());
        assertEquals(normalize(EXPECTED_WAITING_FOR_DELIVERY_REPORT_IDS_WITH_LIMIT_SQL), normalize(executedSql.get(0)));
        assertEquals(normalize(EXPECTED_WAITING_FOR_DELIVERY_REPORT_COUNT_SQL), normalize(executedSql.get(1)));
        // Both the page query and the count query filter on the same status.
        verify(statement, times(2)).setInt(1, SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue());
        verify(statement).setLong(2, 2L);
    }

    @Test
    void retrieveAllWaitingForDeliveryReportSkipsCountWhenPageIsNotFull() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), new Object[] { 11L },
                new Object[] { 12L });

        final Page<Long> page = service.retrieveAllWaitingForDeliveryReport(5);

        assertEquals(List.of(11L, 12L), page.getPageItems());
        assertEquals(2, page.getTotalFilteredRecords());
        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_WAITING_FOR_DELIVERY_REPORT_IDS_WITH_LIMIT_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveAllWaitingForDeliveryReportOmitsLimitWhenLimitIsNotPositive() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), new Object[] { 11L });

        final Page<Long> page = service.retrieveAllWaitingForDeliveryReport(0);

        assertEquals(List.of(11L), page.getPageItems());
        assertEquals(1, page.getTotalFilteredRecords());
        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_WAITING_FOR_DELIVERY_REPORT_IDS_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveAllWaitingForDeliveryReportOmitsLimitWhenLimitIsNull() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        final Page<Long> page = service.retrieveAllWaitingForDeliveryReport(null);

        assertTrue(page.getPageItems().isEmpty());
        assertEquals(0, page.getTotalFilteredRecords());
        assertEquals(1, executedSql.size());
        assertEquals(normalize(EXPECTED_WAITING_FOR_DELIVERY_REPORT_IDS_SQL), normalize(executedSql.get(0)));
    }

    @Test
    void retrieveAllDeliveredFiltersStatusAndHonorsLimitOnBothDialects() throws SQLException {
        for (final SQLTemplates templates : List.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build())) {
            final SmsReadPlatformServiceImpl service = service(templates,
                    messageRow(1L, null, 20L, null, SmsMessageStatusType.DELIVERED, "5551234", "Delivered", 7L, "Campaign"));
            final List<SmsData> messages = service.retrieveAllDelivered(2);
            assertEquals(SmsMessageStatusType.DELIVERED.getCode(), messages.get(0).getStatus().getCode());
            assertTrue(normalize(executedSql.get(executedSql.size() - 1)).toLowerCase(java.util.Locale.ROOT).contains("limit "));
            Mockito.verify(statement).setInt(1, SmsMessageStatusType.DELIVERED.getValue());
            Mockito.reset(statement);
        }
    }

    @Test
    void retrieveAllDeliveredOmitsLimitWhenNull() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());
        assertTrue(service.retrieveAllDelivered(null).isEmpty());
        assertTrue(!normalize(executedSql.get(0)).toLowerCase(java.util.Locale.ROOT).contains("limit "));
    }

    @Test
    void retrieveAllFailedFiltersStatusAndHonorsLimitOnBothDialects() throws SQLException {
        for (final SQLTemplates templates : List.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build())) {
            final SmsReadPlatformServiceImpl service = service(templates,
                    messageRow(1L, null, 20L, null, SmsMessageStatusType.FAILED, "5551234", "Failed", 7L, "Campaign"));
            final List<SmsData> messages = service.retrieveAllFailed(2);
            assertEquals(SmsMessageStatusType.FAILED.getCode(), messages.get(0).getStatus().getCode());
            assertTrue(normalize(executedSql.get(executedSql.size() - 1)).toLowerCase(java.util.Locale.ROOT).contains("limit "));
            Mockito.verify(statement).setInt(1, SmsMessageStatusType.FAILED.getValue());
            Mockito.reset(statement);
        }
    }

    @Test
    void retrieveAllFailedOmitsLimitWhenNull() throws SQLException {
        final SmsReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());
        assertTrue(service.retrieveAllFailed(null).isEmpty());
        assertTrue(!normalize(executedSql.get(0)).toLowerCase(java.util.Locale.ROOT).contains("limit "));
    }

    private static Object[] messageRow(final Long id, final Long groupId, final Long clientId, final Long staffId,
            final SmsMessageStatusType status, final String mobileNo, final String message, final Long providerId,
            final String campaignName) {
        return new Object[] { id, groupId, clientId, staffId, status.getValue(), mobileNo, message, providerId, campaignName };
    }

    private static String normalize(final String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }

    private SmsReadPlatformServiceImpl service(final SQLTemplates templates, final Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));
        final SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        return new SmsReadPlatformServiceImpl(mock(JdbcTemplate.class), mock(DatabaseSpecificSQLGenerator.class),
                mock(PaginationHelper.class), mock(ColumnValidator.class), mock(SqlValidator.class), factory);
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
