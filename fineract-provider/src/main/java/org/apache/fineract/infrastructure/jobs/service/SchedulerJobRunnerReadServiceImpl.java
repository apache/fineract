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
package org.apache.fineract.infrastructure.jobs.service;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.api.IdTypeResolver;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.jobs.data.JobDetailData;
import org.apache.fineract.infrastructure.jobs.data.JobDetailHistoryData;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistoryRepository;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetail;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetailRepository;
import org.apache.fineract.infrastructure.jobs.exception.JobNotFoundException;
import org.apache.fineract.infrastructure.jobs.exception.OperationNotAllowedException;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.query.QJob;
import org.jspecify.annotations.NonNull;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SchedulerJobRunnerReadServiceImpl implements SchedulerJobRunnerReadService, ScheduledJobReadService {

    private final JdbcTemplate jdbcTemplate;
    private final ColumnValidator columnValidator;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final ScheduledJobDetailRepository jobDetailRepository;
    private final ScheduledJobRunHistoryRepository scheduledJobRunHistoryRepository;
    private final SchedulerDetailRepository schedulerDetailRepository;
    private final PaginationHelper paginationHelper;
    private final SqlValidator sqlValidator;
    private final SQLQueryFactory queryFactory;

    @Override
    public ScheduledJobDetail findByJobId(final Long jobId) {
        return this.jobDetailRepository.findByJobId(jobId);
    }

    @Override
    public SchedulerDetail retrieveSchedulerDetail() {
        final List<SchedulerDetail> schedulerDetailList = schedulerDetailRepository.findAllSchedulerDetails();
        if (schedulerDetailList != null && !schedulerDetailList.isEmpty()) {
            return schedulerDetailList.get(0);
        }
        return null;
    }

    @Override
    public List<JobDetailData> findAllJobDetails() {
        return jobDetailRepository.getAllData();
    }

    @Override
    public JobDetailData retrieveOne(IdTypeResolver.@NonNull IdType idType, String identifier) {
        JobDetailData jobDetail = switch (idType) {
            case ID -> jobDetailRepository.getDataById(Long.valueOf(identifier));
            case SHORT_NAME -> jobDetailRepository.getDataByShortName(identifier);
            default -> null;
        };
        if (jobDetail == null) {
            throw new JobNotFoundException(idType, identifier);
        }
        return jobDetail;
    }

    @Override
    public List<ScheduledJobDetail> retrieveAllJobs(final String nodeId) {
        return this.jobDetailRepository.findAllJobs(Integer.parseInt(nodeId));
    }

    @Override
    public ScheduledJobDetail findByJobKey(final String jobKey) {
        return this.jobDetailRepository.findByJobKey(jobKey);
    }

    @Override
    public Long fetchMaxVersionBy(final String jobKey) {
        Long version = 0L;
        final Long versionFromDB = this.scheduledJobRunHistoryRepository.findMaxVersionByJobKey(jobKey);
        if (versionFromDB != null) {
            version = versionFromDB;
        }
        return version;
    }

    @Override
    public Page<JobDetailHistoryData> retrieveJobHistory(IdTypeResolver.@NonNull IdType idType, String identifier,
            SearchParameters searchParameters) {
        sqlValidator.validate(searchParameters.getOrderBy());
        sqlValidator.validate(searchParameters.getSortOrder());
        if (!isJobExist(idType, identifier)) {
            throw new JobNotFoundException(idType, identifier);
        }
        final JobHistoryMapper jobHistoryMapper = new JobHistoryMapper(sqlGenerator);
        final StringBuilder sqlBuilder = new StringBuilder("select " + sqlGenerator.calcFoundRows() + " ").append(jobHistoryMapper.schema())
                .append(" where job.");
        Object idParam;
        switch (idType) {
            case ID -> {
                sqlBuilder.append("id");
                idParam = Long.valueOf(identifier);
            }
            case SHORT_NAME -> {
                sqlBuilder.append("short_name");
                idParam = identifier;
            }
            default -> throw new JobNotFoundException(idType, identifier);
        }
        sqlBuilder.append(" = ?");
        if (searchParameters.hasOrderBy()) {
            sqlBuilder.append(" order by ").append(searchParameters.getOrderBy());
            this.columnValidator.validateSqlInjection(sqlBuilder.toString(), searchParameters.getOrderBy());
            if (searchParameters.hasSortOrder()) {
                sqlBuilder.append(' ').append(searchParameters.getSortOrder());
                this.columnValidator.validateSqlInjection(sqlBuilder.toString(), searchParameters.getSortOrder());
            }
        }

        if (searchParameters.hasLimit()) {
            sqlBuilder.append(" ");
            if (searchParameters.hasOffset()) {
                sqlBuilder.append(sqlGenerator.limit(searchParameters.getLimit(), searchParameters.getOffset()));
            } else {
                sqlBuilder.append(sqlGenerator.limit(searchParameters.getLimit()));
            }
        }

        return this.paginationHelper.fetchPage(this.jdbcTemplate, sqlBuilder.toString(), new Object[] { idParam }, jobHistoryMapper);
    }

    @Override
    @NonNull
    public Long retrieveId(IdTypeResolver.@NonNull IdType idType, String identifier) {
        return switch (idType) {
            case ID -> Long.valueOf(identifier);
            case SHORT_NAME ->
                jobDetailRepository.findIdByShortName(identifier).orElseThrow(() -> new JobNotFoundException(idType, identifier));
            default -> throw new JobNotFoundException(idType, identifier);
        };
    }

    @Override
    public boolean isUpdatesAllowed() {
        final QJob job = new QJob("job");
        final List<String> names = this.queryFactory.select(job.displayName).from(job)
                .where(job.currentlyRunning.isTrue(), job.updatesAllowed.isFalse()).fetch();
        if (names.size() > 0) {
            final String listVals = names.toString();
            final String jobNames = listVals.substring(listVals.indexOf("[") + 1, listVals.indexOf("]"));
            throw new OperationNotAllowedException(jobNames);
        }
        return true;
    }

    private boolean isJobExist(IdTypeResolver.@NonNull IdType idType, @NonNull String jobId) {
        return switch (idType) {
            case ID -> jobDetailRepository.existsById(Long.valueOf(jobId));
            case SHORT_NAME -> jobDetailRepository.existsByShortName(jobId);
            default -> false;
        };
    }

    private static final class JobHistoryMapper implements RowMapper<JobDetailHistoryData> {

        private final String sql;

        JobHistoryMapper(DatabaseSpecificSQLGenerator sqlGenerator) {
            sql = " runHistory.id, runHistory.version, runHistory.start_time as runStartTime, runHistory.end_time as runEndTime, "
                    + "runHistory." + sqlGenerator.escape("status")
                    + ", runHistory.error_message as jobRunErrorMessage, runHistory.trigger_type as triggerType, runHistory.error_log as jobRunErrorLog "
                    + "from job job join job_run_history runHistory ON job.id=runHistory.job_id";
        }

        private String schema() {
            return sql;
        }

        @Override
        public JobDetailHistoryData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            final Long id = rs.getLong("id");
            final Long version = rs.getLong("version");
            final Instant jobRunStartTime = rs.getTimestamp("runStartTime") != null ? rs.getTimestamp("runStartTime").toInstant() : null;
            final Instant jobRunEndTime = rs.getTimestamp("runEndTime") != null ? rs.getTimestamp("runEndTime").toInstant() : null;
            final String status = rs.getString("status");
            final String jobRunErrorMessage = rs.getString("jobRunErrorMessage");
            final String triggerType = rs.getString("triggerType");
            final String jobRunErrorLog = rs.getString("jobRunErrorLog");
            return new JobDetailHistoryData().setId(id).setVersion(version).setJobRunStartTime(jobRunStartTime)
                    .setJobRunEndTime(jobRunEndTime).setStatus(status).setJobRunErrorMessage(jobRunErrorMessage).setTriggerType(triggerType)
                    .setJobRunErrorLog(jobRunErrorLog);
        }
    }
}
