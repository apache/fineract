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
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.fineract.accounting.common.AccountingEnumerations;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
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

    private static final String EXPECTED_UPDATE_SQL = """
            update acc_gl_journal_entry
            set is_running_balance_calculated = ?, organization_running_balance = ?, office_running_balance = ?, last_modified_by = ?, last_modified_on_utc = ?
            where acc_gl_journal_entry.id = ?""";

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final DatabaseSpecificSQLGenerator sqlGenerator = mock(DatabaseSpecificSQLGenerator.class);
    private final PlatformSecurityContext platformSecurityContext = mock(PlatformSecurityContext.class);
    private final List<String> executedSqls = new ArrayList<>();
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
    void updatesOrganizationRunningBalanceBatchOnPostgreSQL() throws SQLException {
        assertUpdatesOrganizationRunningBalanceBatch(PostgreSQLTemplates.builder().build());
    }

    @Test
    void updatesOrganizationRunningBalanceBatchOnMySQL() throws SQLException {
        assertUpdatesOrganizationRunningBalanceBatch(MySQLTemplates.builder().build());
    }

    @Test
    void splitsOrganizationRunningBalanceUpdatesIntoBatchesOf1000() throws SQLException {
        LocalDate entryDate = LocalDate.of(2026, 3, 14);
        JournalEntryRunningBalanceUpdateService service = service(PostgreSQLTemplates.builder().build(), Date.valueOf(entryDate));
        List<JournalEntryData> entries = Collections.nCopies(1001, sampleEntry(10L, 1L, 5L, BigDecimal.TEN));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(entryDate))).thenReturn(entries);

        service.updateRunningBalance();

        verify(statement, times(1001)).addBatch();
        verify(statement, times(2)).executeBatch();
    }

    private void assertUpdatesOrganizationRunningBalanceBatch(SQLTemplates templates) throws SQLException {
        LocalDate entryDate = LocalDate.of(2026, 3, 14);
        JournalEntryRunningBalanceUpdateService service = service(templates, Date.valueOf(entryDate));
        JournalEntryData entry = sampleEntry(10L, 1L, 5L, new BigDecimal("100.00"));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(entryDate))).thenReturn(List.of(entry));

        service.updateRunningBalance();

        assertEquals(2, executedSqls.size());
        assertEquals(EXPECTED_UPDATE_SQL, executedSqls.get(1));
        verify(statement).setBoolean(1, true);
        verify(statement).setBigDecimal(2, new BigDecimal("100.00"));
        verify(statement).setBigDecimal(3, new BigDecimal("100.00"));
        verify(statement).setLong(4, 42L);
        verify(statement).setTimestamp(eq(5), any(Timestamp.class));
        verify(statement).setLong(6, 10L);
        verify(statement).addBatch();
        verify(statement).executeBatch();
    }

    private JournalEntryData sampleEntry(Long id, Long officeId, Long glAccountId, BigDecimal amount) {
        return new JournalEntryData(id, officeId, null, null, glAccountId, null,
                AccountingEnumerations.gLAccountType(GLAccountType.ASSET.getValue()), null,
                AccountingEnumerations.journalEntryType(JournalEntryType.DEBIT.getValue()), amount, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);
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
        executedSqls.clear();
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            executedSql = sql;
            executedSqls.add(sql);
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet);
        when(statement.executeBatch()).thenReturn(new int[] { 1 });
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getDate(1)).thenReturn(minEntryDate);
        when(sqlGenerator.limit(anyInt(), anyInt())).thenReturn("");

        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(42L);
        when(platformSecurityContext.authenticatedUser()).thenReturn(user);

        return new JournalEntryRunningBalanceUpdateServiceImpl(jdbcTemplate,
                new SQLQueryFactory(new Configuration(templates), () -> connection), mock(OfficeRepositoryWrapper.class),
                mock(JournalEntryDataValidator.class), mock(FromJsonHelper.class), sqlGenerator, platformSecurityContext);
    }
}
