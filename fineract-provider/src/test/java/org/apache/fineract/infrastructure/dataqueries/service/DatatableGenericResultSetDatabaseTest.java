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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.ddl.CreateTableClause;
import com.querydsl.sql.ddl.DropTableClause;
import com.querydsl.sql.dml.SQLInsertClause;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.MySQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.PostgreSQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceService;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceServiceFactory;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ DatatableUtil.class, GenericDataServiceImpl.class, SearchUtil.class, DatatableKeywordGenerator.class, DatabaseTypeResolver.class,
        DatabaseSpecificSQLGenerator.class, DatabaseIndependentQueryService.class, MySQLQueryService.class, PostgreSQLQueryService.class,
        RoutingDataSource.class, RoutingDataSourceServiceFactory.class, DatatableGenericResultSetDatabaseTest.TenantConfiguration.class })
@MockitoBean(types = { PlatformSecurityContext.class, SqlValidator.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class DatatableGenericResultSetDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 3, 15);
    private static final LocalDateTime CREATED = LocalDateTime.of(2025, 4, 7, 13, 25, 42);
    private final DatatableUtil datatables;
    private final GenericDataService data;
    private final DatabaseTypeResolver dialect;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactions;
    private final String table = "Survey" + UUID.randomUUID().toString().substring(0, 8);
    private final RelationalPathBase<Object> rows = new RelationalPathBase<>(Object.class, table, null, table);
    private Configuration configuration;

    @TestConfiguration
    static class TenantConfiguration {

        @Bean
        @ConfigurationProperties("spring.datasource.hikari")
        HikariDataSource pool() {
            return new HikariDataSource();
        }

        @Bean
        RoutingDataSourceService tomcatJdbcDataSourcePerTenantService(final HikariDataSource pool) {
            return () -> pool;
        }
    }

    private void createTable(final boolean multiRow) {
        final Configuration quoted = new Configuration(
                dialect.isPostgreSQL() ? PostgreSQLTemplates.builder().quote().build() : MySQLTemplates.builder().quote().build());
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            final CreateTableClause create = new CreateTableClause(connection, quoted, table);
            if (multiRow) {
                create.column("id", Long.class).notNull();
            }
            create.column("loan_id", Long.class).column("Birth Date", Date.class).column("CreatedAt", Timestamp.class)
                    .column("order", Integer.class).primaryKey("pk_" + table, multiRow ? "id" : "loan_id").execute();
            return null;
        });
        configuration = quoted;
    }

    @AfterEach
    void dropTable() {
        if (configuration != null) {
            jdbc.execute((ConnectionCallback<Void>) connection -> {
                new DropTableClause(connection, configuration, table).execute();
                return null;
            });
        }
    }

    private void insert(final Long id, final Long loanId, final LocalDate birthDate, final int position) {
        jdbc.execute((ConnectionCallback<Long>) connection -> {
            final SQLInsertClause insert = new SQLInsertClause(connection, configuration, rows);
            if (id != null) {
                insert.set(Expressions.numberPath(Long.class, rows, "id"), id);
            }
            return insert.set(Expressions.numberPath(Long.class, rows, "loan_id"), loanId)
                    .set(Expressions.datePath(Date.class, rows, "Birth Date"), birthDate == null ? null : Date.valueOf(birthDate))
                    .set(Expressions.dateTimePath(Timestamp.class, rows, "CreatedAt"), Timestamp.valueOf(CREATED))
                    .set(Expressions.numberPath(Integer.class, rows, "order"), position).execute();
        });
    }

    private GenericResultsetData read(final Long loanId, final String order, final Long id) {
        return datatables.retrieveDataTableGenericResultSet(EntityTables.LOAN, table, loanId, order, id);
    }

    @Test
    void singleRowIgnoresEntryIdAndPreservesHeaderAndValueOrder() {
        createTable(false);
        insert(null, 10L, BIRTH_DATE, 2);
        final GenericResultsetData result = read(10L, null, 99L);
        assertThat(result.getColumnHeaders()).extracting(ResultsetColumnHeaderData::getColumnName).containsExactly("loan_id", "Birth Date",
                "CreatedAt", "order");
        assertThat(result.getData()).singleElement()
                .satisfies(row -> assertThat(row.getRow()).containsExactly(10L, BIRTH_DATE, CREATED, 2));
        assertThat(data.generateJsonFromGenericResultsetData(result)).contains("\"Birth Date\": [1990,3,15]",
                "\"CreatedAt\": [2025,4,7,13,25,42,0]");
        final GenericResultsetData missing = read(11L, null, null);
        assertThat(missing.getData()).isEmpty();
        assertThat(missing.getColumnHeaders()).hasSize(4);
    }

    @Test
    void rowIdNeverBypassesParentScope() {
        createTable(true);
        insert(1L, 10L, BIRTH_DATE, 1);
        insert(2L, 10L, null, 2);
        insert(3L, 20L, BIRTH_DATE, 3);
        insert(4L, null, BIRTH_DATE, 4);
        assertThat(read(10L, "   ", null).getData()).extracting(row -> row.getRow().getFirst()).containsExactlyInAnyOrder(1L, 2L);
        assertThat(read(10L, null, 2L).getData()).singleElement()
                .satisfies(row -> assertThat(row.getRow()).containsExactly(2L, 10L, null, CREATED, 2));
        assertThat(read(10L, null, 3L).getData()).isEmpty();
        assertThat(read(null, null, null).getData()).isEmpty();
    }

    @Test
    void sortsByValidatedRuntimeColumnsUsingTheDatabaseTypes() {
        createTable(true);
        insert(1L, 10L, BIRTH_DATE, 10);
        insert(2L, 10L, BIRTH_DATE.plusDays(1), 2);
        assertThat(read(10L, "\"Birth Date\" dEsC", null).getData()).extracting(row -> row.getRow().getFirst()).containsExactly(2L, 1L);
        assertThat(read(10L, "`Birth Date` ASC", null).getData()).extracting(row -> row.getRow().getFirst()).containsExactly(1L, 2L);
        assertThat(read(10L, "order", null).getData()).extracting(row -> row.getRow().getFirst()).containsExactly(2L, 1L);
        final PlatformApiDataValidationException error = assertThrows(PlatformApiDataValidationException.class,
                () -> read(10L, "id DESC, order", null));
        assertThat(error.getGlobalisationMessageCode()).isEqualTo("error.msg.datatables.orderby.invalid");
    }

    @Test
    void skipsOrderingWhenTrimmingLeavesNoCharacters() {
        createTable(false);
        insert(null, 10L, BIRTH_DATE, 1);
        assertThat(read(10L, "\u001B", null).getData()).hasSize(1);
    }

    @Test
    void preservesTiesAndTheDatabaseDefaultNullOrder() {
        createTable(true);
        insert(1L, 10L, BIRTH_DATE, 1);
        insert(2L, 10L, null, 2);
        insert(3L, 10L, BIRTH_DATE, 3);
        final List<Object> ids = read(10L, "\"Birth Date\"", null).getData().stream().map(row -> row.getRow().getFirst()).toList();
        assertThat(ids).containsExactlyInAnyOrder(1L, 2L, 3L);
        assertThat(ids.get(dialect.isPostgreSQL() ? 2 : 0)).isEqualTo(2L);
    }

    @Test
    void seesCallerWritesUntilRollback() {
        createTable(true);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            insert(1L, 10L, BIRTH_DATE, 1);
            assertThat(read(10L, null, 1L).getData()).hasSize(1);
            status.setRollbackOnly();
        });
        assertThat(read(10L, null, 1L).getData()).isEmpty();
    }
}
