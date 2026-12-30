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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.data.AuditSearchData;
import org.apache.fineract.commands.data.request.AuditRequest;
import org.apache.fineract.commands.data.request.MakerCheckerRequest;
import org.apache.fineract.commands.exception.CommandNotFoundException;
import org.apache.fineract.infrastructure.core.data.PaginationParameters;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.service.AppUserReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs the {@link AuditReadPlatformService} queries through the Spring proxy against a real database, so the query
 * factory's {@code SpringConnectionProvider} fails here, as in production, if a method is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(AuditReadPlatformServiceDatabaseTest.TestConfig.class)
class AuditReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long AUDIT_ID = 990_001L;
    private static final long SECOND_AUDIT_ID = 990_002L;
    private static final long THIRD_AUDIT_ID = 990_003L;
    private static final long CHECKER_ROLE_ID = 990_401L;
    private static final long BRANCH_ID = 990_501L;
    private static final long MIFOS_USER_ID = 1L;
    // the search template's action name query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_ACTION_NAMES_SQL = "SELECT distinct(action_name) as actionName, "
            + "CASE WHEN action_name in ('CREATE', 'DELETE', 'UPDATE') THEN action_name ELSE 'ZZZ' END as classifier FROM m_permission p ";
    private static final String NATIVE_LIMITED_CHECKER_JOINS = " join m_role_permission rp on rp.permission_id = p.id"
            + " join m_role r on r.id = rp.role_id join m_appuser_role ur on ur.role_id = r.id and ur.appuser_id = " + MIFOS_USER_ID;
    private static final String NATIVE_WHERE = " where p.action_name is not null and p.action_name <> 'READ' ";
    private static final String NATIVE_CHECKER_CODE = "and p.code like '%\\_CHECKER'";
    private static final String NATIVE_ORDER = " order by classifier, action_name";
    private static final List<Long> TEST_AUDIT_IDS = List.of(AUDIT_ID, SECOND_AUDIT_ID, THIRD_AUDIT_ID);

    private final JdbcTemplate jdbcTemplate;
    private final AuditReadPlatformService auditReadPlatformService;
    private final PlatformSecurityContext context;

    private final JdbcTransactionManager jdbcTransactionManager;

    @MockitoSpyBean
    private SQLQueryFactory queryFactory;

    private AppUser currentUser;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        JdbcTransactionManager jdbcTransactionManager(final DataSource dataSource) {
            return new JdbcTransactionManager(dataSource);
        }

        @Bean
        PlatformSecurityContext platformSecurityContext() {
            return mock(PlatformSecurityContext.class);
        }

        @Bean
        AuditReadPlatformService auditReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory,
                final PlatformSecurityContext context) {
            final AppUserReadPlatformService appUserReadPlatformService = mock(AppUserReadPlatformService.class);
            when(appUserReadPlatformService.retrieveSearchTemplate()).thenReturn(List.of());
            final boolean isPostgreSQL = Boolean.TRUE.equals(jdbcTemplate.execute(
                    (ConnectionCallback<Boolean>) connection -> "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())));
            final DatabaseTypeResolver databaseTypeResolver = mock(DatabaseTypeResolver.class);
            when(databaseTypeResolver.isPostgreSQL()).thenReturn(isPostgreSQL);
            when(databaseTypeResolver.isMySQL()).thenReturn(!isPostgreSQL);
            final DatabaseSpecificSQLGenerator sqlGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
                    mock(RoutingDataSource.class));
            return new AuditReadPlatformServiceImpl(jdbcTemplate, context, new FromJsonHelper(), appUserReadPlatformService, null, null,
                    null, null, sqlGenerator, new PaginationParametersDataValidator(), null, null, mock(SqlValidator.class), queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        currentUser = mock(AppUser.class, Answers.RETURNS_DEEP_STUBS);
        when(currentUser.getOffice().getHierarchy()).thenReturn(".");
        when(currentUser.getId()).thenReturn(MIFOS_USER_ID);
        when(currentUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")).thenReturn(false);
        when(context.authenticatedUser()).thenReturn(currentUser);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        insertAudit(AUDIT_ID, "CREATE", "OFFICE", "2026-01-10 04:30:00");
        insertAudit(SECOND_AUDIT_ID, "UPDATE", "OFFICE", "2026-01-10 05:00:00");
    }

    private void insertAudit(long id, String action, String entity, String madeOn) {
        jdbcTemplate.update(
                "insert into m_portfolio_command_source (id, action_name, entity_name, office_id, resource_id, api_get_url, "
                        + "command_as_json, maker_id, made_on_date, made_on_date_utc, status, idempotency_key) "
                        + "values (?, ?, ?, 1, 1, '/offices/1', '{}', 1, ?, ?, 1, ?)",
                id, action, entity, Timestamp.valueOf(madeOn), Timestamp.valueOf(madeOn), "audit-test-" + id);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_portfolio_command_source where id in (?, ?, ?)", AUDIT_ID, SECOND_AUDIT_ID, THIRD_AUDIT_ID);
        jdbcTemplate.update("delete from m_appuser_role where role_id = ?", CHECKER_ROLE_ID);
        jdbcTemplate.update("delete from m_role_permission where role_id = ?", CHECKER_ROLE_ID);
        jdbcTemplate.update("delete from m_role where id = ?", CHECKER_ROLE_ID);
        jdbcTemplate.update("update m_appuser set office_id = 1 where id = ?", MIFOS_USER_ID);
        jdbcTemplate.update("delete from m_office where id = ?", BRANCH_ID);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void retrievesTheEntryWithItsJoinedNames() {
        final AuditData data = auditReadPlatformService.retrieveAuditEntry(AUDIT_ID);

        assertEquals(AUDIT_ID, data.getId());
        assertEquals("CREATE", data.getActionName());
        assertEquals("OFFICE", data.getEntityName());
        assertEquals(1L, data.getResourceId());
        assertEquals("mifos", data.getMaker());
        assertEquals("Head Office", data.getOfficeName());
        assertEquals(1L, data.getOfficeId());
        assertEquals("Processed", data.getProcessingResult());
        assertEquals("/offices/1", data.getUrl());
    }

    @Test
    void throwsWhenTheEntryDoesNotExist() {
        assertThrows(CommandNotFoundException.class, () -> auditReadPlatformService.retrieveAuditEntry(AUDIT_ID + 100));
    }

    @Test
    void retrievesAFilteredSortedPageAndTheTotal() {
        final AuditRequest request = new AuditRequest();
        request.setEntityName("OFFI");
        request.setMakerDateTimeFrom("2026-01-10");
        request.setMakerDateTimeTo("2026-01-10");
        final PaginationParameters parameters = PaginationParameters.builder().paged(true).orderBy("id").sortOrder("ASC").limit(1).offset(1)
                .build();

        final Page<AuditData> page = auditReadPlatformService.retrievePaginatedAuditEntries(request, false, parameters);

        assertEquals(2, page.getTotalFilteredRecords());
        assertEquals(List.of(SECOND_AUDIT_ID), page.getPageItems().stream().map(AuditData::getId).toList());
        assertEquals("UPDATE", page.getPageItems().get(0).getActionName());
        assertEquals("Head Office", page.getPageItems().get(0).getOfficeName());
    }

    @Test
    void preservesEscapedUnderscoresInEntityNamePatterns() {
        jdbcTemplate.update("update m_portfolio_command_source set entity_name = ? where id = ?", "TEST_OFFICE", AUDIT_ID);
        jdbcTemplate.update("update m_portfolio_command_source set entity_name = ? where id = ?", "TESTXOFFICE", SECOND_AUDIT_ID);
        final AuditRequest request = new AuditRequest();
        final PaginationParameters parameters = PaginationParameters.builder().paged(true).build();

        request.setEntityName("TEST_O");
        assertEquals(2, auditReadPlatformService.retrievePaginatedAuditEntries(request, false, parameters).getTotalFilteredRecords());
        request.setEntityName("TEST\\_O");
        final Page<AuditData> literal = auditReadPlatformService.retrievePaginatedAuditEntries(request, false, parameters);
        assertEquals(1, literal.getTotalFilteredRecords());
        assertEquals(List.of(AUDIT_ID), literal.getPageItems().stream().map(AuditData::getId).toList());
    }

    @Test
    void countsTheSameSnapshotWhenAnotherConnectionCommitsAfterThePageRead() {
        final AuditRequest request = new AuditRequest();
        request.setEntityName("SNAPSHOT");
        jdbcTemplate.update("update m_portfolio_command_source set entity_name = 'SNAPSHOT' where id = ?", AUDIT_ID);
        final TransactionTemplate writer = new TransactionTemplate(jdbcTransactionManager);
        writer.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        doAnswer(invocation -> {
            writer.executeWithoutResult(status -> insertAudit(THIRD_AUDIT_ID, "CREATE", "SNAPSHOT", "2026-01-10 05:00:00"));
            return invocation.callRealMethod();
        }).when(queryFactory).select(Wildcard.count);

        final Page<AuditData> page = auditReadPlatformService.retrievePaginatedAuditEntries(request, false,
                PaginationParameters.builder().paged(true).limit(1).offset(1).build());
        assertEquals(List.of(), page.getPageItems());
        assertEquals(1, page.getTotalFilteredRecords());
        assertEquals(2, jdbcTemplate.queryForObject("select count(*) from m_portfolio_command_source where entity_name = 'SNAPSHOT'",
                Integer.class));
    }

    @Test
    void listsTheSameActionNamesAsTheNativeQuery() {
        final AuditSearchData template = auditReadPlatformService.retrieveSearchTemplate("audit");

        final List<String> expected = nativeActionNames(NATIVE_ACTION_NAMES_SQL + NATIVE_WHERE + NATIVE_ORDER);
        assertThat(expected).startsWith("CREATE", "DELETE", "UPDATE").doesNotContain("READ");
        assertEquals(expected, template.actionNames());
    }

    @Test
    void listsOnlyTheCheckerActionNamesOfALimitedChecker() {
        final List<Map<String, Object>> checkerPermissions = jdbcTemplate.queryForList(
                "select id, action_name from m_permission where code like '%CHECKER' and action_name is not null and action_name <> 'READ' "
                        + "order by id");
        final List<Map<String, Object>> plainPermissions = jdbcTemplate
                .queryForList("select id from m_permission where action_name = 'CREATE' and code not like '%CHECKER' order by id");
        final AppUser limitedChecker = mock(AppUser.class);
        when(limitedChecker.getId()).thenReturn(MIFOS_USER_ID);
        when(limitedChecker.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")).thenReturn(true);
        when(context.authenticatedUser()).thenReturn(limitedChecker);
        jdbcTemplate.update("insert into m_role (id, name, description) values (?, 'Audit test checker', 'Audit test checker')",
                CHECKER_ROLE_ID);
        try {
            for (Map<String, Object> permission : List.of(checkerPermissions.get(0), checkerPermissions.get(1), plainPermissions.get(0))) {
                jdbcTemplate.update("insert into m_role_permission (role_id, permission_id) values (?, ?)", CHECKER_ROLE_ID,
                        permission.get("id"));
            }
            jdbcTemplate.update("insert into m_appuser_role (appuser_id, role_id) values (?, ?)", MIFOS_USER_ID, CHECKER_ROLE_ID);

            final AuditSearchData template = auditReadPlatformService.retrieveSearchTemplate("makerchecker");

            final List<String> expected = nativeActionNames(
                    NATIVE_ACTION_NAMES_SQL + NATIVE_LIMITED_CHECKER_JOINS + NATIVE_WHERE + NATIVE_CHECKER_CODE + NATIVE_ORDER);
            assertThat(expected)
                    .contains((String) checkerPermissions.get(0).get("action_name"), (String) checkerPermissions.get(1).get("action_name"))
                    .doesNotContain("CREATE");
            assertEquals(expected, template.actionNames());
        } finally {
            jdbcTemplate.update("delete from m_appuser_role where role_id = ?", CHECKER_ROLE_ID);
            jdbcTemplate.update("delete from m_role_permission where role_id = ?", CHECKER_ROLE_ID);
            jdbcTemplate.update("delete from m_role where id = ?", CHECKER_ROLE_ID);
        }
    }

    private List<String> nativeActionNames(final String sql) {
        return jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString("actionName"));
    }

    @Test
    void retrievesTheFilteredEntriesNewestFirst() {
        final AuditRequest request = new AuditRequest();
        request.setEntityName("OFFI");
        request.setMakerDateTimeFrom("2026-01-10");

        final List<AuditData> entries = auditReadPlatformService.retrieveAuditEntries(request, false);

        assertEquals(List.of(SECOND_AUDIT_ID, AUDIT_ID), testEntryIds(entries));
        assertEquals("Head Office", entries.get(0).getOfficeName());
        assertNull(entries.get(0).getCommandAsJson());
    }

    @Test
    void makerCheckerInboxOnlyListsEntriesAwaitingApproval() {
        awaitApproval(AUDIT_ID);

        final List<AuditData> entries = auditReadPlatformService.retrieveAllEntriesToBeChecked(new MakerCheckerRequest(), true);

        assertEquals(List.of(AUDIT_ID), testEntryIds(entries));
        assertEquals("Awaiting Approval", entries.get(0).getProcessingResult());
        assertEquals("{}", entries.get(0).getCommandAsJson());
    }

    @Test
    void limitedCheckerOnlySeesCommandsItHoldsTheCheckerPermissionFor() {
        awaitApproval(AUDIT_ID);
        awaitApproval(SECOND_AUDIT_ID);
        when(currentUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")).thenReturn(true);
        final MakerCheckerRequest request = new MakerCheckerRequest();

        assertEquals(List.of(), testEntryIds(auditReadPlatformService.retrieveAllEntriesToBeChecked(request, false)));

        // CREATE_OFFICE_CHECKER covers the CREATE entry (AUDIT_ID) but not the UPDATE one
        jdbcTemplate.update("insert into m_role (id, name, description, is_disabled) values (?, 'Office checker', 'test', false)",
                CHECKER_ROLE_ID);
        jdbcTemplate.update("insert into m_role_permission (role_id, permission_id) "
                + "select ?, id from m_permission where code = 'CREATE_OFFICE_CHECKER'", CHECKER_ROLE_ID);
        jdbcTemplate.update("insert into m_appuser_role (appuser_id, role_id) values (?, ?)", MIFOS_USER_ID, CHECKER_ROLE_ID);

        assertEquals(List.of(AUDIT_ID), testEntryIds(auditReadPlatformService.retrieveAllEntriesToBeChecked(request, false)));
    }

    @Test
    void checkerOfABranchSeesTheRequestsMadeInItsOfficeOrBelow() {
        awaitApproval(AUDIT_ID);
        jdbcTemplate.update("insert into m_office (id, parent_id, hierarchy, name, opening_date) values (?, 1, ?, 'Audit test branch', ?)",
                BRANCH_ID, "." + BRANCH_ID + ".", Date.valueOf("2026-01-01"));
        jdbcTemplate.update("update m_appuser set office_id = ? where id = ?", BRANCH_ID, MIFOS_USER_ID);

        assertEquals(List.of(AUDIT_ID), entriesToCheckIn("."));
        assertEquals(List.of(AUDIT_ID), entriesToCheckIn("." + BRANCH_ID + "."));
        assertEquals(List.of(), entriesToCheckIn("." + BRANCH_ID + ".1."));
        assertEquals(List.of(), entriesToCheckIn(".990502."));
    }

    @Test
    void checkerOfABranchDoesNotSeeTheRequestsOfTheHeadOffice() {
        awaitApproval(AUDIT_ID);

        assertEquals(List.of(), entriesToCheckIn("." + BRANCH_ID + "."));
    }

    private List<Long> entriesToCheckIn(final String checkerHierarchy) {
        when(currentUser.getOffice().getHierarchy()).thenReturn(checkerHierarchy);
        return testEntryIds(auditReadPlatformService.retrieveAllEntriesToBeChecked(new MakerCheckerRequest(), false));
    }

    /** A request that waits for a checker has no office of its own yet. */
    private void awaitApproval(final long auditId) {
        jdbcTemplate.update("update m_portfolio_command_source set status = 2, office_id = null where id = ?", auditId);
    }

    /**
     * The ids of the entries this test inserted, in the order they were returned.
     */
    private static List<Long> testEntryIds(final List<AuditData> entries) {
        return entries.stream().map(AuditData::getId).filter(TEST_AUDIT_IDS::contains).toList();
    }
}
