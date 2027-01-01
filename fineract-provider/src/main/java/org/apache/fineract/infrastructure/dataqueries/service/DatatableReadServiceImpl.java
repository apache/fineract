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
package org.apache.fineract.infrastructure.dataqueries.service;

import static java.util.Arrays.asList;
import static org.apache.fineract.infrastructure.core.service.database.SqlOperator.EQ;

import com.google.common.base.Splitter;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Ops;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.SimpleExpression;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.PagedLocalRequest;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.SqlOperator;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.portfolio.search.data.AdvancedQueryData;
import org.apache.fineract.portfolio.search.data.ColumnFilterData;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.query.QMAppuserRole;
import org.apache.fineract.query.QMPermission;
import org.apache.fineract.query.QMRole;
import org.apache.fineract.query.QMRolePermission;
import org.apache.fineract.query.QXRegisteredTable;
import org.jspecify.annotations.NonNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DatatableReadServiceImpl implements DatatableReadService {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final PlatformSecurityContext context;
    private final GenericDataService genericDataService;
    private final DataTableValidator dataTableValidator;
    private final SqlValidator sqlValidator;
    private final SearchUtil searchUtil;
    private final DatatableUtil datatableUtil;
    private final SQLQueryFactory queryFactory;

    @Override
    public List<DatatableData> retrieveDatatableNames(final String appTable) {
        QXRegisteredTable xRegisteredTable = new QXRegisteredTable("xRegisteredTable");

        SQLQuery<Tuple> query = queryFactory
                .select(xRegisteredTable.applicationTableName, xRegisteredTable.registeredTableName, xRegisteredTable.entitySubtype)
                .from(xRegisteredTable);

        BooleanBuilder where = new BooleanBuilder();
        where.and(hasDatatableReadPermission(xRegisteredTable));

        if (appTable != null) {
            where.and(xRegisteredTable.applicationTableName.like(appTable));
        }

        query.where(where);
        query.orderBy(xRegisteredTable.applicationTableName.asc(), xRegisteredTable.registeredTableName.asc());

        List<Tuple> result = query.fetch();
        final List<DatatableData> datatables = new ArrayList<>();

        for (final Tuple row : result) {
            final String appTableName = row.get(xRegisteredTable.applicationTableName);
            final String registeredDatatableName = row.get(xRegisteredTable.registeredTableName);
            final String entitySubType = row.get(xRegisteredTable.entitySubtype);
            final List<ResultsetColumnHeaderData> columnHeaderData = genericDataService.fillResultsetColumnHeaders(registeredDatatableName);

            datatables.add(DatatableData.create(appTableName, registeredDatatableName, entitySubType, columnHeaderData));
        }

        return datatables;
    }

    @Override
    public DatatableData retrieveDatatable(final String datatable) {
        sqlValidator.validate(datatable);

        QXRegisteredTable xRegisteredTable = new QXRegisteredTable("xRegisteredTable");

        Tuple row = queryFactory
                .select(xRegisteredTable.applicationTableName, xRegisteredTable.registeredTableName, xRegisteredTable.entitySubtype)
                .from(xRegisteredTable)
                .where(xRegisteredTable.registeredTableName.eq(datatable), hasDatatableReadPermission(xRegisteredTable))
                .orderBy(xRegisteredTable.applicationTableName.asc(), xRegisteredTable.registeredTableName.asc()).fetchFirst();

        if (row == null) {
            return null;
        }

        final String appTableName = row.get(xRegisteredTable.applicationTableName);
        final String registeredDatatableName = row.get(xRegisteredTable.registeredTableName);
        final String entitySubType = row.get(xRegisteredTable.entitySubtype);

        final List<ResultsetColumnHeaderData> columnHeaderData = genericDataService.fillResultsetColumnHeaders(registeredDatatableName);

        return DatatableData.create(appTableName, registeredDatatableName, entitySubType, columnHeaderData);
    }

    @Override
    public List<Map<String, Object>> queryDataTable(@NonNull String datatable, @NonNull String columnName, String columnValueString,
            @NonNull String resultColumnsString) {
        datatable = datatableUtil.validateDatatableRegistered(datatable);
        Map<String, ResultsetColumnHeaderData> headersByName = searchUtil
                .mapHeadersToName(genericDataService.fillResultsetColumnHeaders(datatable));

        List<String> resultColumns = asList(resultColumnsString.split(","));
        List<String> selectColumns = searchUtil.validateToJdbcColumnNames(resultColumns, headersByName, false);
        ResultsetColumnHeaderData column = searchUtil.validateToJdbcColumn(columnName, headersByName, false);

        Object columnValue = searchUtil.parseJdbcColumnValue(column, columnValueString, null, null, null, false, sqlGenerator);
        String sql = sqlGenerator.buildSelect(selectColumns, null, false) + " " + sqlGenerator.buildFrom(datatable, null, false) + " WHERE "
                + EQ.formatPlaceholder(sqlGenerator, column.getColumnName(), 1, null);
        SqlRowSet rowSet = jdbcTemplate.queryForRowSet(sql, columnValue); // NOSONAR

        List<Map<String, Object>> results = new ArrayList<>();
        while (rowSet.next()) {
            searchUtil.extractMapResult(rowSet, selectColumns, resultColumns, results);
        }
        return results;
    }

    @Override
    public Page<Map<String, Object>> queryDataTableAdvanced(@NonNull String datatable,
            @NonNull PagedLocalRequest<AdvancedQueryData> pagedRequest) {
        datatable = datatableUtil.validateDatatableRegistered(datatable);
        context.authenticatedUser().validateHasDatatableReadPermission(datatable);

        AdvancedQueryData request = pagedRequest.getRequest().orElseThrow();
        dataTableValidator.validateTableSearch(request);

        Map<String, ResultsetColumnHeaderData> headersByName = searchUtil
                .mapHeadersToName(genericDataService.fillResultsetColumnHeaders(datatable));
        String pkColumn = searchUtil.getFiltered(headersByName.values(), ResultsetColumnHeaderData::getIsColumnPrimaryKey).getColumnName();

        List<ColumnFilterData> columnFilters = request.getNonNullFilters();
        columnFilters.forEach(e -> e.setColumn(searchUtil.validateToJdbcColumnName(e.getColumn(), headersByName, false)));

        List<String> resultColumns = request.getNonNullResultColumns();
        List<String> selectColumns;
        if (resultColumns.isEmpty()) {
            resultColumns.add(pkColumn);
            selectColumns = new ArrayList<>();
            selectColumns.add(pkColumn);
        } else {
            selectColumns = searchUtil.validateToJdbcColumnNames(resultColumns, headersByName, false);
        }
        PageRequest pageable = pagedRequest.toPageable();
        PageRequest sortPageable;
        if (pageable.getSort().isSorted()) {
            List<Sort.Order> orders = pageable.getSort().toList();
            sortPageable = pageable.withSort(Sort.by(orders.stream()
                    .map(e -> e.withProperty(searchUtil.validateToJdbcColumnName(e.getProperty(), headersByName, false))).toList()));
        } else {
            pageable = pageable.withSort(Sort.Direction.DESC, pkColumn);
            sortPageable = pageable;
        }

        String dateFormat = pagedRequest.getDateFormat();
        String dateTimeFormat = pagedRequest.getDateTimeFormat();
        Locale locale = pagedRequest.getLocaleObject();

        var table = Expressions.stringTemplate("{0s}", sqlGenerator.escape(datatable));

        BooleanBuilder conditions = buildFilterPredicate(columnFilters, headersByName, dateFormat, dateTimeFormat, locale);

        List<Map<String, Object>> results = new ArrayList<>();

        // Use the same predicate for both count and page queries.
        Long totalElements = queryFactory.select(Wildcard.count).from(table).where(conditions).fetchOne();

        if (totalElements == null || totalElements == 0L) {
            return PageableExecutionUtils.getPage(results, pageable, () -> 0);
        }

        Expression<?>[] columns = selectColumns.stream()
                .map(column -> Expressions.simpleTemplate(Object.class, "{0s}", sqlGenerator.escape(column))).toArray(Expression<?>[]::new);

        SQLQuery<Tuple> query = queryFactory.select(columns).from(table).where(conditions);

        for (Sort.Order order : sortPageable.getSort()) {
            var sortColumn = Expressions.stringTemplate("{0s}", sqlGenerator.escape(order.getProperty()));

            query.orderBy(order.isAscending() ? sortColumn.asc() : sortColumn.desc());
        }

        if (pageable.isPaged()) {
            query.limit(pageable.getPageSize()).offset(pageable.getOffset());
        }

        var bindings = query.getSQL();

        SqlRowSet rowSet = jdbcTemplate.queryForRowSet(bindings.getSQL(), bindings.getNullFriendlyBindings().toArray());

        while (rowSet.next()) {
            searchUtil.extractMapResult(rowSet, selectColumns, resultColumns, results);
        }

        return PageableExecutionUtils.getPage(results, pageable, () -> totalElements);
    }

    @Override
    public boolean buildDataQueryEmbedded(@NonNull EntityTables entityTable, @NonNull String datatable, @NonNull AdvancedQueryData request,
            @NonNull List<String> selectColumns, @NonNull StringBuilder select, @NonNull StringBuilder from, @NonNull StringBuilder where,
            @NonNull List<Object> params, String mainAlias, String alias, String dateFormat, String dateTimeFormat, Locale locale) {
        List<String> resultColumns = request.getResultColumns();
        List<ColumnFilterData> columnFilters = request.getColumnFilters();
        if ((resultColumns == null || resultColumns.isEmpty()) && (columnFilters == null || columnFilters.isEmpty())) {
            return false;
        }
        datatable = datatableUtil.validateDatatableRegistered(datatable);
        context.authenticatedUser().validateHasDatatableReadPermission(datatable);

        Map<String, ResultsetColumnHeaderData> headersByName = searchUtil
                .mapHeadersToName(genericDataService.fillResultsetColumnHeaders(datatable));

        List<String> thisSelectColumns = searchUtil.validateToJdbcColumnNames(resultColumns, headersByName, true);
        if (columnFilters != null) {
            columnFilters.forEach(e -> e.setColumn(searchUtil.validateToJdbcColumnName(e.getColumn(), headersByName, false)));
        }

        select.append(sqlGenerator.buildSelect(thisSelectColumns, alias, true));
        selectColumns.addAll(thisSelectColumns);

        String joinType = "LEFT";
        if (searchUtil.buildQueryCondition(columnFilters, where, params, alias, headersByName, dateFormat, dateTimeFormat, locale, true,
                sqlGenerator)) {
            joinType = null; // INNER
        }
        from.append(sqlGenerator.buildJoin(datatable, alias, entityTable.getForeignKeyColumnNameOnDatatable(), mainAlias,
                entityTable.getRefColumn(), joinType));
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public GenericResultsetData retrieveDataTableGenericResultSet(final String dataTableName, final Long appTableId, final String order,
            final Long id) {
        this.context.authenticatedUser().validateHasDatatableReadPermission(dataTableName);
        final EntityTables entityTable = datatableUtil.queryForApplicationEntity(dataTableName);
        datatableUtil.checkMainResourceExistsWithinScope(entityTable, appTableId);
        return datatableUtil.retrieveDataTableGenericResultSet(entityTable, dataTableName, appTableId, order, id);
    }

    @Override
    public Long countDatatableEntries(final String datatableName, final Long appTableId, String foreignKeyColumn) {
        final String sqlString = "SELECT COUNT(" + sqlGenerator.escape(foreignKeyColumn) + ") FROM " + sqlGenerator.escape(datatableName)
                + " WHERE " + sqlGenerator.escape(foreignKeyColumn) + " = ?";
        return this.jdbcTemplate.queryForObject(sqlString, Long.class, appTableId); // NOSONAR
    }

    @Override
    public String getDataTableName(String url) {
        List<String> urlParts = Splitter.on('/').splitToList(url);
        return urlParts.get(3);
    }

    @Override
    public String getTableName(String url) {
        List<String> urlParts = Splitter.on('/').splitToList(url);
        return urlParts.get(4);
    }

    private BooleanExpression hasDatatableReadPermission(final QXRegisteredTable xRegisteredTable) {
        QMAppuserRole ur = new QMAppuserRole("ur");
        QMRole r = new QMRole("r");
        QMRolePermission rp = new QMRolePermission("rp");
        QMPermission p = new QMPermission("p");
        Long appuserId = context.authenticatedUser().getId();

        return SQLExpressions.select(Expressions.asString("f")).from(ur).innerJoin(r).on(r.id.eq(ur.roleId)).leftJoin(rp)
                .on(rp.roleId.eq(r.id)).leftJoin(p).on(p.id.eq(rp.permissionId))
                .where(ur.appuserId.eq(appuserId), p.code.in("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ")
                        .or(p.code.eq(Expressions.asString("READ_").concat(xRegisteredTable.registeredTableName))))
                .exists();
    }

    private BooleanBuilder buildFilterPredicate(List<ColumnFilterData> columnFilters, Map<String, ResultsetColumnHeaderData> headersByName,
            String dateFormat, String dateTimeFormat, Locale locale) {

        BooleanBuilder conditions = new BooleanBuilder();

        for (var columnFilter : columnFilters) {

            var columnHeader = searchUtil.validateToJdbcColumn(columnFilter.getColumn(), headersByName, false);

            var column = Expressions.simpleTemplate(Object.class, "{0s}", sqlGenerator.escape(columnHeader.getColumnName()));

            for (var filter : columnFilter.getFilters()) {

                List<Object> values = filter.getValues() == null ? List.of()
                        : filter.getValues().stream().map(value -> searchUtil.parseJdbcColumnValue(columnHeader, value, dateFormat,
                                dateTimeFormat, locale, false, sqlGenerator)).toList();
                filter.getOperator().validateValues(values);
                conditions.and(buildPredicate(column, filter.getOperator(), values));
            }
        }

        return conditions;
    }

    private Expression<?> filterValue(Object value) {
        return value == null ? Expressions.nullExpression() : Expressions.constant(value);
    }

    private Predicate buildPredicate(SimpleExpression<Object> column, SqlOperator operator, List<Object> values) {

        return switch (operator) {
            case NULL -> column.isNull();
            case NNULL -> column.isNotNull();

            case IN -> Expressions.predicate(Ops.IN, column, Expressions.constant(values));

            case NIN -> Expressions.predicate(Ops.IN, column, Expressions.constant(values)).not();

            case EQ -> Expressions.predicate(Ops.EQ, column, filterValue(values.get(0)));

            case NEQ -> Expressions.predicate(Ops.NE, column, filterValue(values.get(0)));

            case GT -> Expressions.predicate(Ops.GT, column, filterValue(values.get(0)));

            case GTE -> Expressions.predicate(Ops.GOE, column, filterValue(values.get(0)));

            case LT -> Expressions.predicate(Ops.LT, column, filterValue(values.get(0)));

            case LTE -> Expressions.predicate(Ops.LOE, column, filterValue(values.get(0)));

            case BTW, NBTW -> {
                var between = Expressions.predicate(Ops.BETWEEN, column, filterValue(values.get(0)), filterValue(values.get(1)));

                yield operator == SqlOperator.BTW ? between : between.not();
            }

            case LIKE, NLIKE -> {
                var like = Expressions.booleanTemplate("{0} LIKE CONCAT('%', {1}, '%')", column, filterValue(values.get(0)));

                yield operator == SqlOperator.LIKE ? like : like.not();
            }
        };
    }

}
