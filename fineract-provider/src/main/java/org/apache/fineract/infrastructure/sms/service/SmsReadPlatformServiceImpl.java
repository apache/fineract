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

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import jakarta.annotation.PostConstruct;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.infrastructure.sms.data.SmsData;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageEnumerations;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageStatusType;
import org.apache.fineract.infrastructure.sms.exception.SmsNotFoundException;
import org.apache.fineract.query.QSmsCampaign;
import org.apache.fineract.query.QSmsMessagesOutbound;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SmsReadPlatformServiceImpl implements SmsReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final PaginationHelper paginationHelper;
    private final ColumnValidator columnValidator;
    private final SqlValidator sqlValidator;
    private SmsMapper smsRowMapper;
    private final SQLQueryFactory sqlQueryFactory;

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

        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final QSmsCampaign smc = new QSmsCampaign("smc");

        return selectSms(smo, smc).fetch().stream().map(row -> mapSms(row, smo, smc)).toList();
    }

    @Override
    public SmsData retrieveOne(final Long resourceId) {
        try {
            final String sql = "select " + this.smsRowMapper.schema() + " where smo.id = ?";
            return this.jdbcTemplate.queryForObject(sql, this.smsRowMapper, new Object[] { resourceId }); // NOSONAR
        } catch (final EmptyResultDataAccessException e) {
            throw new SmsNotFoundException(resourceId, e);
        }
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
    public Page<Long> retrieveAllWaitingForDeliveryReport(final Integer limit, final Long afterId) {
        final QSmsMessagesOutbound smo = new QSmsMessagesOutbound("smo");
        final BooleanExpression waitingForDeliveryReport = smo.statusEnum.eq(SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue());
        final BooleanExpression predicate = afterId == null ? waitingForDeliveryReport : waitingForDeliveryReport.and(smo.id.gt(afterId));
        final SQLQuery<Long> query = this.sqlQueryFactory.select(smo.id).from(smo).where(predicate).orderBy(smo.id.asc());
        final boolean hasLimit = limit != null && limit > 0;
        if (hasLimit) {
            query.limit(limit);
        }

        final List<Long> ids = query.fetch();
        // A page that is not full already holds every matching row, so counting them again is not needed.
        if (!hasLimit || ids.size() < limit) {
            return new Page<>(ids, ids.size());
        }
        final Long totalFilteredRecords = this.sqlQueryFactory.select(smo.id.count()).from(smo).where(predicate).fetchOne();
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
    public Page<SmsData> retrieveSmsByStatus(final Long campaignId, final SearchParameters searchParameters, final Integer status,
            final LocalDate dateFrom, final LocalDate dateTo) {
        sqlValidator.validate(searchParameters.getOrderBy());
        sqlValidator.validate(searchParameters.getSortOrder());

        final StringBuilder sqlBuilder = new StringBuilder(200);
        final Object[] objectArray = new Object[10];
        int arrayPos = 0;
        sqlBuilder.append("select " + sqlGenerator.calcFoundRows() + " ");
        sqlBuilder.append(this.smsRowMapper.schema());
        if (status != null) {
            sqlBuilder.append(" where smo.campaign_id = ? and smo.status_enum= ? ");
            objectArray[arrayPos] = campaignId;
            arrayPos = arrayPos + 1;
            objectArray[arrayPos] = status;
            arrayPos = arrayPos + 1;
        }
        String fromDateString = null;
        String toDateString = null;
        if (dateFrom != null && dateTo != null) {
            fromDateString = DateUtils.DEFAULT_DATE_FORMATTER.format(dateFrom);
            toDateString = DateUtils.DEFAULT_DATE_FORMATTER.format(dateTo);
            sqlBuilder.append(" and smo.submittedon_date >= ? and smo.submittedon_date <= ? ");
            objectArray[arrayPos] = fromDateString;
            arrayPos = arrayPos + 1;

            objectArray[arrayPos] = toDateString;
            arrayPos = arrayPos + 1;
        }

        if (searchParameters.hasOrderBy()) {
            sqlBuilder.append(" order by ").append(searchParameters.getOrderBy());
            this.columnValidator.validateSqlInjection(sqlBuilder.toString(), searchParameters.getOrderBy());
            if (searchParameters.hasSortOrder()) {
                sqlBuilder.append(' ').append(searchParameters.getSortOrder());
                this.columnValidator.validateSqlInjection(sqlBuilder.toString(), searchParameters.getSortOrder());
            }
        } else {
            sqlBuilder.append(" order by smo.submittedon_date, smo.id");
        }

        if (searchParameters.hasLimit()) {
            sqlBuilder.append(" ");
            if (searchParameters.hasOffset()) {
                sqlBuilder.append(sqlGenerator.limit(searchParameters.getLimit(), searchParameters.getOffset()));
            } else {
                sqlBuilder.append(sqlGenerator.limit(searchParameters.getLimit()));
            }
        }
        final Object[] finalObjectArray = Arrays.copyOf(objectArray, arrayPos);
        return this.paginationHelper.fetchPage(this.jdbcTemplate, sqlBuilder.toString(), finalObjectArray, this.smsRowMapper);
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
