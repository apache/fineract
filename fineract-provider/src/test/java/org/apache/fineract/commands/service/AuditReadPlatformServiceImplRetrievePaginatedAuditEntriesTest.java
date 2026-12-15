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
package org.apache.fineract.commands.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.sql.Timestamp;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.data.request.AuditRequest;
import org.apache.fineract.infrastructure.core.data.PaginationParameters;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Runs the QueryDSL queries of
 * {@link AuditReadPlatformServiceImpl#retrievePaginatedAuditEntries(AuditRequest, boolean, PaginationParameters)}
 * through a real {@link SQLQueryFactory} on top of a mocked JDBC connection, so that the generated SQL of the page and
 * count queries, the bound parameters and the result mapping are all verified.
 */
class AuditReadPlatformServiceImplRetrievePaginatedAuditEntriesTest {

    private static final String COUNT_SQL = "select count(*)\nfrom m_portfolio_command_source aud";
    private static final String SCOPE_JOIN = """

            join m_office o2
            on o2.id = (case when aud.result_ids_written = ? then aud.result_office_id else aud.office_id end) \
            and o2.hierarchy like ?""";

    private final List<String> executedSql = new ArrayList<>();
    private final List<Map<Integer, Object>> boundParameters = new ArrayList<>();
    private final AppUser currentUser = mock(AppUser.class, Answers.RETURNS_DEEP_STUBS);

    private TimeZone defaultTimeZone;

    @BeforeEach
    void setUp() {
        defaultTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        TimeZone.setDefault(defaultTimeZone);
    }

    @Test
    void defaultsToNewestFirstWithoutLimitOnPostgreSQL() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".",
                Collections.singletonList(auditRow(true)), 1L);

        Page<AuditData> page = service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged(null, null, null, null));

        assertEquals(2, executedSql.size());
        assertTrue(executedSql.get(0).startsWith("select aud.id, aud.action_name, aud.entity_name, "), executedSql.get(0));
        assertTrue(executedSql.get(0).contains("aud.command_as_json"));
        assertTrue(executedSql.get(0).endsWith("\norder by aud.id desc"), executedSql.get(0));
        assertEquals(COUNT_SQL, executedSql.get(1));
        assertEquals(Map.of(), boundParameters.get(1));
        assertEquals(1, page.getTotalFilteredRecords());
        assertEquals(1, page.getPageItems().size());
        assertEquals("{}", page.getPageItems().get(0).getCommandAsJson());
    }

    @Test
    void defaultsToNewestFirstWithoutLimitOnMySQL() throws SQLException {
        AuditReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(), ".", Collections.singletonList(auditRow(true)),
                1L);

        service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged(null, null, null, null));

        assertTrue(executedSql.get(0).endsWith("\norder by aud.id desc"), executedSql.get(0));
        assertEquals(COUNT_SQL, executedSql.get(1));
    }

    @Test
    void leavesOutTheCommandJsonUnlessAskedFor() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".",
                Collections.singletonList(auditRow(false)), 1L);

        Page<AuditData> page = service.retrievePaginatedAuditEntries(new AuditRequest(), false, paged(null, null, null, null));

        assertFalse(executedSql.get(0).contains("command_as_json"), executedSql.get(0));
        AuditData data = page.getPageItems().get(0);
        assertNull(data.getCommandAsJson());
        // the columns after the missing one are still read from the right place
        assertEquals("Head Office", data.getOfficeName());
        assertEquals("loan-ext-0", data.getSubmittedLoanExternalId());
    }

    @Test
    void appliesOrderSortLimitAndOffset() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", List.of(), 57L);

        Page<AuditData> page = service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged("maker", "desc", 10, 20));

        assertTrue(executedSql.get(0).endsWith("\norder by mk.username desc\nlimit ?\noffset ?"), executedSql.get(0));
        List<Object> values = List.copyOf(boundParameters.get(0).values());
        assertEquals(List.of(10L, 20L), values.subList(values.size() - 2, values.size()));
        // the count ignores ordering and paging
        assertEquals(COUNT_SQL, executedSql.get(1));
        assertEquals(57, page.getTotalFilteredRecords());
        assertTrue(page.getPageItems().isEmpty());
    }

    @Test
    void sortsAscendingWhenNoSortOrderIsGiven() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", List.of(), 0L);

        service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged("madeOnDate", null, null, null));

        assertTrue(executedSql.get(0).endsWith("\norder by aud.made_on_date asc"), executedSql.get(0));
    }

    @Test
    void ignoresAnOffsetWithoutALimit() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", List.of(), 0L);

        service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged(null, null, 0, 20));

        assertTrue(executedSql.get(0).endsWith("\norder by aud.id desc"), executedSql.get(0));
    }

    @Test
    void everySupportedOrderByValueCanBeUsed() throws SQLException {
        @SuppressWarnings("unchecked")
        Set<String> supported = (Set<String>) ReflectionTestUtils.getField(AuditReadPlatformServiceImpl.class, "supportedOrderByValues");
        assertEquals(37, supported.size());

        for (String orderBy : supported) {
            executedSql.clear();
            boundParameters.clear();
            AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", List.of(), 0L);

            service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged(orderBy, "ASC", null, null));

            assertTrue(executedSql.get(0).contains("\norder by "), orderBy + ": " + executedSql.get(0));
            assertTrue(executedSql.get(0).endsWith(" asc"), orderBy + ": " + executedSql.get(0));
        }
    }

    @Test
    void returnedAndSubmittedIdentifierColumnsSortOnTheirCaseExpressions() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", List.of(), 0L);

        service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged("resourceId", "DESC", null, null));

        assertTrue(
                executedSql.get(0).endsWith(
                        "\norder by case when aud.result_ids_written = ? then aud.result_resource_id else aud.resource_id end desc"),
                executedSql.get(0));
    }

    @Test
    void branchUserOnlySeesAndCountsEntriesOfItsOfficeHierarchy() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".1.", List.of(), 0L);

        service.retrievePaginatedAuditEntries(new AuditRequest(), true, paged(null, null, null, null));

        assertTrue(executedSql.get(0).endsWith(SCOPE_JOIN + "\norder by aud.id desc"), executedSql.get(0));
        assertEquals(COUNT_SQL + SCOPE_JOIN, executedSql.get(1));
        assertEquals(List.of(true, ".1.%"), List.copyOf(boundParameters.get(1).values()));
    }

    @Test
    void filtersOnTheRequestInBothQueries() throws SQLException {
        AuditRequest request = new AuditRequest();
        request.setActionName("CREATE");
        request.setEntityName("LOAN");
        request.setMakerId(5L);
        request.setMakerDateTimeFrom("2026-01-01");
        request.setStatus(" 1 ");
        request.setClientId(12L);
        request.setSubmittedLoanExternalId("loan-ext-0");
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", List.of(), 0L);

        service.retrievePaginatedAuditEntries(request, true, paged(null, null, null, null));

        String where = """

                where aud.action_name = ? and aud.entity_name like ? and aud.maker_id = ? \
                and (aud.made_on_date >= ? or aud.made_on_date_utc >= ?) and aud.status = ? \
                and (aud.result_ids_written = ? and aud.result_client_id = ? or aud.result_ids_written = ? and aud.client_id = ?) \
                and (aud.loan_external_id = ? \
                and (aud.submitted_ids_kept = ? or aud.result_ids_written = ? or aud.status in (?, ?, ?)))""";
        assertEquals(COUNT_SQL + where, executedSql.get(1));
        assertTrue(executedSql.get(0).endsWith(where + "\norder by aud.id desc"), executedSql.get(0));

        Timestamp from = Timestamp.valueOf("2026-01-01 00:00:00");
        List<Object> expected = List.of("CREATE", "LOAN%", 5L, from, from, 1, true, 12L, false, 12L, "loan-ext-0", true, true, 2, 3, 4);
        assertEquals(expected, List.copyOf(boundParameters.get(1).values()));
        List<Object> pageValues = List.copyOf(boundParameters.get(0).values());
        assertEquals(expected, pageValues.subList(pageValues.size() - expected.size(), pageValues.size()));
    }

    private static PaginationParameters paged(String orderBy, String sortOrder, Integer limit, Integer offset) {
        return PaginationParameters.builder().paged(true).orderBy(orderBy).sortOrder(sortOrder).limit(limit).offset(offset).build();
    }

    /**
     * An audit row in the column order of the page query, with or without the command JSON.
     */
    private static Object[] auditRow(boolean includeJson) {
        List<Object> row = new ArrayList<>(Arrays.asList(42L, "CREATE", "LOAN", 10L, 11L, 12L, 13L, "maker",
                Timestamp.valueOf("2026-01-10 10:00:00"), Timestamp.valueOf("2026-01-10 04:30:00"), "/loans/13", "checker",
                Timestamp.valueOf("2026-01-11 09:00:00"), null, "Processed", "{}", "Head Office", "Group", "Group A", "Client A",
                "000000013", "000000016", "127.0.0.1", 1L, 15L, 16L, 17L, "tx-1", "res-ext", "sub-ext", "loan-ext", 2L, 25L, 22L, 23L, 26L,
                27L, "tx-0", 20L, "res-ext-0", 21L, "sub-ext-0", "loan-ext-0"));
        if (!includeJson) {
            row.remove(15);
        }
        return row.toArray();
    }

    /**
     * A service whose first query (the page) returns the given rows and whose second query (the count) returns the
     * given total.
     */
    private AuditReadPlatformServiceImpl service(SQLTemplates templates, String hierarchy, List<Object[]> rows, Long total)
            throws SQLException {
        when(currentUser.getOffice().getHierarchy()).thenReturn(hierarchy);
        // a new connection per service, so that stubbing it never runs an earlier stub
        Connection connection = mock(Connection.class);
        PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(currentUser);

        Deque<Object[][]> results = new ArrayDeque<>(List.of(rows.toArray(new Object[0][]), new Object[][] { { total } }));
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            Map<Integer, Object> parameters = new TreeMap<>();
            boundParameters.add(parameters);
            Object[][] result = results.poll();
            return mock(PreparedStatement.class, (Answer<Object>) call -> {
                String method = call.getMethod().getName();
                if ("executeQuery".equals(method)) {
                    return resultSet(result);
                }
                if (method.startsWith("set") && call.getArguments().length == 2) {
                    parameters.put(call.getArgument(0), call.getArgument(1));
                }
                return Mockito.RETURNS_DEFAULTS.answer(call);
            });
        });

        return new AuditReadPlatformServiceImpl(null, context, new FromJsonHelper(), null, null, null, null, null, null,
                new PaginationParametersDataValidator(), null, null, mock(SqlValidator.class),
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
