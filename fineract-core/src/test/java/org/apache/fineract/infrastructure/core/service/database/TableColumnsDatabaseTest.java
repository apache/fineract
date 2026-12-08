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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.querydsl.core.QueryException;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.ddl.CreateTableClause;
import com.querydsl.sql.ddl.DropTableClause;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ MySQLQueryService.class, PostgreSQLQueryService.class, DatabaseIndependentQueryService.class,
        TableColumnsDatabaseTest.ResolverConfiguration.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class TableColumnsDatabaseTest extends QuerydslDatabaseTest {

    private final HikariDataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;
    private final MySQLQueryService mysqlQueryService;
    private final DatabaseIndependentQueryService databaseQueryService;

    @Test
    @EnabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void returnsOrderedMysqlColumnMetadata() {
        final String tableName = uniqueIdentifier("sql026_columns_");
        try {
            createTable(tableName,
                    table -> table.column("b_id", Integer.class).column("a_description", String.class).size(42)
                            .column("m_indexed", String.class).size(12).notNull().primaryKey(tableName + "_pk", "b_id")
                            .index("sql026_name_idx", "m_indexed"));
        } catch (final QueryException creationFailure) {
            try {
                if (mysqlQueryService.isTablePresent(dataSource, tableName)) {
                    dropTable(tableName);
                }
            } catch (final RuntimeException cleanupFailure) {
                creationFailure.addSuppressed(cleanupFailure);
            }
            throw creationFailure;
        }
        try {
            final SqlRowSet columns = mysqlQueryService.getTableColumns(dataSource, tableName);
            assertEquals(5, columns.getMetaData().getColumnCount());
            assertColumn(columns, "b_id", "NO", "int", null, "PRI");
            assertTrue(columns.next());
            assertColumn(columns, "a_description", "YES", "varchar", 42L, "");
            assertTrue(columns.next());
            assertColumn(columns, "m_indexed", "NO", "varchar", 12L, "MUL");
            assertFalse(columns.next());
            columns.beforeFirst();
            assertTrue(columns.next());
            assertEquals("b_id", columns.getString(1));
        } finally {
            dropTable(tableName);
        }
    }

    @Test
    void routesColumnMetadataToTheConfiguredDatabaseService() {
        final String tableName = uniqueIdentifier("sql026_routing_");
        createTable(tableName, table -> table.column("b_id", Integer.class).column("a_description", String.class).size(42)
                .primaryKey(tableName + "_pk", "b_id"));
        try {
            final SqlRowSet columns = databaseQueryService.getTableColumns(dataSource, tableName);
            final String engine = System.getProperty("fineract.test.database", "postgresql");
            if ("postgresql".equals(engine)) {
                assertColumn(columns, "b_id", "NO", "integer", 32L, "true");
                assertTrue(columns.next());
                assertColumn(columns, "a_description", "YES", "character varying", 42L, "false");
            } else {
                assertColumn(columns, "b_id", "NO", "int", null, "PRI");
                assertTrue(columns.next());
                assertColumn(columns, "a_description", "YES", "varchar", 42L, "");
            }
            assertFalse(columns.next());
        } finally {
            dropTable(tableName);
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void looksUpTableNamesAsLiteralValuesAndReportsMissingTables() {
        final String tablePrefix = uniqueIdentifier("sql026_lookup_");
        final String existingTable = tablePrefix + "x";
        createTable(existingTable, table -> table.column("id", Integer.class));
        try {
            assertTableNotFound(tablePrefix + "_");
            assertTableNotFound(tablePrefix + "'");
            assertTableNotFound(null);
        } finally {
            dropTable(existingTable);
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void readsColumnsFromTheSuppliedDataSource() {
        final String tableName = "COLUMNS";
        createTable(tableName, table -> table.column("tenant_column_id", Integer.class));
        try (HikariDataSource catalogDataSource = dataSourceForCatalog("information_schema")) {
            final JdbcTemplate catalogJdbcTemplate = new JdbcTemplate(catalogDataSource);
            assertOnlyTenantColumn(mysqlQueryService.getTableColumns(dataSource, tableName));
            assertEquals("TABLE_CATALOG", mysqlQueryService.getTableColumns(catalogDataSource, tableName).getString(1));

            final ConnectionCallback<String> getCatalog = Connection::getCatalog;
            final String tenantCatalog = jdbcTemplate.execute(getCatalog);
            final ConnectionCallback<Void> switchCatalog = connection -> {
                connection.setCatalog(tenantCatalog);
                return null;
            };
            final TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(catalogDataSource));
            transaction.executeWithoutResult(status -> {
                catalogJdbcTemplate.execute(switchCatalog);
                assertOnlyTenantColumn(mysqlQueryService.getTableColumns(catalogDataSource, tableName));
            });
        } finally {
            dropTable(tableName);
        }
    }

    private void assertTableNotFound(final String tableName) {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> mysqlQueryService.getTableColumns(dataSource, tableName));
        assertEquals("Table " + tableName + " is not found", exception.getMessage());
    }

    private static void assertOnlyTenantColumn(final SqlRowSet columns) {
        assertEquals("tenant_column_id", columns.getString(1));
        assertFalse(columns.next());
    }

    private void createTable(final String tableName, final Consumer<CreateTableClause> defineTable) {
        final ConnectionCallback<Void> create = connection -> {
            final CreateTableClause table = new CreateTableClause(connection, queryFactory.getConfiguration(), tableName);
            defineTable.accept(table);
            table.execute();
            return null;
        };
        jdbcTemplate.execute(create);
    }

    private void dropTable(final String tableName) {
        final ConnectionCallback<Void> drop = connection -> {
            new DropTableClause(connection, queryFactory.getConfiguration(), tableName).execute();
            return null;
        };
        jdbcTemplate.execute(drop);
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
        return prefix + UUID.randomUUID().toString().replace("-", "");
    }

    private static void assertColumn(final SqlRowSet columns, final String name, final String nullable, final String type,
            final Long length, final String key) {
        assertEquals(name, columns.getString(1));
        assertEquals(nullable, columns.getString(2));
        assertEquals(type, columns.getString(3));
        assertEquals(length == null ? 0L : length, columns.getLong(4));
        assertEquals(length == null, columns.wasNull());
        assertEquals(key, columns.getString(5));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ResolverConfiguration {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(final HikariDataSource dataSource) {
            return new DatabaseTypeResolver(dataSource);
        }
    }
}
