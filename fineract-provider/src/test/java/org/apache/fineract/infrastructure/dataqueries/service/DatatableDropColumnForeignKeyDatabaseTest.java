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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.google.gson.JsonObject;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQueryFactory;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.TableColumnReader;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.util.ReflectionTestUtils;

@Import(DatatableDropColumnForeignKeyDatabaseTest.TestConfig.class)
@TestConstructor(autowireMode = AutowireMode.ALL)
class DatatableDropColumnForeignKeyDatabaseTest extends QuerydslDatabaseTest {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseTypeResolver databaseTypeResolver;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final DatatableSchemaServiceImpl datatableSchemaService;

    DatatableDropColumnForeignKeyDatabaseTest(final JdbcTemplate jdbcTemplate, final DatabaseTypeResolver databaseTypeResolver,
            final DatabaseSpecificSQLGenerator sqlGenerator, final SQLQueryFactory queryFactory) {
        this.jdbcTemplate = jdbcTemplate;
        this.databaseTypeResolver = databaseTypeResolver;
        this.sqlGenerator = sqlGenerator;
        this.datatableSchemaService = new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver, sqlGenerator,
                mock(PlatformSecurityContext.class), mock(FromJsonHelper.class), mock(GenericDataService.class),
                mock(DatatableCommandFromApiJsonDeserializer.class), mock(ConfigurationDomainService.class),
                mock(CodeReadPlatformService.class), mock(DataTableValidator.class), mock(NamedParameterJdbcTemplate.class),
                mock(DatatableKeywordGenerator.class), mock(SearchUtil.class), mock(DatatableReadService.class), mock(DatatableUtil.class),
                mock(GlobalConfigurationRepositoryWrapper.class), mock(TableColumnReader.class), queryFactory);
    }

    @Test
    void matchesNativeForeignKeyLookupForPresentAbsentAndNonForeignKeyConstraints() {
        final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toLowerCase(Locale.ROOT);
        final String parentTable = "dt_fk_parent_" + suffix;
        final String childTable = "dt_fk_child_" + suffix;
        final String fkCol = "status_cd";
        final String uniqueCol = "code_val";
        final String plainCol = "note";
        final String fkName = "fk_" + childTable + "_" + fkCol;
        final String uniqueConstraintName = "fk_" + childTable + "_" + uniqueCol;

        jdbcTemplate.execute("CREATE TABLE " + sqlGenerator.escape(parentTable) + " (id BIGINT PRIMARY KEY)");
        jdbcTemplate.execute("CREATE TABLE " + sqlGenerator.escape(childTable) + " (id BIGINT PRIMARY KEY, " + sqlGenerator.escape(fkCol)
                + " BIGINT, " + sqlGenerator.escape(uniqueCol) + " VARCHAR(32), " + sqlGenerator.escape(plainCol)
                + " VARCHAR(32), CONSTRAINT " + sqlGenerator.escape(fkName) + " FOREIGN KEY (" + sqlGenerator.escape(fkCol)
                + ") REFERENCES " + sqlGenerator.escape(parentTable) + " (id), CONSTRAINT " + sqlGenerator.escape(uniqueConstraintName)
                + " UNIQUE (" + sqlGenerator.escape(uniqueCol) + "))");
        try {
            assertMatchesNative(childTable, fkCol, 1L);
            assertMatchesNative(childTable, uniqueCol, 0L);
            assertMatchesNative(childTable, plainCol, 0L);
            assertMatchesNative("missing_datatable_" + suffix, fkCol, 0L);
            assertMatchesNative(childTable, "status_c%", 0L);
            assertMatchesNative(null, null, 0L);

            final JsonObject fkColumnJson = new JsonObject();
            fkColumnJson.addProperty("name", fkCol);
            final StringBuilder fkSqlBuilder = new StringBuilder();
            final StringBuilder fkConstraintBuilder = new StringBuilder();
            final List<String> fkCodeMappings = new ArrayList<>();
            ReflectionTestUtils.invokeMethod(datatableSchemaService, "parseDatatableColumnForDrop", fkColumnJson, fkSqlBuilder, childTable,
                    fkConstraintBuilder, fkCodeMappings);
            assertEquals(List.of(childTable + "_" + fkCol), fkCodeMappings);
            assertEquals(", DROP FOREIGN KEY " + sqlGenerator.escape(fkName) + " ", fkConstraintBuilder.toString());

            final JsonObject plainColumnJson = new JsonObject();
            plainColumnJson.addProperty("name", plainCol);
            final StringBuilder plainSqlBuilder = new StringBuilder();
            final StringBuilder plainConstraintBuilder = new StringBuilder();
            final List<String> plainCodeMappings = new ArrayList<>();
            ReflectionTestUtils.invokeMethod(datatableSchemaService, "parseDatatableColumnForDrop", plainColumnJson, plainSqlBuilder,
                    childTable, plainConstraintBuilder, plainCodeMappings);
            assertEquals(List.of(), plainCodeMappings);
            assertEquals("", plainConstraintBuilder.toString());
        } finally {
            jdbcTemplate.execute("DROP TABLE IF EXISTS " + sqlGenerator.escape(childTable));
            jdbcTemplate.execute("DROP TABLE IF EXISTS " + sqlGenerator.escape(parentTable));
        }
    }

    private void assertMatchesNative(final String tableName, final String columnName, final long expectedCount) {
        final String fkName = tableName != null && columnName != null ? "fk_" + tableName + "_" + columnName : columnName;
        final String schemaSql = databaseTypeResolver.isMySQL() ? "i.TABLE_SCHEMA = SCHEMA()"
                : "i.table_catalog = current_catalog AND i.table_schema = current_schema";
        final String nativeSql = "SELECT count(*) FROM information_schema.TABLE_CONSTRAINTS i WHERE i.CONSTRAINT_TYPE = 'FOREIGN KEY' AND "
                + schemaSql + " AND i.TABLE_NAME = ? AND i.CONSTRAINT_NAME = ?";
        final Long nativeCount = jdbcTemplate.queryForObject(nativeSql, Long.class, tableName, fkName);

        final SQLBindings bindings = datatableSchemaService.foreignKeyConstraintCountQuery(tableName, fkName);
        final Long queryDslCount = jdbcTemplate.queryForObject(bindings.getSQL(), Long.class, bindings.getNullFriendlyBindings().toArray());

        assertEquals(expectedCount, nativeCount);
        assertEquals(nativeCount, queryDslCount);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(final HikariDataSource dataSource) {
            return new DatabaseTypeResolver(dataSource);
        }

        @Bean
        DatabaseSpecificSQLGenerator databaseSpecificSQLGenerator(final DatabaseTypeResolver databaseTypeResolver) {
            return new DatabaseSpecificSQLGenerator(databaseTypeResolver, mock(RoutingDataSource.class));
        }
    }
}
