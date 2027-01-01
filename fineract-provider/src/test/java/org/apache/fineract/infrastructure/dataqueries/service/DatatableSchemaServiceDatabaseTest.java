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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.types.dsl.BooleanPath;
import com.querydsl.core.types.dsl.DateTimePath;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLQueryFactory;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformServiceImpl;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformServiceUnavailableException;
import org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.JdbcJavaType;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.PGConnection;
import org.postgresql.jdbc.AutoSave;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ DatatableSchemaServiceImpl.class, DatatableUtil.class, DatatableKeywordGenerator.class, GenericDataServiceImpl.class,
        DatatableCommandFromApiJsonDeserializer.class, FromJsonHelper.class, SearchUtil.class, DatabaseTypeResolver.class,
        DatabaseSpecificSQLGenerator.class, DatabaseIndependentQueryService.class, MySQLQueryService.class, PostgreSQLQueryService.class,
        RoutingDataSource.class, RoutingDataSourceServiceFactory.class, CodeReadPlatformServiceImpl.class,
        DatatableSchemaServiceDatabaseTest.TenantConfiguration.class })
@MockitoBean(types = { PlatformSecurityContext.class, SqlValidator.class, DatatableReadService.class, DataTableValidator.class,
        GlobalConfigurationRepositoryWrapper.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class DatatableSchemaServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long OFFICE = 871234L;
    private static final int CODE = 871235;
    private final DatatableSchemaService service;
    private final DatabaseTypeResolver dialect;
    private final SQLQueryFactory queries;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactions;
    private final String table = "dt" + UUID.randomUUID().toString().substring(0, 8);
    private final RelationalPathBase<Object> rows = new RelationalPathBase<>(Object.class, table, null, table);

    @MockitoSpyBean
    private GenericDataService metadata;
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

    private void create(final boolean multiRow) {
        service.createDatatable(JsonCommand.from("""
                {"datatableName":"%s","apptableName":"m_office","multiRow":%s,\
                 "columns":[{"name":"note","type":"string","length":40},{"name":"amount","type":"decimal"}]}\
                """.formatted(table, multiRow)));
        clearInvocations(columnReader);
    }

    private void update(final String json) {
        service.updateDatatable(table, JsonCommand.from(json.strip()));
    }

    private void assertSqlFailure(final String state, final String request) {
        final BadSqlGrammarException failure = assertThrows(BadSqlGrammarException.class, () -> update(request));
        assertEquals(state, failure.getSQLException().getSQLState());
    }

    private void assertConstraintFailure(final String request, final String postgresState, final int mysqlCode, final int mariaDbCode) {
        final DataAccessException failure = assertThrows(DataAccessException.class, () -> update(request));
        final SQLException cause = assertInstanceOf(SQLException.class, failure.getMostSpecificCause());
        if (dialect.isPostgreSQL()) {
            assertEquals(postgresState, cause.getSQLState(), cause::getMessage);
        } else {
            assertEquals(isMariaDb() ? mariaDbCode : mysqlCode, cause.getErrorCode(), cause::getMessage);
        }
    }

    private boolean isMariaDb() {
        final String product = jdbc.execute((ConnectionCallback<String>) connection -> connection.getMetaData().getDatabaseProductName());
        return "MariaDB".equals(product);
    }

    private void assertColumnUpdateRejected(final String request) {
        final PlatformServiceUnavailableException failure = assertThrows(PlatformServiceUnavailableException.class, () -> update(request));
        assertEquals("error.msg.datatable.column.update.not.allowed", failure.getGlobalisationMessageCode());
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactions);
    }

    private void insertRow(final String note) {
        transaction().executeWithoutResult(status -> {
            queries.insert(mOffice).set(mOffice.id, OFFICE).set(mOffice.name, table).set(mOffice.openingDate, Date.valueOf("2020-01-01"))
                    .execute();
            queries.insert(rows).set(Expressions.numberPath(Long.class, rows, "office_id"), OFFICE)
                    .set(Expressions.stringPath(rows, "note"), note).execute();
        });
    }

    @AfterEach
    void cleanUp() {
        transaction().executeWithoutResult(status -> queries.delete(rows).execute());
        service.deleteDatatable(table);
        transaction().executeWithoutResult(status -> {
            queries.delete(mOffice).where(mOffice.id.eq(OFFICE), mOffice.name.eq(table)).execute();
            queries.delete(mCode).where(mCode.id.eq(CODE), mCode.codeName.eq(table)).execute();
        });
    }

    private String subtype() {
        return transaction().execute(status -> queries.select(xRegisteredTable.entitySubtype).from(xRegisteredTable)
                .where(xRegisteredTable.registeredTableName.eq(table)).fetchOne());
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
                    keys.add(result.getString("FKCOLUMN_NAME") + ":" + result.getString("PKTABLE_NAME"));
                }
            }
            return keys;
        });
    }

    @Test
    void addsAndDropsMultipleColumnsAndRetainsExistingData() {
        create(false);
        insertRow("retained");
        update("""
                {"addColumns":[{"name":"Start Date","type":"date"},{"name":"Count","type":"number"}]}
                """);
        assertEquals(List.of("office_id", "note", "amount", "created_at", "updated_at", "Start Date", "Count"), names());
        update("""
                {"dropColumns":[{"name":"Count"},{"name":"Start Date"}]}
                """);
        assertEquals(List.of("office_id", "note", "amount", "created_at", "updated_at"), names());
        assertEquals("retained",
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, "note")).from(rows).fetchOne()));
    }

    @Test
    void evictsHeadersAfterEachPhaseAndKeepsQuotedColumnNames() {
        create(false);
        insertRow("retained");
        update("""
                {"dropColumns":[{"name":"amount"}],
                 "addColumns":[{"name":"activeflag","type":"boolean"},{"name":"Description","type":"text"}],
                 "changeColumns":[{"name":"note","newName":"Order","length":55}]}
                """);
        assertEquals(List.of("office_id", "Order", "created_at", "updated_at", "activeflag", "Description"), names());
        assertEquals(55L, header("Order").getColumnLength());
        final BooleanPath active = Expressions.booleanPath(rows, "activeflag");
        transaction().executeWithoutResult(status -> queries.update(rows).set(active, true).execute());
        assertEquals(Boolean.TRUE, transaction().execute(status -> queries.select(active).from(rows).fetchOne()));
        verify(columnReader, times(3)).evict(table);
    }

    private void createWithUniqueNote() {
        create(true);
        insertRow("retained");
        update("""
                {"changeColumns":[{"name":"note","unique":true}]}
                """);
        assertTrue(metadata.isExplicitlyUnique(table, "note"));
    }

    private void insertDuplicate(final String column) {
        transaction().executeWithoutResult(status -> queries.insert(rows).set(Expressions.numberPath(Long.class, rows, "office_id"), OFFICE)
                .set(Expressions.stringPath(rows, column), "retained").execute());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void dropsUniquenessAndAllowsDuplicateValues(final boolean rename) {
        createWithUniqueNote();
        assertThrows(DuplicateKeyException.class, () -> insertDuplicate("note"));
        update(rename ? """
                {"changeColumns":[{"name":"note","newName":"order","length":40,"unique":false}]}
                """ : """
                {"changeColumns":[{"name":"note","unique":false}]}
                """);
        final String target = rename ? "order" : "note";
        assertFalse(metadata.isExplicitlyUnique(table, "note"));
        assertFalse(header(target).getIsColumnUnique());
        insertDuplicate(target);
        assertEquals(List.of("retained", "retained"),
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, target)).from(rows).fetch()));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void replacesTheUniqueConstraintWhenRenamingAUniqueColumn(final boolean explicit) {
        createWithUniqueNote();
        clearInvocations(columnReader);
        update(explicit ? """
                {"changeColumns":[{"name":"note","newName":"reference","length":40,"unique":true}]}
                """ : """
                {"changeColumns":[{"name":"note","newName":"reference","length":40}]}
                """);
        assertFalse(metadata.isExplicitlyUnique(table, "note"));
        assertTrue(metadata.isExplicitlyUnique(table, "reference"));
        verify(columnReader).evict(table);
        assertThrows(DuplicateKeyException.class, () -> insertDuplicate("reference"));
    }

    @Test
    void dropsOnlyTheRequestedConstraintsInOneUpdate() {
        createWithUniqueNote();
        update("""
                {"addColumns":[{"name":"first code","type":"string","length":20,"unique":true},
                               {"name":"second","type":"string","length":20,"unique":true}]}
                """);
        assertTrue(metadata.isExplicitlyUnique(table, "first code"));
        assertTrue(metadata.isExplicitlyUnique(table, "second"));
        update("""
                {"changeColumns":[{"name":"first code","unique":false},{"name":"note","unique":true},
                                  {"name":"second","unique":false},{"name":"amount","unique":false}]}
                """);
        assertFalse(metadata.isExplicitlyUnique(table, "first code"));
        assertFalse(metadata.isExplicitlyUnique(table, "second"));
        assertTrue(metadata.isExplicitlyUnique(table, "note"));
    }

    @Test
    void stopsBeforeAddingConstraintsAndIndexesWhenTheUniqueConstraintIsMissing() {
        create(false);
        final String request = """
                {"changeColumns":[{"name":"note","unique":false,"indexed":true},{"name":"amount","unique":true}]}
                """;
        doReturn(true).doCallRealMethod().when(metadata).isExplicitlyUnique(table, "note");
        assertConstraintFailure(request, "42704", 3940, 1091);
        assertFalse(metadata.isExplicitlyUnique(table, "amount"));
        assertFalse(metadata.isExplicitlyIndexed(table, "note"));

        update("""
                {"changeColumns":[{"name":"note","unique":true}]}
                """);
        assertTrue(metadata.isExplicitlyUnique(table, "note"));
        update(request);
        assertFalse(metadata.isExplicitlyUnique(table, "note"));
        assertTrue(metadata.isExplicitlyUnique(table, "amount"));
        assertTrue(metadata.isExplicitlyIndexed(table, "note"));
    }

    @Test
    void respectsTheDatabaseCommitBoundaryWhenDroppingUniqueness() {
        createWithUniqueNote();
        transaction().executeWithoutResult(status -> {
            update("""
                    {"changeColumns":[{"name":"note","unique":false}]}
                    """);
            insertDuplicate("note");
            status.setRollbackOnly();
        });
        assertEquals(dialect.isPostgreSQL(), metadata.isExplicitlyUnique(table, "note"));
    }

    @Test
    void addsNamedConstraintsAndRebuildsTheIndexOnRename() {
        create(false);
        update("""
                {"addColumns":[{"name":"reference","type":"string","length":24,"mandatory":true,"unique":true},
                               {"name":"eventdate","type":"date","indexed":true}]}
                """);
        assertTrue(header("reference").isMandatory());
        assertTrue(header("reference").getIsColumnUnique());
        assertTrue(metadata.isExplicitlyIndexed(table, "eventdate"));
        update("""
                {"changeColumns":[{"name":"eventdate","newName":"eventtime"}]}
                """);
        assertFalse(metadata.isExplicitlyIndexed(table, "eventdate"));
        assertTrue(metadata.isExplicitlyIndexed(table, "eventtime"));
        update("""
                {"changeColumns":[{"name":"eventtime","indexed":false}]}
                """);
        assertFalse(metadata.isExplicitlyIndexed(table, "eventtime"));
    }

    @Test
    void renamesResizesAndMakesAStringMandatoryAfterReplacingNulls() {
        create(false);
        insertRow(null);
        update("""
                {"changeColumns":[{"name":"note","newName":"details","length":60,"mandatory":true,"after":"amount"}]}
                """);
        assertFalse(names().contains("note"));
        assertEquals(60L, header("details").getColumnLength());
        assertTrue(header("details").isMandatory());
        assertEquals("", transaction().execute(status -> queries.select(Expressions.stringPath(rows, "details")).from(rows).fetchOne()));
        assertEquals(dialect.isMySQL() ? 2 : 1, names().indexOf("details"));
        update("""
                {"changeColumns":[{"name":"details","length":60,"mandatory":false}]}
                """);
        assertFalse(header("details").isMandatory());
    }

    @Test
    void preservesDecimalScaleAndQuotedNamesWhenChangingNullability() {
        create(false);
        update("""
                {"addColumns":[{"name":"Order","type":"decimal","mandatory":true}]}
                """);
        assertDecimalColumn(DatabaseMetaData.columnNoNulls);
        update("""
                {"changeColumns":[{"name":"Order","mandatory":false}]}
                """);
        assertDecimalColumn(DatabaseMetaData.columnNullable);
        insertRow("nullable");
        verify(columnReader, times(2)).evict(table);
    }

    private void assertDecimalColumn(final int nullability) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (ResultSet column = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, "Order")) {
                assertTrue(column.next());
                assertEquals("Order", column.getString("COLUMN_NAME"));
                assertEquals(19, column.getInt("COLUMN_SIZE"));
                assertEquals(6, column.getInt("DECIMAL_DIGITS"));
                assertEquals(nullability, column.getInt("NULLABLE"));
            }
            return null;
        });
    }

    @Test
    void rejectsMandatoryAdditionsToPopulatedTablesBeforeExecutingAnyAdd() {
        create(false);
        insertRow("retained");
        final GeneralPlatformDomainRuleException failure = assertThrows(GeneralPlatformDomainRuleException.class, () -> update("""
                {"addColumns":[{"name":"firstfield","type":"date"},{"name":"requiredfield","type":"date","mandatory":true}]}
                """));
        assertEquals("error.msg.non.empty.datatable.mandatory.column.cannot.be.added", failure.getGlobalisationMessageCode());
        assertFalse(names().contains("firstfield"));
        verify(columnReader, never()).evict(table);
    }

    @Test
    void rejectsDroppingPopulatedColumnsBeforeDroppingAnEmptySibling() {
        create(false);
        insertRow("retained");
        final GeneralPlatformDomainRuleException failure = assertThrows(GeneralPlatformDomainRuleException.class, () -> update("""
                {"dropColumns":[{"name":"amount"},{"name":"note"}]}
                """));
        assertEquals("error.msg.non.empty.datatable.column.cannot.be.deleted", failure.getGlobalisationMessageCode());
        assertTrue(names().containsAll(List.of("note", "amount")));
    }

    @Test
    void aFailedSecondAdditionLeavesNoFirstColumnAndCanBeRetried() {
        create(false);
        assertSqlFailure(dialect.isPostgreSQL() ? "42701" : "42S21", """
                {"addColumns":[{"name":"firstfield","type":"date","unique":true},{"name":"note","type":"date"}]}
                """);
        assertFalse(names().contains("firstfield"));
        update("""
                {"addColumns":[{"name":"firstfield","type":"date"}]}
                """);
        assertTrue(names().contains("firstfield"));
    }

    @Test
    void preservesTheEngineCommitBoundaryBetweenDropAndAdd() {
        create(false);
        assertSqlFailure(dialect.isPostgreSQL() ? "42701" : "42S21", """
                {"dropColumns":[{"name":"amount"}],"addColumns":[{"name":"note","type":"date"}]}
                """);
        assertEquals(dialect.isPostgreSQL(), names().contains("amount"));
        verify(columnReader).evict(table);
    }

    @Test
    void participatesInTheOuterTransaction() {
        create(false);
        transaction().executeWithoutResult(status -> {
            queries.insert(mCode).set(mCode.id, CODE).set(mCode.codeName, table).execute();
            update("""
                    {"addColumns":[{"name":"rollbackfield","type":"date"}]}
                    """);
            assertTrue(names().contains("rollbackfield"));
            status.setRollbackOnly();
        });
        assertEquals(dialect.isMySQL(), names().contains("rollbackfield"));
        final Integer code = transaction()
                .execute(status -> queries.select(mCode.id).from(mCode).where(mCode.id.eq(CODE), mCode.codeName.eq(table)).fetchOne());
        assertEquals(dialect.isMySQL() ? CODE : null, code);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void handlesEntityReassignmentForBothKeyLayouts(final boolean multiRow) {
        create(multiRow);
        final String request = """
                {"apptableName":"m_group"}
                """;
        if (dialect.isPostgreSQL()) {
            assertSqlFailure("42601", request);
            assertEquals(List.of("office_id:m_office"), foreignKeys());
        } else {
            update(request);
            assertEquals(List.of("group_id:m_group"), foreignKeys());
            assertTrue(header("group_id").isMandatory());
        }
        final String link = dialect.isPostgreSQL() ? "office_id" : "group_id";
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (ResultSet primary = connection.getMetaData().getPrimaryKeys(connection.getCatalog(), connection.getSchema(), table)) {
                assertTrue(primary.next());
                assertEquals(multiRow ? "id" : link, primary.getString("COLUMN_NAME"));
                assertFalse(primary.next());
            }
            if (dialect.isMySQL()) {
                final List<String> indexes = new ArrayList<>();
                try (ResultSet index = connection.getMetaData().getIndexInfo(connection.getCatalog(), connection.getSchema(), table, false,
                        false)) {
                    while (index.next()) {
                        if (link.equals(index.getString("COLUMN_NAME"))) {
                            indexes.add(index.getString("INDEX_NAME"));
                        }
                    }
                }
                assertEquals(multiRow, indexes.contains("fk_group_id"));
                assertFalse(indexes.contains("fk_office_id"));
            }
            return null;
        });
        assertEquals(dialect.isPostgreSQL() ? "m_office" : "m_group",
                transaction().execute(status -> queries.select(xRegisteredTable.applicationTableName).from(xRegisteredTable)
                        .where(xRegisteredTable.registeredTableName.eq(table)).fetchOne()));
    }

    private void createCode(final boolean constrained) {
        when(configuration.isConstraintApproachEnabledForDatatables()).thenReturn(constrained);
        transaction().executeWithoutResult(status -> queries.insert(mCode).set(mCode.id, CODE).set(mCode.codeName, table).execute());
    }

    @Test
    void preservesTheDeclaredStringTypeWhenAnArrayCodeRequestsAnIncompatibleForeignKey() {
        create(false);
        createCode(true);
        final String request = """
                {"addColumns":[{"name":"title","type":"string","length":24,"code":["%s"]}]}\
                """.formatted(table);
        assertConstraintFailure(request, "42804", 3780, 1005);
        assertFalse(names().contains("title"));
        assertFalse(foreignKeys().contains("title:m_code_value"));
        assertTrue(mappings("title").isEmpty());
        verify(columnReader, never()).evict(table);
    }

    @Test
    void rejectsChangingTheCodeWhenTheOriginalConstraintIsMissing() {
        create(false);
        createCode(true);
        final String request = """
                {"entitySubType":"branch","changeColumns":[{"name":"note","newName":"details",\
                 "length":40,"code":"OldCode","newCode":"%s"}]}\
                """.formatted(table);
        assertConstraintFailure(request, "42704", 3940, 1091);
        assertEquals(dialect.isMySQL() ? "branch" : null, subtype());
        assertEquals(JdbcJavaType.VARCHAR, header("note").getColumnType());
        assertFalse(names().contains("details"));
        assertTrue(mappings("details").isEmpty());
        verify(columnReader, never()).evict(table);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void addsDropdownsUsingTheSelectedCodeMappingMode(final boolean constrained) {
        create(false);
        createCode(constrained);
        update("""
                {"addColumns":[{"name":"choice","type":"dropdown","code":"%s"}]}\
                """.formatted(table));
        assertTrue(names().contains(constrained ? "choice" : table + "_cd_choice"));
        assertEquals(constrained, foreignKeys().contains("choice:m_code_value"));
        assertEquals(constrained ? List.of(CODE) : List.of(), mappings("choice"));
        if (!constrained) {
            return;
        }
        final String rename = """
                {"changeColumns":[{"name":"choice","newName":"selection","code":"%s","newCode":"%s"}]}\
                """.formatted(table, table);
        final String column;
        if (isMariaDb()) {
            assertColumnUpdateRejected(rename);
            assertFalse(names().contains("selection"));
            assertTrue(mappings("selection").isEmpty());
            column = "choice";
        } else {
            update(rename);
            assertFalse(names().contains("choice"));
            assertTrue(mappings("choice").isEmpty());
            column = "selection";
        }
        assertEquals(JdbcJavaType.INTEGER, header(column).getColumnType());
        assertEquals(List.of(CODE), mappings(column));
        assertTrue(foreignKeys().contains(column + ":m_code_value"));
        final String drop = """
                {"dropColumns":[{"name":"%s"}]}\
                """.formatted(column);
        if (dialect.isPostgreSQL()) {
            assertSqlFailure("42601", drop);
            assertEquals(List.of(CODE), mappings(column));
        } else {
            update(drop);
            assertFalse(names().contains(column));
            assertTrue(mappings(column).isEmpty());
            assertFalse(foreignKeys().contains(column + ":m_code_value"));
        }
    }

    @Test
    void removesTheCodeConstraintWithoutChangingTheColumn() {
        create(false);
        createCode(true);
        update("""
                {"addColumns":[{"name":"choice","type":"dropdown","code":"%s"}]}\
                """.formatted(table));
        assertTrue(foreignKeys().contains("choice:m_code_value"));
        assertEquals(List.of(CODE), mappings("choice"));
        clearInvocations(columnReader);

        update("""
                {"changeColumns":[{"name":"choice","code":"%s"}]}\
                """.formatted(table));
        assertEquals(JdbcJavaType.INTEGER, header("choice").getColumnType());
        assertFalse(foreignKeys().contains("choice:m_code_value"));
        assertTrue(mappings("choice").isEmpty());
        verify(columnReader).evict(table);
    }

    @Test
    void referencesTheGroupTableForCenters() {
        create(false);
        final String request = """
                {"apptableName":"m_center"}
                """;
        if (dialect.isPostgreSQL()) {
            assertSqlFailure("42601", request);
            assertEquals(List.of("office_id:m_office"), foreignKeys());
        } else {
            update(request);
            assertEquals(List.of("center_id:m_group"), foreignKeys());
        }
    }

    private List<Integer> mappings(final String column) {
        return transaction().execute(status -> queries.select(xTableColumnCodeMappings.codeId).from(xTableColumnCodeMappings)
                .where(xTableColumnCodeMappings.columnAliasName.eq(table + "_" + column)).fetch());
    }

    @Test
    void preservesColumnPlacementForAddAndTheDateTimePrecision() {
        create(false);
        final String request = """
                {"addColumns":[{"name":"logged","type":"datetime","after":"note"}]}
                """;
        if (dialect.isPostgreSQL()) {
            assertSqlFailure("42601", request);
            assertFalse(names().contains("logged"));
        } else {
            update(request);
            assertEquals(2, names().indexOf("logged"));
            insertRow("precision");
            final DateTimePath<LocalDateTime> logged = Expressions.dateTimePath(LocalDateTime.class, rows, "logged");
            final LocalDateTime timestamp = LocalDateTime.of(2025, 1, 2, 12, 34, 56, 123_456_000);
            transaction().executeWithoutResult(status -> queries.update(rows).set(logged, timestamp).execute());
            assertEquals(timestamp, transaction().execute(status -> queries.select(logged).from(rows).fetchOne()));
        }
    }

    @Test
    void preservesTheCommitBoundaryWhenThePositionColumnIsMissing() {
        create(false);
        assertSqlFailure(dialect.isPostgreSQL() ? "42601" : "42S22", """
                {"entitySubType":"branch","addColumns":[{"name":"newfield","type":"date","after":"x"}]}
                """);
        assertFalse(names().contains("newfield"));
        assertEquals(dialect.isMySQL() ? "branch" : null, subtype());
    }

    @Test
    void rejectsAMissingPositionContainingAnIdentifierDelimiter() {
        create(false);
        final String position = dialect.isMySQL() ? "mis`sing" : "mis\\\"sing";
        final String request = """
                {"addColumns":[{"name":"newfield","type":"date","after":"%s"}]}\
                """.formatted(position);
        final BadSqlGrammarException failure = assertThrows(BadSqlGrammarException.class, () -> update(request));
        assertTrue(failure.getSql().contains(dialect.isMySQL() ? "AFTER `mis``sing`" : "AFTER \"mis\"\"sing\""));
        assertFalse(names().contains("newfield"));
        verify(columnReader, never()).evict(table);
    }

    @Test
    void preservesAnExplicitNegativeLengthInASingleElementArray() {
        create(false);
        final String request = """
                {"addColumns":[{"name":"counter","type":"number","length":[-1]}]}
                """;
        if (dialect.isMySQL()) {
            assertSqlFailure("42000", request);
            assertFalse(names().contains("counter"));
            verify(columnReader, never()).evict(table);
        } else {
            update(request);
            assertEquals(JdbcJavaType.INTEGER, header("counter").getColumnType());
            verify(columnReader).evict(table);
        }
    }

    @Test
    void preservesDialectLimitsForColumnLengths() {
        create(false);
        final String request = """
                {"addColumns":[{"name":"counter","type":"number","length":256}]}
                """;
        if (dialect.isMySQL()) {
            assertSqlFailure("42000", request);
            assertFalse(names().contains("counter"));
        } else {
            update(request);
            assertTrue(names().contains("counter"));
            update("""
                    {"addColumns":[{"name":"widefield","type":"string","length":2147483647}]}
                    """);
            assertFalse(names().contains("widefield"));
        }
    }

    @Test
    void preservesTheOriginalForeignKeyWhenReassignmentFails() {
        create(false);
        insertRow("keep");
        final String request = """
                {"apptableName":"m_group","entitySubType":"branch"}
                """;
        if (dialect.isPostgreSQL()) {
            assertSqlFailure("42601", request);
        } else {
            update(request);
        }
        assertEquals(List.of("office_id:m_office"), foreignKeys());
        assertTrue(names().contains("office_id"));
        assertEquals(dialect.isMySQL() ? "branch" : null, subtype());
        verify(columnReader, never()).evict(table);
    }

    @Test
    void preservesNullCleanupWhenAnotherColumnCannotBecomeMandatory() {
        create(false);
        insertRow(null);
        final String request = """
                {"changeColumns":[{"name":"note","length":40,"mandatory":true},{"name":"amount","mandatory":true}]}
                """;
        if (dialect.isMySQL() && !isMariaDb()) {
            assertColumnUpdateRejected(request);
        } else {
            update(request);
        }
        assertFalse(header("note").isMandatory());
        assertFalse(header("amount").isMandatory());
        assertEquals(dialect.isMySQL() ? "" : null,
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, "note")).from(rows).fetchOne()));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void failedNarrowingPreservesTheColumnNameLengthAndData(final boolean rename) {
        create(false);
        insertRow("preserve");
        update(rename ? """
                {"changeColumns":[{"name":"note","newName":"details","length":3}]}
                """ : """
                {"changeColumns":[{"name":"note","length":3}]}
                """);
        assertFalse(names().contains("details"));
        assertEquals(40L, header("note").getColumnLength());
        assertEquals("preserve",
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, "note")).from(rows).fetchOne()));
    }

    @Test
    void resizesAColumnWithoutRenamingItOrChangingItsData() {
        create(false);
        insertRow("preserve");
        update("""
                {"changeColumns":[{"name":"note","length":10}]}
                """);
        assertEquals(10L, header("note").getColumnLength());
        assertEquals("preserve",
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, "note")).from(rows).fetchOne()));
        verify(columnReader).evict(table);
    }

    @Test
    void preservesAllNamesWhenNarrowingFailsAfterMultipleRenames() {
        create(false);
        insertRow("preserve");
        final List<String> original = names();
        final String request = """
                {"changeColumns":[{"name":"amount","newName":"balance"},{"name":"note","newName":"details","length":3}]}
                """;
        if (dialect.isPostgreSQL()) {
            transaction().executeWithoutResult(status -> jdbc.execute((ConnectionCallback<Void>) connection -> {
                final PGConnection postgres = connection.unwrap(PGConnection.class);
                final AutoSave previous = postgres.getAutosave();
                try {
                    postgres.setAutosave(AutoSave.ALWAYS);
                    update(request);
                } finally {
                    postgres.setAutosave(previous);
                }
                return null;
            }));
        } else {
            update(request);
        }
        assertEquals(original, names());
        assertEquals(40L, header("note").getColumnLength());
        assertEquals("preserve",
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, "note")).from(rows).fetchOne()));
        verify(columnReader, never()).evict(table);
    }

    @Test
    void preservesBothColumnsWhenTheSecondRenameConflicts() {
        create(false);
        insertRow("retained");
        final List<String> original = names();
        assertSqlFailure(dialect.isPostgreSQL() ? "42701" : "42S21", """
                {"changeColumns":[{"name":"note","newName":"details","length":40},{"name":"amount","newName":"details"}]}
                """);
        assertEquals(original, names());
        assertEquals("retained",
                transaction().execute(status -> queries.select(Expressions.stringPath(rows, "note")).from(rows).fetchOne()));
        verify(columnReader, never()).evict(table);
    }

    @Test
    void skipsSchemaChangesForMetadataOnlyUpdates() {
        create(false);
        update("""
                {"entitySubType":"branch"}
                """);
        assertEquals("branch", subtype());
        verify(columnReader, never()).evict(table);
    }

    @ParameterizedTest
    @CsvSource({ "invalid.name,date", "validname,unsupported" })
    void rejectsInvalidNamesAndTypesBeforeChangingTheSchema(final String name, final String type) {
        create(false);
        final List<String> original = names();
        final String request = """
                {"addColumns":[{"name":"%s","type":"%s"}]}\
                """.formatted(name, type);
        assertThrows(PlatformApiDataValidationException.class, () -> update(request));
        assertEquals(original, names());
        verify(columnReader, never()).evict(table);
    }

    @Test
    void rejectsReservedNamesBeforeRenaming() {
        create(false);
        assertThrows(PlatformApiDataValidationException.class, () -> update("""
                {"changeColumns":[{"name":"note","newName":"id"}]}
                """));
        verify(columnReader, never()).evict(table);
    }
}
