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

import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.hooks.data.HookData;
import org.apache.fineract.infrastructure.hooks.data.HookDetailsData;
import org.apache.fineract.infrastructure.hooks.data.HookEventData;
import org.apache.fineract.infrastructure.hooks.data.HookFieldData;
import org.apache.fineract.infrastructure.hooks.data.HookGroupingData;
import org.apache.fineract.infrastructure.hooks.data.HookTemplateData;
import org.apache.fineract.infrastructure.hooks.domain.Hook;
import org.apache.fineract.infrastructure.hooks.domain.HookEventResultSetExtractor;
import org.apache.fineract.infrastructure.hooks.domain.HookRepository;
import org.apache.fineract.infrastructure.hooks.exception.HookNotFoundException;
import org.apache.fineract.query.QMHook;
import org.apache.fineract.query.QMHookSchema;
import org.apache.fineract.query.QMHookTemplates;
import org.apache.fineract.query.QMTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.EmptyResultDataAccessException;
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
    private static final QMTemplate UGD_TEMPLATE = new QMTemplate("tp");

    protected final JdbcTemplate jdbcTemplate;
    protected final HookRepository hookRepository;
    protected final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public Collection<HookData> retrieveAllHooks() {
        final HookMapper rm = new HookMapper(jdbcTemplate);

        return queryFactory
                .select(HOOK.id, TEMPLATE.name, HOOK.name, HOOK.isActive, HOOK.createdDate, HOOK.lastmodifiedDate, HOOK.ugdTemplateId,
                        UGD_TEMPLATE.name)
                .from(HOOK).leftJoin(TEMPLATE).on(HOOK.templateId.eq(TEMPLATE.id)).leftJoin(UGD_TEMPLATE)
                .on(HOOK.ugdTemplateId.eq(UGD_TEMPLATE.id)).orderBy(HOOK.name.asc()).fetch().stream()
                // a hook without a UGD template keeps template id 0, as ResultSet#getLong returned it
                .map(row -> rm.toHookData(row.get(HOOK.id), row.get(TEMPLATE.name), row.get(HOOK.name),
                        Boolean.TRUE.equals(row.get(HOOK.isActive)), toLocalDate(row.get(HOOK.createdDate)),
                        toLocalDate(row.get(HOOK.lastmodifiedDate)), Objects.requireNonNullElse(row.get(HOOK.ugdTemplateId), 0L),
                        row.get(UGD_TEMPLATE.name)))
                .toList();
    }

    private static LocalDate toLocalDate(final Timestamp timestamp) {
        return timestamp != null ? timestamp.toLocalDateTime().toLocalDate() : null;
    }

    @Override
    public HookData retrieveHook(final Long hookId) {
        try {
            final HookMapper rm = new HookMapper(jdbcTemplate);
            final String sql = "select " + rm.schema() + " where h.id = ?";

            return jdbcTemplate.queryForObject(sql, rm, hookId); // NOSONAR
        } catch (final EmptyResultDataAccessException e) {
            throw new HookNotFoundException(hookId, e);
        }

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
        final String sql = "select p.grouping, p.entity_name, p.action_name from m_permission p "
                + " where p.action_name NOT LIKE '%CHECKER%' AND p.action_name NOT LIKE '%READ%' " + " order by p.grouping, p.entity_name ";
        final HookEventResultSetExtractor extractor = new HookEventResultSetExtractor();
        return jdbcTemplate.query(sql, extractor);
    }

    @RequiredArgsConstructor
    private static final class HookMapper implements RowMapper<HookData> {

        private final JdbcTemplate jdbcTemplate;

        private String schema() {
            return " h.id, s.name as name, h.name as display_name, h.is_active, h.created_date,"
                    + " h.lastmodified_date, h.ugd_template_id, tp.name as ugd_template_name, "
                    + "h.ugd_template_id from m_hook h left join m_hook_templates s on h.template_id = s.id"
                    + " left join m_template tp on h.ugd_template_id = tp.id";
        }

        @Override
        public HookData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final String name = rs.getString("name");
            final String displayname = rs.getString("display_name");
            final boolean isActive = rs.getBoolean("is_active");
            final LocalDate createdAt = JdbcSupport.getLocalDate(rs, "created_date");
            final LocalDate updatedAt = JdbcSupport.getLocalDate(rs, "lastmodified_date");
            final Long templateId = rs.getLong("ugd_template_id");
            final String templateName = rs.getString("ugd_template_name");
            return toHookData(id, name, displayname, isActive, createdAt, updatedAt, templateId, templateName);
        }

        private HookData toHookData(final Long id, final String name, final String displayname, final boolean isActive,
                final LocalDate createdAt, final LocalDate updatedAt, final Long templateId, final String templateName) {
            final List<HookEventData> registeredEvents = retrieveEvents(id);
            final List<HookFieldData> config = retrieveConfig(id);

            return HookData.builder().id(id).name(name).displayName(displayname).isActive(isActive).createdAt(createdAt)
                    .updatedAt(updatedAt).templateId(templateId).events(registeredEvents).config(config).templateName(templateName).build();
        }

        private List<HookEventData> retrieveEvents(final Long hookId) {

            final HookEventMapper rm = new HookEventMapper();
            final String sql = "select " + rm.schema() + " where h.id= ?";

            return jdbcTemplate.query(sql, rm, hookId); // NOSONAR
        }

        private List<HookFieldData> retrieveConfig(final Long hookId) {

            final HookConfigMapper rm = new HookConfigMapper();
            final String sql = "select " + rm.schema() + " where h.id= ? order by hc.field_name";

            return jdbcTemplate.query(sql, rm, hookId); // NOSONAR
        }
    }

    private static final class HookEventMapper implements RowMapper<HookEventData> {

        private String schema() {
            return " re.action_name, re.entity_name from m_hook h inner join m_hook_registered_events re on h.id = re.hook_id ";
        }

        @Override
        public HookEventData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            final String actionName = rs.getString("action_name");
            final String entityName = rs.getString("entity_name");
            return HookEventData.instance(actionName, entityName);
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
            return HookFieldData.fromConfig(fieldName, fieldValue);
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

}
