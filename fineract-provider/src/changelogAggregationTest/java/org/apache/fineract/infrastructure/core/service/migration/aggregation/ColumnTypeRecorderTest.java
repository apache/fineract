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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import liquibase.database.core.MySQLDatabase;
import liquibase.datatype.DataTypeFactory;
import liquibase.sqlgenerator.SqlGeneratorFactory;
import liquibase.statement.AbstractSqlStatement;
import liquibase.statement.core.AddColumnStatement;
import liquibase.statement.core.CreateTableStatement;
import liquibase.statement.core.DropColumnStatement;
import liquibase.statement.core.DropTableStatement;
import liquibase.statement.core.ModifyDataTypeStatement;
import liquibase.statement.core.RenameColumnStatement;
import liquibase.statement.core.RenameTableStatement;
import org.junit.jupiter.api.Test;

class ColumnTypeRecorderTest {

    private final MySQLDatabase database = new MySQLDatabase();
    private final ColumnTypeRecorder recorder = new ColumnTypeRecorder();

    @Test
    void followsTheColumnsThroughTheChangelogs() {
        CreateTableStatement createTable = new CreateTableStatement(null, null, "m_office")
                .addColumn("id", DataTypeFactory.getInstance().fromDescription("BIGINT", database))
                .addColumn("Is_Active", DataTypeFactory.getInstance().fromDescription("boolean", database))
                .addColumn("account_usage", DataTypeFactory.getInstance().fromDescription("TINYINT", database))
                .addColumn("external_id", DataTypeFactory.getInstance().fromDescription("uuid", database));
        run(createTable, new AddColumnStatement(null, null, "m_office", "is_deleted", "BOOLEAN", null),
                new AddColumnStatement(null, null, "m_office", "legacy_flag", "boolean", null));
        assertThat(recorder.lines()).containsExactly("m_office\texternal_id\tUUID", "m_office\tis_active\tBOOLEAN",
                "m_office\tis_deleted\tBOOLEAN", "m_office\tlegacy_flag\tBOOLEAN");

        run(new ModifyDataTypeStatement(null, null, "m_office", "account_usage", "boolean"),
                new ModifyDataTypeStatement(null, null, "m_office", "legacy_flag", "INT"),
                new RenameColumnStatement(null, null, "m_office", "is_deleted", "deleted", null),
                new RenameColumnStatement(null, null, "m_office", "is_active", "status", "SMALLINT"),
                new RenameTableStatement(null, null, "m_office", "m_branch"));
        assertThat(recorder.lines()).containsExactly("m_branch\taccount_usage\tBOOLEAN", "m_branch\tdeleted\tBOOLEAN",
                "m_branch\texternal_id\tUUID");

        run(new DropColumnStatement(null, null, "m_branch", "deleted"),
                new CreateTableStatement(null, null, "m_other").addColumn("flag",
                        DataTypeFactory.getInstance().fromDescription("boolean", database)),
                new DropTableStatement(null, null, "m_branch", false));
        assertThat(recorder.lines()).containsExactly("m_other\tflag\tBOOLEAN");
    }

    @Test
    void handlesSeveralColumnsInOneStatement() {
        run(new AddColumnStatement(List.of(new AddColumnStatement(null, null, "m_loan", "a", "boolean", null),
                new AddColumnStatement(null, null, "m_loan", "b", "boolean", null))));
        run(new DropColumnStatement(List.of(new DropColumnStatement(null, null, "m_loan", "a"))));

        assertThat(recorder.lines()).containsExactly("m_loan\tb\tBOOLEAN");
    }

    @Test
    void seesTheStatementsLiquibaseGeneratesSqlFor() throws Exception {
        CreateTableStatement createTable = new CreateTableStatement(null, null, "m_office").addColumn("is_active",
                DataTypeFactory.getInstance().fromDescription("boolean", database));
        // Liquibase has already cached the generators for this statement type
        SqlGeneratorFactory.getInstance().generateSql(createTable, database);
        AggregatedChangelogGenerator.withRecorder(recorder, () -> SqlGeneratorFactory.getInstance().generateSql(createTable, database));
        SqlGeneratorFactory.getInstance().generateSql(new CreateTableStatement(null, null, "m_later").addColumn("flag",
                DataTypeFactory.getInstance().fromDescription("boolean", database)), database);

        assertThat(recorder.lines()).containsExactly("m_office\tis_active\tBOOLEAN");
    }

    private void run(AbstractSqlStatement... statements) {
        for (AbstractSqlStatement statement : statements) {
            assertThat(recorder.supports(statement, database)).isTrue();
            recorder.record(statement, database);
        }
    }
}
