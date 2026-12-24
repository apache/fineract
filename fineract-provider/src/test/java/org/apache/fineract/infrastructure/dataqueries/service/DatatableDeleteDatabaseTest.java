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

import static org.apache.fineract.query.QCConfiguration.cConfiguration;
import static org.apache.fineract.query.QMCode.mCode;
import static org.apache.fineract.query.QMPermission.mPermission;
import static org.apache.fineract.query.QXRegisteredTable.xRegisteredTable;
import static org.apache.fineract.query.QXTableColumnCodeMappings.xTableColumnCodeMappings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.ddl.CreateTableClause;
import com.querydsl.sql.ddl.DropTableClause;
import java.sql.ResultSet;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformServiceImpl;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.MySQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.PostgreSQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceServiceFactory;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableNotFoundException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.TableColumnReader;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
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
        DatatableSchemaServiceDatabaseTest.TenantConfiguration.class })
@MockitoBean(types = { PlatformSecurityContext.class, SqlValidator.class, DatatableReadService.class, DataTableValidator.class,
        GlobalConfigurationRepositoryWrapper.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class DatatableDeleteDatabaseTest extends QuerydslDatabaseTest {

    private static final int CODE = 871236;
    private final DatatableSchemaService service;
    private final SQLQueryFactory queries;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactions;
    private final DatabaseTypeResolver dialect;
    private final String table = "dt" + UUID.randomUUID().toString().substring(0, 8);
    private final String child = table + "child";
    private final String alias = table + "_choice";
    private final String unrelated = "other_" + table;

    @MockitoBean
    private ConfigurationDomainService configuration;
    @MockitoBean
    private TableColumnReader columnReader;

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactions);
    }

    @BeforeEach
    void createTable() {
        transaction().executeWithoutResult(status -> new CreateTableClause(queries.getConnection(), queries.getConfiguration(), table)
                .column("id", Integer.class).notNull().primaryKey("pk_" + table, "id").execute());
        service.registerDatatable(table, "m_office", null);
    }

    @AfterEach
    void cleanUp() {
        if (registered()) {
            service.deregisterDatatable(table);
        }
        transaction().executeWithoutResult(status -> {
            queries.delete(xTableColumnCodeMappings).where(xTableColumnCodeMappings.columnAliasName.in(alias, unrelated)).execute();
            queries.delete(mCode).where(mCode.id.eq(CODE), mCode.codeName.eq(table)).execute();
            queries.delete(cConfiguration).where(cConfiguration.name.eq(table)).execute();
        });
        for (final String name : List.of(child, table)) {
            if (exists(name)) {
                dropPhysicalTable(name);
            }
        }
    }

    private void dropPhysicalTable(final String name) {
        transaction()
                .executeWithoutResult(status -> new DropTableClause(queries.getConnection(), queries.getConfiguration(), name).execute());
        assertFalse(exists(name));
    }

    private boolean exists(final String name) {
        return Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            try (ResultSet tables = connection.getMetaData().getTables(connection.getCatalog(), connection.getSchema(), name, null)) {
                return tables.next();
            }
        }));
    }

    private boolean registered() {
        return Boolean.TRUE.equals(transaction().execute(status -> queries.selectOne().from(xRegisteredTable)
                .where(xRegisteredTable.registeredTableName.eq(table)).fetchFirst() != null));
    }

    private void createMappings(final boolean constrained) {
        when(configuration.isConstraintApproachEnabledForDatatables()).thenReturn(constrained);
        transaction().executeWithoutResult(status -> {
            queries.insert(mCode).set(mCode.id, CODE).set(mCode.codeName, table).execute();
            for (final String name : List.of(alias, unrelated)) {
                queries.insert(xTableColumnCodeMappings).set(xTableColumnCodeMappings.columnAliasName, name)
                        .set(xTableColumnCodeMappings.codeId, CODE).execute();
            }
        });
    }

    private List<String> mappings() {
        return transaction().execute(status -> queries.select(xTableColumnCodeMappings.columnAliasName).from(xTableColumnCodeMappings)
                .where(xTableColumnCodeMappings.codeId.eq(CODE)).orderBy(xTableColumnCodeMappings.columnAliasName.asc()).fetch());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void dropsOnlyTheRegisteredTableAndConditionallyRemovesMappings(final boolean constrained) {
        createMappings(constrained);
        transaction().executeWithoutResult(status -> {
            queries.insert(cConfiguration).set(cConfiguration.name, table).set(cConfiguration.value, 0).set(cConfiguration.enabled, false)
                    .execute();
            assertEquals(7L, queries.select(mPermission.id.count()).from(mPermission).where(mPermission.entityName.eq(table)).fetchOne());
        });

        service.deleteDatatable(table);

        assertFalse(exists(table));
        assertFalse(registered());
        assertEquals(constrained ? List.of(unrelated) : List.of(alias, unrelated), mappings());
        transaction().executeWithoutResult(status -> {
            assertEquals(0L, queries.select(mPermission.id.count()).from(mPermission).where(mPermission.entityName.eq(table)).fetchOne());
            assertEquals(0L,
                    queries.select(cConfiguration.id.count()).from(cConfiguration).where(cConfiguration.name.eq(table)).fetchOne());
        });
        verify(columnReader).evict(table);
    }

    @Test
    void respectsTheEngineCommitBoundaryWhenTheCommandRollsBack() {
        transaction().executeWithoutResult(status -> {
            service.deleteDatatable(table);
            assertFalse(registered());
            status.setRollbackOnly();
        });

        assertEquals(dialect.isPostgreSQL(), exists(table));
        assertEquals(dialect.isPostgreSQL(), registered());
    }

    @Test
    void rejectsNonEmptyTablesBeforeDeregistration() {
        final RelationalPathBase<Void> rows = new RelationalPathBase<>(Void.class, table, null, table);
        transaction()
                .executeWithoutResult(status -> queries.insert(rows).set(Expressions.numberPath(Integer.class, rows, "id"), 1).execute());

        assertThrows(GeneralPlatformDomainRuleException.class, () -> service.deleteDatatable(table));

        assertTrue(registered());
        transaction().executeWithoutResult(
                status -> assertEquals(List.of(1), queries.select(Expressions.numberPath(Integer.class, rows, "id")).from(rows).fetch()));
        verify(columnReader, never()).evict(table);
    }

    @Test
    void propagatesRowCountFailureWhenRegisteredTableIsMissing() {
        dropPhysicalTable(table);

        assertThrows(DataAccessException.class, () -> service.deleteDatatable(table));

        assertTrue(registered());
        verify(columnReader, never()).evict(table);
    }

    @Test
    void rejectsInvalidNamesAndUnregisteredTables() {
        assertThrows(PlatformDataIntegrityException.class, () -> service.deleteDatatable(table + "!"));
        service.deregisterDatatable(table);
        assertThrows(DatatableNotFoundException.class, () -> service.deleteDatatable(table));
        assertTrue(exists(table));
        verify(columnReader, never()).evict(table);
    }

    @Test
    void preservesTheTableAndMappingsWhenAnotherTableReferencesIt() {
        createMappings(true);
        transaction().executeWithoutResult(status -> new CreateTableClause(queries.getConnection(), queries.getConfiguration(), child)
                .column("parent_id", Integer.class).foreignKey("fk_" + child, "parent_id").references(table, "id").execute());

        assertThrows(DataAccessException.class, () -> service.deleteDatatable(table));

        assertTrue(exists(table));
        assertEquals(dialect.isPostgreSQL(), registered());
        assertEquals(List.of(alias, unrelated), mappings());
        verify(columnReader, never()).evict(table);
    }
}
