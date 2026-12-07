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
package org.apache.fineract.infrastructure.event.external.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.JdbcTemplateFactory;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/** Not transactional on purpose: the validation runs at startup, outside a transaction. */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class ExternalEventConfigurationsDatabaseTest extends QuerydslDatabaseTest {

    private static final FineractPlatformTenant TENANT = new FineractPlatformTenant(1L, "default", "Default Tenant", "Europe/Budapest",
            null);

    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;

    @Test
    void readsTheConfiguredEventTypesOutsideATransaction() {
        final JdbcTemplateFactory jdbcTemplateFactory = mock(JdbcTemplateFactory.class);
        when(jdbcTemplateFactory.create(any())).thenReturn(jdbcTemplate);
        final ExternalEventConfigurationValidationService service = new ExternalEventConfigurationValidationService(null,
                jdbcTemplateFactory, null, queryFactory);

        final List<String> eventTypes = service.getExternalEventConfigurationsForTenant(TENANT);

        final List<String> expected = jdbcTemplate.queryForList("select type from m_external_event_configuration", String.class);
        assertEquals(expected.stream().sorted().toList(), eventTypes.stream().sorted().toList());
        assertTrue(eventTypes.contains("LoanCreatedBusinessEvent"), "The seeded event types are missing");
    }
}
