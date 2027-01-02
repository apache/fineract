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
package org.apache.fineract.accounting.glaccount.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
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
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.accounting.glaccount.data.GLAccountData;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.accounting.journalentry.data.JournalEntryAssociationParametersData;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class GLAccountReadPlatformServiceImplTest {

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final List<String> executedSql = new ArrayList<>();

    @Test
    void retrieveGLAccountByIdKeepsIsRunningBalanceCalculatedInLeftJoinOnPostgreSQL() throws SQLException {
        assertRunningBalanceLeftJoin(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveGLAccountByIdKeepsIsRunningBalanceCalculatedInLeftJoinOnMySQL() throws SQLException {
        assertRunningBalanceLeftJoin(MySQLTemplates.builder().build());
    }

    @Test
    void retrieveGLAccountByIdThrowsWhenAccountNotFound() throws SQLException {
        final GLAccountReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());
        final JournalEntryAssociationParametersData params = new JournalEntryAssociationParametersData(false, true);

        assertThrows(GLAccountNotFoundException.class, () -> service.retrieveGLAccountById(99L, params));
    }

    private void assertRunningBalanceLeftJoin(final SQLTemplates templates) throws SQLException {
        final Object[] row = new Object[] { 10L, "Cash", null, "1000", false, true, 1, 1, "Cash account", "Cash", null, null, null };
        final GLAccountReadPlatformServiceImpl service = service(templates, row);
        final JournalEntryAssociationParametersData params = new JournalEntryAssociationParametersData(false, true);

        final GLAccountData result = service.retrieveGLAccountById(10L, params);

        assertEquals(10L, result.getId());
        assertEquals("Cash", result.getName());
        assertEquals(0L, result.getOrganizationRunningBalance());
        assertEquals(1, executedSql.size());

        final String sql = executedSql.get(0).replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        final int whereIndex = sql.indexOf(" where ");
        final int balanceFlagIndex = sql.indexOf("is_running_balance_calculated");
        assertTrue(whereIndex > 0, "Expected WHERE clause in SQL: " + sql);
        assertTrue(balanceFlagIndex > 0 && balanceFlagIndex < whereIndex,
                "Expected is_running_balance_calculated in LEFT JOIN ON clause before WHERE, got: " + sql);
    }

    private GLAccountReadPlatformServiceImpl service(final SQLTemplates templates, final Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));
        final SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        return new GLAccountReadPlatformServiceImpl(factory);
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
