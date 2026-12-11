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
package org.apache.fineract.commands.service;

import static org.apache.fineract.commands.domain.CommandProcessingResultType.AWAITING_APPROVAL;
import static org.apache.fineract.commands.domain.CommandProcessingResultType.REJECTED;
import static org.apache.fineract.commands.domain.CommandProcessingResultType.UNDER_PROCESSING;

import com.querydsl.core.types.Expression;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.SimpleExpression;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.fineract.commands.domain.CommandProcessingResultType;
import org.apache.fineract.infrastructure.security.utils.SQLBuilder;
import org.apache.fineract.infrastructure.security.utils.SQLBuilder.WhereLogicalOperator;
import org.apache.fineract.query.QMPortfolioCommandSource;

/**
 * Each identifier of a command is reported twice by the audit API: the value the command returned and the value it was
 * submitted with. Rows written before the result columns existed hold the returned values in the request columns, so
 * these helpers pick the right column per row.
 */
public final class AuditColumns {

    private static final String RESULT_IDS_WRITTEN = "aud.result_ids_written";
    private static final String SUBMITTED_IDS_KEPT = "aud.submitted_ids_kept";
    private static final String STATUS = "aud.status";
    /*
     * Statuses of commands that never reached the point where their submitted identifiers used to be overwritten, for
     * rows inserted before they were kept.
     */
    private static final List<Integer> NEVER_OVERWRITTEN = Stream.of(AWAITING_APPROVAL, REJECTED, UNDER_PROCESSING)
            .map(CommandProcessingResultType::getValue).toList();

    private AuditColumns() {}

    /**
     * SQL expression for the returned value of the given request column, e.g. {@code resource_id}. Commands that were
     * never processed have no returned values; for those the submitted value is reported, as it always was.
     */
    public static String returned(final String column) {
        return "(CASE WHEN " + RESULT_IDS_WRITTEN + " = true THEN aud.result_" + column + " ELSE aud." + column + " END)";
    }

    /**
     * SQL expression for the submitted value of the given request column. Rows inserted before submitted identifiers
     * were kept had them overwritten by the returned ones once processing got that far, which a processed or failed
     * status cannot rule out; the value is null on those rows.
     */
    public static String submitted(final String column) {
        return "(CASE WHEN " + SUBMITTED_IDS_KEPT + " = true OR " + RESULT_IDS_WRITTEN + " = true OR " + STATUS + " IN ("
                + NEVER_OVERWRITTEN.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ") THEN aud." + column + " END)";
    }

    /**
     * QueryDSL form of {@link #returned(String)}: the result column for rows whose returned identifiers were written,
     * the request column otherwise.
     *
     * @param aud
     *            the command source table
     * @param resultColumn
     *            the {@code result_*} column
     * @param column
     *            the request column
     */
    public static <T> Expression<T> returned(final QMPortfolioCommandSource aud, final Expression<T> resultColumn,
            final Expression<T> column) {
        return new CaseBuilder().when(aud.resultIdsWritten.isTrue()).then(resultColumn).otherwise(column);
    }

    /**
     * QueryDSL form of {@link #submitted(String)}: the request column where it still holds the submitted value, null
     * otherwise.
     *
     * @param aud
     *            the command source table
     * @param column
     *            the request column
     */
    public static <T> Expression<T> submitted(final QMPortfolioCommandSource aud, final Expression<T> column) {
        return new CaseBuilder().when(aud.submittedIdsKept.isTrue().or(aud.resultIdsWritten.isTrue()).or(aud.status.in(NEVER_OVERWRITTEN)))
                .then(column).otherwise(Expressions.<T>nullExpression());
    }

    /**
     * Adds an equality filter on the returned value of the given request column, if the value is not null.
     */
    public static void addReturnedCriteria(final SQLBuilder criteria, final String column, final Object value) {
        if (value == null) {
            return;
        }
        // AND binds tighter than OR: (written AND result_column = ?) OR (not written AND column = ?)
        criteria.addSubOperation((SQLBuilder sub) -> {
            sub.addCriteria(RESULT_IDS_WRITTEN + " =", true, WhereLogicalOperator.NONE);
            sub.addCriteria("aud.result_" + column + " =", value, WhereLogicalOperator.AND);
            sub.addCriteria(RESULT_IDS_WRITTEN + " =", false, WhereLogicalOperator.OR);
            sub.addCriteria("aud." + column + " =", value, WhereLogicalOperator.AND);
        });
    }

    /**
     * Adds an equality filter on the submitted value of the given request column, if the value is not null.
     */
    public static void addSubmittedCriteria(final SQLBuilder criteria, final String column, final Object value) {
        if (value == null) {
            return;
        }
        criteria.addCriteria("aud." + column + " =", value);
        criteria.addSubOperation((SQLBuilder sub) -> {
            sub.addCriteria(SUBMITTED_IDS_KEPT + " =", true, WhereLogicalOperator.NONE);
            sub.addCriteria(RESULT_IDS_WRITTEN + " =", true, WhereLogicalOperator.OR);
            NEVER_OVERWRITTEN.forEach(status -> sub.addCriteria(STATUS + " =", status, WhereLogicalOperator.OR));
        });
    }

    /**
     * QueryDSL form of {@link #addReturnedCriteria(SQLBuilder, String, Object)}: an equality filter on the returned
     * value of the given request column, or null (no filter) if the value is null.
     *
     * @param aud
     *            the command source table
     * @param resultColumn
     *            the {@code result_*} column
     * @param column
     *            the request column
     * @param value
     *            the value to filter on, may be null
     */
    public static <T> BooleanExpression returnedEquals(final QMPortfolioCommandSource aud, final SimpleExpression<T> resultColumn,
            final SimpleExpression<T> column, final T value) {
        if (value == null) {
            return null;
        }
        // rows where result_ids_written is null match neither branch, as before
        return aud.resultIdsWritten.eq(true).and(resultColumn.eq(value)).or(aud.resultIdsWritten.eq(false).and(column.eq(value)));
    }

    /**
     * QueryDSL form of {@link #addSubmittedCriteria(SQLBuilder, String, Object)}: an equality filter on the submitted
     * value of the given request column, or null (no filter) if the value is null.
     *
     * @param aud
     *            the command source table
     * @param column
     *            the request column
     * @param value
     *            the value to filter on, may be null
     */
    public static <T> BooleanExpression submittedEquals(final QMPortfolioCommandSource aud, final SimpleExpression<T> column,
            final T value) {
        if (value == null) {
            return null;
        }
        return column.eq(value).and(aud.submittedIdsKept.eq(true).or(aud.resultIdsWritten.eq(true)).or(aud.status.in(NEVER_OVERWRITTEN)));
    }
}
