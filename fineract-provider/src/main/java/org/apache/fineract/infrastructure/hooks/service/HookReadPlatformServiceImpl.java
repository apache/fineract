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

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.StringUtil;
import org.apache.fineract.infrastructure.hooks.api.HookApiConstants;
import org.apache.fineract.infrastructure.hooks.data.HookData;
import org.apache.fineract.infrastructure.hooks.data.HookDetailsData;
import org.apache.fineract.infrastructure.hooks.data.HookEntityData;
import org.apache.fineract.infrastructure.hooks.data.HookEventData;
import org.apache.fineract.infrastructure.hooks.data.HookFieldData;
import org.apache.fineract.infrastructure.hooks.data.HookGroupingData;
import org.apache.fineract.infrastructure.hooks.data.HookTemplateData;
import org.apache.fineract.infrastructure.hooks.domain.Hook;
import org.apache.fineract.infrastructure.hooks.domain.HookRepository;
import org.apache.fineract.infrastructure.hooks.exception.HookNotFoundException;
import org.apache.fineract.query.QMHook;
import org.apache.fineract.query.QMHookRegisteredEvents;
import org.apache.fineract.query.QMHookSchema;
import org.apache.fineract.query.QMHookTemplates;
import org.apache.fineract.query.QMPermission;
import org.apache.fineract.query.QMTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
@ConditionalOnMissingBean(value = HookReadPlatformService.class, ignored = HookReadPlatformServiceImpl.class)
public class HookReadPlatformServiceImpl implements HookReadPlatformService {

    private static final QMHookTemplates TEMPLATE = new QMHookTemplates("s");
    private static final QMHookSchema SCHEMA = new QMHookSchema("hs");
    private static final QMHook HOOK = new QMHook("h");
    private static final QMHookRegisteredEvents EVENT = new QMHookRegisteredEvents("re");
    private static final QMTemplate UGD_TEMPLATE = new QMTemplate("tp");
    private static final QMPermission PERMISSION = new QMPermission("p");

    protected final JdbcTemplate jdbcTemplate;
    protected final HookRepository hookRepository;
    protected final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public Collection<HookData> retrieveAllHooks() {
        final HookMapper rm = new HookMapper(jdbcTemplate, queryFactory);

        return queryFactory
                .select(HOOK.id, TEMPLATE.name, HOOK.name, HOOK.isActive, HOOK.createdDate, HOOK.lastmodifiedDate, HOOK.ugdTemplateId,
                        UGD_TEMPLATE.name)
                .from(HOOK).leftJoin(TEMPLATE).on(HOOK.templateId.eq(TEMPLATE.id)).leftJoin(UGD_TEMPLATE)
                .on(HOOK.ugdTemplateId.eq(UGD_TEMPLATE.id)).orderBy(HOOK.name.asc()).fetch().stream()
                .map(row -> mapTupleToHookData(rm, row)).toList();
    }

    private static HookData mapTupleToHookData(final HookMapper rm, final Tuple row) {
        // a hook without a UGD template keeps template id 0, as ResultSet#getLong returned it
        return rm.toHookData(row.get(HOOK.id), row.get(TEMPLATE.name), row.get(HOOK.name), Boolean.TRUE.equals(row.get(HOOK.isActive)),
                toLocalDate(row.get(HOOK.createdDate)), toLocalDate(row.get(HOOK.lastmodifiedDate)),
                Objects.requireNonNullElse(row.get(HOOK.ugdTemplateId), 0L), row.get(UGD_TEMPLATE.name));
    }

    private static LocalDate toLocalDate(final Timestamp timestamp) {
        return timestamp != null ? timestamp.toLocalDateTime().toLocalDate() : null;
    }

    @Override
    @Transactional(readOnly = true)
    public HookData retrieveHook(final Long hookId) {
        final Tuple row = queryFactory
                .select(HOOK.id, TEMPLATE.name, HOOK.name, HOOK.isActive, HOOK.createdDate, HOOK.lastmodifiedDate, HOOK.ugdTemplateId,
                        UGD_TEMPLATE.name)
                .from(HOOK).leftJoin(TEMPLATE).on(HOOK.templateId.eq(TEMPLATE.id)).leftJoin(UGD_TEMPLATE)
                .on(HOOK.ugdTemplateId.eq(UGD_TEMPLATE.id)).where(HOOK.id.eq(hookId)).fetchOne();
        if (row == null) {
            throw new HookNotFoundException(hookId);
        }

        return mapTupleToHookData(new HookMapper(jdbcTemplate, queryFactory), row);
    }

    @Override
    @Cacheable(value = "hooks", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('HK|' + #entityName + '|' + #actionName)")
    public List<Hook> retrieveHooksByEvent(final String entityName, final String actionName) {
        return hookRepository.findAllHooksListeningToEvent(entityName, actionName);
    }

    @Override
    @Transactional(readOnly = true)
    public HookDetailsData retrieveNewHookDetails(final String templateName) {
        final TemplateMapper rm = new TemplateMapper(queryFactory);
        final String sql;
        List<HookTemplateData> templateData;

        if (templateName == null) {
            sql = "select " + rm.schema() + " order by s.name";
            templateData = jdbcTemplate.query(sql, rm); // NOSONAR
        } else {
            sql = "select " + rm.schema() + " where s.name = ? order by s.name";
            templateData = jdbcTemplate.query(sql, rm, templateName); // NOSONAR
        }

        final List<HookGroupingData> events = getTemplateForEvents();

        return HookDetailsData.builder().templates(templateData).groupings(events).build();
    }

    private List<HookGroupingData> getTemplateForEvents() {
        final List<Tuple> rows = queryFactory.select(PERMISSION.grouping, PERMISSION.entityName, PERMISSION.actionName).from(PERMISSION)
                .where(PERMISSION.actionName.notLike("%CHECKER%"), PERMISSION.actionName.notLike("%READ%"))
                .orderBy(PERMISSION.grouping.asc(), PERMISSION.entityName.asc()).fetch();

        final Map<String, Map<String, List<String>>> groupToEntityMapping = new HashMap<>();
        for (final Tuple row : rows) {
            final String groupingName = row.get(PERMISSION.grouping);
            final String entityName = row.get(PERMISSION.entityName);
            final String actionName = row.get(PERMISSION.actionName);
            groupToEntityMapping.computeIfAbsent(groupingName, k -> new HashMap<>()).computeIfAbsent(entityName, k -> new ArrayList<>())
                    .add(actionName);
        }

        final List<HookGroupingData> groupings = new ArrayList<>();
        for (final Map.Entry<String, Map<String, List<String>>> groupingEntry : groupToEntityMapping.entrySet()) {
            final List<HookEntityData> entities = new ArrayList<>();
            for (final Map.Entry<String, List<String>> entityEntry : groupingEntry.getValue().entrySet()) {
                final List<String> actions = new ArrayList<>(entityEntry.getValue());
                Collections.sort(actions);
                entities.add(HookEntityData.builder().name(entityEntry.getKey()).actions(actions).build());
            }
            entities.sort(Comparator.comparing(HookEntityData::getName));
            groupings.add(HookGroupingData.builder().name(groupingEntry.getKey()).entities(entities).build());
        }

        groupings.sort(Comparator.comparing(HookGroupingData::getName));
        return groupings;
    }

    @RequiredArgsConstructor
    private static final class HookMapper {

        private final JdbcTemplate jdbcTemplate;
        private final SQLQueryFactory queryFactory;

        private HookData toHookData(final Long id, final String name, final String displayname, final boolean isActive,
                final LocalDate createdAt, final LocalDate updatedAt, final Long templateId, final String templateName) {
            final List<HookEventData> registeredEvents = retrieveEvents(id);
            final List<HookFieldData> config = retrieveConfig(id);

            return HookData.builder().id(id).name(name).displayName(displayname).isActive(isActive).createdAt(createdAt)
                    .updatedAt(updatedAt).templateId(templateId).events(registeredEvents).config(config).templateName(templateName).build();
        }

        private List<HookEventData> retrieveEvents(final Long hookId) {
            return queryFactory.select(EVENT.actionName, EVENT.entityName).from(HOOK).innerJoin(EVENT).on(HOOK.id.eq(EVENT.hookId))
                    .where(HOOK.id.eq(hookId)).fetch().stream()
                    .map(row -> HookEventData.instance(row.get(EVENT.actionName), row.get(EVENT.entityName))).toList();
        }

        private List<HookFieldData> retrieveConfig(final Long hookId) {

            final HookConfigMapper rm = new HookConfigMapper();
            final String sql = "select " + rm.schema() + " where h.id= ? order by hc.field_name";

            return jdbcTemplate.query(sql, rm, hookId); // NOSONAR
        }
    }

    private static final class HookConfigMapper implements RowMapper<HookFieldData> {

        private String schema() {
            return " hc.field_name, hc.field_value from m_hook h inner join m_hook_configuration hc on h.id = hc.hook_id ";
        }

        @Override
        public HookFieldData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            final String fieldName = rs.getString("field_name");
            final String fieldValue = rs.getString("field_value");
            return HookFieldData.fromConfig(fieldName, maskSecret(fieldName, fieldValue));
        }
    }

    @RequiredArgsConstructor
    private static final class TemplateMapper implements RowMapper<HookTemplateData> {

        private final SQLQueryFactory queryFactory;

        private String schema() {
            return " s.id, s.name from m_hook_templates s ";
        }

        @Override
        public HookTemplateData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final String name = rs.getString("name");
            final List<HookFieldData> schema = retrieveSchema(id);

            return HookTemplateData.instance(id, name, schema);
        }

        private List<HookFieldData> retrieveSchema(final Long templateId) {
            return queryFactory.select(SCHEMA.fieldType, SCHEMA.fieldName, SCHEMA.placeholder, SCHEMA.optional).from(TEMPLATE)
                    .innerJoin(SCHEMA).on(TEMPLATE.id.eq(SCHEMA.hookTemplateId)).where(TEMPLATE.id.eq(templateId.intValue()))
                    .orderBy(SCHEMA.fieldName.asc()).fetch().stream().map(row -> HookFieldData.fromSchema(row.get(SCHEMA.fieldType),
                            row.get(SCHEMA.fieldName), row.get(SCHEMA.optional), row.get(SCHEMA.placeholder)))
                    .toList();
        }
    }

    static String maskSecret(final String fieldName, final String fieldValue) {
        return fieldValue != null && HookApiConstants.isSecretField(fieldName) ? StringUtil.maskValue(fieldValue) : fieldValue;
    }

}
