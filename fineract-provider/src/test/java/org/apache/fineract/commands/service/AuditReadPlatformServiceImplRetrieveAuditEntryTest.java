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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.exception.CommandNotFoundException;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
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
 * Runs the QueryDSL query of {@link AuditReadPlatformServiceImpl#retrieveAuditEntry(Long)} through a real
 * {@link SQLQueryFactory} on top of a mocked JDBC connection, so that the generated SQL, the bound parameters and the
 * result mapping are all verified.
 */
class AuditReadPlatformServiceImplRetrieveAuditEntryTest {

    private static final List<String> RETURNED_COLUMNS = List.of("resource_id", "subresource_id", "client_id", "loan_id", "office_id",
            "group_id", "savings_account_id", "product_id", "transaction_id", "resource_external_id", "subresource_external_id",
            "loan_external_id");
    private static final List<String> SUBMITTED_COLUMNS = List.of("office_id", "group_id", "client_id", "loan_id", "savings_account_id",
            "product_id", "transaction_id", "resource_id", "resource_external_id", "subresource_id", "subresource_external_id",
            "loan_external_id");
    private static final List<Integer> NEVER_OVERWRITTEN_STATUSES = List.of(2, 3, 4);

    private static final String EXPECTED_SQL = "select aud.id, aud.action_name, aud.entity_name, " + returned("resource_id") + ", "
            + returned("subresource_id") + ", " + returned("client_id") + ", " + returned("loan_id") + ", "
            + "mk.username, aud.made_on_date, aud.made_on_date_utc, aud.api_get_url, ck.username, aud.checked_on_date, "
            + "aud.checked_on_date_utc, ev.enum_value, aud.command_as_json, o.name, gl.level_name, g.display_name, c.display_name, "
            + "l.account_no, s.account_no, aud.client_ip, "
            + String.join(", ", RETURNED_COLUMNS.subList(4, RETURNED_COLUMNS.size()).stream().map(c -> returned(c)).toList()) + ", "
            + String.join(", ", SUBMITTED_COLUMNS.stream().map(c -> submitted(c)).toList())
            + """

                    from m_portfolio_command_source aud
                    left join m_appuser mk
                    on mk.id = aud.maker_id
                    left join m_appuser ck
                    on ck.id = aud.checker_id
                    left join m_office o
                    on o.id = ($office_id)
                    left join m_group g
                    on g.id = ($group_id)
                    left join m_group_level gl
                    on gl.id = g.level_id
                    left join m_client c
                    on c.id = ($client_id)
                    left join m_loan l
                    on l.id = ($loan_id)
                    left join m_savings_account s
                    on s.id = ($savings_account_id)
                    left join r_enum_value ev
                    on ev.enum_name = ? and ev.enum_id = aud.status
                    where aud.id = ?
                    limit ?""".replace("$office_id", returned("office_id")).replace("$group_id", returned("group_id"))
                    .replace("$client_id", returned("client_id")).replace("$loan_id", returned("loan_id"))
                    .replace("$savings_account_id", returned("savings_account_id"));

    private static final ZoneId TENANT_ZONE = ZoneId.of("Asia/Kolkata");

    private final Connection connection = mock(Connection.class);
    private final List<String> executedSql = new ArrayList<>();
    private final Map<Integer, Object> boundParameters = new TreeMap<>();
    private final AppUser currentUser = mock(AppUser.class, Answers.RETURNS_DEEP_STUBS);

    private TimeZone defaultTimeZone;

    @BeforeEach
    void setUp() {
        // the database session and the JVM run in UTC, like the server (-Duser.timezone=UTC)
        defaultTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", TENANT_ZONE.getId(), null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        TimeZone.setDefault(defaultTimeZone);
    }

    @Test
    void headOfficeUserGeneratesExpectedSqlOnPostgreSQL() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow());

        service.retrieveAuditEntry(42L);

        assertEquals(List.of(EXPECTED_SQL), executedSql);
        assertEquals(expectedParameters(), List.copyOf(boundParameters.values()));
    }

    @Test
    void headOfficeUserGeneratesExpectedSqlOnMySQL() throws SQLException {
        AuditReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(), ".", auditRow());

        service.retrieveAuditEntry(42L);

        assertEquals(List.of(EXPECTED_SQL), executedSql);
        assertEquals(expectedParameters(), List.copyOf(boundParameters.values()));
    }

    @Test
    void branchUserOnlySeesEntriesOfItsOfficeHierarchy() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".1.", auditRow());

        service.retrieveAuditEntry(42L);

        assertEquals(List.of(EXPECTED_SQL.replace("\nwhere aud.id = ?", """

                join m_office o2
                on o2.id = (case when aud.result_ids_written = ? then aud.result_office_id else aud.office_id end) \
                and o2.hierarchy like ?
                where aud.id = ?""")), executedSql);
        List<Object> expected = new ArrayList<>(expectedParameters());
        expected.addAll(expected.size() - 2, List.of(true, ".1.%"));
        assertEquals(expected, List.copyOf(boundParameters.values()));
    }

    @Test
    void mapsReturnedAndSubmittedIdentifiersAndNames() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow());

        AuditData data = service.retrieveAuditEntry(42L);

        assertEquals(42L, data.getId());
        assertEquals("CREATE", data.getActionName());
        assertEquals("LOAN", data.getEntityName());
        assertEquals(10L, data.getResourceId());
        assertEquals(11L, data.getSubresourceId());
        assertEquals(12L, data.getClientId());
        assertEquals(13L, data.getLoanId());
        assertEquals("maker", data.getMaker());
        assertEquals("checker", data.getChecker());
        assertEquals("Processed", data.getProcessingResult());
        assertEquals("{}", data.getCommandAsJson());
        assertEquals("Head Office", data.getOfficeName());
        assertEquals("Group", data.getGroupLevelName());
        assertEquals("Group A", data.getGroupName());
        assertEquals("Client A", data.getClientName());
        assertEquals("000000013", data.getLoanAccountNo());
        assertEquals("000000016", data.getSavingsAccountNo());
        assertEquals("/loans/13", data.getUrl());
        assertEquals("127.0.0.1", data.getIp());
        assertEquals(1L, data.getOfficeId());
        assertEquals(15L, data.getGroupId());
        assertEquals(16L, data.getSavingsAccountId());
        assertEquals(17L, data.getProductId());
        assertEquals("tx-1", data.getTransactionId());
        assertEquals("res-ext", data.getResourceExternalId());
        assertEquals("sub-ext", data.getSubresourceExternalId());
        assertEquals("loan-ext", data.getLoanExternalId());
        assertEquals(2L, data.getSubmittedOfficeId());
        assertEquals(25L, data.getSubmittedGroupId());
        assertEquals(22L, data.getSubmittedClientId());
        assertEquals(23L, data.getSubmittedLoanId());
        assertEquals(26L, data.getSubmittedSavingsAccountId());
        assertEquals(27L, data.getSubmittedProductId());
        assertEquals("tx-0", data.getSubmittedTransactionId());
        assertEquals(20L, data.getSubmittedResourceId());
        assertEquals("res-ext-0", data.getSubmittedResourceExternalId());
        assertEquals(21L, data.getSubmittedSubresourceId());
        assertEquals("sub-ext-0", data.getSubmittedSubresourceExternalId());
        assertEquals("loan-ext-0", data.getSubmittedLoanExternalId());
    }

    @Test
    void prefersUtcDatesAndFallsBackToTenantDates() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", auditRow());

        AuditData data = service.retrieveAuditEntry(42L);

        // made on: the UTC column (04:30Z) is set and wins, shown at the tenant's offset (+05:30)
        assertEquals(Instant.parse("2026-01-10T04:30:00Z"), data.getMadeOnDate().toInstant());
        assertEquals(OffsetDateTime.parse("2026-01-10T10:00:00+05:30"), data.getMadeOnDate().toOffsetDateTime());
        // checked on: no UTC value, so the tenant date is used
        assertEquals(ZonedDateTime.of(2026, 1, 11, 9, 0, 0, 0, TENANT_ZONE), data.getCheckedOnDate());
    }

    @Test
    void leavesMissingJoinsAndDatesEmpty() throws SQLException {
        Object[] row = auditRow();
        for (int i = 3; i < row.length; i++) {
            row[i] = null;
        }
        row[15] = "{}";
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", row);

        AuditData data = service.retrieveAuditEntry(42L);

        assertNull(data.getResourceId());
        assertNull(data.getMaker());
        assertNull(data.getMadeOnDate());
        assertNull(data.getCheckedOnDate());
        assertNull(data.getOfficeName());
        assertNull(data.getSubmittedOfficeId());
    }

    @Test
    void theStoredRequestIsReturnedWithoutSecrets() throws SQLException {
        Object[] row = auditRow();
        assertEquals("{}", row[15]);
        row[15] = "{\"s3_secret_key\":\"abc\",\"s3_bucket_name\":\"docs\"}";
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".", row);

        assertEquals("{\"s3_secret_key\":\"***\",\"s3_bucket_name\":\"docs\"}", service.retrieveAuditEntry(42L).getCommandAsJson());
    }

    @Test
    void throwsWhenTheEntryDoesNotExist() throws SQLException {
        AuditReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), ".");

        assertThrows(CommandNotFoundException.class, () -> service.retrieveAuditEntry(42L));
        assertEquals(List.of(EXPECTED_SQL), executedSql);
    }

    /**
     * The parameters of the head office query: one {@code true} per returned identifier in the select list and the
     * joins, then the submitted-identifier conditions, the enum name and the audit id.
     */
    private static List<Object> expectedParameters() {
        List<Object> parameters = new ArrayList<>();
        RETURNED_COLUMNS.forEach(column -> parameters.add(true));
        SUBMITTED_COLUMNS.forEach(column -> {
            parameters.add(true);
            parameters.add(true);
            parameters.addAll(NEVER_OVERWRITTEN_STATUSES);
        });
        for (int join = 0; join < 5; join++) {
            parameters.add(true);
        }
        parameters.add("processing_result_enum");
        parameters.add(42L);
        parameters.add(2L);
        return parameters;
    }

    private static String returned(String column) {
        return "case when aud.result_ids_written = ? then aud.result_" + column + " else aud." + column + " end";
    }

    private static String submitted(String column) {
        return "case when (aud.submitted_ids_kept = ? or aud.result_ids_written = ? or aud.status in (?, ?, ?)) then aud." + column
                + " else null end";
    }

    /**
     * An audit row in the column order of the query.
     */
    private static Object[] auditRow() {
        return new Object[] { 42L, "CREATE", "LOAN", 10L, 11L, 12L, 13L, "maker", Timestamp.valueOf("2026-01-10 10:00:00"),
                Timestamp.valueOf("2026-01-10 04:30:00"), "/loans/13", "checker", Timestamp.valueOf("2026-01-11 09:00:00"), null,
                "Processed", "{}", "Head Office", "Group", "Group A", "Client A", "000000013", "000000016", "127.0.0.1", 1L, 15L, 16L, 17L,
                "tx-1", "res-ext", "sub-ext", "loan-ext", 2L, 25L, 22L, 23L, 26L, 27L, "tx-0", 20L, "res-ext-0", 21L, "sub-ext-0",
                "loan-ext-0" };
    }

    private AuditReadPlatformServiceImpl service(SQLTemplates templates, String hierarchy, Object[]... rows) throws SQLException {
        when(currentUser.getOffice().getHierarchy()).thenReturn(hierarchy);
        PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(currentUser);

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
