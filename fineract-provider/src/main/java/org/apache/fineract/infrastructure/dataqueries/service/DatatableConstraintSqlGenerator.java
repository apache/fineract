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

import java.util.Arrays;
import java.util.List;
import liquibase.change.ColumnConfig;
import liquibase.database.Database;
import liquibase.database.ObjectQuotingStrategy;
import liquibase.database.core.MySQLDatabase;
import liquibase.database.core.PostgresDatabase;
import liquibase.sql.Sql;
import liquibase.sqlgenerator.SqlGeneratorFactory;
import liquibase.statement.SqlStatement;
import liquibase.statement.core.AddUniqueConstraintStatement;
import liquibase.structure.core.Column;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.springframework.stereotype.Component;

/**
 * Generates the DDL for the unique constraint of a datatable column with Liquibase, which knows the syntax and the
 * quoting rules of each database.
 */
@Component
@RequiredArgsConstructor
public class DatatableConstraintSqlGenerator {

    private final DatabaseTypeResolver databaseTypeResolver;

    public List<String> addUniqueConstraint(final String tableName, final String columnName, final String constraintName) {
        final ColumnConfig column = new ColumnConfig().setName(columnName);
        return generate(new AddUniqueConstraintStatement(null, null, tableName, new ColumnConfig[] { column }, constraintName));
    }

    private List<String> generate(final SqlStatement statement) {
        return Arrays.stream(SqlGeneratorFactory.getInstance().generateSql(statement, createDatabase())).map(Sql::toSql).toList();
    }

    // Only describes the SQL dialect. It must not get the connection of the current transaction: Liquibase changes the
    // auto-commit mode of a connection it is given.
    private Database createDatabase() {
        final Database database = switch (databaseTypeResolver.databaseType()) {
            case POSTGRESQL -> new PostgresDatabase() {

                @Override
                public String escapeColumnNameList(final String columnNames) {
                    return escapeSingleColumnName(this, columnNames);
                }
            };
            case MYSQL -> new MySQLDatabase() {

                @Override
                public String escapeColumnNameList(final String columnNames) {
                    return escapeSingleColumnName(this, columnNames);
                }
            };
        };
        database.setObjectQuotingStrategy(ObjectQuotingStrategy.QUOTE_ALL_OBJECTS);
        return database;
    }

    // The name of a datatable column may contain spaces. Liquibase reads a name that ends with " asc" or " desc" as a
    // column with a sort order, so the constraint would be created on another column. Quote the whole name instead.
    private static String escapeSingleColumnName(final Database database, final String columnName) {
        return database.escapeObjectName(columnName, Column.class);
    }
}
