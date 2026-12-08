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
package org.apache.fineract.infrastructure.core.service.database;

import static org.apache.fineract.query.informationschema.QColumns.columns;
import static org.apache.fineract.query.pgcatalog.QPgIndexes.pgIndexes;

import com.querydsl.core.types.dsl.Coalesce;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.Param;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLTemplates;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PostgreSQLQueryService implements DatabaseQueryService {

    private static final SQLTemplates CATALOG_TEMPLATES = PostgreSQLTemplates.builder().printSchema().build();
    private static final Param<String> TABLE_NAME = new Param<>(String.class, "tableName");

    private final DatabaseTypeResolver databaseTypeResolver;

    @Override
    public boolean isSupported() {
        return databaseTypeResolver.isPostgreSQL();
    }

    @Override
    public boolean isTablePresent(DataSource dataSource, String tableName) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        Integer result = jdbcTemplate.queryForObject(
                "SELECT COUNT(table_name) FROM information_schema.tables " + "WHERE table_schema = current_schema() AND table_name = ?",
                Integer.class, tableName);
        return Objects.equals(result, 1);
    }

    @Override
    public SqlRowSet getTableColumns(final DataSource dataSource, final String tableName) {
        final Coalesce<Integer> maxLength = new Coalesce<>(Integer.class, columns.characterMaximumLength).add(columns.numericPrecision)
                .add(columns.datetimePrecision);
        final SQLBindings bindings = new SQLQuery<Void>(CATALOG_TEMPLATES)
                .select(columns.columnName, columns.isNullable, columns.dataType, maxLength.as("max_length"),
                        columns.ordinalPosition.eq(Expressions.ONE).as("column_key"))
                .from(columns)
                .where(columns.tableCatalog.eq(Expressions.stringTemplate("current_catalog")),
                        columns.tableSchema.eq(Expressions.stringTemplate("current_schema()")), columns.tableName.eq(TABLE_NAME))
                .orderBy(columns.ordinalPosition.asc()).set(TABLE_NAME, tableName).getSQL();
        final SqlRowSet columnDefinitions = new JdbcTemplate(dataSource).queryForRowSet(bindings.getSQL(),
                bindings.getNullFriendlyBindings().toArray());
        if (columnDefinitions.next()) {
            return columnDefinitions;
        }
        throw new IllegalArgumentException("Table " + tableName + " is not found");
    }

    @Override
    public List<IndexDetail> getTableIndexes(final DataSource dataSource, final String tableName) {
        final SQLBindings bindings = tableIndexesQuery(tableName);
        final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        final List<String> indexNames = jdbcTemplate.queryForList(bindings.getSQL(), String.class,
                bindings.getNullFriendlyBindings().toArray());
        if (indexNames.isEmpty()) {
            throw new IllegalArgumentException("Table " + tableName + " is not found");
        }
        return indexNames.stream().map(IndexDetail::new).collect(Collectors.toCollection(ArrayList::new));
    }

    static SQLBindings tableIndexesQuery(final String tableName) {
        return new SQLQuery<Void>(CATALOG_TEMPLATES).select(pgIndexes.indexname).from(pgIndexes)
                .where(pgIndexes.schemaname.eq(Expressions.stringTemplate("current_schema()")), pgIndexes.tablename.eq(TABLE_NAME))
                .set(TABLE_NAME, tableName).getSQL();
    }
}
