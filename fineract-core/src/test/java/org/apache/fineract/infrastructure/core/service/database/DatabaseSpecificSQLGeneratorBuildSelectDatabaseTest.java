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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.ddl.CreateTableClause;
import com.querydsl.sql.ddl.DropTableClause;
import com.querydsl.sql.dml.SQLInsertClause;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

@Import(DatabaseSpecificSQLGeneratorBuildSelectDatabaseTest.GeneratorConfiguration.class)
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class DatabaseSpecificSQLGeneratorBuildSelectDatabaseTest extends QuerydslDatabaseTest {

    private static final int FIXTURE_ID = 7;
    private static final String FIXTURE_NAME = "selected value";

    private final boolean postgresql = "postgresql".equals(System.getProperty("fineract.test.database", "postgresql"));
    private final String quotedId = postgresql ? "\"id\"" : "`id`";
    private final String quotedName = postgresql ? "\"Name\"" : "`Name`";
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final JdbcTemplate jdbcTemplate;

    @Test
    void returnsAnEmptyFragmentForNullAndEmptyFieldsInBothModes() {
        assertEquals("", sqlGenerator.buildSelect(null, null, false));
        assertEquals("", sqlGenerator.buildSelect(null, null, true));
        assertEquals("", sqlGenerator.buildSelect(List.of(), "main", false));
        assertEquals("", sqlGenerator.buildSelect(List.of(), "d0", true));
    }

    @Test
    void rendersNullBetweenFieldsAsAQuotedIdentifierInBothModes() {
        final List<String> fields = Arrays.asList("id", null, "Name");
        final String expectedStandalone = postgresql ? "SELECT \"id\", \"null\", \"Name\"" : "SELECT `id`, `null`, `Name`";
        final String expectedEmbedded = postgresql ? "d0.\"id\", d0.\"null\", d0.\"Name\"" : "d0.`id`, d0.`null`, d0.`Name`";

        assertEquals(expectedStandalone, sqlGenerator.buildSelect(fields, null, false));
        assertEquals(expectedEmbedded, sqlGenerator.buildSelect(fields, "d0", true));
    }

    @Test
    void rendersUnquotedFieldsWhenTheDialectIsUninitialized() {
        final DatabaseSpecificSQLGenerator generator = new DatabaseSpecificSQLGenerator(mock(DatabaseTypeResolver.class),
                mock(RoutingDataSource.class));
        final List<String> fields = List.of("id", "Name");

        assertEquals("SELECT id, Name", generator.buildSelect(fields, null, false));
        assertEquals("d0.id, d0.Name", generator.buildSelect(fields, "d0", true));
    }

    @Test
    void selectsOrderedColumnsWithDuplicatesAndPreservesTheCallerBind() {
        withFixture(tableName -> {
            final List<String> fields = List.of("id", "Name", "id");
            final String standalone = sqlGenerator.buildSelect(fields, null, false);
            assertEquals("SELECT " + quotedId + ", " + quotedName + ", " + quotedId, standalone);
            assertEquals(standalone, sqlGenerator.buildSelect(fields, "", false));

            final String from = sqlGenerator.buildFrom(tableName, null, false);
            final String filtered = standalone + " " + from + " WHERE " + quotedId + " = ?";
            final SqlRowSet row = jdbcTemplate.queryForRowSet(filtered, FIXTURE_ID);
            assertTrue(row.next());
            assertEquals(List.of("id", "Name", "id"), List.of(row.getMetaData().getColumnNames()));
            assertEquals(FIXTURE_ID, row.getInt(1));
            assertEquals(FIXTURE_NAME, row.getString(2));
            assertEquals(FIXTURE_ID, row.getInt(3));
            assertFalse(row.next());
            assertFalse(jdbcTemplate.queryForRowSet(filtered, FIXTURE_ID + 1).next());
        });
    }

    @Test
    void composesAnEmbeddedProjectionWithPopulatedAndEmptyMainSelections() {
        withFixture(tableName -> {
            final String main = sqlGenerator.buildSelect(List.of("id"), "main", false);
            final String embedded = sqlGenerator.buildSelect(List.of("Name"), "d0", true);
            assertEquals("SELECT main." + quotedId, main);
            assertEquals("d0." + quotedName, embedded);

            final String embeddedFrom = " " + sqlGenerator.buildFrom(tableName, "main", false) + ", "
                    + sqlGenerator.buildFrom(tableName, "d0", true);
            final SqlRowSet combined = jdbcTemplate.queryForRowSet(main + ", " + embedded + embeddedFrom);
            assertTrue(combined.next());
            assertEquals(FIXTURE_ID, combined.getInt(1));
            assertEquals(FIXTURE_NAME, combined.getString(2));
            assertFalse(combined.next());

            final String emptyMain = sqlGenerator.buildSelect(List.of(), "main", false);
            final SqlRowSet embeddedOnly = jdbcTemplate.queryForRowSet(emptyMain + "SELECT " + embedded + embeddedFrom);
            assertTrue(embeddedOnly.next());
            assertEquals(FIXTURE_NAME, embeddedOnly.getString(1));
            assertFalse(embeddedOnly.next());
        });
    }

    private void withFixture(final Consumer<String> scenario) {
        final String tableName = "select_fixture_" + UUID.randomUUID().toString().replace("-", "");
        final RelationalPathBase<Object> table = new RelationalPathBase<>(Object.class, tableName, null, tableName);
        final NumberPath<Integer> id = Expressions.numberPath(Integer.class, table, "id");
        final StringPath name = Expressions.stringPath(table, "Name");
        final Configuration configuration = new Configuration(
                postgresql ? PostgreSQLTemplates.builder().quote().build() : MySQLTemplates.builder().quote().build());

        final ConnectionCallback<Void> create = connection -> {
            new CreateTableClause(connection, configuration, tableName).column("id", Integer.class).column("Name", String.class).size(32)
                    .execute();
            return null;
        };
        jdbcTemplate.execute(create);
        try {
            final ConnectionCallback<Long> insert = connection -> new SQLInsertClause(connection, configuration, table).set(id, FIXTURE_ID)
                    .set(name, FIXTURE_NAME).execute();
            assertEquals(Long.valueOf(1), jdbcTemplate.execute(insert));
            scenario.accept(tableName);
        } finally {
            final ConnectionCallback<Void> drop = connection -> {
                new DropTableClause(connection, configuration, tableName).execute();
                return null;
            };
            jdbcTemplate.execute(drop);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import(DatabaseTypeResolver.class)
    static class GeneratorConfiguration {

        @Bean
        DatabaseSpecificSQLGenerator sqlGenerator(final DatabaseTypeResolver databaseTypeResolver) {
            return new DatabaseSpecificSQLGenerator(databaseTypeResolver, mock(RoutingDataSource.class));
        }
    }
}
