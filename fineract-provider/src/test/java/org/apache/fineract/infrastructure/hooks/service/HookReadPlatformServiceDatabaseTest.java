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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.hooks.data.HookData;
import org.apache.fineract.infrastructure.hooks.data.HookDetailsData;
import org.apache.fineract.infrastructure.hooks.data.HookEntityData;
import org.apache.fineract.infrastructure.hooks.data.HookEventData;
import org.apache.fineract.infrastructure.hooks.data.HookFieldData;
import org.apache.fineract.infrastructure.hooks.data.HookGroupingData;
import org.apache.fineract.infrastructure.hooks.data.HookTemplateData;
import org.apache.fineract.infrastructure.hooks.domain.HookRepository;
import org.apache.fineract.infrastructure.hooks.exception.HookNotFoundException;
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
 * Runs {@link HookReadPlatformService#retrieveAllHooks} and {@link HookReadPlatformService#retrieveNewHookDetails}
 * through the Spring proxy against a real database, so the query factory's {@code SpringConnectionProvider} fails here,
 * as in production, if the method is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(HookReadPlatformServiceDatabaseTest.TestConfig.class)
class HookReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final int TEST_TEMPLATE_ID = 30_001;
    private static final int EMPTY_TEMPLATE_ID = 30_002;
    // the template list query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_TEMPLATES_SQL = "select s.id, s.name from m_hook_templates s order by s.name";
    // the template schema query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SCHEMA_SQL = "select hs.field_type, hs.field_name, hs.placeholder, hs.optional from m_hook_templates s "
            + " inner join m_hook_schema hs on s.id = hs.hook_template_id where s.id= ? order by hs.field_name ";

    private static final long UGD_TEMPLATE_ID = 30_101L;
    private static final long HOOK_WITH_UGD_TEMPLATE_ID = 30_101L;
    private static final long HOOK_WITHOUT_UGD_TEMPLATE_ID = 30_102L;
    // the hook list query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_HOOKS_SQL = "select h.id, s.name as name, h.name as display_name, h.is_active, h.created_date,"
            + " h.lastmodified_date, h.ugd_template_id, tp.name as ugd_template_name, "
            + "h.ugd_template_id from m_hook h left join m_hook_templates s on h.template_id = s.id"
            + " left join m_template tp on h.ugd_template_id = tp.id order by h.name";
    // the event template query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_EVENTS_SQL = "select p.grouping, p.entity_name, p.action_name from m_permission p "
            + " where p.action_name NOT LIKE '%CHECKER%' AND p.action_name NOT LIKE '%READ%' " + " order by p.grouping, p.entity_name ";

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
        jdbcTemplate.update("delete from m_hook_registered_events where hook_id in (?, ?)", HOOK_WITH_UGD_TEMPLATE_ID,
                HOOK_WITHOUT_UGD_TEMPLATE_ID);
        jdbcTemplate.update("delete from m_hook_configuration where hook_id in (?, ?)", HOOK_WITH_UGD_TEMPLATE_ID,
                HOOK_WITHOUT_UGD_TEMPLATE_ID);
        jdbcTemplate.update("delete from m_hook where id in (?, ?)", HOOK_WITH_UGD_TEMPLATE_ID, HOOK_WITHOUT_UGD_TEMPLATE_ID);
        jdbcTemplate.update("delete from m_template where id = ?", UGD_TEMPLATE_ID);
        jdbcTemplate.update("delete from m_hook_schema where hook_template_id in (?, ?)", TEST_TEMPLATE_ID, EMPTY_TEMPLATE_ID);
        jdbcTemplate.update("delete from m_hook_templates where id in (?, ?)", TEST_TEMPLATE_ID, EMPTY_TEMPLATE_ID);
    }

    @Test
    void listsTheSameHooksAsTheNativeQuery() {
        insertHooks();

        final List<HookData> expected = jdbcTemplate.query(NATIVE_HOOKS_SQL,
                (rs, rowNum) -> HookData.builder().id(rs.getLong("id")).name(rs.getString("name")).displayName(rs.getString("display_name"))
                        .isActive(rs.getBoolean("is_active")).createdAt(JdbcSupport.getLocalDate(rs, "created_date"))
                        .updatedAt(JdbcSupport.getLocalDate(rs, "lastmodified_date")).templateId(rs.getLong("ugd_template_id"))
                        .templateName(rs.getString("ugd_template_name")).build());

        assertThat(expected).extracting(HookData::getId).contains(HOOK_WITH_UGD_TEMPLATE_ID, HOOK_WITHOUT_UGD_TEMPLATE_ID);
        assertThat(hookReadPlatformService.retrieveAllHooks()).usingRecursiveFieldByFieldElementComparatorIgnoringFields("events", "config")
                .containsExactlyElementsOf(expected);
    }

    @Test
    void mapsEachHookWithItsEventsAndConfigurationInNameOrder() {
        insertHooks();

        final List<HookData> hooks = hookReadPlatformService.retrieveAllHooks().stream()
                .filter(hook -> hook.getDisplayName().startsWith("Hook test ")).toList();

        assertEquals(List.of("Hook test A", "Hook test B"), hooks.stream().map(HookData::getDisplayName).toList());

        final HookData withoutUgdTemplate = hooks.get(0);
        assertEquals(HOOK_WITHOUT_UGD_TEMPLATE_ID, withoutUgdTemplate.getId());
        assertEquals("Web", withoutUgdTemplate.getName());
        assertEquals(Boolean.FALSE, withoutUgdTemplate.getIsActive());
        assertNull(withoutUgdTemplate.getCreatedAt());
        assertNull(withoutUgdTemplate.getUpdatedAt());
        // as before, a hook without a UGD template reports template id 0
        assertEquals(0L, withoutUgdTemplate.getTemplateId());
        assertNull(withoutUgdTemplate.getTemplateName());
        assertEquals(List.of(), withoutUgdTemplate.getEvents());
        assertEquals(List.of(), withoutUgdTemplate.getConfig());

        final HookData withUgdTemplate = hooks.get(1);
        assertEquals(HOOK_WITH_UGD_TEMPLATE_ID, withUgdTemplate.getId());
        assertEquals("Web", withUgdTemplate.getName());
        assertEquals(Boolean.TRUE, withUgdTemplate.getIsActive());
        assertEquals(LocalDate.of(2026, 1, 2), withUgdTemplate.getCreatedAt());
        assertEquals(LocalDate.of(2026, 3, 4), withUgdTemplate.getUpdatedAt());
        assertEquals(UGD_TEMPLATE_ID, withUgdTemplate.getTemplateId());
        assertEquals("Hook test UGD", withUgdTemplate.getTemplateName());
        assertThat(withUgdTemplate.getEvents()).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(HookEventData.instance("CREATE", "CLIENT"));
        assertThat(withUgdTemplate.getConfig()).usingRecursiveFieldByFieldElementComparator().containsExactly(
                HookFieldData.fromConfig("Content Type", "json"), HookFieldData.fromConfig("Payload URL", "https://example.org"));
    }

    @Test
    void retrievesHookByIdAndThrowsWhenMissing() {
        insertHooks();

        final HookData withUgdTemplate = hookReadPlatformService.retrieveHook(HOOK_WITH_UGD_TEMPLATE_ID);
        assertEquals(HOOK_WITH_UGD_TEMPLATE_ID, withUgdTemplate.getId());
        assertEquals("Hook test B", withUgdTemplate.getDisplayName());
        assertEquals(UGD_TEMPLATE_ID, withUgdTemplate.getTemplateId());
        assertEquals("Hook test UGD", withUgdTemplate.getTemplateName());
        assertThat(withUgdTemplate.getEvents()).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(HookEventData.instance("CREATE", "CLIENT"));
        assertThat(withUgdTemplate.getConfig()).usingRecursiveFieldByFieldElementComparator().containsExactly(
                HookFieldData.fromConfig("Content Type", "json"), HookFieldData.fromConfig("Payload URL", "https://example.org"));

        final HookData withoutUgdTemplate = hookReadPlatformService.retrieveHook(HOOK_WITHOUT_UGD_TEMPLATE_ID);
        assertEquals(HOOK_WITHOUT_UGD_TEMPLATE_ID, withoutUgdTemplate.getId());
        assertEquals(0L, withoutUgdTemplate.getTemplateId());
        assertNull(withoutUgdTemplate.getTemplateName());

        assertThatThrownBy(() -> hookReadPlatformService.retrieveHook(999_999L)).isInstanceOf(HookNotFoundException.class);
    }

    @Test
    void retrievesOnlyEventsRegisteredForTheRequestedHook() {
        insertHooks();
        assertThat(hookReadPlatformService.retrieveHook(HOOK_WITHOUT_UGD_TEMPLATE_ID).getEvents()).isEmpty();

        jdbcTemplate.update("insert into m_hook_registered_events (hook_id, entity_name, action_name) values (?, 'LOAN', 'APPROVE')",
                HOOK_WITH_UGD_TEMPLATE_ID);
        jdbcTemplate.update("insert into m_hook_registered_events (hook_id, entity_name, action_name) values (?, 'CLIENT', 'UPDATE')",
                HOOK_WITHOUT_UGD_TEMPLATE_ID);

        assertThat(hookReadPlatformService.retrieveHook(HOOK_WITH_UGD_TEMPLATE_ID).getEvents())
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactlyInAnyOrder(HookEventData.instance("CREATE", "CLIENT"), HookEventData.instance("APPROVE", "LOAN"));
    }

    @Test
    void listsTheSameTemplatesAsTheNativeQueryInNameOrder() {
        final List<HookTemplateData> expected = jdbcTemplate.query(NATIVE_TEMPLATES_SQL,
                (rs, rowNum) -> HookTemplateData.instance(rs.getLong("id"), rs.getString("name"), List.of()));

        final List<HookTemplateData> actual = hookReadPlatformService.retrieveNewHookDetails(null).getTemplates();

        assertThat(actual).extracting(HookTemplateData::getName)
                .containsExactlyElementsOf(expected.stream().map(HookTemplateData::getName).toList());

        assertThat(actual).extracting(HookTemplateData::getId)
                .containsExactlyElementsOf(expected.stream().map(HookTemplateData::getId).toList());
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

    @Test
    void listsTheSameEventGroupingsAsTheNativeQuery() {
        final Map<String, Map<String, List<String>>> expectedMap = new HashMap<>();
        jdbcTemplate.query(NATIVE_EVENTS_SQL, rs -> {
            expectedMap.computeIfAbsent(rs.getString("grouping"), k -> new HashMap<>())
                    .computeIfAbsent(rs.getString("entity_name"), k -> new ArrayList<>()).add(rs.getString("action_name"));
        });
        final List<HookGroupingData> expected = new ArrayList<>();
        for (final Map.Entry<String, Map<String, List<String>>> groupEntry : expectedMap.entrySet()) {
            final List<HookEntityData> entities = new ArrayList<>();
            for (final Map.Entry<String, List<String>> entityEntry : groupEntry.getValue().entrySet()) {
                final List<String> actions = new ArrayList<>(entityEntry.getValue());
                Collections.sort(actions);
                entities.add(HookEntityData.builder().name(entityEntry.getKey()).actions(actions).build());
            }
            entities.sort(Comparator.comparing(HookEntityData::getName));
            expected.add(HookGroupingData.builder().name(groupEntry.getKey()).entities(entities).build());
        }
        expected.sort(Comparator.comparing(HookGroupingData::getName));

        final List<HookGroupingData> actual = hookReadPlatformService.retrieveNewHookDetails(null).getGroupings();

        assertThat(actual).isNotEmpty();
        assertThat(actual).usingRecursiveFieldByFieldElementComparator().containsExactlyElementsOf(expected);
        assertThat(actual).flatExtracting(HookGroupingData::getEntities).flatExtracting(HookEntityData::getActions)
                .noneMatch(action -> action.contains("CHECKER") || action.contains("READ"));
    }

    private void insertHooks() {
        final Integer webTemplateId = jdbcTemplate.queryForObject("select id from m_hook_templates where name = 'Web'", Integer.class);
        jdbcTemplate.update("insert into m_template (id, name, text) values (?, 'Hook test UGD', 'text')", UGD_TEMPLATE_ID);
        jdbcTemplate.update(
                "insert into m_hook (id, template_id, is_active, name, created_date, lastmodified_date, ugd_template_id)"
                        + " values (?, ?, ?, 'Hook test B', ?, ?, ?)",
                HOOK_WITH_UGD_TEMPLATE_ID, webTemplateId, true, Timestamp.valueOf("2026-01-02 10:15:30"),
                Timestamp.valueOf("2026-03-04 23:59:59"), UGD_TEMPLATE_ID);
        jdbcTemplate.update("insert into m_hook (id, template_id, is_active, name) values (?, ?, ?, 'Hook test A')",
                HOOK_WITHOUT_UGD_TEMPLATE_ID, webTemplateId, false);
        jdbcTemplate.update("insert into m_hook_registered_events (hook_id, entity_name, action_name) values (?, 'CLIENT', 'CREATE')",
                HOOK_WITH_UGD_TEMPLATE_ID);
        jdbcTemplate.update(
                "insert into m_hook_configuration (hook_id, field_type, field_name, field_value) values (?, 'string', 'Payload URL', 'https://example.org')",
                HOOK_WITH_UGD_TEMPLATE_ID);
        jdbcTemplate.update(
                "insert into m_hook_configuration (hook_id, field_type, field_name, field_value) values (?, 'string', 'Content Type', 'json')",
                HOOK_WITH_UGD_TEMPLATE_ID);
    }

    private void insertField(final int id, final String name, final String type, final boolean optional, final String placeholder) {
        jdbcTemplate.update(
                "insert into m_hook_schema (id, hook_template_id, field_type, field_name, placeholder, optional) values (?, ?, ?, ?, ?, ?)",
                id, TEST_TEMPLATE_ID, type, name, placeholder, optional);
    }
}
