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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.data.AuditSearchData;
import org.apache.fineract.commands.exception.CommandNotFoundException;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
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
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link AuditReadPlatformService#retrieveAuditEntry} and {@link AuditReadPlatformService#retrieveSearchTemplate}
 * through the Spring proxy against a real database, so the query factory's {@code SpringConnectionProvider} fails here,
 * as in production, if a method is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(AuditReadPlatformServiceDatabaseTest.TestConfig.class)
class AuditReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long AUDIT_ID = 990_001L;
    private static final long CHECKER_ROLE_ID = 990_401L;
    private static final long MIFOS_USER_ID = 1L;
    // the search template's action name query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_ACTION_NAMES_SQL = "SELECT distinct(action_name) as actionName, "
            + "CASE WHEN action_name in ('CREATE', 'DELETE', 'UPDATE') THEN action_name ELSE 'ZZZ' END as classifier FROM m_permission p ";
    private static final String NATIVE_LIMITED_CHECKER_JOINS = " join m_role_permission rp on rp.permission_id = p.id"
            + " join m_role r on r.id = rp.role_id join m_appuser_role ur on ur.role_id = r.id and ur.appuser_id = " + MIFOS_USER_ID;
    private static final String NATIVE_WHERE = " where p.action_name is not null and p.action_name <> 'READ' ";
    private static final String NATIVE_CHECKER_CODE = "and p.code like '%\\_CHECKER'";
    private static final String NATIVE_ORDER = " order by classifier, action_name";

    private final JdbcTemplate jdbcTemplate;
    private final AuditReadPlatformService auditReadPlatformService;
    private final PlatformSecurityContext context;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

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
                    null, null, null, sqlGenerator, null, null, null, null, null, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        final AppUser headOfficeUser = mock(AppUser.class, Answers.RETURNS_DEEP_STUBS);
        when(headOfficeUser.getOffice().getHierarchy()).thenReturn(".");
        when(context.authenticatedUser()).thenReturn(headOfficeUser);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        jdbcTemplate.update(
                "insert into m_portfolio_command_source (id, action_name, entity_name, office_id, resource_id, api_get_url, "
                        + "command_as_json, maker_id, made_on_date, made_on_date_utc, status, idempotency_key) "
                        + "values (?, 'CREATE', 'OFFICE', 1, 1, '/offices/1', '{}', 1, '2026-01-10 04:30:00', '2026-01-10 04:30:00', 1, ?)",
                AUDIT_ID, "audit-database-test");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_portfolio_command_source where id = ?", AUDIT_ID);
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
        assertThrows(CommandNotFoundException.class, () -> auditReadPlatformService.retrieveAuditEntry(AUDIT_ID + 1));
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
}
