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
package org.apache.fineract.accounting.journalentry.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JournalEntryRunningBalanceUpdateServiceImplTest {

    private static final String EXPECTED_SQL = """
            select min(je.entry_date)
            from acc_gl_journal_entry je
            where je.is_running_balance_calculated = ?
            limit ?""";

    private static final String EXPECTED_OFFICE_UPDATE_SQL = """
            update acc_gl_journal_entry
            set office_running_balance = ?, last_modified_by = ?, last_modified_on_utc = ?
            where acc_gl_journal_entry.id = ?""";

    private static final Long OFFICE_ID = 3L;
    private static final LocalDate OFFICE_ENTRY_DATE = LocalDate.of(2026, 4, 1);

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final DatabaseSpecificSQLGenerator sqlGenerator = mock(DatabaseSpecificSQLGenerator.class);
    private final FromJsonHelper fromApiJsonHelper = mock(FromJsonHelper.class);
    private final PlatformSecurityContext platformSecurityContext = mock(PlatformSecurityContext.class);
    private String executedSql;

    @Test
    void updatesFromTheEarliestUncalculatedEntryDateOnPostgreSQL() throws SQLException {
        assertUpdatesFrom(PostgreSQLTemplates.builder().build());
    }

    @Test
    void updatesFromTheEarliestUncalculatedEntryDateOnMySQL() throws SQLException {
        assertUpdatesFrom(MySQLTemplates.builder().build());
    }

    @Test
    void passesNullWhenAllEntriesAreCalculated() throws SQLException {
        JournalEntryRunningBalanceUpdateService service = service(PostgreSQLTemplates.builder().build(), null);

        service.updateRunningBalance();

        verify(jdbcTemplate, times(2)).queryForList(anyString(), (Object) isNull(), (Object) isNull());
        verify(jdbcTemplate).query(anyString(), any(RowMapper.class), (Object) isNull());
    }

    @Test
    void updatesOfficeRunningBalancesInOneBatch() throws SQLException {
        JournalEntryRunningBalanceUpdateService service = service(PostgreSQLTemplates.builder().build(), null);
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(7L);
        when(platformSecurityContext.authenticatedUser()).thenReturn(user);
        when(statement.executeBatch()).thenReturn(new int[] { 1, 1 });
        stubOfficeEntries(List.of(debit(11L, "100"), debit(12L, "30")));

        service.updateOfficeRunningBalance(officeCommand());

        assertEquals(EXPECTED_OFFICE_UPDATE_SQL, executedSql);
        verify(statement).setBigDecimal(1, new BigDecimal("100"));
        verify(statement).setBigDecimal(1, new BigDecimal("130"));
        verify(statement, times(2)).setLong(2, 7L);
        verify(statement, times(2)).setTimestamp(eq(3), any(Timestamp.class));
        verify(statement).setLong(4, 11L);
        verify(statement).setLong(4, 12L);
        verify(statement, times(2)).addBatch();
        verify(statement).executeBatch();
    }

    @Test
    void skipsTheOfficeUpdateWhenThereAreNoEntries() throws SQLException {
        JournalEntryRunningBalanceUpdateService service = service(PostgreSQLTemplates.builder().build(), null);
        stubOfficeEntries(List.of());

        service.updateOfficeRunningBalance(officeCommand());

        verify(connection, never()).prepareStatement(anyString());
    }

    private void stubOfficeEntries(List<JournalEntryData> entries) {
        when(fromApiJsonHelper.extractLongNamed(eq("officeId"), any())).thenReturn(OFFICE_ID);
        when(jdbcTemplate.queryForObject(anyString(), eq(LocalDate.class), eq(OFFICE_ID))).thenReturn(OFFICE_ENTRY_DATE);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(OFFICE_ID), eq(OFFICE_ENTRY_DATE))).thenReturn(entries);
    }

    private static JsonCommand officeCommand() {
        return mock(JsonCommand.class);
    }

    private static JournalEntryData debit(Long id, String amount) {
        JournalEntryData entry = new JournalEntryData();
        entry.setId(id);
        entry.setGlAccountId(1L);
        entry.setGlAccountType(new EnumOptionData(1L, "accountType.asset", "ASSET"));
        entry.setEntryType(new EnumOptionData(2L, "journalEntryType.debit", "DEBIT"));
        entry.setAmount(new BigDecimal(amount));
        return entry;
    }

    private void assertUpdatesFrom(SQLTemplates templates) throws SQLException {
        LocalDate entryDate = LocalDate.of(2026, 3, 14);
        JournalEntryRunningBalanceUpdateService service = service(templates, Date.valueOf(entryDate));

        service.updateRunningBalance();

        assertEquals(EXPECTED_SQL, executedSql);
        verify(statement).setBoolean(1, false);
        verify(jdbcTemplate, times(2)).queryForList(anyString(), eq(entryDate), eq(entryDate));
        verify(jdbcTemplate).query(anyString(), any(RowMapper.class), eq(entryDate));
    }

    private JournalEntryRunningBalanceUpdateService service(SQLTemplates templates, Date minEntryDate) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql = invocation.getArgument(0);
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getDate(1)).thenReturn(minEntryDate);
        when(sqlGenerator.limit(anyInt(), anyInt())).thenReturn("");

        return new JournalEntryRunningBalanceUpdateServiceImpl(jdbcTemplate, new SQLQueryFactory(new Configuration(templates), () -> connection),
                mock(OfficeRepositoryWrapper.class), mock(JournalEntryDataValidator.class), fromApiJsonHelper, sqlGenerator,
                platformSecurityContext);
    }
}
