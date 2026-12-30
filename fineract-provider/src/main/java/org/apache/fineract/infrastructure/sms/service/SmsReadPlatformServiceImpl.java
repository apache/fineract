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
package org.apache.fineract.infrastructure.sms.service;

import com.google.common.base.Splitter;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import jakarta.annotation.PostConstruct;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.sms.data.SmsData;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageEnumerations;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageStatusType;
import org.apache.fineract.infrastructure.sms.exception.SmsNotFoundException;
import org.apache.fineract.query.QSmsCampaign;
import org.apache.fineract.query.QSmsMessagesOutbound;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SmsReadPlatformServiceImpl implements SmsReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private SmsMapper smsRowMapper;
    private final SQLQueryFactory sqlQueryFactory;
    private static final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
    private static final QSmsCampaign smc = new QSmsCampaign("smc");

    /**
     * What each supported {@code orderBy} value of {@link #retrieveSmsByStatus} sorts on. Both the column names and the
     * aliases of the former native query are accepted, in any case, as before.
     */
    private static final Map<String, Expression<?>> ORDER_BY_COLUMNS = Map.ofEntries(Map.entry("id", smo.id),
            Map.entry("group_id", smo.groupId), Map.entry("groupid", smo.groupId), Map.entry("client_id", smo.clientId),
            Map.entry("clientid", smo.clientId), Map.entry("staff_id", smo.staffId), Map.entry("staffid", smo.staffId),
            Map.entry("status_enum", smo.statusEnum), Map.entry("statusid", smo.statusEnum), Map.entry("mobile_no", smo.mobileNo),
            Map.entry("mobileno", smo.mobileNo), Map.entry("message", smo.message), Map.entry("campaign_id", smo.campaignId),
            Map.entry("external_id", smo.externalId), Map.entry("submittedon_date", smo.submittedonDate),
            Map.entry("delivered_on_date", smo.deliveredOnDate), Map.entry("provider_id", smc.providerId),
            Map.entry("providerid", smc.providerId), Map.entry("smc.provider_id", smc.providerId),
            Map.entry("campaign_name", smc.campaignName), Map.entry("campaignname", smc.campaignName),
            Map.entry("smc.campaign_name", smc.campaignName));

    @PostConstruct
    public void init() {
        this.smsRowMapper = new SmsMapper();
    }

    private static final class SmsMapper implements RowMapper<SmsData> {

        private static final String SMS_SCHEMA = """
                 smo.id as id,
                smo.group_id as groupId,
                smo.client_id as clientId,
                smo.staff_id as staffId,
                smo.status_enum as statusId,
                smo.mobile_no as mobileNo,
                smo.message as message,
                smc.provider_id as providerId,
                smc.campaign_name as campaignName
                from sms_messages_outbound smo
                join sms_campaign smc on smc.id = smo.campaign_id\s""";

        SmsMapper() {}

        private String schema() {
            return SMS_SCHEMA;
        }

        private String tableName() {
            return "sms_messages_outbound";
        }

        @Override
        public SmsData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = JdbcSupport.getLong(rs, "id");
            final Long groupId = JdbcSupport.getLong(rs, "groupId");
            final Long clientId = JdbcSupport.getLong(rs, "clientId");
            final Long staffId = JdbcSupport.getLong(rs, "staffId");

            final String mobileNo = rs.getString("mobileNo");
            final String message = rs.getString("message");

            final Integer statusId = JdbcSupport.getInteger(rs, "statusId");
            final EnumOptionData status = SmsMessageEnumerations.status(statusId);

            final Long providerId = JdbcSupport.getLong(rs, "providerId");

            final String campaignName = rs.getString("campaignName");

            return SmsData.instance(id, groupId, clientId, staffId, status, mobileNo, message, providerId, campaignName);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<SmsData> retrieveAll() {
        return selectSms(smo, smc).fetch().stream().map(row -> mapSms(row, smo, smc)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SmsData retrieveOne(final Long resourceId) {
        Tuple result = selectSms(smo, smc).where(smo.id.eq(resourceId)).fetchOne();

        if (result == null) {
            throw new SmsNotFoundException(resourceId);
        }
        return mapSms(result, smo, smc);
    }

    @Override
    public List<SmsData> retrieveAllPending(final Long campaignId, final Integer limit) {
        final String sqlPlusLimit = limit > 0 ? " " + sqlGenerator.limit(limit) : "";
        String sql = "select " + this.smsRowMapper.schema() + " where smo.status_enum = ?";
        List<Object> params = new ArrayList<>();
        params.add(SmsMessageStatusType.PENDING.getValue());

        if (campaignId != null) {
            sql += " and smo.campaign_id = ?";
            params.add(campaignId);
        }

        sql += sqlPlusLimit;

        return this.jdbcTemplate.query(sql, this.smsRowMapper, params.toArray()); // NOSONAR
    }

    @Override
    @Transactional(readOnly = true)
    public List<SmsData> retrieveAllSent(final Integer limit) {
        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final QSmsCampaign smc = new QSmsCampaign("smc");
        final SQLQuery<Tuple> query = selectSms(smo, smc).where(
                smo.statusEnum.in(SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue(), SmsMessageStatusType.SENT.getValue()));
        if (limit > 0) {
            query.limit(limit);
        }
        return query.fetch().stream().map(row -> mapSms(row, smo, smc)).toList();
    }

    @Override
    public List<Long> retrieveExternalIdsOfAllSent(final Integer limit) {
        final String sqlPlusLimit = limit > 0 ? " " + sqlGenerator.limit(limit) : "";
        final String sql = "select external_id from " + this.smsRowMapper.tableName() + " where status_enum = "
                + SmsMessageStatusType.SENT.getValue() + sqlPlusLimit;

        return this.jdbcTemplate.queryForList(sql, Long.class); // NOSONAR
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Long> retrieveAllWaitingForDeliveryReport(final Integer limit) {
        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final BooleanExpression waitingForDeliveryReport = smo.statusEnum.eq(SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue());
        final SQLQuery<Long> query = this.sqlQueryFactory.select(smo.id).from(smo).where(waitingForDeliveryReport);
        final boolean hasLimit = limit != null && limit > 0;
        if (hasLimit) {
            query.limit(limit);
        }

        final List<Long> ids = query.fetch();
        // A page that is not full already holds every matching row, so counting them again is not needed.
        if (!hasLimit || ids.size() < limit) {
            return new Page<>(ids, ids.size());
        }
        final Long totalFilteredRecords = this.sqlQueryFactory.select(smo.id.count()).from(smo).where(waitingForDeliveryReport).fetchOne();
        return new Page<>(ids, totalFilteredRecords == null ? 0 : totalFilteredRecords.intValue());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> retrieveAllPending(final Integer limit) {
        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final SQLQuery<String> query = this.sqlQueryFactory.select(smo.externalId).from(smo)
                .where(smo.statusEnum.eq(SmsMessageStatusType.PENDING.getValue()));
        if (limit != null && limit > 0) {
            query.limit(limit);
        }

        return query.fetch().stream().map(externalId -> externalId == null ? null : Long.valueOf(externalId)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SmsData> retrieveAllDelivered(final Integer limit) {
        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final QSmsCampaign smc = new QSmsCampaign("smc");
        final SQLQuery<Tuple> query = selectSms(smo, smc).where(smo.statusEnum.eq(SmsMessageStatusType.DELIVERED.getValue()));
        if (limit != null && limit > 0) {
            query.limit(limit);
        }
        return query.fetch().stream().map(row -> mapSms(row, smo, smc)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SmsData> retrieveAllFailed(final Integer limit) {
        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final QSmsCampaign smc = new QSmsCampaign("smc");
        final SQLQuery<Tuple> query = selectSms(smo, smc).where(smo.statusEnum.eq(SmsMessageStatusType.FAILED.getValue()));
        if (limit > 0) {
            query.limit(limit);
        }

        return query.fetch().stream().map(row -> mapSms(row, smo, smc)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SmsData> retrieveSmsByStatus(final Long campaignId, final SearchParameters searchParameters, final Integer status,
            final LocalDate dateFrom, final LocalDate dateTo) {
        final BooleanBuilder filters = new BooleanBuilder(smo.campaignId.eq(campaignId));
        if (status != null) {
            filters.and(smo.statusEnum.eq(status));
        }
        if (dateFrom != null && dateTo != null) {
            filters.and(smo.submittedonDate.goe(Date.valueOf(dateFrom))).and(smo.submittedonDate.loe(Date.valueOf(dateTo)));
        }

        final SQLQuery<Tuple> query = selectSms(smo, smc).where(filters);
        if (searchParameters.hasOrderBy()) {
            query.orderBy(orderBy(searchParameters));
        } else {
            query.orderBy(smo.submittedonDate.asc(), smo.id.asc());
        }
        // as before, an offset is only applied together with a limit
        if (searchParameters.hasLimit()) {
            query.limit(searchParameters.getLimit());
            if (searchParameters.hasOffset()) {
                query.offset(searchParameters.getOffset());
            }
        }
        final List<SmsData> messages = query.fetch().stream().map(row -> mapSms(row, smo, smc)).toList();

        final Long total = this.sqlQueryFactory.select(smo.id.count()).from(smo).innerJoin(smc).on(smc.id.eq(smo.campaignId)).where(filters)
                .fetchOne();
        return new Page<>(messages, total == null ? 0 : Math.toIntExact(total));
    }

    /**
     * The requested order. As before, {@code orderBy} may name several columns and {@code sortOrder} applies to the
     * last one.
     */
    private static OrderSpecifier<?>[] orderBy(final SearchParameters searchParameters) {
        final List<String> names = Splitter.on(',').trimResults().splitToList(searchParameters.getOrderBy());
        final OrderSpecifier<?>[] specifiers = new OrderSpecifier<?>[names.size()];
        for (int i = 0; i < names.size(); i++) {
            final boolean descending = i == names.size() - 1 && "DESC".equalsIgnoreCase(searchParameters.getSortOrder());
            specifiers[i] = orderSpecifier(descending ? Order.DESC : Order.ASC, orderByColumn(names.get(i)));
        }
        return specifiers;
    }

    private static Expression<?> orderByColumn(final String name) {
        final String key = name.toLowerCase(Locale.ROOT);
        final Expression<?> column = ORDER_BY_COLUMNS.get(key.startsWith("smo.") ? key.substring("smo.".length()) : key);
        if (column == null) {
            throw new PlatformApiDataValidationException(List.of(ApiParameterError.parameterError(
                    "validation.msg.sms.orderBy.value.is.not.supported", "The orderBy value '" + name
                            + "' is not supported. The supported orderBy values are " + new TreeSet<>(ORDER_BY_COLUMNS.keySet()),
                    "orderBy", name)));
        }
        return column;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static OrderSpecifier<?> orderSpecifier(final Order order, final Expression<?> column) {
        return new OrderSpecifier(order, column);
    }

    private SQLQuery<Tuple> selectSms(final QSmsMessagesOutbound smo, final QSmsCampaign smc) {
        return this.sqlQueryFactory.select(smo.id, smo.groupId, smo.clientId, smo.staffId, smo.statusEnum, smo.mobileNo, smo.message,
                smc.providerId, smc.campaignName).from(smo).innerJoin(smc).on(smc.id.eq(smo.campaignId));
    }

    private static SmsData mapSms(final Tuple row, final QSmsMessagesOutbound smo, final QSmsCampaign smc) {
        return SmsData.instance(row.get(smo.id), row.get(smo.groupId), row.get(smo.clientId), row.get(smo.staffId),
                SmsMessageEnumerations.status(row.get(smo.statusEnum)), row.get(smo.mobileNo), row.get(smo.message),
                row.get(smc.providerId), row.get(smc.campaignName));
    }

}
