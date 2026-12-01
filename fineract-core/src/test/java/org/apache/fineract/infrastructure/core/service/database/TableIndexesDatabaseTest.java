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
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.ddl.CreateTableClause;
import com.querydsl.sql.ddl.DropTableClause;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ MySQLQueryService.class, PostgreSQLQueryService.class, DatabaseIndependentQueryService.class,
        TableIndexesDatabaseTest.ResolverConfiguration.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class TableIndexesDatabaseTest extends QuerydslDatabaseTest {

    private final HikariDataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;
    private final MySQLQueryService mysqlQueryService;
    private final DatabaseIndependentQueryService databaseQueryService;

    @Test
    void routesIndexMetadataAndReturnsTheExpectedNamesForTheConfiguredEngine() {
        final String tableName = uniqueIdentifier("index_lookup_");
        final String primaryIndex = "%s_pk".formatted(tableName);
        final String uniqueIndex = "%s_uq".formatted(tableName);
        final String categoryIndex = "%s_idx".formatted(tableName);
        final String compositeIndex = "%s_pair".formatted(tableName);
        final boolean postgresql = "postgresql".equals(System.getProperty("fineract.test.database", "postgresql"));
        try (TestTable fixture = new TestTable(tableName)) {
            fixture.create(table -> table.column("id", Integer.class).notNull().column("code", Integer.class).notNull()
                    .column("category", Integer.class).notNull().primaryKey(primaryIndex, "id").index(uniqueIndex, "code").unique()
                    .index(categoryIndex, "category").index(compositeIndex, "category", "code"));

            final List<String> expectedNames = postgresql ? List.of(primaryIndex, uniqueIndex, categoryIndex, compositeIndex)
                    : List.of("PRIMARY", uniqueIndex, categoryIndex, compositeIndex, compositeIndex);
            assertIndexNames(expectedNames, databaseQueryService.getTableIndexes(dataSource, tableName));
            if (!postgresql) {
                assertIndexNames(expectedNames, mysqlQueryService.getTableIndexes(dataSource, tableName));
            }
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void treatsTableNamesAsLiteralValues() {
        final String tablePrefix = uniqueIdentifier("index_filter_");
        final String requestedTable = "%s_".formatted(tablePrefix);
        final String otherTable = "%sx".formatted(tablePrefix);
        try (TestTable requested = new TestTable(requestedTable); TestTable other = new TestTable(otherTable)) {
            requested.create(table -> table.column("id", Integer.class).notNull().index("requested_index", "id"));
            other.create(table -> table.column("id", Integer.class).notNull().index("other_index", "id"));

            assertIndexNames(List.of("requested_index"), mysqlQueryService.getTableIndexes(dataSource, requestedTable));
            assertTableNotFound(dataSource, "%s'".formatted(tablePrefix));
        }
    }

    @Test
    void reportsMissingIndexRowsForTablesWithoutIndexesMissingTablesAndNull() {
        final String tableName = uniqueIdentifier("without_indexes_");
        try (TestTable fixture = new TestTable(tableName)) {
            fixture.create(table -> table.column("id", Integer.class));

            assertTableNotFound(dataSource, tableName);
            assertTableNotFound(dataSource, "%s_absent".formatted(tableName));
            assertTableNotFound(dataSource, null);
        }
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void translatesMissingMysqlCatalogTableToSpringBadSqlGrammarException() {
        final BadSqlGrammarException exception = assertThrows(BadSqlGrammarException.class,
                () -> mysqlQueryService.getTableIndexes(dataSource, "m_client"));
        assertEquals("42P01", exception.getSQLException().getSQLState());
    }

    @Test
    @EnabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void usesTheCurrentCatalogOfTheSuppliedDataSourceConnection() {
        final String tableName = uniqueIdentifier("catalog_lookup_");
        final ConnectionCallback<String> getCatalog = connection -> connection.getCatalog();
        final String tenantCatalog = jdbcTemplate.execute(getCatalog);
        try (TestTable fixture = new TestTable(tableName)) {
            fixture.create(table -> table.column("id", Integer.class).notNull().index("tenant_index", "id"));
            try (HikariDataSource catalogDataSource = dataSourceForCatalog("information_schema")) {
                final JdbcTemplate catalogJdbcTemplate = new JdbcTemplate(catalogDataSource);

                assertIndexNames(List.of("tenant_index"), mysqlQueryService.getTableIndexes(dataSource, tableName));
                assertTableNotFound(catalogDataSource, tableName);

                final TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(catalogDataSource));
                transaction.executeWithoutResult(status -> {
                    final ConnectionCallback<Void> lookupInTenantCatalog = connection -> {
                        final String originalCatalog = connection.getCatalog();
                        connection.setCatalog(tenantCatalog);
                        try {
                            assertIndexNames(List.of("tenant_index"), mysqlQueryService.getTableIndexes(catalogDataSource, tableName));
                        } finally {
                            connection.setCatalog(originalCatalog);
                        }
                        return null;
                    };
                    catalogJdbcTemplate.execute(lookupInTenantCatalog);
                });
                assertTableNotFound(catalogDataSource, tableName);
            }
        }
    }

    private void assertTableNotFound(final DataSource queryDataSource, final String tableName) {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> databaseQueryService.getTableIndexes(queryDataSource, tableName));
        assertEquals("Table %s is not found".formatted(tableName), exception.getMessage());
    }

    private static void assertIndexNames(final List<String> expectedNames, final List<IndexDetail> indexes) {
        assertEquals(expectedNames.stream().sorted().toList(), indexes.stream().map(IndexDetail::getIndexName).sorted().toList());
    }

    private HikariDataSource dataSourceForCatalog(final String catalog) {
        final HikariConfig config = new HikariConfig();
        config.setDriverClassName(dataSource.getDriverClassName());
        config.setJdbcUrl(dataSource.getJdbcUrl());
        config.setUsername(dataSource.getUsername());
        config.setPassword(dataSource.getPassword());
        config.setCatalog(catalog);
        return new HikariDataSource(config);
    }

    private static String uniqueIdentifier(final String prefix) {
        return "%s%s".formatted(prefix, UUID.randomUUID().toString().replace("-", ""));
    }

    private final class TestTable implements AutoCloseable {

        private final String name;

        private TestTable(final String name) {
            this.name = name;
        }

        private void create(final Consumer<CreateTableClause> defineTable) {
            final ConnectionCallback<Void> create = connection -> {
                final CreateTableClause table = new CreateTableClause(connection, queryFactory.getConfiguration(), name);
                defineTable.accept(table);
                table.execute();
                return null;
            };
            jdbcTemplate.execute(create);
        }

        @Override
        public void close() {
            final ConnectionCallback<Void> drop = connection -> {
                new DropTableClause(connection, queryFactory.getConfiguration(), name).execute();
                return null;
            };
            jdbcTemplate.execute(drop);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ResolverConfiguration {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(final HikariDataSource dataSource) {
            return new DatabaseTypeResolver(dataSource);
        }
    }
}
