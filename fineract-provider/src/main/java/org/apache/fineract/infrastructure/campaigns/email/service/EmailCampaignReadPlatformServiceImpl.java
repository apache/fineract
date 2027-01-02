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
package org.apache.fineract.infrastructure.campaigns.email.service;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Predicate;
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
import org.apache.fineract.infrastructure.campaigns.email.data.EmailBusinessRulesData;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailCampaignData;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailCampaignTimeLine;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignStatus;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignStatusEnumerations;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignType;
import org.apache.fineract.infrastructure.campaigns.email.exception.EmailBusinessRuleNotFound;
import org.apache.fineract.infrastructure.campaigns.email.exception.EmailCampaignNotFound;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.query.QMAppuser;
import org.apache.fineract.query.QScheduledEmailCampaign;
import org.apache.fineract.query.QStretchyParameter;
import org.apache.fineract.query.QStretchyReport;
import org.apache.fineract.query.QStretchyReportParameter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EmailCampaignReadPlatformServiceImpl implements EmailCampaignReadPlatformService {

    private static final QScheduledEmailCampaign CAMPAIGN = new QScheduledEmailCampaign("ec");
    private static final QMAppuser SUBMITTED_BY = new QMAppuser("sbu");
    private static final QMAppuser ACTIVATED_BY = new QMAppuser("acu");
    private static final QMAppuser CLOSED_BY = new QMAppuser("clu");
    private static final QStretchyReport REPORT = new QStretchyReport("sr");

    private final SQLQueryFactory sqlQueryFactory;

    @Autowired
    public EmailCampaignReadPlatformServiceImpl(final SQLQueryFactory sqlQueryFactory) {
        this.sqlQueryFactory = sqlQueryFactory;
    }

    @Override
    public Collection<EmailBusinessRulesData> retrieveAll() {
        return retrieveBusinessRules(null);
    }

    @Override
    public EmailBusinessRulesData retrieveOneTemplate(final Long resourceId) {
        if (resourceId == null) {
            throw new EmailBusinessRuleNotFound(resourceId);
        }
        final Collection<EmailBusinessRulesData> businessRules = retrieveBusinessRules(resourceId);
        if (businessRules.isEmpty()) {
            throw new EmailBusinessRuleNotFound(resourceId);
        }
        return businessRules.iterator().next();
    }

    /**
     * Retrieves the email business rules (stretchy reports of type "Email") together with their parameters. A report
     * with several parameters comes back as several rows, which are merged into one {@link EmailBusinessRulesData}.
     *
     * @param reportId
     *            the report to retrieve, or {@code null} to retrieve all email business rules
     */
    private Collection<EmailBusinessRulesData> retrieveBusinessRules(final Long reportId) {
        if (reportId != null && (reportId < Integer.MIN_VALUE || reportId > Integer.MAX_VALUE)) {
            return List.of();
        }
        final String searchType = "Email";
        final QStretchyReport report = new QStretchyReport("sr");
        final QStretchyReportParameter reportParameter = new QStretchyReportParameter("srp");
        final QStretchyParameter parameter = new QStretchyParameter("sp");

        // QueryDSL ignores a null predicate, so the id condition is only added when a report id is given
        final List<Tuple> rows = this.sqlQueryFactory
                .select(report.id, report.reportName, report.reportType, report.reportSubtype, report.description, parameter.parameterLabel,
                        parameter.parameterName)
                .from(report).leftJoin(reportParameter).on(reportParameter.reportId.eq(report.id)).leftJoin(parameter)
                .on(parameter.id.eq(reportParameter.parameterId))
                .where(report.reportType.eq(searchType), reportId != null ? report.id.eq(reportId.intValue()) : null).fetch();

        final Map<Long, EmailBusinessRulesData> businessRulesById = new LinkedHashMap<>();
        for (final Tuple row : rows) {
            final Integer reportIdValue = row.get(report.id);
            final Long id = reportIdValue != null ? reportIdValue.longValue() : null;
            final String paramName = row.get(parameter.parameterName);
            final String paramLabel = row.get(parameter.parameterLabel);

            EmailBusinessRulesData businessRule = businessRulesById.get(id);
            if (businessRule == null) {
                businessRule = EmailBusinessRulesData.instance(id, row.get(report.reportName), row.get(report.reportType), new HashMap<>(),
                        row.get(report.reportSubtype), row.get(report.description));
                businessRulesById.put(id, businessRule);
            }
            if (paramLabel != null && paramName != null) {
                businessRule.getReportParamName().put(paramLabel, paramName);
            }
        }
        return businessRulesById.values();
    }

    @Override
    @Transactional(readOnly = true)
    public EmailCampaignData retrieveOne(final Long resourceId) {
        return retrieveCampaigns(CAMPAIGN.id.eq(resourceId), CAMPAIGN.isVisible.isTrue()).stream().findFirst()
                .orElseThrow(() -> new EmailCampaignNotFound(resourceId));
    }

    @Override
    public Collection<EmailCampaignData> retrieveAllCampaign() {
        return retrieveCampaigns(CAMPAIGN.isVisible.isTrue());
    }

    /**
     * Retrieves the email campaigns matching the given conditions, together with the users who submitted, activated and
     * closed them.
     *
     * @param conditions
     *            the conditions the campaigns have to match
     */
    private List<EmailCampaignData> retrieveCampaigns(final Predicate... conditions) {
        return this.sqlQueryFactory
                .select(CAMPAIGN.id, CAMPAIGN.campaignName, CAMPAIGN.campaignType, CAMPAIGN.businessRuleId, CAMPAIGN.paramValue,
                        CAMPAIGN.emailSubject, CAMPAIGN.emailMessage, CAMPAIGN.emailAttachmentFileFormat, REPORT.id,
                        CAMPAIGN.stretchyReportParamMap, CAMPAIGN.statusEnum, CAMPAIGN.nextTriggerDate, CAMPAIGN.lastTriggerDate,
                        CAMPAIGN.closedonDate, CLOSED_BY.username, CAMPAIGN.submittedonDate, SUBMITTED_BY.username, CAMPAIGN.approvedonDate,
                        ACTIVATED_BY.username, CAMPAIGN.recurrence, CAMPAIGN.recurrenceStartDate)
                .from(CAMPAIGN).leftJoin(SUBMITTED_BY).on(SUBMITTED_BY.id.eq(CAMPAIGN.submittedonUserid)).leftJoin(ACTIVATED_BY)
                .on(ACTIVATED_BY.id.eq(CAMPAIGN.approvedonUserid)).leftJoin(CLOSED_BY).on(CLOSED_BY.id.eq(CAMPAIGN.closedonUserid))
                .leftJoin(REPORT).on(CAMPAIGN.stretchyReportId.eq(REPORT.id)).where(conditions).fetch().stream()
                .map(EmailCampaignReadPlatformServiceImpl::toEmailCampaignData).toList();
    }

    private static EmailCampaignData toEmailCampaignData(final Tuple row) {
        final Integer businessRuleId = row.get(CAMPAIGN.businessRuleId);
        final Integer reportId = row.get(REPORT.id);
        final Integer statusId = row.get(CAMPAIGN.statusEnum);
        final Timestamp lastTriggerDate = row.get(CAMPAIGN.lastTriggerDate);
        final EmailCampaignTimeLine timeLine = new EmailCampaignTimeLine()
                .setSubmittedOnDate(toLocalDate(row.get(CAMPAIGN.submittedonDate))).setSubmittedByUsername(row.get(SUBMITTED_BY.username))
                .setActivatedOnDate(toLocalDate(row.get(CAMPAIGN.approvedonDate))).setActivatedByUsername(row.get(ACTIVATED_BY.username))
                .setClosedOnDate(toLocalDate(row.get(CAMPAIGN.closedonDate))).setClosedByUsername(row.get(CLOSED_BY.username));

        return EmailCampaignData.instance(row.get(CAMPAIGN.id), row.get(CAMPAIGN.campaignName), row.get(CAMPAIGN.campaignType),
                businessRuleId != null ? businessRuleId.longValue() : null, row.get(CAMPAIGN.paramValue),
                EmailCampaignStatusEnumerations.status(statusId), row.get(CAMPAIGN.emailSubject), row.get(CAMPAIGN.emailMessage),
                row.get(CAMPAIGN.emailAttachmentFileFormat), reportId != null ? reportId.longValue() : null,
                row.get(CAMPAIGN.stretchyReportParamMap), toTenantDateTime(row.get(CAMPAIGN.nextTriggerDate)),
                lastTriggerDate != null ? lastTriggerDate.toLocalDateTime().toLocalDate() : null, timeLine,
                toTenantDateTime(row.get(CAMPAIGN.recurrenceStartDate)), row.get(CAMPAIGN.recurrence));
    }

    private static LocalDate toLocalDate(final Date date) {
        return date != null ? date.toLocalDate() : null;
    }

    private static ZonedDateTime toTenantDateTime(final Timestamp timestamp) {
        return timestamp != null ? ZonedDateTime.of(timestamp.toLocalDateTime(), DateUtils.getDateTimeZoneOfTenant()) : null;
    }

    @Override
    public Collection<EmailCampaignData> retrieveAllScheduleActiveCampaign() {
        return retrieveCampaigns(CAMPAIGN.statusEnum.eq(EmailCampaignStatus.ACTIVE.getValue()),
                CAMPAIGN.campaignType.eq(EmailCampaignType.SCHEDULE.getValue()), CAMPAIGN.isVisible.isTrue());
    }

}
