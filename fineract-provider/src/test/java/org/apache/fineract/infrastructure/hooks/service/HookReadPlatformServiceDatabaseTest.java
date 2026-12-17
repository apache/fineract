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
package org.apache.fineract.infrastructure.hooks.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.hooks.data.HookDetailsData;
import org.apache.fineract.infrastructure.hooks.data.HookFieldData;
import org.apache.fineract.infrastructure.hooks.data.HookTemplateData;
import org.apache.fineract.infrastructure.hooks.domain.HookRepository;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link HookReadPlatformService#retrieveNewHookDetails} through the Spring proxy against a real database, so the
 * query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(HookReadPlatformServiceDatabaseTest.TestConfig.class)
class HookReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final int TEST_TEMPLATE_ID = 30_001;
    private static final int EMPTY_TEMPLATE_ID = 30_002;
    // the template schema query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SCHEMA_SQL = "select hs.field_type, hs.field_name, hs.placeholder, hs.optional from m_hook_templates s "
            + " inner join m_hook_schema hs on s.id = hs.hook_template_id where s.id= ? order by hs.field_name ";

    private final JdbcTemplate jdbcTemplate;
    private final HookReadPlatformService hookReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it
    @Configuration
    static class TestConfig {

        @Bean
        HookReadPlatformService hookReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            return new HookReadPlatformServiceImpl(jdbcTemplate, mock(HookRepository.class), queryFactory);
        }
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_hook_schema where hook_template_id in (?, ?)", TEST_TEMPLATE_ID, EMPTY_TEMPLATE_ID);
        jdbcTemplate.update("delete from m_hook_templates where id in (?, ?)", TEST_TEMPLATE_ID, EMPTY_TEMPLATE_ID);
    }

    @Test
    void listsTheSameSchemaAsTheNativeQueryForEverySeededTemplate() {
        final List<HookTemplateData> templates = hookReadPlatformService.retrieveNewHookDetails(null).getTemplates();

        assertThat(templates).extracting(HookTemplateData::getName).contains("Web", "SMS Bridge", "Elastic Search", "Message Gateway");
        for (HookTemplateData template : templates) {
            final List<HookFieldData> expected = jdbcTemplate.query(NATIVE_SCHEMA_SQL,
                    (rs, rowNum) -> HookFieldData.fromSchema(rs.getString("field_type"), rs.getString("field_name"),
                            rs.getBoolean("optional"), rs.getString("placeholder")),
                    template.getId());
            assertThat(expected).as(template.getName()).isNotEmpty();
            assertThat(template.getSchema()).as(template.getName()).usingRecursiveFieldByFieldElementComparator()
                    .containsExactlyElementsOf(expected);
        }
    }

    @Test
    void mapsEachFieldOfTheNamedTemplateInFieldNameOrder() {
        jdbcTemplate.update("insert into m_hook_templates (id, name) values (?, 'Schema test')", TEST_TEMPLATE_ID);
        insertField(30_001, "url", "string", false, "https://example.org");
        insertField(30_002, "apiKey", "string", true, null);

        final HookDetailsData details = hookReadPlatformService.retrieveNewHookDetails("Schema test");

        assertEquals(1, details.getTemplates().size());
        final List<HookFieldData> schema = details.getTemplates().get(0).getSchema();
        assertEquals(List.of("apiKey", "url"), schema.stream().map(HookFieldData::getFieldName).toList());
        assertEquals("string", schema.get(0).getFieldType());
        assertEquals(Boolean.TRUE, schema.get(0).getOptional());
        assertNull(schema.get(0).getPlaceholder());
        assertEquals(Boolean.FALSE, schema.get(1).getOptional());
        assertEquals("https://example.org", schema.get(1).getPlaceholder());
    }

    @Test
    void listsAnEmptySchemaForATemplateWithoutFields() {
        jdbcTemplate.update("insert into m_hook_templates (id, name) values (?, 'Empty schema test')", EMPTY_TEMPLATE_ID);

        final HookDetailsData details = hookReadPlatformService.retrieveNewHookDetails("Empty schema test");

        assertEquals(1, details.getTemplates().size());
        assertEquals(List.of(), details.getTemplates().get(0).getSchema());
    }

    private void insertField(final int id, final String name, final String type, final boolean optional, final String placeholder) {
        jdbcTemplate.update(
                "insert into m_hook_schema (id, hook_template_id, field_type, field_name, placeholder, optional) values (?, ?, ?, ?, ?, ?)",
                id, TEST_TEMPLATE_ID, type, name, placeholder, optional);
    }
}
