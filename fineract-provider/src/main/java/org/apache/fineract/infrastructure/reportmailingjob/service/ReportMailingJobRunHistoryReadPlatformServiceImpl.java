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
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobRunHistoryData;
import org.apache.fineract.query.QMReportMailingJobRunHistory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportMailingJobRunHistoryReadPlatformServiceImpl implements ReportMailingJobRunHistoryReadPlatformService {

    private static final QMReportMailingJobRunHistory RUN_HISTORY = new QMReportMailingJobRunHistory("rmjrh");

    /**
     * Supported {@code orderBy} values for report mailing job run history, accepting both the underlying column names
     * and the former native SQL aliases in any case.
     */
    private static final Map<String, Expression<?>> ORDER_BY_COLUMNS = Map.ofEntries(Map.entry("id", RUN_HISTORY.id),
            Map.entry("job_id", RUN_HISTORY.jobId), Map.entry("reportmailingjobid", RUN_HISTORY.jobId),
            Map.entry("start_datetime", RUN_HISTORY.startDatetime), Map.entry("startdatetime", RUN_HISTORY.startDatetime),
            Map.entry("end_datetime", RUN_HISTORY.endDatetime), Map.entry("enddatetime", RUN_HISTORY.endDatetime),
            Map.entry("status", RUN_HISTORY.status), Map.entry("error_message", RUN_HISTORY.errorMessage),
            Map.entry("errormessage", RUN_HISTORY.errorMessage), Map.entry("error_log", RUN_HISTORY.errorLog),
            Map.entry("errorlog", RUN_HISTORY.errorLog));

    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public Page<ReportMailingJobRunHistoryData> retrieveRunHistoryByJobId(final Long reportMailingJobId,
            final SearchParameters searchParameters) {
        final SQLQuery<Tuple> query = queryFactory.select(RUN_HISTORY.id, RUN_HISTORY.jobId, RUN_HISTORY.startDatetime,
                RUN_HISTORY.endDatetime, RUN_HISTORY.status, RUN_HISTORY.errorMessage, RUN_HISTORY.errorLog).from(RUN_HISTORY);
        final SQLQuery<Long> countQuery = queryFactory.select(RUN_HISTORY.id.count()).from(RUN_HISTORY);

        if (reportMailingJobId != null) {
            query.where(RUN_HISTORY.jobId.eq(reportMailingJobId));
            countQuery.where(RUN_HISTORY.jobId.eq(reportMailingJobId));
        }

        if (searchParameters != null) {
            if (searchParameters.hasOrderBy()) {
                final Expression<?> column = orderByColumn(searchParameters.getOrderBy());
                final Order order = searchParameters.hasSortOrder() ? parseSortOrder(searchParameters.getSortOrder()) : Order.ASC;
                query.orderBy(orderSpecifier(order, column));
            }

            if (searchParameters.hasLimit()) {
                query.limit(searchParameters.getLimit());
                if (searchParameters.hasOffset()) {
                    query.offset(searchParameters.getOffset());
                }
            }
        }

        final List<ReportMailingJobRunHistoryData> history = query.fetch().stream()
                .map(ReportMailingJobRunHistoryReadPlatformServiceImpl::toRunHistoryData).toList();
        final Long total = countQuery.fetchOne();

        return new Page<>(history, total == null ? 0 : Math.toIntExact(total));
    }

    private static Expression<?> orderByColumn(final String orderBy) {
        final Expression<?> column = ORDER_BY_COLUMNS.get(orderBy.toLowerCase(Locale.ROOT));
        if (column == null) {
            throw new PlatformApiDataValidationException(List.of(ApiParameterError.parameterError(
                    "validation.msg.reportmailingjob.runhistory.orderBy.value.is.not.supported", "The orderBy value '" + orderBy
                            + "' is not supported. The supported orderBy values are " + new TreeSet<>(ORDER_BY_COLUMNS.keySet()),
                    "orderBy", orderBy)));
        }
        return column;
    }

    private static Order parseSortOrder(final String sortOrder) {
        return switch (sortOrder.toUpperCase(Locale.ROOT)) {
            case "ASC" -> Order.ASC;
            case "DESC" -> Order.DESC;
            default -> throw new PlatformApiDataValidationException(
                    List.of(ApiParameterError.parameterError("validation.msg.reportmailingjob.runhistory.sortOrder.value.is.not.supported",
                            "The sortOrder value '" + sortOrder + "' is not supported. The supported sortOrder values are ASC, DESC",
                            "sortOrder", sortOrder)));
        };
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static OrderSpecifier<?> orderSpecifier(final Order order, final Expression<?> column) {
        return new OrderSpecifier(order, column);
    }

    private static ReportMailingJobRunHistoryData toRunHistoryData(final Tuple row) {
        return ReportMailingJobRunHistoryData.newInstance(row.get(RUN_HISTORY.id), row.get(RUN_HISTORY.jobId),
                JdbcSupport.toZonedDateTime(row.get(RUN_HISTORY.startDatetime)),
                JdbcSupport.toZonedDateTime(row.get(RUN_HISTORY.endDatetime)), row.get(RUN_HISTORY.status),
                row.get(RUN_HISTORY.errorMessage), row.get(RUN_HISTORY.errorLog));
    }
}
