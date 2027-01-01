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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.data.request.AuditRequest;
import org.apache.fineract.commands.data.request.MakerCheckerRequest;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

/**
 * Runs the QueryDSL queries of {@link AuditReadPlatformServiceImpl#retrieveAuditEntries(AuditRequest, boolean)} and
 * {@link AuditReadPlatformServiceImpl#retrieveAllEntriesToBeChecked(MakerCheckerRequest, boolean)} through a real
 * {@link SQLQueryFactory} on top of a mocked JDBC connection, so that the generated SQL, the bound parameters and the
 * result mapping are all verified.
 */
class AuditReadPlatformServiceImplRetrieveAuditEntriesTest {

    private static final String MAKER_SCOPE_JOIN = """

            join m_office mo
            on mo.id = mk.office_id and mo.hierarchy like ?""";
    private static final String SCOPE_JOIN = """

            join m_office o2
            on o2.id = (case when aud.result_ids_written = ? then aud.result_office_id else aud.office_id end) \
            and o2.hierarchy like ?""";
    private static final String CHECKER_PERMISSION_JOINS = """

            join m_permission p
            on replace(p.action_name, '_CHECKER', '') = aud.action_name and p.entity_name = aud.entity_name \
            and p.code like '%\\_CHECKER'
            join m_role_permission rp
            on rp.permission_id = p.id
            join m_role r
            on r.id = rp.role_id
            join m_appuser_role ur
            on ur.role_id = r.id and ur.appuser_id = ?""";

    private final List<String> executedSql = new ArrayList<>();
    private final Map<Integer, Object> boundParameters = new TreeMap<>();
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
    void listsTheNewestEntriesUpToTheMaximumPageLimitOnPostgreSQL() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(true));

        List<AuditData> entries = service.retrieveAuditEntries(new AuditRequest(), true);

        assertEquals(1, executedSql.size());
        assertTrue(executedSql.get(0).startsWith("select aud.id, aud.action_name, aud.entity_name, "), executedSql.get(0));
        assertTrue(executedSql.get(0).contains("aud.command_as_json"));
        assertFalse(executedSql.get(0).contains("\nwhere "), executedSql.get(0));
        assertTrue(executedSql.get(0).endsWith("\norder by aud.id desc\nlimit ?"), executedSql.get(0));
        assertEquals(100L, lastBoundParameter());
        assertEquals(1, entries.size());
        assertEquals(42L, entries.get(0).getId());
        assertEquals("{}", entries.get(0).getCommandAsJson());
        assertEquals("Head Office", entries.get(0).getOfficeName());
        assertEquals("loan-ext-0", entries.get(0).getSubmittedLoanExternalId());
    }

    @Test
    void listsTheNewestEntriesUpToTheMaximumPageLimitOnMySQL() throws SQLException {
        AuditReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(), ".", auditRow(true));

        service.retrieveAuditEntries(new AuditRequest(), true);

        assertTrue(executedSql.get(0).endsWith("\norder by aud.id desc\nlimit ?"), executedSql.get(0));
        assertEquals(100L, lastBoundParameter());
    }

    @Test
    void leavesOutTheCommandJsonUnlessAskedFor() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(false));

        List<AuditData> entries = service.retrieveAuditEntries(new AuditRequest(), false);

        assertFalse(executedSql.get(0).contains("command_as_json"), executedSql.get(0));
        assertNull(entries.get(0).getCommandAsJson());
        assertEquals("Head Office", entries.get(0).getOfficeName());
    }

    @Test
    void branchUserOnlyListsEntriesOfItsOfficeHierarchy() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".1.", auditRow(false));

        service.retrieveAuditEntries(new AuditRequest(), false);

        assertTrue(executedSql.get(0).contains(SCOPE_JOIN + "\norder by aud.id desc"), executedSql.get(0));
        assertTrue(boundParameters.containsValue(".1.%"));
    }

    @Test
    void filtersTheListOnTheRequest() throws SQLException {
        AuditRequest request = new AuditRequest();
        request.setActionName("CREATE");
        request.setEntityName("LOAN");
        request.setCheckerId(6L);
        request.setCheckerDateTimeTo("2026-01-31");
        request.setStatus(" 2 ");
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(false));

        service.retrieveAuditEntries(request, false);

        assertTrue(executedSql.get(0).endsWith("""

                where aud.action_name = ? and aud.entity_name like ? and aud.checker_id = ? \
                and (aud.checked_on_date <= ? or aud.checked_on_date_utc <= ?) and aud.status = ?
                order by aud.id desc
                limit ?"""), executedSql.get(0));
        Timestamp to = Timestamp.valueOf("2026-01-31 23:59:59.999999999");
        assertEquals(List.of("CREATE", "LOAN%", 6L, to, to, 2, 100L), lastBoundParameters(7));
        assertInstanceOf(Integer.class, lastBoundParameters(2).get(0));
    }

    @Test
    void blankStatusIsNotFiltered() throws SQLException {
        AuditRequest request = new AuditRequest();
        request.setStatus(" ");
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(false));

        service.retrieveAuditEntries(request, false);

        assertFalse(executedSql.get(0).contains("\nwhere "), executedSql.get(0));
    }

    @Test
    void nonNumericStatusIsRejectedBeforeQuerying() throws SQLException {
        AuditRequest request = new AuditRequest();
        request.setStatus("abc");
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(false));

        assertThrows(PlatformApiDataValidationException.class, () -> service.retrieveAuditEntries(request, false));
        assertEquals(List.of(), executedSql);
    }

    @Test
    void identifierFiltersMatchTheReturnedOrSubmittedValue() throws SQLException {
        AuditRequest request = new AuditRequest();
        request.setResourceId(5L);
        request.setSubmittedLoanExternalId("ext-1");
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(false));

        service.retrieveAuditEntries(request, false);

        assertTrue(executedSql.get(0).endsWith("""

                where (aud.result_ids_written = ? and aud.result_resource_id = ? or aud.result_ids_written = ? and aud.resource_id = ?) \
                and (aud.loan_external_id = ? \
                and (aud.submitted_ids_kept = ? or aud.result_ids_written = ? or aud.status in (?, ?, ?)))
                order by aud.id desc
                limit ?"""), executedSql.get(0));
        assertEquals(List.of(true, 5L, false, 5L, "ext-1", true, true, 2, 3, 4, 100L), lastBoundParameters(11));
    }

    @Test
    void makerCheckerInboxListsEntriesAwaitingApprovalForASuperUser() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(true));

        List<AuditData> entries = service.retrieveAllEntriesToBeChecked(new MakerCheckerRequest(), true);

        assertFalse(executedSql.get(0).contains("m_permission"), executedSql.get(0));
        assertTrue(executedSql.get(0).endsWith("\nwhere aud.status = ?\norder by aud.id asc, mk.username asc"), executedSql.get(0));
        assertEquals(2, lastBoundParameter());
        assertEquals(42L, entries.get(0).getId());
        assertEquals("{}", entries.get(0).getCommandAsJson());
    }

    @Test
    void limitedCheckerOnlySeesCommandsItHoldsTheCheckerPermissionFor() throws SQLException {
        when(currentUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")).thenReturn(true);
        when(currentUser.getId()).thenReturn(7L);
        AuditReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(), ".1.", auditRow(false));

        service.retrieveAllEntriesToBeChecked(new MakerCheckerRequest(), false);

        // a waiting request has no office of its own, so the office of its maker counts
        assertTrue(executedSql.get(0).contains(MAKER_SCOPE_JOIN + CHECKER_PERMISSION_JOINS + "\nwhere aud.status = ?"), executedSql.get(0));
        assertEquals(List.of(".1.%", 7L, 2), lastBoundParameters(3));
    }

    @Test
    void filtersTheMakerCheckerInboxOnTheRequest() throws SQLException {
        MakerCheckerRequest request = new MakerCheckerRequest();
        request.setEntityName("LOAN");
        request.setUsername(" mak ");
        request.setMakerDateTimeFrom("01 January 2026");
        request.setMakerDateTimeTo("31 January 2026");
        request.setClientId(12L);
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow(false));

        service.retrieveAllEntriesToBeChecked(request, false);

        assertTrue(executedSql.get(0).endsWith("""

                where aud.entity_name like ? and mk.username like ? \
                and (aud.made_on_date >= ? or aud.made_on_date_utc >= ?) and (aud.made_on_date <= ? or aud.made_on_date_utc <= ?) \
                and (aud.result_ids_written = ? and aud.result_client_id = ? or aud.result_ids_written = ? and aud.client_id = ?) \
                and aud.status = ?
                order by aud.id asc, mk.username asc"""), executedSql.get(0));
        // the dates are bound as OffsetDateTime against both columns, as the native query did
        OffsetDateTime from = request.getMakerDateTimeFrom();
        OffsetDateTime to = request.getMakerDateTimeTo();
        assertEquals(List.of("LOAN%", "mak%", from, from, to, to, true, 12L, false, 12L, 2), lastBoundParameters(11));
    }

    private Object lastBoundParameter() {
        return lastBoundParameters(1).get(0);
    }

    private List<Object> lastBoundParameters(int count) {
        List<Object> values = List.copyOf(boundParameters.values());
        return values.subList(values.size() - count, values.size());
    }

    /**
     * An audit row in the column order of the query, with or without the command JSON.
     */
    private static Object[] auditRow(boolean includeJson) {
        List<Object> row = new ArrayList<>(List.of(42L, "CREATE", "LOAN", 10L, 11L, 12L, 13L, "maker",
                Timestamp.valueOf("2026-01-10 10:00:00"), Timestamp.valueOf("2026-01-10 04:30:00"), "/loans/13", "checker",
                Timestamp.valueOf("2026-01-11 09:00:00"), Timestamp.valueOf("2026-01-11 03:30:00"), "Processed", "{}", "Head Office",
                "Group", "Group A", "Client A", "000000013", "000000016", "127.0.0.1", 1L, 15L, 16L, 17L, "tx-1", "res-ext", "sub-ext",
                "loan-ext", 2L, 25L, 22L, 23L, 26L, 27L, "tx-0", 20L, "res-ext-0", 21L, "sub-ext-0", "loan-ext-0"));
        if (!includeJson) {
            row.remove(15);
        }
        return row.toArray();
    }

    private AuditReadPlatformServiceImpl service(SQLTemplates templates, String hierarchy, Object[]... rows) throws SQLException {
        when(currentUser.getOffice().getHierarchy()).thenReturn(hierarchy);
        PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(currentUser);

        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class, (Answer<Object>) invocation -> {
            String method = invocation.getMethod().getName();
            if ("executeQuery".equals(method)) {
                return resultSet(rows);
            }
            if (method.startsWith("set") && invocation.getArguments().length == 2) {
                boundParameters.put(invocation.getArgument(0), invocation.getArgument(1));
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        });
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });

        return new AuditReadPlatformServiceImpl(null, context, new FromJsonHelper(), null, null, null, null, null, null, null, null, null,
                null, new SQLQueryFactory(new Configuration(templates), () -> connection));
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
