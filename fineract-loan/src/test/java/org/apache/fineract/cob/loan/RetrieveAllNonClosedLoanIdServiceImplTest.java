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
package org.apache.fineract.cob.loan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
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
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.cob.data.COBPartition;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

/**
 * Runs the QueryDSL partition query of {@link RetrieveAllNonClosedIdServiceImpl} through a real {@link SQLQueryFactory}
 * on top of a mocked JDBC connection, so that the generated SQL, the bound parameters and the row mapping are verified.
 */
class RetrieveAllNonClosedLoanIdServiceImplTest {

    private static final String EXPECTED_SQL = """
            select min(t2.id), max(t2.id), t2.page, count(t2.id)
            from (select floor((row_number() over (order by t.id asc) - 1) / ?) as page, t.id as id
            from (select m_loan.id
            from m_loan m_loan
            where m_loan.loan_status_id in (?, ?, ?, ?, ?) and (m_loan.last_closed_business_date = ? or m_loan.last_closed_business_date is null)
            order by m_loan.id asc) as t) as t2
            group by t2.page
            order by t2.page asc""";

    private static final String EXPECTED_CATCH_UP_SQL = EXPECTED_SQL.replace(
            "(m_loan.last_closed_business_date = ? or m_loan.last_closed_business_date is null)", "m_loan.last_closed_business_date = ?");

    private static final LocalDate BUSINESS_DATE = LocalDate.parse("2023-06-28");

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final List<String> executedSql = new ArrayList<>();

    @Test
    void retrieveLoanCOBPartitionsGeneratesExpectedSqlOnPostgreSQL() throws SQLException {
        service(PostgreSQLTemplates.builder().build()).retrieveLoanCOBPartitions(1L, BUSINESS_DATE, false, 5);

        assertEquals(List.of(EXPECTED_SQL), executedSql);
        verifyParameters(5);
    }

    @Test
    void retrieveLoanCOBPartitionsGeneratesExpectedSqlOnMySQL() throws SQLException {
        service(MySQLTemplates.builder().build()).retrieveLoanCOBPartitions(1L, BUSINESS_DATE, false, 5);

        assertEquals(List.of(EXPECTED_SQL), executedSql);
        verifyParameters(5);
    }

    @Test
    void retrieveLoanCOBPartitionsOnCatchUpLeavesOutLoansNeverClosed() throws SQLException {
        service(PostgreSQLTemplates.builder().build()).retrieveLoanCOBPartitions(1L, BUSINESS_DATE, true, 5);

        assertEquals(List.of(EXPECTED_CATCH_UP_SQL), executedSql);
        verifyParameters(5);
    }

    @Test
    void retrieveLoanCOBPartitionsMapsEachRowToAPartition() throws SQLException {
        List<COBPartition> partitions = service(PostgreSQLTemplates.builder().build(), new Object[] { 1L, 5L, 0L, 5L },
                new Object[] { 6L, 8L, 1L, 3L }).retrieveLoanCOBPartitions(1L, BUSINESS_DATE, false, 5);

        assertEquals(List.of(new COBPartition(1L, 5L, 0L, 5L), new COBPartition(6L, 8L, 1L, 3L)), partitions);
    }

    private void verifyParameters(int partitionSize) throws SQLException {
        verify(statement).setInt(1, partitionSize);
        verify(statement).setInt(2, 100);
        verify(statement).setInt(3, 200);
        verify(statement).setInt(4, 300);
        verify(statement).setInt(5, 303);
        verify(statement).setInt(6, 304);
        verify(statement).setDate(7, Date.valueOf("2023-06-27"));
    }

    private RetrieveAllNonClosedIdServiceImpl service(SQLTemplates templates, Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));
        return new RetrieveAllNonClosedIdServiceImpl(mock(LoanRepository.class),
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    /**
     * A {@link ResultSet} that serves the given rows by column index, including {@link ResultSet#wasNull()}.
     */
    private static ResultSet resultSet(Object[]... rows) {
        AtomicInteger current = new AtomicInteger(-1);
        AtomicInteger lastColumn = new AtomicInteger();

        Answer<Object> answer = invocation -> {
            String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };
        return mock(ResultSet.class, answer);
    }
}
