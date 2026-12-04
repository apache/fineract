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

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.Param;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLTemplates;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Component;

@Component
public class MySQLQueryService implements DatabaseQueryService {

    private static final InformationSchemaColumns COLUMNS = new InformationSchemaColumns();
    private static final Param<String> TABLE_NAME = new Param<>(String.class, "tableName");
    private static final SQLTemplates CATALOG_TEMPLATES = MySQLTemplates.builder().printSchema().build();

    private final DatabaseTypeResolver databaseTypeResolver;

    public MySQLQueryService(final DatabaseTypeResolver databaseTypeResolver) {
        this.databaseTypeResolver = databaseTypeResolver;
    }

    @Override
    public boolean isSupported() {
        return databaseTypeResolver.isMySQL();
    }

    @Override
    public boolean isTablePresent(DataSource dataSource, String tableName) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        return jdbcTemplate.queryForRowSet("SHOW TABLES LIKE ?", tableName).next();
    }

    @Override
    public SqlRowSet getTableColumns(final DataSource dataSource, final String tableName) {
        final SQLBindings bindings = new SQLQuery<Void>(CATALOG_TEMPLATES)
                .select(COLUMNS.columnName, COLUMNS.isNullable, COLUMNS.dataType, COLUMNS.characterMaximumLength, COLUMNS.columnKey)
                .from(COLUMNS).where(COLUMNS.tableSchema.eq(Expressions.stringTemplate("SCHEMA()")), COLUMNS.tableName.eq(TABLE_NAME))
                .orderBy(COLUMNS.ordinalPosition.asc()).set(TABLE_NAME, tableName).getSQL();
        final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        final SqlRowSet columnDefinitions = jdbcTemplate.queryForRowSet(bindings.getSQL(), bindings.getNullFriendlyBindings().toArray());
        if (columnDefinitions.next()) {
            return columnDefinitions;
        }
        throw new IllegalArgumentException("Table " + tableName + " is not found");
    }

    @Override
    public List<IndexDetail> getTableIndexes(DataSource dataSource, String tableName) {
        final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        final String sql = "SELECT i.INDEX_NAME FROM INFORMATION_SCHEMA.STATISTICS i WHERE TABLE_SCHEMA = schema() AND TABLE_NAME = ?";
        final SqlRowSet indexDefinitions = jdbcTemplate.queryForRowSet(sql, new Object[] { tableName }); // NOSONAR
        if (indexDefinitions.next()) {
            return DatabaseIndexMapper.getIndexDetails(indexDefinitions);
        } else {
            throw new IllegalArgumentException("Table " + tableName + " is not found");
        }
    }

    private static final class InformationSchemaColumns extends RelationalPathBase<Object> {

        private static final long serialVersionUID = 1L;

        private final StringPath tableSchema = createString("TABLE_SCHEMA");
        private final StringPath tableName = createString("TABLE_NAME");
        private final StringPath columnName = createString("COLUMN_NAME");
        private final StringPath isNullable = createString("IS_NULLABLE");
        private final StringPath dataType = createString("DATA_TYPE");
        private final NumberPath<Long> characterMaximumLength = createNumber("CHARACTER_MAXIMUM_LENGTH", Long.class);
        private final StringPath columnKey = createString("COLUMN_KEY");
        private final NumberPath<Long> ordinalPosition = createNumber("ORDINAL_POSITION", Long.class);

        private InformationSchemaColumns() {
            super(Object.class, "c", "INFORMATION_SCHEMA", "COLUMNS");
        }
    }
}
