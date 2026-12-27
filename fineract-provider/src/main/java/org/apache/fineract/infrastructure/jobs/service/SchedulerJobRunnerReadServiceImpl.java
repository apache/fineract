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

import static org.apache.fineract.query.QJob.job;
import static org.apache.fineract.query.QJobRunHistory.jobRunHistory;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.api.IdTypeResolver;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.jobs.data.JobDetailData;
import org.apache.fineract.infrastructure.jobs.data.JobDetailHistoryData;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistoryRepository;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetail;
import org.apache.fineract.infrastructure.jobs.domain.SchedulerDetailRepository;
import org.apache.fineract.infrastructure.jobs.exception.JobNotFoundException;
import org.apache.fineract.infrastructure.jobs.exception.JobRunNotFoundException;
import org.apache.fineract.infrastructure.jobs.exception.OperationNotAllowedException;
import org.apache.fineract.query.QJob;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SchedulerJobRunnerReadServiceImpl implements SchedulerJobRunnerReadService, ScheduledJobReadService {

    /**
     * What each supported {@code orderBy} value of the run history sorts on. Both the column names and the aliases of
     * the former native query are accepted, in any case, as before.
     */
    private static final Map<String, Expression<?>> ORDER_BY_COLUMNS = Map.ofEntries(Map.entry("id", jobRunHistory.id),
            Map.entry("version", jobRunHistory.version), Map.entry("start_time", jobRunHistory.startTime),
            Map.entry("runstarttime", jobRunHistory.startTime), Map.entry("end_time", jobRunHistory.endTime),
            Map.entry("runendtime", jobRunHistory.endTime), Map.entry("status", jobRunHistory.status),
            Map.entry("error_message", jobRunHistory.errorMessage), Map.entry("jobrunerrormessage", jobRunHistory.errorMessage),
            Map.entry("trigger_type", jobRunHistory.triggerType), Map.entry("triggertype", jobRunHistory.triggerType),
            Map.entry("error_log", jobRunHistory.errorLog), Map.entry("jobrunerrorlog", jobRunHistory.errorLog));

    private final ScheduledJobDetailRepository jobDetailRepository;
    private final ScheduledJobRunHistoryRepository scheduledJobRunHistoryRepository;
    private final SchedulerDetailRepository schedulerDetailRepository;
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
        if (!isJobExist(idType, identifier)) {
            throw new JobNotFoundException(idType, identifier);
        }
        final Predicate filter = jobFilter(idType, identifier);

        final SQLQuery<Tuple> query = selectHistory().where(filter);
        if (searchParameters.hasOrderBy()) {
            final Order order = "DESC".equalsIgnoreCase(searchParameters.getSortOrder()) ? Order.DESC : Order.ASC;
            query.orderBy(orderSpecifier(order, orderByColumn(searchParameters.getOrderBy())));
        }
        // as before, an offset is only applied together with a limit
        if (searchParameters.hasLimit()) {
            query.limit(searchParameters.getLimit());
            if (searchParameters.hasOffset()) {
                query.offset(searchParameters.getOffset());
            }
        }
        final List<JobDetailHistoryData> history = query.fetch().stream().map(SchedulerJobRunnerReadServiceImpl::toHistoryData).toList();

        final Long total = this.queryFactory.select(jobRunHistory.id.count()).from(job).innerJoin(jobRunHistory)
                .on(jobRunHistory.jobId.eq(job.id)).where(filter).fetchOne();
        return new Page<>(history, total == null ? 0 : Math.toIntExact(total));
    }

    @Override
    public JobDetailHistoryData retrieveJobRun(@NonNull final Long jobId, @NonNull final Long runId) {
        final Tuple run = selectHistory().where(job.id.eq(jobId), jobRunHistory.id.eq(runId)).fetchOne();
        if (run == null) {
            throw new JobRunNotFoundException(jobId, runId);
        }
        return toHistoryData(run);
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

    private static Predicate jobFilter(IdTypeResolver.IdType idType, String identifier) {
        return switch (idType) {
            case ID -> job.id.eq(Long.valueOf(identifier));
            case SHORT_NAME -> job.shortName.eq(identifier);
            default -> throw new JobNotFoundException(idType, identifier);
        };
    }

    private static Expression<?> orderByColumn(final String orderBy) {
        final Expression<?> column = ORDER_BY_COLUMNS.get(orderBy.toLowerCase(Locale.ROOT));
        if (column == null) {
            throw new PlatformApiDataValidationException(List.of(ApiParameterError.parameterError(
                    "validation.msg.jobs.runhistory.orderBy.value.is.not.supported", "The orderBy value '" + orderBy
                            + "' is not supported. The supported orderBy values are " + new TreeSet<>(ORDER_BY_COLUMNS.keySet()),
                    "orderBy", orderBy)));
        }
        return column;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static OrderSpecifier<?> orderSpecifier(final Order order, final Expression<?> column) {
        return new OrderSpecifier(order, column);
    }

    private SQLQuery<Tuple> selectHistory() {
        return this.queryFactory
                .select(jobRunHistory.id, jobRunHistory.version, jobRunHistory.startTime, jobRunHistory.endTime, jobRunHistory.status,
                        jobRunHistory.errorMessage, jobRunHistory.triggerType, jobRunHistory.errorLog)
                .from(job).innerJoin(jobRunHistory).on(jobRunHistory.jobId.eq(job.id));
    }

    private static JobDetailHistoryData toHistoryData(final Tuple row) {
        final Timestamp startTime = row.get(jobRunHistory.startTime);
        final Timestamp endTime = row.get(jobRunHistory.endTime);
        return new JobDetailHistoryData().setId(row.get(jobRunHistory.id)).setVersion(row.get(jobRunHistory.version))
                .setJobRunStartTime(startTime == null ? null : startTime.toInstant())
                .setJobRunEndTime(endTime == null ? null : endTime.toInstant()).setStatus(row.get(jobRunHistory.status))
                .setJobRunErrorMessage(row.get(jobRunHistory.errorMessage)).setTriggerType(row.get(jobRunHistory.triggerType))
                .setJobRunErrorLog(row.get(jobRunHistory.errorLog));
    }

    @Override
    public ScheduledJobRunHistory findRunHistoryById(final Long runId) {
        return this.scheduledJobRunHistoryRepository.findById(runId).orElse(null);
    }
}
