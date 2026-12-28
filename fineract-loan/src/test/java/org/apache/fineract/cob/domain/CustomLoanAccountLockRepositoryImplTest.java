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
package org.apache.fineract.cob.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.QueryException;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomLoanAccountLockRepositoryImplTest {

    private static final String CHUNK_PROCESSING = "LOAN_COB_CHUNK_PROCESSING";
    private static final String INLINE_PROCESSING = "LOAN_INLINE_COB_PROCESSING";

    private static final String LOCK_FILTER = "lock_placed_on_cob_business_date is not null and %1$s.error is not null"
            + " and %1$s.lock_owner in (?, ?)";
    private static final String EXPECTED_SQL_TEMPLATE = "update m_loan set last_closed_business_date = (select %s"
            + " from m_loan_account_locks lck where lck.loan_id = m_loan.id and lck." + LOCK_FILTER.formatted("lck") + ")"
            + " where m_loan.last_closed_business_date is null and exists (select lck2.loan_id"
            + " from m_loan_account_locks lck2 where lck2.loan_id = m_loan.id and lck2." + LOCK_FILTER.formatted("lck2") + ")";
    private static final String EXPECTED_POSTGRESQL_SQL = EXPECTED_SQL_TEMPLATE
            .formatted("lck.lock_placed_on_cob_business_date + interval '-1 days'");
    private static final String EXPECTED_MYSQL_SQL = EXPECTED_SQL_TEMPLATE
            .formatted("date_add(lck.lock_placed_on_cob_business_date, interval -1 day)");

    @Mock
    private Connection connection;

    @Mock
    private PreparedStatement statement;

    private final List<String> executedSql = new ArrayList<>();

    @Test
    void updateLoanFromAccountLocksGeneratesExpectedSqlOnPostgreSQL() throws SQLException {
        repository(PostgreSQLTemplates.builder().build()).updateLoanFromAccountLocks();

        assertUpdate(EXPECTED_POSTGRESQL_SQL);
    }

    @Test
    void updateLoanFromAccountLocksGeneratesExpectedSqlOnMySQL() throws SQLException {
        repository(MySQLTemplates.builder().build()).updateLoanFromAccountLocks();

        assertUpdate(EXPECTED_MYSQL_SQL);
    }

    @Test
    void updateLoanFromAccountLocksBindsLockOwnersOfBothSubqueries() throws SQLException {
        repository(PostgreSQLTemplates.builder().build()).updateLoanFromAccountLocks();

        // The set clause subquery binds first, then the exists subquery in the where clause.
        verify(statement).setString(1, CHUNK_PROCESSING);
        verify(statement).setString(2, INLINE_PROCESSING);
        verify(statement).setString(3, CHUNK_PROCESSING);
        verify(statement).setString(4, INLINE_PROCESSING);
        verify(statement, times(4)).setString(anyInt(), anyString());
    }

    @Test
    void updateLoanFromAccountLocksExecutesSingleUpdate() throws SQLException {
        repository(PostgreSQLTemplates.builder().build()).updateLoanFromAccountLocks();

        assertEquals(1, executedSql.size());
        verify(statement).executeUpdate();
        verify(statement, never()).executeQuery();
        verify(statement).close();
    }

    @Test
    void updateLoanFromAccountLocksPropagatesDatabaseFailure() throws SQLException {
        final CustomLoanAccountLockRepositoryImpl repository = repository(PostgreSQLTemplates.builder().build());
        when(statement.executeUpdate()).thenThrow(new SQLException("database unavailable"));

        assertThrows(QueryException.class, repository::updateLoanFromAccountLocks);
        verify(statement).close();
    }

    private void assertUpdate(final String expectedSql) throws SQLException {
        assertEquals(1, executedSql.size());
        assertEquals(expectedSql, normalize(executedSql.get(0)));
        verify(statement).executeUpdate();
    }

    private static String normalize(final String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }

    private CustomLoanAccountLockRepositoryImpl repository(final SQLTemplates templates) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        final SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        return new CustomLoanAccountLockRepositoryImpl(factory);
    }
}
