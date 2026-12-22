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

import static org.apache.fineract.query.QMCode.mCode;
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.apache.fineract.query.QXRegisteredTable.xRegisteredTable;
import static org.apache.fineract.query.QXTableColumnCodeMappings.xTableColumnCodeMappings;
import static org.apache.fineract.query.informationschema.QColumns.columns;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.types.dsl.DateTimePath;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.ddl.DropTableClause;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Date;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformServiceImpl;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.MySQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.PostgreSQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceService;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceServiceFactory;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.TableColumnReader;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ DatatableSchemaServiceImpl.class, DatatableUtil.class, DatatableKeywordGenerator.class, GenericDataServiceImpl.class,
        DatatableCommandFromApiJsonDeserializer.class, FromJsonHelper.class, SearchUtil.class, DatabaseTypeResolver.class,
        DatabaseSpecificSQLGenerator.class, DatabaseIndependentQueryService.class, MySQLQueryService.class, PostgreSQLQueryService.class,
        RoutingDataSource.class, RoutingDataSourceServiceFactory.class, CodeReadPlatformServiceImpl.class,
        DatatableCreateDatabaseTest.TenantConfiguration.class })
@MockitoBean(types = { PlatformSecurityContext.class, SqlValidator.class, DatatableReadService.class, DataTableValidator.class,
        GlobalConfigurationRepositoryWrapper.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class DatatableCreateDatabaseTest extends QuerydslDatabaseTest {

    private static final long OFFICE = 881234L;
    private static final int CODE = 881235;
    private final DatatableSchemaService service;
    private final GenericDataService metadata;
    private final DatabaseTypeResolver dialect;
    private final SQLQueryFactory queries;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactions;
    private final String table = "dt" + UUID.randomUUID().toString().substring(0, 8);
    private final RelationalPathBase<Object> rows = new RelationalPathBase<>(Object.class, table, null, table);

    @MockitoBean
    private ConfigurationDomainService configuration;
    @MockitoBean
    private TableColumnReader columnReader;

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

    private List<String> names() {
        return metadata.fillResultsetColumnHeaders(table).stream().map(ResultsetColumnHeaderData::getColumnName).toList();
    }

    private ResultsetColumnHeaderData header(final String name) {
        return metadata.fillResultsetColumnHeaders(table).stream().filter(column -> column.isNamed(name)).findFirst().orElseThrow();
    }

    private List<String> foreignKeys() {
        return jdbc.execute((ConnectionCallback<List<String>>) connection -> {
            final List<String> keys = new ArrayList<>();
            try (ResultSet result = connection.getMetaData().getImportedKeys(connection.getCatalog(), connection.getSchema(), table)) {
                while (result.next()) {
                    keys.add(result.getString("FK_NAME") + ":" + result.getString("FKCOLUMN_NAME") + ":" + result.getString("PKTABLE_NAME")
                            + ":" + result.getString("PKCOLUMN_NAME"));
                }
            }
            return keys;
        });
    }

    private List<String> indexes(final String column) {
        return jdbc.execute((ConnectionCallback<List<String>>) connection -> {
            final List<String> indexes = new ArrayList<>();
            try (ResultSet result = connection.getMetaData().getIndexInfo(connection.getCatalog(), connection.getSchema(), table, false,
                    false)) {
                while (result.next()) {
                    if (column.equals(result.getString("COLUMN_NAME"))) {
                        indexes.add(result.getString("INDEX_NAME"));
                    }
                }
            }
            return indexes;
        });
    }

    private List<Integer> mappings(final String column) {
        return transaction().execute(status -> queries.select(xTableColumnCodeMappings.codeId).from(xTableColumnCodeMappings)
                .where(xTableColumnCodeMappings.columnAliasName.eq(table + "_" + column)).fetch());
    }

    private String create(final boolean multiRow, final String columns) {
        return service.createDatatable(JsonCommand.from("""
                {"datatableName":"%s","apptableName":"m_office",%s"columns":[%s]}\
                """.formatted(table, multiRow ? "\"multiRow\":true," : "", columns))).getResourceIdentifier();
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactions);
    }

    private boolean tableExists() {
        return jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            try (ResultSet tables = connection.getMetaData().getTables(connection.getCatalog(), connection.getSchema(), table, null)) {
                return tables.next();
            }
        });
    }

    private boolean registered() {
        return transaction().execute(status -> queries.selectOne().from(xRegisteredTable)
                .where(xRegisteredTable.registeredTableName.eq(table)).fetchFirst() != null);
    }

    @AfterEach
    void cleanUp() {
        if (registered()) {
            transaction().executeWithoutResult(status -> queries.delete(rows).execute());
            service.deleteDatatable(table);
        } else if (tableExists()) {
            jdbc.execute((ConnectionCallback<Void>) connection -> {
                new DropTableClause(connection, queries.getConfiguration(), table).execute();
                return null;
            });
        }
        transaction().executeWithoutResult(status -> {
            queries.delete(mOffice).where(mOffice.id.eq(OFFICE), mOffice.name.eq(table)).execute();
            queries.delete(mCode).where(mCode.id.eq(CODE), mCode.codeName.eq(table)).execute();
        });
    }

    private void insert(final long office, final String note) {
        transaction().executeWithoutResult(status -> queries.insert(rows).set(Expressions.numberPath(Long.class, rows, "office_id"), office)
                .set(Expressions.stringPath(rows, "note"), note).execute());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void enforcesEntityKeysAndGeneratesIdsOnlyForMultipleRows(final boolean multiRow) {
        assertEquals(table, create(multiRow, """
                {"name":"note","type":"string","length":40}
                """));
        verify(columnReader).evict(table);
        assertTrue(registered());
        assertTrue(foreignKeys().contains("fk_" + table + "_office_id:office_id:m_office:id"));
        assertEquals(multiRow ? List.of("id", "office_id", "note", "created_at", "updated_at")
                : List.of("office_id", "note", "created_at", "updated_at"), names());
        transaction().executeWithoutResult(status -> queries.insert(mOffice).set(mOffice.id, OFFICE).set(mOffice.name, table)
                .set(mOffice.openingDate, Date.valueOf("2020-01-01")).execute());
        insert(OFFICE, "first");
        if (multiRow) {
            assertTrue(indexes("office_id").contains("idx_" + table + "_office_id"));
            if (dialect.isMySQL()) {
                assertTrue(indexes("office_id").contains("fk_office_id"));
            } else {
                final String identity = jdbc.execute((ConnectionCallback<String>) connection -> new SQLQuery<Void>(connection,
                        PostgreSQLTemplates.builder().printSchema().build()).select(columns.identityGeneration).from(columns)
                        .where(columns.tableSchema.eq(connection.getSchema()), columns.tableName.eq(table), columns.columnName.eq("id"))
                        .fetchOne());
                assertEquals("BY DEFAULT", identity);
            }
            insert(OFFICE, "second");
            final NumberPath<Long> id = Expressions.numberPath(Long.class, rows, "id");
            assertEquals(List.of(1L, 2L), transaction().execute(status -> queries.select(id).from(rows).orderBy(id.asc()).fetch()));
        } else {
            assertThrows(DataIntegrityViolationException.class, () -> insert(OFFICE, "duplicate"));
        }
        assertThrows(DataIntegrityViolationException.class, () -> insert(OFFICE + 1, "missing"));
        final DateTimePath<LocalDateTime> audit = Expressions.dateTimePath(LocalDateTime.class, rows, "created_at");
        final LocalDateTime timestamp = LocalDateTime.of(2025, 1, 2, 12, 34, 56, 123_456_000);
        transaction().executeWithoutResult(status -> queries.update(rows).set(audit, timestamp).execute());
        assertEquals(timestamp, transaction().execute(status -> queries.select(audit).from(rows).fetchFirst()));
    }

    @Test
    void preservesQuotedColumnsPrecisionUniqueConstraintsAndIndexes() {
        create(true, """
                {"name":"Order","type":"decimal"},
                {"name":"reference","type":"string","length":24,"mandatory":true,"unique":true},
                {"name":"eventdate","type":"date","indexed":true}
                """);
        assertTrue(header("reference").isMandatory());
        assertTrue(header("reference").getIsColumnUnique());
        assertFalse(header("Order").isMandatory());
        assertTrue(metadata.isExplicitlyIndexed(table, "eventdate"));
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (ResultSet column = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, "Order")) {
                assertTrue(column.next());
                assertEquals("Order", column.getString("COLUMN_NAME"));
                assertEquals(19, column.getInt("COLUMN_SIZE"));
                assertEquals(6, column.getInt("DECIMAL_DIGITS"));
            }
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void createsCodeAliasesOrNamedForeignKeysAndMappings(final boolean constrained) {
        when(configuration.isConstraintApproachEnabledForDatatables()).thenReturn(constrained);
        transaction().executeWithoutResult(status -> queries.insert(mCode).set(mCode.id, CODE).set(mCode.codeName, table).execute());
        create(false, """
                {"name":"choice","type":"dropdown","code":"%s"}\
                """.formatted(table));
        assertTrue(names().contains(constrained ? "choice" : table + "_cd_choice"));
        assertEquals(constrained, foreignKeys().contains("fk_" + table + "_choice:choice:m_code_value:id"));
        assertEquals(constrained ? List.of(CODE) : List.of(), mappings("choice"));
    }

    @Test
    void rejectsInvalidNamesBeforeDdlAndPreservesRegistrationOnDuplicateCreation() {
        assertThrows(PlatformApiDataValidationException.class, () -> create(false, """
                {"name":"bad!name","type":"date"}
                """));
        assertFalse(tableExists());
        assertFalse(registered());
        verify(columnReader, never()).evict(table);
        final String column = """
                {"name":"firstdate","type":"date"}
                """;
        create(false, column);
        assertThrows(PlatformApiDataValidationException.class, () -> create(true, column));
        assertTrue(registered());
        assertFalse(names().contains("id"));
    }

    @Test
    void treatsSortSuffixAsPartOfTheUniqueColumnName() {
        create(false, """
                {"name":"rating","type":"number"},{"name":"rating ASC","type":"number","unique":true}
                """);
        assertTrue(indexes("rating ASC").contains("uk_" + table + "_rating ASC"));
        assertTrue(indexes("rating").isEmpty());
    }

    @Test
    void allowsAnExistingTableWithTheDefaultPrimaryKeyIndexName() {
        final String sibling = table + "_pkey";
        service.createDatatable(JsonCommand.from("""
                {"datatableName":"%s","apptableName":"m_office","columns":[{"name":"eventdate","type":"date"}]}\
                """.formatted(sibling)));
        try {
            create(false, """
                    {"name":"eventdate","type":"date"}
                    """);
            assertTrue(registered());
            assertTrue(indexes("office_id").stream().anyMatch(name -> !name.equals(sibling)));
        } finally {
            service.deleteDatatable(sibling);
        }
    }

    @Test
    void preservesDdlAndRegistrationBoundariesOnCallerRollback() {
        transaction().executeWithoutResult(status -> {
            create(false, """
                    {"name":"firstdate","type":"date"}
                    """);
            assertTrue(registered());
            status.setRollbackOnly();
        });
        assertEquals(dialect.isMySQL(), tableExists());
        assertFalse(registered());
    }
}
