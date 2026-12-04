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
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.ddl.CreateTableClause;
import com.querydsl.sql.ddl.DropTableClause;
import com.zaxxer.hikari.HikariDataSource;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ PostgreSQLQueryService.class, MySQLQueryService.class, DatabaseIndependentQueryService.class,
        PostgreSQLTableIndexesDatabaseTest.ResolverConfiguration.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class PostgreSQLTableIndexesDatabaseTest extends QuerydslDatabaseTest {

    private static final boolean POSTGRESQL = "postgresql".equals(System.getProperty("fineract.test.database", "postgresql"));
    private static final Configuration DDL = new Configuration(
            POSTGRESQL ? PostgreSQLTemplates.builder().quote().build() : MySQLTemplates.builder().quote().build());
    private static final String INDEX_COLUMN = "value";

    private final HikariDataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final PostgreSQLQueryService postgres;
    private final DatabaseIndependentQueryService databaseQueryService;

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void rendersTheSameCatalogQueryWithOneBoundValueForNamesAndNull() {
        final String tableName = "Querydsl_index_lookup";
        final SQLBindings named = PostgreSQLQueryService.tableIndexesQuery(tableName);
        final SQLBindings missing = PostgreSQLQueryService.tableIndexesQuery(null);
        final String sql = named.getSQL();
        assertEquals(sql, missing.getSQL());
        assertTrue(sql.contains("pg_catalog.pg_indexes"), sql);
        assertTrue(sql.contains(".schemaname = current_schema()"), sql);
        assertTrue(sql.contains(".tablename = ?"), sql);
        assertEquals(1L, sql.chars().filter(character -> character == '?').count(), sql);
        assertEquals(List.of(tableName), named.getNullFriendlyBindings());
        assertEquals(Collections.singletonList(null), missing.getNullFriendlyBindings());
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void readsAllIndexNamesAndTreatsTableNamesAsLiteralValuesOutsideATransaction() {
        final String tableName = "Querydsl_index_lookup";
        final String similarName = "QuerydslXindex_lookup";
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            createTable(tableName,
                    table -> table.column("category", Integer.class).primaryKey("Querydsl_lookup_pk", INDEX_COLUMN)
                            .index("querydsl_lookup_uq", INDEX_COLUMN).unique().index("querydsl_lookup_idx", INDEX_COLUMN)
                            .index("querydsl_lookup_pair", "category", INDEX_COLUMN));
            createTable(similarName, table -> table.primaryKey("querydsl_similar_pk", INDEX_COLUMN));
        });
        try {
            assertIndexNames(dataSource, tableName, "Querydsl_lookup_pk", "querydsl_lookup_idx", "querydsl_lookup_pair",
                    "querydsl_lookup_uq");
            final List<IndexDetail> similarIndexes = postgres.getTableIndexes(dataSource, similarName);
            assertEquals("querydsl_similar_pk", similarIndexes.removeFirst().getIndexName());
            assertTrue(similarIndexes.isEmpty());
            assertTableNotFound(tableName.toLowerCase(Locale.ROOT));
            assertTableNotFound(tableName + "'");
        } finally {
            dropTable(similarName);
            dropTable(tableName);
        }
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void looksUpIdenticallyNamedTablesInTheSchemaOfEachDataSource() {
        final DriverManagerDataSource catalogDataSource = new DriverManagerDataSource(dataSource.getJdbcUrl(), dataSource.getUsername(),
                dataSource.getPassword());
        catalogDataSource.setSchema("pg_catalog");

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            createTable("pg_class", table -> table.primaryKey("querydsl_catalog_lookup_pk", INDEX_COLUMN));

            assertIndexNames(dataSource, "pg_class", "querydsl_catalog_lookup_pk");
            assertIndexNames(catalogDataSource, "pg_class", "pg_class_oid_index", "pg_class_relname_nsp_index",
                    "pg_class_tblspc_relfilenode_index");
        });
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void preservesMissingIndexErrorsAndAllowsTheCallerToCommit() {
        final String tableName = "querydsl_table_without_index";
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            createTable(tableName, table -> table.notNull());
            assertTableNotFound(tableName);
            assertTableNotFound("querydsl_missing_table");
            assertTableNotFound(null);
        });
        dropTable(tableName);
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void seesAnUncommittedIndexOnTheSuppliedDataSourceUntilRollback() {
        final String tableName = "querydsl_uncommitted_index";
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            createTable(tableName, table -> table.primaryKey("querydsl_uncommitted_pk", INDEX_COLUMN));

            assertIndexNames(dataSource, tableName, "querydsl_uncommitted_pk");
        });
        assertTableNotFound(tableName);
    }

    @Test
    void routesIndexLookupOutsideATransaction() {
        final String tableName = "querydsl_routed_indexes";
        final String primaryKey = "querydsl_routed_pk";
        createTable(tableName, table -> table.primaryKey(primaryKey, INDEX_COLUMN));
        try {
            final List<IndexDetail> indexes = databaseQueryService.getTableIndexes(dataSource, tableName);
            assertEquals(List.of(POSTGRESQL ? primaryKey : "PRIMARY"), indexes.stream().map(IndexDetail::getIndexName).toList());
        } finally {
            dropTable(tableName);
        }
    }

    private void createTable(final String tableName, final Consumer<CreateTableClause> configureIndexes) {
        final ConnectionCallback<Void> create = connection -> {
            final CreateTableClause table = new CreateTableClause(connection, DDL, tableName).column(INDEX_COLUMN, Integer.class);
            configureIndexes.accept(table);
            table.execute();
            return null;
        };
        jdbcTemplate.execute(create);
    }

    private void dropTable(final String tableName) {
        final ConnectionCallback<Void> drop = connection -> {
            new DropTableClause(connection, DDL, tableName).execute();
            return null;
        };
        jdbcTemplate.execute(drop);
    }

    private void assertIndexNames(final DataSource source, final String tableName, final String... expectedNames) {
        final List<String> actual = postgres.getTableIndexes(source, tableName).stream().map(IndexDetail::getIndexName).sorted().toList();
        assertEquals(List.of(expectedNames).stream().sorted().toList(), actual);
    }

    private void assertTableNotFound(final String tableName) {
        final IllegalArgumentException error = assertThrowsExactly(IllegalArgumentException.class,
                () -> postgres.getTableIndexes(dataSource, tableName));
        assertEquals("Table " + tableName + " is not found", error.getMessage());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ResolverConfiguration {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(final HikariDataSource source) {
            return new DatabaseTypeResolver(source);
        }
    }
}
