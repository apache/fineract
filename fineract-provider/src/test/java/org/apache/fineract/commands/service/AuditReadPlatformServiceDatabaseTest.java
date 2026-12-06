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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.exception.CommandNotFoundException;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link AuditReadPlatformService#retrieveAuditEntry} through the Spring proxy against a real database, so the
 * query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(AuditReadPlatformServiceDatabaseTest.ServiceConfiguration.class)
class AuditReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long AUDIT_ID = 990_001L;

    private final JdbcTemplate jdbcTemplate;
    private final AuditReadPlatformService auditReadPlatformService;

    @Configuration
    static class ServiceConfiguration {

        @Bean
        AuditReadPlatformService auditReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            final AppUser headOfficeUser = mock(AppUser.class, Answers.RETURNS_DEEP_STUBS);
            when(headOfficeUser.getOffice().getHierarchy()).thenReturn(".");
            final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
            when(context.authenticatedUser()).thenReturn(headOfficeUser);
            return new AuditReadPlatformServiceImpl(jdbcTemplate, context, new FromJsonHelper(), null, null, null, null, null, null, null,
                    null, null, null, null, null, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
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
}
