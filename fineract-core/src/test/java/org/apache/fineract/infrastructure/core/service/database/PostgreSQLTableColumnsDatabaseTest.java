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
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.ddl.CreateTableClause;
import com.zaxxer.hikari.HikariDataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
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
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.jdbc.support.rowset.SqlRowSetMetaData;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.annotation.Transactional;

@Import({ PostgreSQLQueryService.class, MySQLQueryService.class, DatabaseIndependentQueryService.class,
        PostgreSQLTableColumnsDatabaseTest.ResolverConfiguration.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class PostgreSQLTableColumnsDatabaseTest extends QuerydslDatabaseTest {

    private final HikariDataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;
    private final PostgreSQLQueryService postgres;
    private final DatabaseIndependentQueryService databaseQueryService;

    @Test
    @Transactional
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void readsOrderedColumnMetadataForAnUncommittedTable() {
        final String table = "metadata_test_columns";
        final ConnectionCallback<Void> create = connection -> {
            new CreateTableClause(connection, queryFactory.getConfiguration(), table).column("description", String.class).size(17)
                    .column("amount", BigDecimal.class).size(9).column("recorded_at", Timestamp.class).size(3)
                    .primaryKey("metadata_test_columns_pk", "amount").execute();
            return null;
        };
        jdbcTemplate.execute(create);

        final SqlRowSet rows = postgres.getTableColumns(dataSource, table);
        final SqlRowSetMetaData metadata = rows.getMetaData();
        assertEquals(5, metadata.getColumnCount());
        assertEquals(List.of("column_name", "is_nullable", "data_type", "max_length", "column_key"), List.of(metadata.getColumnLabel(1),
                metadata.getColumnLabel(2), metadata.getColumnLabel(3), metadata.getColumnLabel(4), metadata.getColumnLabel(5)));
        assertEquals(17, rows.getObject("max_length"));
        assertEquals(Boolean.TRUE, rows.getObject("column_key"));
        rows.beforeFirst();
        assertTrue(rows.next());
        assertColumn(rows, "description", "YES", "character varying", 17L, "true");
        assertTrue(rows.next());
        assertColumn(rows, "amount", "NO", "numeric", 9L, "false");
        assertEquals(Boolean.FALSE, rows.getObject("column_key"));
        assertTrue(rows.next());
        assertColumn(rows, "recorded_at", "YES", "timestamp without time zone", 3L, "false");
        assertFalse(rows.next());
    }

    @Test
    @Transactional
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void resolvesIdenticallyNamedTablesInTheSuppliedSchema() {
        final ConnectionCallback<Void> create = connection -> {
            new CreateTableClause(connection, queryFactory.getConfiguration(), "columns").column("tenant_column", Integer.class).execute();
            return null;
        };
        jdbcTemplate.execute(create);
        final DriverManagerDataSource catalog = new DriverManagerDataSource(dataSource.getJdbcUrl(), dataSource.getUsername(),
                dataSource.getPassword());
        catalog.setSchema("information_schema");

        final SqlRowSet tenantColumns = postgres.getTableColumns(dataSource, "columns");
        assertEquals("tenant_column", tenantColumns.getString(1));
        assertFalse(tenantColumns.next());
        assertEquals("table_catalog", postgres.getTableColumns(catalog, "columns").getString(1));
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void reportsAbsentTablesAndTreatsNamesLiterally() {
        assertTableNotFound("missing_metadata_table");
        assertTableNotFound("m_offic_");
        assertTableNotFound("m_office'");
        assertTableNotFound(null);
    }

    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mysql|mariadb")
    void readsTextWithoutALengthFromTheTenantSchema() {
        final SqlRowSet rows = postgres.getTableColumns(dataSource, "m_password_validation_policy");
        assertEquals("id", rows.getString(1));
        assertTrue(rows.next());
        assertColumn(rows, "regex", "NO", "text", null, "false");
    }

    @Test
    void routesMetadataReadsOutsideATransaction() {
        final SqlRowSet rows = databaseQueryService.getTableColumns(dataSource, "m_office");
        if ("postgresql".equals(System.getProperty("fineract.test.database", "postgresql"))) {
            assertColumn(rows, "id", "NO", "bigint", 64L, "true");
        } else {
            assertColumn(rows, "id", "NO", "bigint", null, "PRI");
        }
    }

    private void assertTableNotFound(final String name) {
        final IllegalArgumentException failure = assertThrowsExactly(IllegalArgumentException.class,
                () -> postgres.getTableColumns(dataSource, name));
        assertEquals("Table " + name + " is not found", failure.getMessage());
    }

    private static void assertColumn(final SqlRowSet rows, final String name, final String nullable, final String type, final Long length,
            final String key) {
        assertEquals(name, rows.getString(1));
        assertEquals(nullable, rows.getString(2));
        assertEquals(type, rows.getString(3));
        assertEquals(length == null ? 0L : length, rows.getLong(4));
        assertEquals(length == null, rows.wasNull());
        assertEquals(key, rows.getString(5));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ResolverConfiguration {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(final HikariDataSource dataSource) {
            return new DatabaseTypeResolver(dataSource);
        }
    }
}
