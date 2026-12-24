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

import static org.apache.fineract.query.QXRegisteredTable.xRegisteredTable;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.querydsl.core.types.Constant;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Operation;
import com.querydsl.core.types.Ops;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.dml.SQLDeleteClause;
import com.querydsl.sql.dml.SQLInsertClause;
import com.querydsl.sql.spring.SpringExceptionTranslator;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetRowData;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableNotFoundException;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.TableColumnReader;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.querydsl.ddl.AlterTableClause;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DatatableWriteServiceImplTest {

    private static final String DATATABLE_NAME = "dt_test_loan";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private SQLDeleteClause sqlDeleteClause;
    @Mock
    private DatabaseTypeResolver databaseTypeResolver;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private FromJsonHelper fromJsonHelper;
    @Mock
    private GenericDataService genericDataService;
    @Mock
    private DatatableCommandFromApiJsonDeserializer fromApiJsonDeserializer;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private CodeReadPlatformService codeReadPlatformService;
    @Mock
    private DataTableValidator dataTableValidator;
    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private DatatableKeywordGenerator datatableKeywordGenerator;
    @Mock
    private SearchUtil searchUtil;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private DatatableReadService datatableReadService;
    @Mock
    private DatatableUtil datatableUtil;
    @Mock
    private GlobalConfigurationRepositoryWrapper globalConfigurationRepository;
    @Mock
    private TableColumnReader tableColumnReader;
    @Mock
    private SQLQueryFactory queryFactory;

    @InjectMocks
    private DatatableSchemaServiceImpl datatableSchemaService;

    @InjectMocks
    private DatatableEntryWriteServiceImpl datatableEntryWriteService;

    private DatatableWriteServiceImpl underTest;

    @BeforeEach
    void setUp() {
        underTest = new DatatableWriteServiceImpl(datatableSchemaService, datatableEntryWriteService);
    }

    private Statement prepareDrop(final SQLTemplates templates) throws SQLException {
        mockEmptyDatatable();
        final Configuration configuration = new Configuration(templates);
        configuration.setExceptionTranslator(new SpringExceptionTranslator());
        final Connection connection = mock(Connection.class);
        final Statement statement = mock(Statement.class);
        when(queryFactory.getConfiguration()).thenReturn(configuration);
        when(queryFactory.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        return statement;
    }

    @Test
    void propagatesMySqlUnknownTableDuringDrop() throws SQLException {
        final Statement statement = prepareDrop(MySQLTemplates.DEFAULT);
        final SQLException cause = new SQLException("Unknown table 'dt_test_loan'", "42S02");
        when(statement.execute("DROP TABLE `dt_test_loan`")).thenThrow(cause);

        assertDropFailure(cause);
    }

    @Test
    void propagatesPostgreSqlUndefinedTableDuringDrop() throws SQLException {
        final Statement statement = prepareDrop(PostgreSQLTemplates.DEFAULT);
        final SQLException cause = new SQLException("relation \"dt_test_loan\" does not exist", "42P01");
        when(statement.execute("DROP TABLE \"dt_test_loan\"")).thenThrow(cause);

        assertDropFailure(cause);
    }

    private void assertDropFailure(final SQLException cause) {
        final DataAccessException failure = assertThrows(DataAccessException.class, () -> underTest.deleteDatatable(DATATABLE_NAME));

        assertSame(cause, failure.getMostSpecificCause());
        verify(tableColumnReader, never()).evict(DATATABLE_NAME);
    }

    @Test
    void doesNotInterpretTheTableNameAsAnErrorMessage() throws SQLException {
        final Statement statement = prepareDrop(PostgreSQLTemplates.DEFAULT);
        final SQLException cause = new SQLException("cannot drop table \"Unknown table\" because other objects depend on it", "2BP01");
        when(statement.execute("DROP TABLE \"Unknown table\"")).thenThrow(cause);

        final DataAccessException failure = assertThrows(DataAccessException.class, () -> underTest.deleteDatatable("Unknown table"));

        assertSame(cause, failure.getMostSpecificCause());
        verify(tableColumnReader, never()).evict("Unknown table");
    }

    @Test
    void propagatesDeregistrationFailureBeforeDrop() {
        mockEmptyDatatable();
        final DataIntegrityViolationException failure = new DataIntegrityViolationException("Registration still referenced");
        when(jdbcTemplate.update("DELETE FROM x_registered_table WHERE registered_table_name = ?", DATATABLE_NAME)).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> underTest.deleteDatatable(DATATABLE_NAME)));

        verify(queryFactory, never()).getConnection();
        verify(tableColumnReader, never()).evict(DATATABLE_NAME);
    }

    @Test
    void propagatesMappingCleanupFailureAfterDropWithoutEvictingHeaders() throws SQLException {
        final Statement statement = prepareDrop(MySQLTemplates.DEFAULT);
        when(configurationDomainService.isConstraintApproachEnabledForDatatables()).thenReturn(true);
        final DataIntegrityViolationException failure = new DataIntegrityViolationException("Mapping cleanup failed");
        when(queryFactory.delete(any(RelationalPath.class))).thenReturn(sqlDeleteClause);
        when(sqlDeleteClause.where(any(Predicate.class))).thenReturn(sqlDeleteClause);
        when(sqlDeleteClause.execute()).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> underTest.deleteDatatable(DATATABLE_NAME)));

        verify(statement).execute("DROP TABLE `dt_test_loan`");
        verify(tableColumnReader, never()).evict(DATATABLE_NAME);
    }

    @Test
    void testDeregisterDatatableUsesParameterizedQueries() {
        underTest.deregisterDatatable(DATATABLE_NAME);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);

        verify(jdbcTemplate, atLeastOnce()).update(sqlCaptor.capture(), paramsCaptor.capture());

        List<String> allSql = sqlCaptor.getAllValues();
        List<Object[]> allParams = paramsCaptor.getAllValues();

        // First call: DELETE FROM m_role_permission WHERE ... IN (?, ?, ?, ?, ?, ?, ?)
        assertTrue(allSql.get(0).contains("m_role_permission"), "First DELETE should target m_role_permission");
        assertTrue(allSql.get(0).contains("?"), "SQL should use ? placeholders");
        assertFalse(allSql.get(0).contains("'" + DATATABLE_NAME), "SQL should not contain concatenated datatable name");
        assertEquals(7, allParams.get(0).length, "Should have 7 permission code parameters");

        // Second call: DELETE FROM m_permission WHERE code IN (?, ?, ?, ?, ?, ?, ?)
        assertTrue(allSql.get(1).contains("m_permission"), "Second DELETE should target m_permission");
        assertTrue(allSql.get(1).contains("?"), "SQL should use ? placeholders");
        assertEquals(7, allParams.get(1).length, "Should have 7 permission code parameters");

        // Third call: DELETE FROM x_registered_table WHERE registered_table_name = ?
        assertTrue(allSql.get(2).contains("x_registered_table"), "Third DELETE should target x_registered_table");
        assertTrue(allSql.get(2).contains("= ?"), "SQL should use ? placeholder");

        // Fourth call: DELETE FROM c_configuration WHERE name = ?
        assertTrue(allSql.get(3).contains("c_configuration"), "Fourth DELETE should target c_configuration");
        assertTrue(allSql.get(3).contains("= ?"), "SQL should use ? placeholder");
    }

    @Test
    void testDeregisterDatatableEvictsTheGlobalConfigurationCache() {
        underTest.deregisterDatatable(DATATABLE_NAME);

        // The c_configuration row of a PPI datatable is deleted with plain JDBC, so the cached snapshot must go too
        verify(globalConfigurationRepository).removeFromCache();
    }

    @Test
    void testRegisterPpiDatatableEvictsTheGlobalConfigurationCache() {
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), anyString())).thenReturn("true");
        SQLInsertClause insert = setupRegisterInsertMock();

        ReflectionTestUtils.invokeMethod(datatableSchemaService, "registerDataTable", "m_client", DATATABLE_NAME, null,
                DataTableApiConstant.CATEGORY_PPI);

        verify(insert).execute();
        verify(namedParameterJdbcTemplate).update(sqlContaining("c_configuration"), eq(Map.of("dataTableName", DATATABLE_NAME)));
        verify(globalConfigurationRepository).removeFromCache();
    }

    @Test
    void testRegisterDefaultDatatableDoesNotTouchTheGlobalConfigurationCache() {
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), anyString())).thenReturn("true");
        SQLInsertClause insert = setupRegisterInsertMock();

        ReflectionTestUtils.invokeMethod(datatableSchemaService, "registerDataTable", "m_client", DATATABLE_NAME, null,
                DataTableApiConstant.CATEGORY_DEFAULT);

        verify(insert).execute();
        verify(namedParameterJdbcTemplate, never()).update(sqlContaining("c_configuration"), anyMap());
        verify(globalConfigurationRepository, never()).removeFromCache();
    }

    private SQLInsertClause setupRegisterInsertMock() {
        SQLInsertClause insert = mock(SQLInsertClause.class, RETURNS_SELF);
        when(queryFactory.insert(xRegisteredTable)).thenReturn(insert);
        return insert;
    }

    private static String sqlContaining(final String fragment) {
        return argThat(sql -> sql != null && sql.contains(fragment));
    }

    @Test
    void testDeleteColumnCodeMappingUsesParameterizedQuery() throws SQLException {
        List<String> columnNames = List.of("test_column_1", "test_column_2");

        for (SQLTemplates templates : List.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build())) {
            List<String> executedSql = new ArrayList<>();
            Connection connection = mock(Connection.class);
            PreparedStatement statement = mock(PreparedStatement.class);
            when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
                executedSql.add(invocation.getArgument(0));
                return statement;
            });
            when(statement.executeUpdate()).thenReturn(1);

            SQLQueryFactory realFactory = new SQLQueryFactory(new Configuration(templates), () -> connection);
            DatatableSchemaServiceImpl schemaServiceWithRealFactory = new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver,
                    sqlGenerator, context, fromJsonHelper, genericDataService, fromApiJsonDeserializer, configurationDomainService,
                    codeReadPlatformService, dataTableValidator, namedParameterJdbcTemplate, datatableKeywordGenerator, searchUtil,
                    datatableReadService, datatableUtil, globalConfigurationRepository, tableColumnReader, realFactory);

            ReflectionTestUtils.invokeMethod(schemaServiceWithRealFactory, "deleteColumnCodeMapping", columnNames);

            assertEquals(2, executedSql.size(), "Should execute one DELETE per column for " + templates.getClass().getSimpleName());
            for (String sql : executedSql) {
                String normalizedSql = sql.toLowerCase(Locale.ROOT);
                assertTrue(normalizedSql.contains("delete from") && normalizedSql.contains("x_table_column_code_mappings"),
                        "Should delete from x_table_column_code_mappings: " + sql);
                assertTrue(normalizedSql.contains("column_alias_name = ?"), "Should use ? placeholder for column_alias_name: " + sql);
                assertFalse(sql.contains("test_column"), "SQL should not contain concatenated column name: " + sql);
            }
            ArgumentCaptor<String> paramCaptor = ArgumentCaptor.forClass(String.class);
            verify(statement, times(2)).setString(eq(1), paramCaptor.capture());
            assertEquals(columnNames, paramCaptor.getAllValues());
            verify(statement, times(2)).executeUpdate();
        }
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void testDeleteColumnCodeMappingSkipsWhenNullOrEmpty() {
        ReflectionTestUtils.invokeMethod(datatableSchemaService, "deleteColumnCodeMapping", (Object) null);
        ReflectionTestUtils.invokeMethod(datatableSchemaService, "deleteColumnCodeMapping", List.of());

        verifyNoInteractions(queryFactory);
    }

    @Test
    void testDeleteDatatableUsesQuerydslForColumnCodeMappings() throws SQLException {
        when(configurationDomainService.isConstraintApproachEnabledForDatatables()).thenReturn(true);
        final Statement statement = prepareDrop(PostgreSQLTemplates.DEFAULT);
        when(queryFactory.delete(any(RelationalPath.class))).thenReturn(sqlDeleteClause);
        when(sqlDeleteClause.where(any(Predicate.class))).thenReturn(sqlDeleteClause);
        when(sqlDeleteClause.execute()).thenReturn(1L);

        datatableSchemaService.deleteDatatable("Test Data");

        final InOrder inOrder = inOrder(statement, sqlDeleteClause);
        inOrder.verify(statement).execute("DROP TABLE \"Test Data\"");
        final ArgumentCaptor<Predicate> predicateCaptor = ArgumentCaptor.forClass(Predicate.class);
        inOrder.verify(sqlDeleteClause).where(predicateCaptor.capture());
        inOrder.verify(sqlDeleteClause).execute();
        final Operation<?> likePredicate = (Operation<?>) predicateCaptor.getValue();
        assertEquals(Ops.LIKE, likePredicate.getOperator());
        assertEquals("test_data_%", ((Constant<?>) likePredicate.getArg(1)).getConstant());
    }

    @Test
    void testDeleteDatatableSkipsMappingDeleteWhenConstraintApproachDisabled() throws SQLException {
        when(configurationDomainService.isConstraintApproachEnabledForDatatables()).thenReturn(false);
        final Statement statement = prepareDrop(PostgreSQLTemplates.DEFAULT);

        datatableSchemaService.deleteDatatable("Test Data");

        verify(statement).execute("DROP TABLE \"Test Data\"");
        verify(queryFactory, never()).delete(any(RelationalPath.class));
    }

    @Test
    void testGetCodeIdForColumnUsesParameterizedQuery() {
        String dataTableAlias = "dt_test";
        String columnName = "status";

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), anyString())).thenReturn(42);

        ReflectionTestUtils.invokeMethod(datatableSchemaService, "getCodeIdForColumn", dataTableAlias, columnName);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> paramCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(sqlCaptor.capture(), eq(Integer.class), paramCaptor.capture());

        String sql = sqlCaptor.getValue();
        String param = paramCaptor.getValue();

        assertTrue(sql.contains("column_alias_name = ?"), "SQL should use ? placeholder");
        assertFalse(sql.contains(dataTableAlias + "_" + columnName), "SQL should not contain concatenated alias");
        assertEquals(dataTableAlias + "_" + columnName, param, "Parameter should be the combined alias_name");
    }

    @Test
    void testIsDatatableAttachedUsesParameterizedQuery() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), anyString())).thenReturn(0L);

        ReflectionTestUtils.invokeMethod(datatableEntryWriteService, "isDatatableAttachedToEntityDatatableCheck", DATATABLE_NAME);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> paramCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(sqlCaptor.capture(), eq(Long.class), paramCaptor.capture());

        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("x_registered_table_name = ?"), "SQL should use ? placeholder for datatable name");
        assertFalse(sql.contains("'" + DATATABLE_NAME + "'"), "SQL should not contain concatenated datatable name");
        assertEquals(DATATABLE_NAME, paramCaptor.getValue(), "Parameter should be the datatable name");
    }

    @Test
    void testParseDatatableColumnForDropUsesParameterizedFKLookup() {
        when(databaseTypeResolver.isMySQL()).thenReturn(true);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), anyString(), anyString())).thenReturn(0);

        final JsonObject column = new JsonObject();
        column.addProperty("name", "test_col");
        when(queryFactory.getConfiguration()).thenReturn(new Configuration(MySQLTemplates.DEFAULT));
        final AlterTableClause alter = new AlterTableClause(queryFactory, DATATABLE_NAME);

        ReflectionTestUtils.invokeMethod(datatableSchemaService, "parseDatatableColumnForDrop", column, alter, new ArrayList<String>());

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<String> param1Captor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<String> param2Captor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(sqlCaptor.capture(), eq(Integer.class), param1Captor.capture(), param2Captor.capture());

        final String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("i.TABLE_NAME = ?"), "SQL should use ? placeholder for TABLE_NAME");
        assertTrue(sql.contains("i.CONSTRAINT_NAME = ?"), "SQL should use ? placeholder for CONSTRAINT_NAME");
        assertFalse(sql.contains("'" + DATATABLE_NAME + "'"), "SQL should not contain concatenated table name");
        assertEquals(DATATABLE_NAME, param1Captor.getValue(), "First param should be the table name");
        assertEquals("fk_dt_test_loan_test_col", param2Captor.getValue(), "Second param should be the FK constraint name");
    }

    @Test
    void testRegisterPermissionsUsesParameterizedQuery() {
        when(sqlGenerator.escape(anyString())).thenAnswer(invocation -> "\"" + invocation.getArgument(0) + "\"");

        ReflectionTestUtils.invokeMethod(datatableSchemaService, "registerPermissions", DATATABLE_NAME, true);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate, atLeastOnce()).update(sqlCaptor.capture(), paramsCaptor.capture());

        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("INSERT INTO m_permission"), "SQL should be an INSERT into m_permission");
        assertTrue(sql.contains("VALUES ('datatable', ?, ?, ?, ?)"), "SQL should use ? placeholders for values");
        assertFalse(sql.contains("'" + DATATABLE_NAME + "'"), "SQL should not contain concatenated datatable name");

        List<Object[]> allParams = paramsCaptor.getAllValues();
        assertEquals(7, allParams.size(), "Should create 7 permission entries");
        assertEquals("CREATE_" + DATATABLE_NAME, allParams.get(0)[0], "First permission code should be CREATE_<datatable>");
    }

    @Test
    void testCreateDatatableUsesUtf8mb4UnicodeCiForMySql() {
        setupRegisterInsertMock();
        final JsonElement payload = JsonParser.parseString("""
                {
                  "datatableName": "dt_charset_test",
                  "apptableName": "m_client",
                  "entitySubType": "PERSON",
                  "multiRow": false,
                  "columns": [
                    {
                      "name": "itsAString",
                      "type": "String",
                      "mandatory": true,
                      "length": 10
                    }
                  ]
                }
                """);

        final JsonCommand command = mock(JsonCommand.class);
        when(command.json()).thenReturn(payload.toString());
        when(command.commandId()).thenReturn(1L);

        when(databaseTypeResolver.isMySQL()).thenReturn(true);
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.MYSQL);
        when(configurationDomainService.isConstraintApproachEnabledForDatatables()).thenReturn(false);
        when(sqlGenerator.currentSchema()).thenReturn("database()");
        when(sqlGenerator.escape(anyString())).thenAnswer(invocation -> "`" + invocation.getArgument(0) + "`");
        when(datatableUtil.resolveEntity("m_client")).thenReturn(EntityTables.CLIENT);
        when(datatableUtil.getFKField(EntityTables.CLIENT)).thenReturn("client_id");
        when(fromJsonHelper.parse(anyString())).thenReturn(payload);
        when(fromJsonHelper.extractJsonArrayNamed(eq("columns"), eq(payload)))
                .thenReturn(payload.getAsJsonObject().getAsJsonArray("columns"));
        when(fromJsonHelper.extractStringNamed(eq("datatableName"), eq(payload))).thenReturn("dt_charset_test");
        when(fromJsonHelper.extractStringNamed(eq("entitySubType"), eq(payload))).thenReturn("PERSON");
        when(fromJsonHelper.extractStringNamed(eq("apptableName"), eq(payload))).thenReturn("m_client");
        when(fromJsonHelper.extractBooleanNamed(eq("multiRow"), eq(payload))).thenReturn(false);
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), eq("dt_charset_test"))).thenReturn("true");

        underTest.createDatatable(command);

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).execute(sqlCaptor.capture());
        assertTrue(sqlCaptor.getValue().contains("ENGINE=InnoDB DEFAULT CHARSET=UTF8MB4 COLLATE=UTF8MB4_UNICODE_CI;"),
                "MySQL table creation must include utf8mb4 charset and utf8mb4_unicode_ci collation");
    }

    @Test
    void testDeleteOneToManyEntryOfAnotherEntityIsNotFound() {
        setupDeleteEntryMocks(true);
        when(jdbcTemplate.update(anyString(), eq(3L), eq(7L))).thenReturn(0);

        assertThrows(DatatableNotFoundException.class,
                () -> underTest.deleteDatatableEntry(DATATABLE_NAME, 3L, 7L, mock(JsonCommand.class)));
        verify(jdbcTemplate).update(anyString(), eq(3L), eq(7L));
        verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any());
    }

    @Test
    void testDeleteAllEntriesOfAnEntityOnPostgreSQL() {
        setupDeleteEntryMocks(false);
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.POSTGRESQL);

        underTest.deleteDatatableEntries(DATATABLE_NAME, 3L, mock(JsonCommand.class));

        verify(jdbcTemplate).update("""
                delete from "dt_test_loan"
                where "dt_test_loan"."client_id" = ?""", 3L);
        verify(businessEventNotifierService).notifyPostBusinessEvent(any());
    }

    @Test
    void testDeleteOneEntryOnPostgreSQL() {
        setupDeleteEntryMocks(true);
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.POSTGRESQL);
        when(jdbcTemplate.update(anyString(), eq(3L), eq(7L))).thenReturn(1);

        underTest.deleteDatatableEntry(DATATABLE_NAME, 3L, 7L, mock(JsonCommand.class));

        verify(jdbcTemplate).update("""
                delete from "dt_test_loan"
                where "dt_test_loan"."client_id" = ? and "dt_test_loan"."id" = ?""", 3L, 7L);
    }

    @Test
    void testDeleteOneEntryOnMySQL() {
        setupDeleteEntryMocks(true);
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.MYSQL);
        when(jdbcTemplate.update(anyString(), eq(3L), eq(7L))).thenReturn(1);

        underTest.deleteDatatableEntry(DATATABLE_NAME, 3L, 7L, mock(JsonCommand.class));

        verify(jdbcTemplate).update("""
                delete from `dt_test_loan`
                where `dt_test_loan`.`client_id` = ? and `dt_test_loan`.`id` = ?""", 3L, 7L);
    }

    @Test
    void testDeleteOneToOneEntryWithIdIsRejected() {
        setupDeleteEntryMocks(false);

        PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> underTest.deleteDatatableEntry(DATATABLE_NAME, 3L, 4L, mock(JsonCommand.class)));
        assertEquals("error.msg.datatable.entry.id.not.allowed.for.one.to.one", exception.getGlobalisationMessageCode());
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void testUpdateOneToOneEntryWithIdIsRejected() {
        setupUpdateEntryMocks(false, 3L, 4L);

        PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> underTest.updateDatatableEntryOneToMany(DATATABLE_NAME, 3L, 4L, mock(JsonCommand.class)));
        assertEquals("error.msg.datatable.entry.id.not.allowed.for.one.to.one", exception.getGlobalisationMessageCode());
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void testUpdateKeysOnTheReadRowsPrimaryKey() {
        // a registered table whose primary key is client_id and which also has a plain id column reads as one to many
        setupUpdateEntryMocks(true, 3L, 4L);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        CommandProcessingResult result = underTest.updateDatatableEntryOneToMany(DATATABLE_NAME, 3L, 4L, mock(JsonCommand.class));

        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(anyString(), paramsCaptor.capture());
        Object[] params = paramsCaptor.getValue();
        assertEquals(3L, params[params.length - 1], "the UPDATE must key on the primary key of the row read for appTableId");
        assertEquals(3L, result.getResourceId());
    }

    @Test
    void testUpdateDatatableDropColumnThrowsWhenColumnHasNonNullValues() {
        SQLQuery<Long> sqlQuery = setupDropColumnMocks(1L);
        JsonCommand command = mock(JsonCommand.class);

        GeneralPlatformDomainRuleException exception = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.updateDatatable(DATATABLE_NAME, command));

        assertEquals("error.msg.non.empty.datatable.column.cannot.be.deleted", exception.getGlobalisationMessageCode());
        verify(queryFactory, times(2)).select(Wildcard.count);
        verify(sqlQuery).from(any(Expression.class));
        verify(sqlQuery).where(any(Predicate.class));
        verify(sqlQuery).fetchOne();
        verify(queryFactory, never()).getConnection();
        verify(jdbcTemplate, never()).execute(anyString());
    }

    @Test
    void testUpdateDatatableDropColumnSucceedsWhenColumnHasOnlyNullValues() throws SQLException {
        final SQLQuery<Long> sqlQuery = setupDropColumnMocks(0L);
        final Connection connection = mock(Connection.class);
        final Statement statement = mock(Statement.class);
        when(queryFactory.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        JsonCommand command = mock(JsonCommand.class);

        underTest.updateDatatable(DATATABLE_NAME, command);

        verify(queryFactory, times(2)).select(Wildcard.count);
        verify(sqlQuery).from(any(Expression.class));
        verify(sqlQuery).where(any(Predicate.class));
        verify(sqlQuery).fetchOne();
        verify(statement).execute("ALTER TABLE \"dt_test_loan\" DROP COLUMN \"note\"");
    }

    @Test
    void testDatatableRowCountUsesEscapedTableWithQueryDsl() throws SQLException {
        for (SQLTemplates templates : List.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build())) {
            String quote = templates instanceof MySQLTemplates ? "`" : "\"";
            List<String> executedSql = new ArrayList<>();
            Connection connection = mock(Connection.class);
            PreparedStatement statement = mock(PreparedStatement.class);
            ResultSet resultSet = mock(ResultSet.class);
            when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
                executedSql.add(invocation.getArgument(0));
                return statement;
            });
            when(statement.executeQuery()).thenReturn(resultSet);
            when(resultSet.next()).thenReturn(true, false);
            when(resultSet.getLong(1)).thenReturn(7L);
            when(resultSet.wasNull()).thenReturn(false);
            when(sqlGenerator.escape(DATATABLE_NAME)).thenReturn(quote + DATATABLE_NAME + quote);

            SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
            DatatableSchemaServiceImpl service = new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver, sqlGenerator, context,
                    fromJsonHelper, genericDataService, fromApiJsonDeserializer, configurationDomainService, codeReadPlatformService,
                    dataTableValidator, namedParameterJdbcTemplate, datatableKeywordGenerator, searchUtil, datatableReadService,
                    datatableUtil, globalConfigurationRepository, tableColumnReader, factory);

            Integer count = ReflectionTestUtils.invokeMethod(service, "getDatatableRowCount", DATATABLE_NAME);
            assertEquals(7, count);
            assertEquals(List.of("select count(*)\nfrom " + quote + DATATABLE_NAME + quote), executedSql);
        }
    }

    @Test
    void testHasNonNullValuesGeneratesExpectedSqlWithQueryDsl() throws SQLException {
        for (SQLTemplates templates : List.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build())) {
            String quote = templates instanceof MySQLTemplates ? "`" : "\"";
            List<String> executedSql = new ArrayList<>();
            Connection connection = mock(Connection.class);
            final Statement ddl = mock(Statement.class);
            when(connection.createStatement()).thenReturn(ddl);
            PreparedStatement statement = mock(PreparedStatement.class);
            ResultSet resultSet = mock(ResultSet.class);
            when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
                executedSql.add(invocation.getArgument(0));
                return statement;
            });
            when(statement.executeQuery()).thenReturn(resultSet);
            when(resultSet.next()).thenReturn(true, false, true, false);
            when(resultSet.getLong(1)).thenReturn(1L, 0L);
            when(resultSet.wasNull()).thenReturn(false);

            SQLQueryFactory realFactory = new SQLQueryFactory(new Configuration(templates), () -> connection);
            DatatableSchemaServiceImpl schemaServiceWithRealFactory = new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver,
                    sqlGenerator, context, fromJsonHelper, genericDataService, fromApiJsonDeserializer, configurationDomainService,
                    codeReadPlatformService, dataTableValidator, namedParameterJdbcTemplate, datatableKeywordGenerator, searchUtil,
                    datatableReadService, datatableUtil, globalConfigurationRepository, tableColumnReader, realFactory);

            JsonObject dropCol = new JsonObject();
            dropCol.addProperty(DataTableApiConstant.API_FIELD_NAME, "columnWithNull");
            JsonArray dropColumns = new JsonArray();
            dropColumns.add(dropCol);
            JsonElement rootElement = new JsonObject();
            when(fromJsonHelper.parse(any())).thenReturn(rootElement);
            when(fromJsonHelper.extractJsonArrayNamed(DataTableApiConstant.API_PARAM_DROPCOLUMNS, rootElement)).thenReturn(dropColumns);
            when(sqlGenerator.escape(anyString())).thenAnswer(invocation -> quote + invocation.getArgument(0) + quote);
            when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class))).thenReturn(1);
            when(genericDataService.fillResultsetColumnHeaders(DATATABLE_NAME)).thenReturn(List.of());
            when(searchUtil.mapHeadersToName(any())).thenReturn(Map.of());

            schemaServiceWithRealFactory.updateDatatable(DATATABLE_NAME, mock(JsonCommand.class));

            verify(ddl).execute("ALTER TABLE " + quote + DATATABLE_NAME + quote + " DROP COLUMN " + quote + "columnWithNull" + quote);
            assertEquals(2, executedSql.size());
            String sql = executedSql.get(1);
            assertTrue(sql.toLowerCase(Locale.ROOT).contains("select count(*)"), "Unexpected SQL: " + sql);
            assertTrue(sql.contains(DATATABLE_NAME), "Missing table name in SQL: " + sql);
            assertTrue(sql.contains("columnWithNull"), "Missing column name in SQL: " + sql);
            assertTrue(sql.toLowerCase(Locale.ROOT).contains("is not null"), "Missing IS NOT NULL in SQL: " + sql);
            // Check exact SQL for debugging/verification
            assertEquals("select count(*)\nfrom " + quote + DATATABLE_NAME + quote + "\nwhere " + quote + "columnWithNull" + quote
                    + " is not null", sql, "Generated SQL for " + templates.getClass().getSimpleName());
        }
    }

    @SuppressWarnings("unchecked")
    private SQLQuery<Long> setupDropColumnMocks(Long nonNullCount) {
        JsonObject dropCol = new JsonObject();
        dropCol.addProperty(DataTableApiConstant.API_FIELD_NAME, "note");
        JsonArray dropColumns = new JsonArray();
        dropColumns.add(dropCol);
        JsonElement rootElement = new JsonObject();

        when(fromJsonHelper.parse(any())).thenReturn(rootElement);
        when(fromJsonHelper.extractJsonArrayNamed(DataTableApiConstant.API_PARAM_DROPCOLUMNS, rootElement)).thenReturn(dropColumns);
        when(sqlGenerator.escape(anyString())).thenAnswer(invocation -> "\"" + invocation.getArgument(0) + "\"");
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class))).thenReturn(1);
        when(genericDataService.fillResultsetColumnHeaders(DATATABLE_NAME)).thenReturn(List.of());
        when(searchUtil.mapHeadersToName(any())).thenReturn(Map.of());

        SQLQuery<Long> sqlQuery = mock(SQLQuery.class);
        when(queryFactory.getConfiguration()).thenReturn(new Configuration(PostgreSQLTemplates.DEFAULT));
        SQLQuery<Long> rowCountQuery = mock(SQLQuery.class);
        when(queryFactory.select(Wildcard.count)).thenReturn(rowCountQuery, sqlQuery);
        when(rowCountQuery.from(any(Expression.class))).thenReturn(rowCountQuery);
        when(rowCountQuery.fetchOne()).thenReturn(1L);
        when(sqlQuery.from(any(Expression.class))).thenReturn(sqlQuery);
        when(sqlQuery.where(any(Predicate.class))).thenReturn(sqlQuery);
        when(sqlQuery.fetchOne()).thenReturn(nonNullCount);
        return sqlQuery;
    }

    @SuppressWarnings("unchecked")
    private void mockEmptyDatatable() {
        when(sqlGenerator.escape(anyString())).thenAnswer(invocation -> "\"" + invocation.getArgument(0) + "\"");
        final SQLQuery<Long> rowCountQuery = mock(SQLQuery.class);
        when(queryFactory.select(Wildcard.count)).thenReturn(rowCountQuery);
        when(rowCountQuery.from(any(Expression.class))).thenReturn(rowCountQuery);
        when(rowCountQuery.fetchOne()).thenReturn(0L);
    }

    private void setupDeleteEntryMocks(boolean multiRow) {
        when(sqlGenerator.escape(anyString())).thenAnswer(invocation -> "\"" + invocation.getArgument(0) + "\"");
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), anyString())).thenReturn(0L);
        when(datatableUtil.queryForApplicationEntity(DATATABLE_NAME)).thenReturn(EntityTables.CLIENT);
        when(datatableUtil.getFKField(EntityTables.CLIENT)).thenReturn("client_id");
        when(datatableUtil.checkMainResourceExistsWithinScope(eq(EntityTables.CLIENT), any()))
                .thenReturn(mock(CommandProcessingResult.class));
        when(genericDataService.fillResultsetColumnHeaders(DATATABLE_NAME)).thenReturn(List.of());
        when(datatableUtil.isMultirowDatatable(any())).thenReturn(multiRow);
    }

    private void setupUpdateEntryMocks(boolean multiRow, Long primaryKey, Long idColumnValue) {
        ResultsetColumnHeaderData pk = ResultsetColumnHeaderData.detailed("client_id", "bigint", null, false, true, List.of(), null, false,
                false, DatabaseType.POSTGRESQL);
        ResultsetColumnHeaderData id = ResultsetColumnHeaderData.basic("id", "bigint", DatabaseType.POSTGRESQL);
        ResultsetColumnHeaderData note = ResultsetColumnHeaderData.basic("note", "varchar", DatabaseType.POSTGRESQL);
        List<ResultsetColumnHeaderData> headers = List.of(pk, id, note);
        GenericResultsetData read = new GenericResultsetData(headers,
                List.of(ResultsetRowData.create(new ArrayList<>(List.of(primaryKey, idColumnValue, "old")))));

        when(datatableUtil.queryForApplicationEntity(DATATABLE_NAME)).thenReturn(EntityTables.CLIENT);
        when(datatableUtil.checkMainResourceExistsWithinScope(eq(EntityTables.CLIENT), any()))
                .thenReturn(mock(CommandProcessingResult.class));
        when(datatableUtil.retrieveDataTableGenericResultSet(eq(EntityTables.CLIENT), eq(DATATABLE_NAME), any(), any(), any()))
                .thenReturn(read);
        when(datatableUtil.isMultirowDatatable(headers)).thenReturn(multiRow);
        Map<String, ResultsetColumnHeaderData> headersByName = new HashMap<>();
        headers.forEach(header -> headersByName.put(header.getColumnName(), header));
        when(searchUtil.mapHeadersToName(headers)).thenReturn(headersByName);
        when(searchUtil.getFiltered(eq(headers), any())).thenReturn(pk);
        when(searchUtil.validateToJdbcColumn(eq("note"), any(), eq(false))).thenReturn(note);
        when(searchUtil.parseColumnValue(eq(note), eq("new"), any(), any(), any(), eq(false), any())).thenReturn("new");
        when(fromJsonHelper.extractDataMap(any(), any())).thenReturn(new HashMap<>(Map.of("note", "new")));
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.POSTGRESQL);
        when(sqlGenerator.buildUpdate(eq(DATATABLE_NAME), any(), any())).thenReturn("UPDATE \"" + DATATABLE_NAME + "\" SET x = ?");
    }

    @Test
    void registerColumnCodeMappingsBindsValuesOnBothDialects() throws SQLException {
        for (SQLTemplates templates : List.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build())) {
            Connection connection = mock(Connection.class);
            PreparedStatement statement = mock(PreparedStatement.class);
            List<String> sql = new ArrayList<>();
            when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
                sql.add(invocation.getArgument(0));
                return statement;
            });
            SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
            DatatableSchemaServiceImpl service = new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver, sqlGenerator, context,
                    fromJsonHelper, genericDataService, fromApiJsonDeserializer, configurationDomainService, codeReadPlatformService,
                    dataTableValidator, namedParameterJdbcTemplate, datatableKeywordGenerator, searchUtil, datatableReadService,
                    datatableUtil, globalConfigurationRepository, tableColumnReader, factory);

            ReflectionTestUtils.invokeMethod(service, "registerColumnCodeMapping", Map.of("loan_code", 42L));

            assertEquals(1, sql.size());
            assertTrue(sql.get(0).contains("x_table_column_code_mappings"));
            verify(statement).setString(1, "loan_code");
            verify(statement).setInt(2, 42);
            verify(statement).executeUpdate();
        }
    }
}
