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
package org.apache.fineract.infrastructure.campaigns.sms.service;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.campaigns.constants.CampaignType;
import org.apache.fineract.infrastructure.campaigns.sms.constants.SmsCampaignTriggerType;
import org.apache.fineract.infrastructure.campaigns.sms.data.SmsBusinessRulesData;
import org.apache.fineract.infrastructure.campaigns.sms.data.SmsCampaignData;
import org.apache.fineract.infrastructure.campaigns.sms.data.SmsCampaignTimeLine;
import org.apache.fineract.infrastructure.campaigns.sms.data.SmsProviderData;
import org.apache.fineract.infrastructure.campaigns.sms.domain.SmsCampaignStatusEnumerations;
import org.apache.fineract.infrastructure.campaigns.sms.exception.SmsCampaignNotFound;
import org.apache.fineract.infrastructure.campaigns.sms.mapper.BusinessRuleMapper;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.portfolio.calendar.service.CalendarDropdownReadPlatformService;
import org.apache.fineract.query.QMAppuser;
import org.apache.fineract.query.QSmsCampaign;
import org.apache.fineract.query.QStretchyParameter;
import org.apache.fineract.query.QStretchyReport;
import org.apache.fineract.query.QStretchyReportParameter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SmsCampaignReadPlatformServiceImpl implements SmsCampaignReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final SmsCampaignDropdownReadPlatformService smsCampaignDropdownReadPlatformService;
    private final CalendarDropdownReadPlatformService calendarDropdownReadPlatformService;
    private final BusinessRuleMapper businessRuleMapper;
    private final SQLQueryFactory sqlQueryFactory;

    @Override
    @Transactional(readOnly = true)
    public SmsCampaignData retrieveOne(final Long campaignId) {
        if (campaignId == null) {
            throw new SmsCampaignNotFound(campaignId);
        }

        final QSmsCampaign campaign = new QSmsCampaign("sc");
        final QMAppuser submittedBy = new QMAppuser("sbu");
        final QMAppuser approvedBy = new QMAppuser("acu");
        final QMAppuser closedBy = new QMAppuser("clu");
        final QStretchyReport report = new QStretchyReport("sr");

        final Tuple row = selectCampaigns(campaign, submittedBy, approvedBy, closedBy, report)
                .where(campaign.id.eq(campaignId), campaign.isVisible.eq(true)).fetchOne();

        if (row == null) {
            throw new SmsCampaignNotFound(campaignId);
        }

        return mapCampaign(row, campaign, submittedBy, approvedBy, closedBy, report);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SmsCampaignData> retrieveAll(final SearchParameters searchParameters) {
        final QSmsCampaign campaign = new QSmsCampaign("sc");
        final QMAppuser submittedBy = new QMAppuser("sbu");
        final QMAppuser approvedBy = new QMAppuser("acu");
        final QMAppuser closedBy = new QMAppuser("clu");
        final QStretchyReport report = new QStretchyReport("sr");

        final BooleanExpression visible = campaign.isVisible.eq(true);

        // The joins are left joins on primary keys, so counting the campaigns alone gives the same total.
        final Long total = this.sqlQueryFactory.select(Wildcard.count).from(campaign).where(visible).fetchOne();

        final SQLQuery<Tuple> query = selectCampaigns(campaign, submittedBy, approvedBy, closedBy, report).where(visible);
        // As before, an offset is only applied together with a limit.
        if (searchParameters.hasLimit()) {
            query.limit(searchParameters.getLimit());
            if (searchParameters.hasOffset()) {
                query.offset(searchParameters.getOffset());
            }
        }

        final List<SmsCampaignData> campaigns = query.fetch().stream()
                .map(row -> mapCampaign(row, campaign, submittedBy, approvedBy, closedBy, report)).toList();
        return new Page<>(campaigns, total == null ? 0 : total.intValue());
    }

    @Override
    @Transactional(readOnly = true)
    public SmsCampaignData retrieveTemplate(final String reportType) {
        final QStretchyReport report = new QStretchyReport("sr");
        final QStretchyParameter sp = new QStretchyParameter("sp");
        final QStretchyReportParameter srp = new QStretchyReportParameter("srp");

        SQLQuery<Tuple> query = sqlQueryFactory
                .select(report.id, report.reportName, report.reportType, report.reportSubtype, report.description, sp.parameterVariable,
                        sp.parameterFormatType, sp.parameterLabel, sp.parameterName)
                .from(report).leftJoin(srp).on(srp.reportId.eq(report.id)).leftJoin(sp).on(sp.id.eq(srp.parameterId));

        BooleanBuilder where = new BooleanBuilder();
        if (StringUtils.isNotBlank(reportType)) {
            where.and(report.reportType.eq(reportType));
        }
        query.where(where);

        final Map<Long, SmsBusinessRulesData> byReport = new LinkedHashMap<>();
        for (final Tuple row : query.fetch()) {
            final Long id = row.get(report.id).longValue();

            byReport.computeIfAbsent(id,
                            k -> SmsBusinessRulesData.instance(k, row.get(report.reportName), row.get(report.reportType),
                                    row.get(report.reportSubtype), new HashMap<>(), row.get(report.description)))
                    .reportParamName().put(row.get(sp.parameterLabel), row.get(sp.parameterName));
        }

        final Collection<SmsBusinessRulesData> businessRulesOptions = byReport.values();
        final Collection<SmsProviderData> smsProviderOptions = this.smsCampaignDropdownReadPlatformService.retrieveSmsProviders();
        final Collection<EnumOptionData> campaignTypeOptions = this.smsCampaignDropdownReadPlatformService.retrieveCampaignTypes();
        final Collection<EnumOptionData> campaignTriggerTypeOptions = this.smsCampaignDropdownReadPlatformService
                .retrieveCampaignTriggerTypes();
        final Collection<EnumOptionData> months = this.smsCampaignDropdownReadPlatformService.retrieveMonths();
        final Collection<EnumOptionData> weekDays = this.smsCampaignDropdownReadPlatformService.retrieveWeeks();
        final Collection<EnumOptionData> frequencyTypeOptions = this.calendarDropdownReadPlatformService
                .retrieveCalendarFrequencyTypeOptions();
        final Collection<EnumOptionData> periodFrequencyOptions = this.smsCampaignDropdownReadPlatformService.retrivePeriodFrequencyTypes();
        return SmsCampaignData.template(smsProviderOptions, campaignTypeOptions, businessRulesOptions, campaignTriggerTypeOptions, months,
                weekDays, frequencyTypeOptions, periodFrequencyOptions);
    }

    private SQLQuery<Tuple> selectCampaigns(final QSmsCampaign campaign, final QMAppuser submittedBy, final QMAppuser approvedBy,
            final QMAppuser closedBy, final QStretchyReport report) {
        return this.sqlQueryFactory
                .select(campaign.id, campaign.campaignName, campaign.campaignType, campaign.campaignTriggerType, campaign.reportId,
                        campaign.message, campaign.paramValue, campaign.statusEnum, campaign.recurrence, campaign.recurrenceStartDate,
                        campaign.nextTriggerDate, campaign.lastTriggerDate, campaign.submittedonDate, submittedBy.username,
                        campaign.closedonDate, closedBy.username, approvedBy.username, campaign.approvedonDate, report.reportName,
                        campaign.providerId, campaign.isNotification)
                .from(campaign).leftJoin(submittedBy).on(submittedBy.id.eq(campaign.submittedonUserid)).leftJoin(approvedBy)
                .on(approvedBy.id.eq(campaign.approvedonUserid)).leftJoin(closedBy).on(closedBy.id.eq(campaign.closedonUserid))
                .leftJoin(report).on(report.id.eq(campaign.reportId));
    }

    private static SmsCampaignData mapCampaign(final Tuple row, final QSmsCampaign campaign, final QMAppuser submittedBy,
            final QMAppuser approvedBy, final QMAppuser closedBy, final QStretchyReport report) {
        final SmsCampaignTimeLine timeline = new SmsCampaignTimeLine(toLocalDate(row.get(campaign.submittedonDate)),
                row.get(submittedBy.username), toLocalDate(row.get(campaign.approvedonDate)), row.get(approvedBy.username),
                toLocalDate(row.get(campaign.closedonDate)), row.get(closedBy.username));

        final Integer reportId = row.get(campaign.reportId);
        final Long providerId = row.get(campaign.providerId);
        final Timestamp lastTriggerDate = row.get(campaign.lastTriggerDate);

        return SmsCampaignData.instance(row.get(campaign.id), row.get(campaign.campaignName),
                CampaignType.campaignType(row.get(campaign.campaignType)),
                SmsCampaignTriggerType.triggerType(row.get(campaign.campaignTriggerType)), reportId == null ? null : reportId.longValue(),
                row.get(report.reportName), row.get(campaign.paramValue),
                SmsCampaignStatusEnumerations.status(row.get(campaign.statusEnum)), row.get(campaign.message),
                toZonedDateTime(row.get(campaign.nextTriggerDate)),
                lastTriggerDate == null ? null : lastTriggerDate.toLocalDateTime().toLocalDate(), timeline,
                toZonedDateTime(row.get(campaign.recurrenceStartDate)), row.get(campaign.recurrence), providerId == null ? 0L : providerId,
                Boolean.TRUE.equals(row.get(campaign.isNotification)));
    }

    private static LocalDate toLocalDate(final Date date) {
        return date == null ? null : date.toLocalDate();
    }

    private static ZonedDateTime toZonedDateTime(final Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime().atZone(DateUtils.getDateTimeZoneOfTenant());
    }
}
