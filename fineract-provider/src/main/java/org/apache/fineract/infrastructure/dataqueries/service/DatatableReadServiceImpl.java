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
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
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

    protected final JdbcTemplate jdbcTemplate;
    protected final DatabaseSpecificSQLGenerator sqlGenerator;
    protected final PlatformSecurityContext context;
    protected final GenericDataService genericDataService;
    protected final DataTableValidator dataTableValidator;
    protected final SqlValidator sqlValidator;
    protected final SearchUtil searchUtil;
    protected final DatatableUtil datatableUtil;
    protected final SQLQueryFactory queryFactory;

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

        String select = sqlGenerator.buildSelect(selectColumns, null, false);
        String from = " " + sqlGenerator.buildFrom(datatable, null, false);
        StringBuilder where = new StringBuilder();
        ArrayList<Object> params = new ArrayList<>();
        searchUtil.buildQueryCondition(columnFilters, where, params, null, headersByName, dateFormat, dateTimeFormat, locale, false,
                sqlGenerator);

        List<Map<String, Object>> results = new ArrayList<>();
        Object[] args = params.toArray();

        // Execute the count Query
        String countQuery = "SELECT COUNT(*)" + from + where;
        Integer totalElements = jdbcTemplate.queryForObject(countQuery, Integer.class, args); // NOSONAR
        if (totalElements == null || totalElements == 0) {
            return PageableExecutionUtils.getPage(results, pageable, () -> 0);
        }

        StringBuilder query = new StringBuilder().append(select).append(from).append(where);
        query.append(" ").append(sqlGenerator.buildOrderBy(sortPageable.getSort().toList(), null, false));
        if (pageable.isPaged()) {
            query.append(" ").append(sqlGenerator.limit(pageable.getPageSize(), (int) pageable.getOffset()));
        }

        SqlRowSet rowSet = jdbcTemplate.queryForRowSet(query.toString(), args);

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

}
