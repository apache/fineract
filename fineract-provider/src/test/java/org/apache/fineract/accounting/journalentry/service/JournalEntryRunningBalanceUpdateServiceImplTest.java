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
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JournalEntryRunningBalanceUpdateServiceImplTest {

    private static final String EXPECTED_SQL = """
            select min(je.entry_date)
            from acc_gl_journal_entry je
            where je.is_running_balance_calculated = ?
            limit ?""";

    private static final String EXPECTED_ORGANIZATION_RUNNING_BALANCE_SQL = """
            select je.organization_running_balance, je.account_id
            from acc_gl_journal_entry je
            inner join (select max(daily_entry.id) as id
            from acc_gl_journal_entry daily_entry
            where daily_entry.entry_date < ?
            group by daily_entry.account_id, daily_entry.entry_date) as je2
            on je2.id = je.id
            inner join (select max(dated_entry.entry_date) as latest_date
            from acc_gl_journal_entry dated_entry
            where dated_entry.entry_date < ?
            group by dated_entry.account_id) as je3
            on je.entry_date = je3.latest_date
            group by je.id
            order by je.entry_date desc
            limit ?""";

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final DatabaseSpecificSQLGenerator sqlGenerator = mock(DatabaseSpecificSQLGenerator.class);
    private final List<String> executedSql = new ArrayList<>();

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

        assertEquals(List.of(EXPECTED_SQL), executedSql);
        verify(jdbcTemplate).queryForList(anyString(), (Object) isNull(), (Object) isNull());
        verify(jdbcTemplate).query(anyString(), any(RowMapper.class), (Object) isNull());
    }

    private void assertUpdatesFrom(SQLTemplates templates) throws SQLException {
        LocalDate entryDate = LocalDate.of(2026, 3, 14);
        JournalEntryRunningBalanceUpdateService service = service(templates, Date.valueOf(entryDate));

        service.updateRunningBalance();

        assertEquals(List.of(EXPECTED_SQL, EXPECTED_ORGANIZATION_RUNNING_BALANCE_SQL), executedSql);
        verify(statement).setBoolean(1, false);
        verify(statement, times(2)).setDate(anyInt(), eq(Date.valueOf(entryDate)));
        verify(statement).setLong(anyInt(), eq(10000L));
        verify(jdbcTemplate).queryForList(anyString(), eq(entryDate), eq(entryDate));
        verify(jdbcTemplate).query(anyString(), any(RowMapper.class), eq(entryDate));
    }

    private JournalEntryRunningBalanceUpdateService service(SQLTemplates templates, Date minEntryDate) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getDate(1)).thenReturn(minEntryDate);
        when(sqlGenerator.limit(anyInt(), anyInt())).thenReturn("");

        return new JournalEntryRunningBalanceUpdateServiceImpl(jdbcTemplate, new SQLQueryFactory(new Configuration(templates), () -> connection),
                mock(OfficeRepositoryWrapper.class), mock(JournalEntryDataValidator.class), mock(FromJsonHelper.class), sqlGenerator,
                mock(PlatformSecurityContext.class));
    }
}
