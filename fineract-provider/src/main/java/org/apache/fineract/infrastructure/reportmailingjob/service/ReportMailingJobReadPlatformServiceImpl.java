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
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobStretchyReportParamDateOption;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobTimelineData;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobNotFoundException;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.query.QMAppuser;
import org.apache.fineract.query.QMReportMailingJob;
import org.apache.fineract.query.QStretchyReport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportMailingJobReadPlatformServiceImpl implements ReportMailingJobReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;
    private final ColumnValidator columnValidator;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final PaginationHelper paginationHelper;

    @Autowired
    public ReportMailingJobReadPlatformServiceImpl(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory,
            final ColumnValidator columnValidator, DatabaseSpecificSQLGenerator sqlGenerator, PaginationHelper paginationHelper) {
        this.jdbcTemplate = jdbcTemplate;
        this.queryFactory = queryFactory;
        this.columnValidator = columnValidator;
        this.sqlGenerator = sqlGenerator;
        this.paginationHelper = paginationHelper;
    }

    @Override
    public Page<ReportMailingJobData> retrieveAllReportMailingJobs(final SearchParameters searchParameters) {
        final StringBuilder sqlStringBuilder = new StringBuilder(200);
        final List<Object> queryParameters = new ArrayList<>();
        final ReportMailingJobMapper mapper = new ReportMailingJobMapper();

        sqlStringBuilder.append("select " + sqlGenerator.calcFoundRows() + " ");
        sqlStringBuilder.append(mapper.reportMailingJobSchema());
        sqlStringBuilder.append(" where rmj.is_deleted = false");

        if (searchParameters.hasOrderBy()) {
            sqlStringBuilder.append(" order by ").append(searchParameters.getOrderBy());
            this.columnValidator.validateSqlInjection(sqlStringBuilder.toString(), searchParameters.getOrderBy());
            if (searchParameters.hasSortOrder()) {
                sqlStringBuilder.append(" ").append(searchParameters.getSortOrder());
                this.columnValidator.validateSqlInjection(sqlStringBuilder.toString(), searchParameters.getSortOrder());
            }
        } else {
            sqlStringBuilder.append(" order by rmj.name ");
        }

        if (searchParameters.hasLimit()) {
            sqlStringBuilder.append(" ");
            if (searchParameters.hasOffset()) {
                sqlStringBuilder.append(sqlGenerator.limit(searchParameters.getLimit(), searchParameters.getOffset()));
            } else {
                sqlStringBuilder.append(sqlGenerator.limit(searchParameters.getLimit()));
            }
        }

        return paginationHelper.fetchPage(this.jdbcTemplate, sqlStringBuilder.toString(), queryParameters.toArray(), mapper);
    }

    @Override
    public Collection<ReportMailingJobData> retrieveAllActiveReportMailingJobs() {
        final ReportMailingJobMapper mapper = new ReportMailingJobMapper();
        final String sql = "select " + mapper.reportMailingJobSchema() + " where rmj.is_deleted = false and is_active = true"
                + " order by rmj.name";

        return this.jdbcTemplate.query(sql, mapper); // NOSONAR
    }

    @Override
    @Transactional(readOnly = true)
    public ReportMailingJobData retrieveReportMailingJob(final Long reportMailingJobId) {
        if (reportMailingJobId == null) {
            throw new ReportMailingJobNotFoundException(null);
        }

        final QMReportMailingJob rmj = new QMReportMailingJob("rmj");
        final QMAppuser cbu = new QMAppuser("cbu");
        final QMAppuser mbu = new QMAppuser("mbu");
        final QStretchyReport sr = new QStretchyReport("sr");

        final Tuple row = this.queryFactory
                .select(rmj.id, rmj.name, rmj.description, rmj.startDatetime, rmj.recurrence, rmj.createdDate, cbu.username, cbu.firstname,
                        cbu.lastname, rmj.lastmodifiedDate, mbu.username, mbu.firstname, mbu.lastname, rmj.emailRecipients,
                        rmj.emailSubject, rmj.emailMessage, rmj.emailAttachmentFileFormat, rmj.stretchyReportParamMap,
                        rmj.previousRunDatetime, rmj.nextRunDatetime, rmj.previousRunStatus, rmj.previousRunErrorLog,
                        rmj.previousRunErrorMessage, rmj.numberOfRuns, rmj.isActive, rmj.runAsUserid, sr.id, sr.reportName, sr.reportType,
                        sr.reportSubtype, sr.reportCategory, sr.reportSql, sr.description, sr.coreReport, sr.useReport)
                .from(rmj).innerJoin(cbu).on(cbu.id.eq(rmj.createdbyId)).leftJoin(mbu).on(mbu.id.eq(rmj.lastmodifiedbyId)).leftJoin(sr)
                .on(rmj.stretchyReportId.eq(sr.id)).where(rmj.id.eq(reportMailingJobId).and(rmj.isDeleted.eq(false))).fetchOne();

        if (row == null) {
            throw new ReportMailingJobNotFoundException(reportMailingJobId);
        }

        final Long id = row.get(rmj.id);
        final String name = row.get(rmj.name);
        final String description = row.get(rmj.description);
        final ZonedDateTime startDateTime = toZonedDateTime(row.get(rmj.startDatetime));
        final String recurrence = row.get(rmj.recurrence);
        final LocalDate createdOnDate = toLocalDate(row.get(rmj.createdDate));
        final LocalDate updatedOnDate = toLocalDate(row.get(rmj.lastmodifiedDate));
        final String emailRecipients = row.get(rmj.emailRecipients);
        final String emailSubject = row.get(rmj.emailSubject);
        final String emailMessage = row.get(rmj.emailMessage);
        final String emailAttachmentFileFormatString = row.get(rmj.emailAttachmentFileFormat);
        EnumOptionData emailAttachmentFileFormat = null;

        if (emailAttachmentFileFormatString != null) {
            ReportMailingJobEmailAttachmentFileFormat format = ReportMailingJobEmailAttachmentFileFormat
                    .newInstance(emailAttachmentFileFormatString);
            emailAttachmentFileFormat = format.toEnumOptionData();
        }

        final String stretchyReportParamMap = row.get(rmj.stretchyReportParamMap);
        final ZonedDateTime previousRunDateTime = toZonedDateTime(row.get(rmj.previousRunDatetime));
        final ZonedDateTime nextRunDateTime = toZonedDateTime(row.get(rmj.nextRunDatetime));
        final String previousRunStatus = row.get(rmj.previousRunStatus);
        final String previousRunErrorLog = row.get(rmj.previousRunErrorLog);
        final String previousRunErrorMessage = row.get(rmj.previousRunErrorMessage);
        final Integer numberOfRuns = row.get(rmj.numberOfRuns);
        final boolean isActive = Boolean.TRUE.equals(row.get(rmj.isActive));
        final String createdByUsername = row.get(cbu.username);
        final String createdByFirstname = row.get(cbu.firstname);
        final String createdByLastname = row.get(cbu.lastname);
        final String updatedByUsername = row.get(mbu.username);
        final String updatedByFirstname = row.get(mbu.firstname);
        final String updatedByLastname = row.get(mbu.lastname);
        final ReportMailingJobTimelineData timeline = new ReportMailingJobTimelineData().setCreatedOnDate(createdOnDate)
                .setCreatedByUsername(createdByUsername).setCreatedByFirstname(createdByFirstname).setCreatedByLastname(createdByLastname)
                .setUpdatedOnDate(updatedOnDate).setUpdatedByUsername(updatedByUsername).setUpdatedByFirstname(updatedByFirstname)
                .setUpdatedByLastname(updatedByLastname);
        final Long runAsUserId = row.get(rmj.runAsUserid);

        final Integer reportIdValue = row.get(sr.id);
        final Long reportId = reportIdValue != null ? reportIdValue.longValue() : null;
        final String reportName = row.get(sr.reportName);
        final String reportType = row.get(sr.reportType);
        final String reportSubType = row.get(sr.reportSubtype);
        final String reportCategory = row.get(sr.reportCategory);
        final String reportSql = row.get(sr.reportSql);
        final String reportDescription = row.get(sr.description);
        final boolean coreReport = Boolean.TRUE.equals(row.get(sr.coreReport));
        final boolean useReport = Boolean.TRUE.equals(row.get(sr.useReport));

        final ReportData stretchyReport = new ReportData(reportId, reportName, reportType, reportSubType, reportCategory, reportDescription,
                reportSql, coreReport, useReport, null);

        return ReportMailingJobData.newInstance(id, name, description, startDateTime, recurrence, timeline, emailRecipients, emailSubject,
                emailMessage, emailAttachmentFileFormat, stretchyReport, stretchyReportParamMap, previousRunDateTime, nextRunDateTime,
                previousRunStatus, previousRunErrorLog, previousRunErrorMessage, numberOfRuns, isActive, runAsUserId);
    }

    private static ZonedDateTime toZonedDateTime(final Timestamp timestamp) {
        return timestamp != null ? ZonedDateTime.of(timestamp.toLocalDateTime(), DateUtils.getDateTimeZoneOfTenant()) : null;
    }

    private static LocalDate toLocalDate(final Date date) {
        return date != null ? date.toLocalDate() : null;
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
