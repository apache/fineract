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
package org.apache.fineract.infrastructure.core.service.migration.aggregation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import liquibase.database.Database;
import liquibase.datatype.DataTypeFactory;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.BooleanType;
import liquibase.datatype.core.UUIDType;
import liquibase.exception.ValidationErrors;
import liquibase.sql.Sql;
import liquibase.sqlgenerator.SqlGeneratorChain;
import liquibase.sqlgenerator.core.AbstractSqlGenerator;
import liquibase.statement.AbstractSqlStatement;
import liquibase.statement.SqlStatement;
import liquibase.statement.core.AddColumnStatement;
import liquibase.statement.core.CreateTableStatement;
import liquibase.statement.core.DropColumnStatement;
import liquibase.statement.core.DropTableStatement;
import liquibase.statement.core.ModifyDataTypeStatement;
import liquibase.statement.core.RenameColumnStatement;
import liquibase.statement.core.RenameTableStatement;

/**
 * MySQL: records the columns the changelogs create as {@code boolean} or {@code uuid} while the generator builds the
 * source database. Liquibase creates these types differently on MySQL and MariaDB ({@code boolean}: {@code TINYINT} on
 * MySQL, {@code TINYINT(1)} on MariaDB; {@code uuid}: {@code CHAR(36)} on MySQL, {@code UUID} on MariaDB), so a MySQL
 * source database no longer shows which columns have them. The aggregated MySQL changelogs give these columns the
 * Liquibase type again, so Liquibase creates them on each database the way the standalone changelogs do.
 * <p>
 * It is registered with the {@link liquibase.sqlgenerator.SqlGeneratorFactory} before the other generators, notes the
 * column changes of every statement it sees and passes the statement on unchanged. It is typed on
 * {@link AbstractSqlStatement}, because Liquibase skips generators typed on {@link SqlStatement} itself; all the
 * statements it looks at extend it. Columns added with plain SQL are not seen here.
 */
final class ColumnTypeRecorder extends AbstractSqlGenerator<AbstractSqlStatement> {

    static final String BOOLEAN = "BOOLEAN";
    static final String UUID = "UUID";

    /** Recorded type of each column, by {@code table<TAB>column} in lower case. */
    private final Map<String, String> columns = new TreeMap<>();

    @Override
    public int getPriority() {
        return PRIORITY_DATABASE + 100;
    }

    @Override
    public boolean supports(AbstractSqlStatement statement, Database database) {
        return statement instanceof CreateTableStatement || statement instanceof AddColumnStatement
                || statement instanceof ModifyDataTypeStatement || statement instanceof RenameColumnStatement
                || statement instanceof RenameTableStatement || statement instanceof DropColumnStatement
                || statement instanceof DropTableStatement;
    }

    @Override
    public ValidationErrors validate(AbstractSqlStatement statement, Database database, SqlGeneratorChain<AbstractSqlStatement> chain) {
        return chain.validate(statement, database);
    }

    @Override
    public Sql[] generateSql(AbstractSqlStatement statement, Database database, SqlGeneratorChain<AbstractSqlStatement> chain) {
        record(statement, database);
        return chain.generateSql(statement, database);
    }

    /**
     * The columns recorded so far, one {@code table<TAB>column<TAB>type} per line, sorted, type {@link #BOOLEAN} or
     * {@link #UUID}.
     */
    List<String> lines() {
        List<String> lines = new ArrayList<>();
        columns.forEach((column, type) -> lines.add(column + "\t" + type));
        return lines;
    }

    void record(SqlStatement statement, Database database) {
        if (statement instanceof CreateTableStatement createTable) {
            for (Map.Entry<String, LiquibaseDataType> column : createTable.getColumnTypes().entrySet()) {
                set(createTable.getTableName(), column.getKey(), typeOf(column.getValue()));
            }
        } else if (statement instanceof AddColumnStatement addColumn) {
            List<AddColumnStatement> added = addColumn.isMultiple() ? addColumn.getColumns() : List.of(addColumn);
            for (AddColumnStatement column : added) {
                set(column.getTableName(), column.getColumnName(), typeOf(column.getColumnType(), database));
            }
        } else if (statement instanceof ModifyDataTypeStatement modifyDataType) {
            set(modifyDataType.getTableName(), modifyDataType.getColumnName(), typeOf(modifyDataType.getNewDataType(), database));
        } else if (statement instanceof RenameColumnStatement renameColumn) {
            String oldType = columns.remove(key(renameColumn.getTableName(), renameColumn.getOldColumnName()));
            String dataType = renameColumn.getColumnDataType();
            String newType = dataType == null || dataType.isBlank() ? oldType : typeOf(dataType, database);
            set(renameColumn.getTableName(), renameColumn.getNewColumnName(), newType);
        } else if (statement instanceof RenameTableStatement renameTable) {
            String oldPrefix = key(renameTable.getOldTableName(), "");
            List<String> renamed = columns.keySet().stream().filter(column -> column.startsWith(oldPrefix)).toList();
            for (String column : renamed) {
                String type = columns.remove(column);
                columns.put(key(renameTable.getNewTableName(), column.substring(oldPrefix.length())), type);
            }
        } else if (statement instanceof DropColumnStatement dropColumn) {
            List<DropColumnStatement> dropped = dropColumn.isMultiple() ? dropColumn.getColumns() : List.of(dropColumn);
            for (DropColumnStatement column : dropped) {
                columns.remove(key(column.getTableName(), column.getColumnName()));
            }
        } else if (statement instanceof DropTableStatement dropTable) {
            String prefix = key(dropTable.getTableName(), "");
            columns.keySet().removeIf(column -> column.startsWith(prefix));
        }
    }

    private void set(String table, String column, String type) {
        if (type == null) {
            columns.remove(key(table, column));
        } else {
            columns.put(key(table, column), type);
        }
    }

    private static String typeOf(String dataType, Database database) {
        return dataType == null ? null : typeOf(DataTypeFactory.getInstance().fromDescription(dataType, database));
    }

    private static String typeOf(LiquibaseDataType dataType) {
        if (dataType instanceof BooleanType) {
            return BOOLEAN;
        }
        if (dataType instanceof UUIDType) {
            return UUID;
        }
        return null;
    }

    private static String key(String table, String column) {
        return (table + "\t" + column).toLowerCase(Locale.ROOT);
    }
}
