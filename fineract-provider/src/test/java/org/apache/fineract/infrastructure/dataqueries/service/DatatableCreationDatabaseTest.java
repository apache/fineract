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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import com.zaxxer.hikari.HikariConfig;
import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.data.CodeData;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.persistence.ExtendedDataSourceTransactionManager;
import org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.TableColumnReader;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Runs {@link DatatableSchemaService#createDatatable(JsonCommand)} against a real database: a datatable the database
 * rejects must be reported and must not leave a table behind.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(DatatableCreationDatabaseTest.TestConfig.class)
class DatatableCreationDatabaseTest extends QuerydslDatabaseTest {

    private static final String DATATABLE = "dt_creation_test";
    private static final String LONG_DATATABLE = "dt_creation_test_" + "x".repeat(28);
    private static final String CITY = "{\"name\":\"city\",\"type\":\"String\",\"length\":20,\"mandatory\":false}";

    private final DatatableSchemaService datatableSchemaService;
    private final DatabaseTypeResolver databaseTypeResolver;
    private final JdbcTemplate jdbcTemplate;
    private final ConfigurationDomainService configurationDomainService;
    private final CodeReadPlatformService codeReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it
    @Configuration
    static class TestConfig {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(@Value("${spring.datasource.driver-class-name}") final String driverClassName) {
            final HikariConfig hikariConfig = new HikariConfig();
            hikariConfig.setDriverClassName(driverClassName);
            return new DatabaseTypeResolver(hikariConfig);
        }

        // the Fineract transaction manager, as it runs the work registered for after the transaction
        @Bean
        PlatformTransactionManager transactionManager(final DataSource dataSource) {
            final ExtendedDataSourceTransactionManager transactionManager = new ExtendedDataSourceTransactionManager(false);
            transactionManager.setDataSource(dataSource);
            return transactionManager;
        }

        @Bean
        ConfigurationDomainService configurationDomainService() {
            return mock(ConfigurationDomainService.class);
        }

        @Bean
        CodeReadPlatformService codeReadPlatformService() {
            return mock(CodeReadPlatformService.class);
        }

        @Bean
        DatatableSchemaService datatableSchemaService(final JdbcTemplate jdbcTemplate,
                final NamedParameterJdbcTemplate namedParameterJdbcTemplate, final DatabaseTypeResolver databaseTypeResolver,
                final SQLQueryFactory queryFactory, final ConfigurationDomainService configurationDomainService,
                final CodeReadPlatformService codeReadPlatformService) {
            final DatabaseSpecificSQLGenerator sqlGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
                    mock(RoutingDataSource.class));
            final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
            final GenericDataService genericDataService = mock(GenericDataService.class);
            final SearchUtil searchUtil = mock(SearchUtil.class);
            final FromJsonHelper fromJsonHelper = new FromJsonHelper();
            final DatatableUtil datatableUtil = new DatatableUtil(searchUtil, jdbcTemplate, mock(SqlValidator.class), context,
                    genericDataService, sqlGenerator, queryFactory);
            return new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver, sqlGenerator, context, fromJsonHelper,
                    genericDataService, new DatatableCommandFromApiJsonDeserializer(fromJsonHelper, databaseTypeResolver),
                    configurationDomainService, codeReadPlatformService, mock(DataTableValidator.class), namedParameterJdbcTemplate,
                    new DatatableKeywordGenerator(), searchUtil, mock(DatatableReadService.class), datatableUtil,
                    mock(GlobalConfigurationRepositoryWrapper.class), mock(TableColumnReader.class), queryFactory);
        }
    }

    @AfterEach
    void tearDown() {
        reset(configurationDomainService, codeReadPlatformService);
        jdbcTemplate.update("delete from x_table_column_code_mappings where column_alias_name like 'dt_creation_test%'");
        for (final String datatable : List.of(DATATABLE, LONG_DATATABLE)) {
            jdbcTemplate.execute("drop table if exists " + datatable);
            jdbcTemplate.update("delete from m_permission where entity_name = ?", datatable);
            jdbcTemplate.update("delete from x_registered_table where registered_table_name = ?", datatable);
        }
    }

    @Test
    void createsAndRegistersTheDatatable() {
        create(DATATABLE, "m_office", CITY);

        assertTrue(tableExists(DATATABLE));
        assertTrue(isRegistered(DATATABLE));
    }

    @Test
    void reportsADuplicateColumnAsAValidationError() {
        final PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class,
                () -> create(DATATABLE, "m_office", CITY + "," + CITY));

        assertThat(e.getErrors()).extracting(ApiParameterError::getUserMessageGlobalisationCode)
                .containsExactly("validation.msg.datatable.name.duplicate.column.name");
        assertNothingIsLeft(DATATABLE);
    }

    // the table is created and its index is not: PostgreSQL cannot index a JSON column, and the index name is too long
    // for MySQL and MariaDB
    @Test
    void reportsAFailedIndexAndAllowsARetryWithTheSameName() {
        assertThrows(DataAccessException.class, () -> create(DATATABLE, "m_office",
                "{\"name\":\"" + "j".repeat(45) + "\",\"type\":\"Json\",\"mandatory\":false,\"indexed\":true}"));
        assertNothingIsLeft(DATATABLE);

        create(DATATABLE, "m_office", CITY);
        assertTrue(isRegistered(DATATABLE));
    }

    // the name is allowed, but the foreign key name built from it exceeds the 64 characters of MySQL and MariaDB;
    // PostgreSQL shortens it
    @Test
    void reportsATooLongForeignKeyName() {
        if (databaseTypeResolver.isMySQL()) {
            assertThrows(DataAccessException.class, () -> create(LONG_DATATABLE, "m_savings_account_transaction", CITY));
            assertNothingIsLeft(LONG_DATATABLE);
        } else {
            create(LONG_DATATABLE, "m_savings_account_transaction", CITY);
            assertTrue(isRegistered(LONG_DATATABLE));
        }
    }

    // the table and its registration succeed, but the alias "<datatable>_<column>" of the code mapping does not fit
    // into
    // its column
    @Test
    void reportsAFailedCodeMappingAndAllowsARetryWithTheSameName() {
        final Long codeId = jdbcTemplate.queryForObject("select min(id) from m_code", Long.class);
        when(configurationDomainService.isConstraintApproachEnabledForDatatables()).thenReturn(true);
        when(codeReadPlatformService.retrieveCode("Gender")).thenReturn(CodeData.instance(codeId, "Gender", true));

        assertThrows(DataAccessException.class, () -> create(LONG_DATATABLE, "m_office", dropdown("status")));
        assertNothingIsLeft(LONG_DATATABLE);

        create(LONG_DATATABLE, "m_office", dropdown("st"));
        assertTrue(isRegistered(LONG_DATATABLE));
        assertThat(codeMappings(LONG_DATATABLE)).containsExactly(LONG_DATATABLE + "_st");
    }

    private String dropdown(final String name) {
        return "{\"name\":\"" + name + "\",\"type\":\"Dropdown\",\"code\":\"Gender\",\"mandatory\":false}";
    }

    private void create(final String datatable, final String entity, final String columns) {
        datatableSchemaService.createDatatable(JsonCommand.from("{\"datatableName\":\"" + datatable + "\",\"apptableName\":\"" + entity
                + "\",\"multiRow\":false,\"columns\":[" + columns + "]}"));
    }

    private void assertNothingIsLeft(final String datatable) {
        assertFalse(tableExists(datatable));
        assertFalse(isRegistered(datatable));
        assertThat(jdbcTemplate.queryForList("select code from m_permission where entity_name = ?", String.class, datatable)).isEmpty();
        assertThat(codeMappings(datatable)).isEmpty();
    }

    private List<String> codeMappings(final String datatable) {
        return jdbcTemplate.queryForList("select column_alias_name from x_table_column_code_mappings where column_alias_name like ?",
                String.class, datatable + "%");
    }

    private boolean tableExists(final String datatable) {
        return !jdbcTemplate.queryForList("select 1 from information_schema.tables where table_name = ?", datatable).isEmpty();
    }

    private boolean isRegistered(final String datatable) {
        return !jdbcTemplate.queryForList("select 1 from x_registered_table where registered_table_name = ?", datatable).isEmpty();
    }
}
