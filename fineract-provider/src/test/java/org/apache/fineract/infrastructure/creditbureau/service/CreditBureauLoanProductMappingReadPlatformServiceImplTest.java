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
package org.apache.fineract.infrastructure.creditbureau.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauLoanProductMappingData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Runs the QueryDSL query of {@link CreditBureauLoanProductMappingReadPlatformServiceImpl} through a real
 * {@link SQLQueryFactory} on top of a mocked JDBC connection, so that the generated SQL and result mapping are
 * verified.
 */
class CreditBureauLoanProductMappingReadPlatformServiceImplTest {

    private static final String EXPECTED_SQL = """
            select cblp.id, cblp.organisation_creditbureau_id, orgcb.alias, cb.product, cb.name, cb.country, \
            cblp.loan_product_id, lp.name, cblp.is_creditcheck_mandatory, cblp.skip_creditcheck_in_failure, \
            cblp.stale_period, cblp.is_active
            from m_creditbureau_loanproduct_mapping cblp
            inner join m_organisation_creditbureau orgcb
            on cblp.organisation_creditbureau_id = orgcb.id
            inner join m_product_loan lp
            on cblp.loan_product_id = lp.id
            inner join m_creditbureau cb
            on orgcb.creditbureau_id = cb.id
            order by cblp.id asc""";

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final List<String> executedSql = new ArrayList<>();

    @Test
    void readCreditBureauLoanProductMappingGeneratesExpectedSqlOnPostgreSQL() throws SQLException {
        CreditBureauLoanProductMappingReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(),
                new Object[] { 1L, 2L, "THU-Alias", "Consumer", "Thunes", "Kenya", 10L, "Short Term Loan", true, false, 30, true });

        Collection<CreditBureauLoanProductMappingData> result = service.readCreditBureauLoanProductMapping();

        verify(context).authenticatedUser();
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL, executedSql.get(0));
        assertEquals(1, result.size());
        CreditBureauLoanProductMappingData mapping = result.iterator().next();
        assertEquals(1L, mapping.getCreditbureauLoanProductMappingId());
        assertEquals(2L, mapping.getOrganisationCreditBureauId());
        assertEquals("THU-Alias", mapping.getAlias());
        assertEquals("Consumer - Thunes - Kenya", mapping.getCreditbureauSummary());
        assertEquals("Short Term Loan", mapping.getLoanProductName());
        assertEquals(10L, mapping.getLoanProductId());
        assertTrue(mapping.isCreditCheckMandatory());
        assertFalse(mapping.isSkipCrediCheckInFailure());
        assertEquals(30L, mapping.getStalePeriod());
        assertTrue(mapping.isActive());
    }

    @Test
    void readCreditBureauLoanProductMappingGeneratesExpectedSqlOnMySQL() throws SQLException {
        CreditBureauLoanProductMappingReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(),
                new Object[] { 3L, 4L, "EQF-Alias", "Commercial", "Equifax", "USA", 20L, "Business Loan", false, true, 15, true });

        Collection<CreditBureauLoanProductMappingData> result = service.readCreditBureauLoanProductMapping();

        verify(context).authenticatedUser();
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL, executedSql.get(0));
        assertEquals(1, result.size());
        CreditBureauLoanProductMappingData mapping = result.iterator().next();
        assertEquals(3L, mapping.getCreditbureauLoanProductMappingId());
        assertEquals("Commercial - Equifax - USA", mapping.getCreditbureauSummary());
        assertFalse(mapping.isCreditCheckMandatory());
        assertTrue(mapping.isSkipCrediCheckInFailure());
        assertEquals(15L, mapping.getStalePeriod());
    }

    @Test
    void readCreditBureauLoanProductMappingMapsMultipleRowsAndNullableFields() throws SQLException {
        CreditBureauLoanProductMappingReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(),
                new Object[] { 1L, 2L, "Alias1", "Prod1", "Bureau1", "Country1", 10L, "Loan1", null, null, null, null },
                new Object[] { 2L, 3L, "Alias2", "Prod2", "Bureau2", "Country2", 11L, "Loan2", true, true, 45, false });

        List<CreditBureauLoanProductMappingData> result = List.copyOf(service.readCreditBureauLoanProductMapping());

        assertEquals(2, result.size());
        CreditBureauLoanProductMappingData first = result.get(0);
        assertEquals(1L, first.getCreditbureauLoanProductMappingId());
        assertFalse(first.isCreditCheckMandatory());
        assertFalse(first.isSkipCrediCheckInFailure());
        assertEquals(0L, first.getStalePeriod());
        assertFalse(first.isActive());

        CreditBureauLoanProductMappingData second = result.get(1);
        assertEquals(2L, second.getCreditbureauLoanProductMappingId());
        assertTrue(second.isCreditCheckMandatory());
        assertTrue(second.isSkipCrediCheckInFailure());
        assertEquals(45L, second.getStalePeriod());
        assertFalse(second.isActive());
    }

    @Test
    void readCreditBureauLoanProductMappingReturnsEmptyCollectionWhenNoRows() throws SQLException {
        CreditBureauLoanProductMappingReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        Collection<CreditBureauLoanProductMappingData> result = service.readCreditBureauLoanProductMapping();

        assertNotNull(result);
        assertTrue(result.isEmpty());
        assertEquals(EXPECTED_SQL, executedSql.get(0));
    }

    private CreditBureauLoanProductMappingReadPlatformServiceImpl service(SQLTemplates templates, Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));

        return new CreditBureauLoanProductMappingReadPlatformServiceImpl(context, jdbcTemplate,
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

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
