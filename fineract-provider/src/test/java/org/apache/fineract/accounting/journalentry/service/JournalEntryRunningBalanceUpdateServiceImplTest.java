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
import static org.mockito.Mockito.times;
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
import java.time.LocalDate;
import org.apache.fineract.accounting.journalentry.api.JournalEntryJsonInputParams;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JournalEntryRunningBalanceUpdateServiceImplTest {

    private static final Long OFFICE_ID = 7L;

    private static final String EXPECTED_OFFICE_DATE_SQL = """
            select min(je.entry_date)
            from acc_gl_journal_entry je
            where je.is_running_balance_calculated = ? and je.office_id = ?
            limit ?""";

    private static final String EXPECTED_SQL = """
            select min(je.entry_date)
            from acc_gl_journal_entry je
            where je.is_running_balance_calculated = ?
            limit ?""";

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final DatabaseSpecificSQLGenerator sqlGenerator = mock(DatabaseSpecificSQLGenerator.class);
    private final FromJsonHelper fromJsonHelper = mock(FromJsonHelper.class);
    private final JsonCommand command = mock(JsonCommand.class);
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
    void officeUpdateStartsFromTheEarliestUncalculatedEntryOnPostgreSQL() throws SQLException {
        assertOfficeUpdateStartsFromEarliestUncalculatedEntry(PostgreSQLTemplates.builder().build());
    }

    @Test
    void officeUpdateStartsFromTheEarliestUncalculatedEntryOnMySQL() throws SQLException {
        assertOfficeUpdateStartsFromEarliestUncalculatedEntry(MySQLTemplates.builder().build());
    }

    @Test
    void officeUpdatePassesNullWhenAllEntriesAreCalculated() throws SQLException {
        final JournalEntryRunningBalanceUpdateService service = service(PostgreSQLTemplates.builder().build(), null);

        service.updateOfficeRunningBalance(command);

        verify(jdbcTemplate).queryForList(anyString(), eq(OFFICE_ID), isNull(), eq(OFFICE_ID), isNull());
    }

    private void assertOfficeUpdateStartsFromEarliestUncalculatedEntry(final SQLTemplates templates) throws SQLException {
        final LocalDate earliestEntryDate = LocalDate.of(2026, 3, 14);
        final JournalEntryRunningBalanceUpdateService service = service(templates, Date.valueOf(earliestEntryDate));

        service.updateOfficeRunningBalance(command);

        assertEquals(EXPECTED_OFFICE_DATE_SQL, executedSql);
        verify(statement).setBoolean(1, false);
        verify(statement).setLong(2, OFFICE_ID);
        verify(jdbcTemplate).queryForList(anyString(), eq(OFFICE_ID), eq(earliestEntryDate), eq(OFFICE_ID), eq(earliestEntryDate));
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

        when(fromJsonHelper.extractLongNamed(eq(JournalEntryJsonInputParams.OFFICE_ID.getValue()), any())).thenReturn(OFFICE_ID);

        return new JournalEntryRunningBalanceUpdateServiceImpl(jdbcTemplate, new SQLQueryFactory(new Configuration(templates), () -> connection),
                mock(OfficeRepositoryWrapper.class), mock(JournalEntryDataValidator.class), fromJsonHelper, sqlGenerator,
                mock(PlatformSecurityContext.class));
    }
}
