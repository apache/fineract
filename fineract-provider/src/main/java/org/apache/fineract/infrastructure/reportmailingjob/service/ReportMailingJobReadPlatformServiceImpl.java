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
package org.apache.fineract.infrastructure.reportmailingjob.service;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobStretchyReportParamDateOption;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobTimelineData;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobNotFoundException;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.query.QMAppuser;
import org.apache.fineract.query.QMReportMailingJob;
import org.apache.fineract.query.QStretchyReport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportMailingJobReadPlatformServiceImpl implements ReportMailingJobReadPlatformService {

    private static final QMReportMailingJob RMJ = new QMReportMailingJob("rmj");
    private static final QMAppuser CBU = new QMAppuser("cbu");
    private static final QMAppuser MBU = new QMAppuser("mbu");
    private static final QStretchyReport SR = new QStretchyReport("sr");

    private static final Map<String, ComparableExpressionBase<?>> ORDER_BY_COLUMNS = Map.ofEntries(Map.entry("id", RMJ.id),
            Map.entry("rmj.id", RMJ.id), Map.entry("name", RMJ.name), Map.entry("rmj.name", RMJ.name),
            Map.entry("description", RMJ.description), Map.entry("startDateTime", RMJ.startDatetime),
            Map.entry("start_datetime", RMJ.startDatetime), Map.entry("recurrence", RMJ.recurrence),
            Map.entry("createdOnDate", RMJ.createdDate), Map.entry("created_date", RMJ.createdDate),
            Map.entry("createdByUsername", CBU.username), Map.entry("createdByFirstname", CBU.firstname),
            Map.entry("createdByLastname", CBU.lastname), Map.entry("updatedOnDate", RMJ.lastmodifiedDate),
            Map.entry("lastmodified_date", RMJ.lastmodifiedDate), Map.entry("updatedByUsername", MBU.username),
            Map.entry("updatedByFirstname", MBU.firstname), Map.entry("updatedByLastname", MBU.lastname),
            Map.entry("emailRecipients", RMJ.emailRecipients), Map.entry("email_recipients", RMJ.emailRecipients),
            Map.entry("emailSubject", RMJ.emailSubject), Map.entry("email_subject", RMJ.emailSubject),
            Map.entry("emailMessage", RMJ.emailMessage), Map.entry("email_message", RMJ.emailMessage),
            Map.entry("emailAttachmentFileFormat", RMJ.emailAttachmentFileFormat),
            Map.entry("email_attachment_file_format", RMJ.emailAttachmentFileFormat),
            Map.entry("stretchyReportParamMap", RMJ.stretchyReportParamMap),
            Map.entry("stretchy_report_param_map", RMJ.stretchyReportParamMap), Map.entry("previousRunDateTime", RMJ.previousRunDatetime),
            Map.entry("previous_run_datetime", RMJ.previousRunDatetime), Map.entry("nextRunDateTime", RMJ.nextRunDatetime),
            Map.entry("next_run_datetime", RMJ.nextRunDatetime), Map.entry("previousRunStatus", RMJ.previousRunStatus),
            Map.entry("previous_run_status", RMJ.previousRunStatus), Map.entry("previousRunErrorLog", RMJ.previousRunErrorLog),
            Map.entry("previous_run_error_log", RMJ.previousRunErrorLog), Map.entry("previousRunErrorMessage", RMJ.previousRunErrorMessage),
            Map.entry("previous_run_error_message", RMJ.previousRunErrorMessage), Map.entry("numberOfRuns", RMJ.numberOfRuns),
            Map.entry("number_of_runs", RMJ.numberOfRuns), Map.entry("isActive", RMJ.isActive), Map.entry("is_active", RMJ.isActive),
            Map.entry("runAsUserId", RMJ.runAsUserid), Map.entry("run_as_userid", RMJ.runAsUserid), Map.entry("reportId", SR.id),
            Map.entry("reportName", SR.reportName), Map.entry("report_name", SR.reportName), Map.entry("reportType", SR.reportType),
            Map.entry("report_type", SR.reportType), Map.entry("reportSubType", SR.reportSubtype),
            Map.entry("report_subtype", SR.reportSubtype), Map.entry("reportCategory", SR.reportCategory),
            Map.entry("report_category", SR.reportCategory), Map.entry("reportSql", SR.reportSql), Map.entry("report_sql", SR.reportSql),
            Map.entry("reportDescription", SR.description), Map.entry("coreReport", SR.coreReport), Map.entry("core_report", SR.coreReport),
            Map.entry("useReport", SR.useReport), Map.entry("use_report", SR.useReport));

    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory sqlQueryFactory;

    @Autowired
    public ReportMailingJobReadPlatformServiceImpl(final JdbcTemplate jdbcTemplate, final SQLQueryFactory sqlQueryFactory) {
        this.jdbcTemplate = jdbcTemplate;
        this.sqlQueryFactory = sqlQueryFactory;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReportMailingJobData> retrieveAllReportMailingJobs(final SearchParameters searchParameters) {
        final OrderSpecifier<?>[] orderBy = resolveOrderBy(searchParameters);
        final BooleanExpression notDeleted = RMJ.isDeleted.isFalse();

        final SQLQuery<Tuple> query = selectReportMailingJobs().where(notDeleted).orderBy(orderBy);

        // As before, an offset is only applied together with a limit.
        if (searchParameters.hasLimit()) {
            query.limit(searchParameters.getLimit());
            if (searchParameters.hasOffset()) {
                query.offset(searchParameters.getOffset());
            }
        }

        final List<ReportMailingJobData> jobs = query.fetch().stream().map(ReportMailingJobReadPlatformServiceImpl::mapRow).toList();
        final Long total = this.sqlQueryFactory.select(Wildcard.count).from(RMJ).innerJoin(CBU).on(CBU.id.eq(RMJ.createdbyId))
                .where(notDeleted).fetchOne();

        return new Page<>(jobs, total == null ? 0 : Math.toIntExact(total));
    }

    private SQLQuery<Tuple> selectReportMailingJobs() {
        return this.sqlQueryFactory
                .select(RMJ.id, RMJ.name, RMJ.description, RMJ.startDatetime, RMJ.recurrence, RMJ.createdDate, CBU.username, CBU.firstname,
                        CBU.lastname, RMJ.lastmodifiedDate, MBU.username, MBU.firstname, MBU.lastname, RMJ.emailRecipients,
                        RMJ.emailSubject, RMJ.emailMessage, RMJ.emailAttachmentFileFormat, RMJ.stretchyReportParamMap,
                        RMJ.previousRunDatetime, RMJ.nextRunDatetime, RMJ.previousRunStatus, RMJ.previousRunErrorLog,
                        RMJ.previousRunErrorMessage, RMJ.numberOfRuns, RMJ.isActive, RMJ.runAsUserid, SR.id, SR.reportName, SR.reportType,
                        SR.reportSubtype, SR.reportCategory, SR.reportSql, SR.description, SR.coreReport, SR.useReport)
                .from(RMJ).innerJoin(CBU).on(CBU.id.eq(RMJ.createdbyId)).leftJoin(MBU).on(MBU.id.eq(RMJ.lastmodifiedbyId)).leftJoin(SR)
                .on(RMJ.stretchyReportId.eq(SR.id));
    }

    private static OrderSpecifier<?>[] resolveOrderBy(final SearchParameters searchParameters) {
        if (!searchParameters.hasOrderBy()) {
            return new OrderSpecifier<?>[] { RMJ.name.asc() };
        }

        final String[] tokens = searchParameters.getOrderBy().split(",", -1);
        final Order finalOrder = searchParameters.hasSortOrder() && "DESC".equalsIgnoreCase(searchParameters.getSortOrder()) ? Order.DESC
                : Order.ASC;
        final OrderSpecifier<?>[] specifiers = new OrderSpecifier<?>[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            final String orderByKey = tokens[i].trim();
            if (orderByKey.isEmpty()) {
                throw new InputValidationException("orderBy column must not be blank");
            }
            final ComparableExpressionBase<?> orderByColumn = ORDER_BY_COLUMNS.get(orderByKey);
            if (orderByColumn == null) {
                throw new InputValidationException("orderBy column is not supported: " + orderByKey);
            }
            // Match SQL semantics for "ORDER BY a, b DESC": apply sortOrder to the final column and ASC to preceding
            // ones.
            final Order order = i == tokens.length - 1 ? finalOrder : Order.ASC;
            specifiers[i] = order == Order.DESC ? orderByColumn.desc() : orderByColumn.asc();
        }

        return specifiers;
    }

    private static ReportMailingJobData mapRow(final Tuple row) {
        final String emailAttachmentFileFormatString = row.get(RMJ.emailAttachmentFileFormat);
        EnumOptionData emailAttachmentFileFormat = null;
        if (emailAttachmentFileFormatString != null) {
            emailAttachmentFileFormat = ReportMailingJobEmailAttachmentFileFormat.newInstance(emailAttachmentFileFormatString)
                    .toEnumOptionData();
        }

        final ReportMailingJobTimelineData timeline = new ReportMailingJobTimelineData()
                .setCreatedOnDate(JdbcSupport.toLocalDate(row.get(RMJ.createdDate))).setCreatedByUsername(row.get(CBU.username))
                .setCreatedByFirstname(row.get(CBU.firstname)).setCreatedByLastname(row.get(CBU.lastname))
                .setUpdatedOnDate(JdbcSupport.toLocalDate(row.get(RMJ.lastmodifiedDate))).setUpdatedByUsername(row.get(MBU.username))
                .setUpdatedByFirstname(row.get(MBU.firstname)).setUpdatedByLastname(row.get(MBU.lastname));

        final Integer reportId = row.get(SR.id);
        final ReportData stretchyReport = new ReportData(reportId == null ? null : reportId.longValue(), row.get(SR.reportName),
                row.get(SR.reportType), row.get(SR.reportSubtype), row.get(SR.reportCategory), row.get(SR.description),
                row.get(SR.reportSql), Boolean.TRUE.equals(row.get(SR.coreReport)), Boolean.TRUE.equals(row.get(SR.useReport)), null);

        return ReportMailingJobData.newInstance(row.get(RMJ.id), row.get(RMJ.name), row.get(RMJ.description),
                JdbcSupport.toZonedDateTime(row.get(RMJ.startDatetime)), row.get(RMJ.recurrence), timeline, row.get(RMJ.emailRecipients),
                row.get(RMJ.emailSubject), row.get(RMJ.emailMessage), emailAttachmentFileFormat, stretchyReport,
                row.get(RMJ.stretchyReportParamMap), JdbcSupport.toZonedDateTime(row.get(RMJ.previousRunDatetime)),
                JdbcSupport.toZonedDateTime(row.get(RMJ.nextRunDatetime)), row.get(RMJ.previousRunStatus), row.get(RMJ.previousRunErrorLog),
                row.get(RMJ.previousRunErrorMessage), row.get(RMJ.numberOfRuns), Boolean.TRUE.equals(row.get(RMJ.isActive)),
                row.get(RMJ.runAsUserid));
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<ReportMailingJobData> retrieveAllActiveReportMailingJobs() {
        return selectReportMailingJobs().where(RMJ.isDeleted.isFalse(), RMJ.isActive.isTrue()).orderBy(RMJ.name.asc()).fetch().stream()
                .map(ReportMailingJobReadPlatformServiceImpl::mapRow).toList();
    }

    @Override
    public ReportMailingJobData retrieveReportMailingJob(final Long reportMailingJobId) {
        try {
            final ReportMailingJobMapper mapper = new ReportMailingJobMapper();
            final String sql = "select " + mapper.reportMailingJobSchema() + " where rmj.id = ? and rmj.is_deleted = false";

            return this.jdbcTemplate.queryForObject(sql, mapper, new Object[] { reportMailingJobId }); // NOSONAR
        }

        catch (final EmptyResultDataAccessException ex) {
            throw new ReportMailingJobNotFoundException(reportMailingJobId, ex);
        }
    }

    @Override
    public ReportMailingJobData retrieveReportMailingJobEnumOptions() {
        final List<EnumOptionData> emailAttachmentFileFormatOptions = ReportMailingJobEmailAttachmentFileFormat.validOptions();
        final List<EnumOptionData> stretchyReportParamDateOptions = ReportMailingJobStretchyReportParamDateOption.validOptions();

        return ReportMailingJobData.newInstance(emailAttachmentFileFormatOptions, stretchyReportParamDateOptions);
    }

    private static final class ReportMailingJobMapper implements RowMapper<ReportMailingJobData> {

        private String reportMailingJobSchema() {
            return "rmj.id, rmj.name, rmj.description, rmj.start_datetime as startDateTime, rmj.recurrence, rmj.created_date as createdOnDate, "
                    + "cbu.username as createdByUsername, cbu.firstname as createdByFirstname, cbu.lastname as createdByLastname, "
                    + "rmj.lastmodified_date as updatedOnDate, "
                    + "mbu.username as updatedByUsername, mbu.firstname as updatedByFirstname, mbu.lastname as updatedByLastname, "
                    + "rmj.email_recipients as emailRecipients, " + "rmj.email_subject as emailSubject, rmj.email_message as emailMessage, "
                    + "rmj.email_attachment_file_format as emailAttachmentFileFormat, "
                    + "rmj.stretchy_report_param_map as stretchyReportParamMap, rmj.previous_run_datetime as previousRunDateTime, "
                    + "rmj.next_run_datetime as nextRunDateTime, rmj.previous_run_status as previousRunStatus, "
                    + "rmj.previous_run_error_log as previousRunErrorLog, rmj.previous_run_error_message as previousRunErrorMessage, "
                    + "rmj.number_of_runs as numberOfRuns, rmj.is_active as isActive, rmj.run_as_userid as runAsUserId, "
                    + "sr.id as reportId, sr.report_name as reportName, sr.report_type as reportType, sr.report_subtype as reportSubType, "
                    + "sr.report_category as reportCategory, sr.report_sql as reportSql, sr.description as reportDescription, "
                    + "sr.core_report as coreReport, sr.use_report as useReport " + "from m_report_mailing_job rmj "
                    + "inner join m_appuser cbu " + "on cbu.id = rmj.createdby_id " + "left join m_appuser mbu "
                    + "on mbu.id = rmj.lastmodifiedby_id " + "left join stretchy_report sr " + "on rmj.stretchy_report_id = sr.id";
        }

        @Override
        public ReportMailingJobData mapRow(ResultSet rs, int rowNum) throws SQLException {
            final Long id = rs.getLong("id");
            final String name = rs.getString("name");
            final String description = rs.getString("description");
            final ZonedDateTime startDateTime = JdbcSupport.getDateTime(rs, "startDateTime");
            final String recurrence = rs.getString("recurrence");
            final LocalDate createdOnDate = JdbcSupport.getLocalDate(rs, "createdOnDate");
            final LocalDate updatedOnDate = JdbcSupport.getLocalDate(rs, "updatedOnDate");
            final String emailRecipients = rs.getString("emailRecipients");
            final String emailSubject = rs.getString("emailSubject");
            final String emailMessage = rs.getString("emailMessage");
            final String emailAttachmentFileFormatString = rs.getString("emailAttachmentFileFormat");
            EnumOptionData emailAttachmentFileFormat = null;

            if (emailAttachmentFileFormatString != null) {
                ReportMailingJobEmailAttachmentFileFormat format = ReportMailingJobEmailAttachmentFileFormat
                        .newInstance(emailAttachmentFileFormatString);

                emailAttachmentFileFormat = format.toEnumOptionData();
            }

            final String stretchyReportParamMap = rs.getString("stretchyReportParamMap");
            final ZonedDateTime previousRunDateTime = JdbcSupport.getDateTime(rs, "previousRunDateTime");
            final ZonedDateTime nextRunDateTime = JdbcSupport.getDateTime(rs, "nextRunDateTime");
            final String previousRunStatus = rs.getString("previousRunStatus");
            final String previousRunErrorLog = rs.getString("previousRunErrorLog");
            final String previousRunErrorMessage = rs.getString("previousRunErrorMessage");
            final Integer numberOfRuns = JdbcSupport.getInteger(rs, "numberOfRuns");
            final boolean isActive = rs.getBoolean("isActive");
            final String createdByUsername = rs.getString("createdByUsername");
            final String createdByFirstname = rs.getString("createdByFirstname");
            final String createdByLastname = rs.getString("createdByLastname");
            final String updatedByUsername = rs.getString("updatedByUsername");
            final String updatedByFirstname = rs.getString("updatedByFirstname");
            final String updatedByLastname = rs.getString("updatedByLastname");
            final ReportMailingJobTimelineData timeline = new ReportMailingJobTimelineData().setCreatedOnDate(createdOnDate)
                    .setCreatedByUsername(createdByUsername).setCreatedByFirstname(createdByFirstname)
                    .setCreatedByLastname(createdByLastname).setUpdatedOnDate(updatedOnDate).setUpdatedByUsername(updatedByUsername)
                    .setUpdatedByFirstname(updatedByFirstname).setUpdatedByLastname(updatedByLastname);
            final Long runAsUserId = JdbcSupport.getLong(rs, "runAsUserId");

            final Long reportId = JdbcSupport.getLong(rs, "reportId");
            final String reportName = rs.getString("reportName");
            final String reportType = rs.getString("reportType");
            final String reportSubType = rs.getString("reportSubType");
            final String reportCategory = rs.getString("reportCategory");
            final String reportSql = rs.getString("reportSql");
            final String reportDescription = rs.getString("reportDescription");
            final boolean coreReport = rs.getBoolean("coreReport");
            final boolean useReport = rs.getBoolean("useReport");

            final ReportData stretchyReport = new ReportData(reportId, reportName, reportType, reportSubType, reportCategory,
                    reportDescription, reportSql, coreReport, useReport, null);

            return ReportMailingJobData.newInstance(id, name, description, startDateTime, recurrence, timeline, emailRecipients,
                    emailSubject, emailMessage, emailAttachmentFileFormat, stretchyReport, stretchyReportParamMap, previousRunDateTime,
                    nextRunDateTime, previousRunStatus, previousRunErrorLog, previousRunErrorMessage, numberOfRuns, isActive, runAsUserId);
        }
    }
}
