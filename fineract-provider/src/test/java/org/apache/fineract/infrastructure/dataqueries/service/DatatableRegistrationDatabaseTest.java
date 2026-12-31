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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import com.zaxxer.hikari.HikariConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs {@link DatatableSchemaService#registerDatatable(String, String, String)} through the Spring proxy against a real
 * database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not
 * transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(DatatableRegistrationDatabaseTest.TestConfig.class)
class DatatableRegistrationDatabaseTest extends QuerydslDatabaseTest {

    private static final String DATATABLE = "dt_registration_test";
    private static final String REFERENCE_DATATABLE = "dt_registration_reference";
    // the insert before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_REGISTER_SQL = "insert into x_registered_table "
            + "(registered_table_name, application_table_name, entity_subtype, category) "
            + "values (:dataTableName, :applicationTableName, :entitySubType, :category)";

    private final DatatableSchemaService datatableSchemaService;
    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final PlatformTransactionManager transactionManager;

    // named TestConfig so the component scan of the shared TestConfiguration skips it
    @Configuration
    static class TestConfig {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(@Value("${spring.datasource.driver-class-name}") final String driverClassName) {
            final HikariConfig hikariConfig = new HikariConfig();
            hikariConfig.setDriverClassName(driverClassName);
            return new DatabaseTypeResolver(hikariConfig);
        }

        @Bean
        DatatableSchemaService datatableSchemaService(final JdbcTemplate jdbcTemplate,
                final NamedParameterJdbcTemplate namedParameterJdbcTemplate, final DatabaseTypeResolver databaseTypeResolver,
                final SQLQueryFactory queryFactory) {
            final DatabaseSpecificSQLGenerator sqlGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
                    mock(RoutingDataSource.class));
            final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
            final GenericDataService genericDataService = mock(GenericDataService.class);
            final SearchUtil searchUtil = mock(SearchUtil.class);
            final DatatableUtil datatableUtil = new DatatableUtil(searchUtil, jdbcTemplate, mock(SqlValidator.class), context,
                    genericDataService, sqlGenerator, queryFactory);
            return new DatatableSchemaServiceImpl(jdbcTemplate, databaseTypeResolver, sqlGenerator, context, mock(FromJsonHelper.class),
                    genericDataService, mock(DatatableCommandFromApiJsonDeserializer.class), mock(ConfigurationDomainService.class),
                    mock(CodeReadPlatformService.class), mock(DataTableValidator.class), namedParameterJdbcTemplate,
                    mock(DatatableKeywordGenerator.class), searchUtil, mock(DatatableReadService.class), datatableUtil,
                    mock(GlobalConfigurationRepositoryWrapper.class), mock(TableColumnReader.class), queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("create table " + DATATABLE + " (id bigint)");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("drop table " + DATATABLE);
        jdbcTemplate.update("delete from m_permission where entity_name = ?", DATATABLE);
        jdbcTemplate.update("delete from x_registered_table where registered_table_name in (?, ?)", DATATABLE, REFERENCE_DATATABLE);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "PERSON" })
    void registersTheSameRowAsTheNativeInsert(final String entitySubType) {
        insertNatively(REFERENCE_DATATABLE, entitySubType);

        datatableSchemaService.registerDatatable(DATATABLE, "m_client", entitySubType);

        final Map<String, Object> registered = registration(DATATABLE);
        assertThat(registered).isEqualTo(registration(REFERENCE_DATATABLE)).containsEntry("application_table_name", "m_client")
                .containsEntry("entity_subtype", entitySubType).containsEntry("category", 100);
        assertEquals(7, permissionCount());
    }

    @Test
    void registersThePermissionsOfTheDatatable() {
        datatableSchemaService.registerDatatable(DATATABLE, "m_client", null);

        final List<String> permissions = jdbcTemplate.query(
                "select p.grouping, p.code, p.action_name, p.can_maker_checker from m_permission p where p.entity_name = ? order by p.id",
                (resultSet, rowNumber) -> String.join(" ", resultSet.getString(1), resultSet.getString(2), resultSet.getString(3),
                        String.valueOf(resultSet.getBoolean(4))),
                DATATABLE);
        assertThat(permissions).containsExactly("datatable CREATE_dt_registration_test CREATE true",
                "datatable CREATE_dt_registration_test_CHECKER CREATE false", "datatable READ_dt_registration_test READ false",
                "datatable UPDATE_dt_registration_test UPDATE true", "datatable UPDATE_dt_registration_test_CHECKER UPDATE false",
                "datatable DELETE_dt_registration_test DELETE true", "datatable DELETE_dt_registration_test_CHECKER DELETE false");
    }

    @Test
    void reportsADuplicateRegistrationAsBeforeAndRollsBack() {
        datatableSchemaService.registerDatatable(DATATABLE, "m_client", null);

        assertSameFailure(() -> insertNatively(DATATABLE, null), () -> datatableSchemaService.registerDatatable(DATATABLE, "m_loan", null));

        assertThat(registration(DATATABLE)).containsEntry("application_table_name", "m_client");
        assertEquals(7, permissionCount());
    }

    @Test
    void reportsATooLongSubtypeAsBeforeAndRollsBack() {
        final String tooLong = "x".repeat(51);

        assertSameFailure(() -> insertNatively(DATATABLE, tooLong),
                () -> datatableSchemaService.registerDatatable(DATATABLE, "m_client", tooLong));

        assertThat(jdbcTemplate.queryForList("select 1 from x_registered_table where registered_table_name = ?", DATATABLE)).isEmpty();
        assertEquals(0, permissionCount());
    }

    @Test
    void takesPartInTheCallersTransaction() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            datatableSchemaService.registerDatatable(DATATABLE, "m_client", null);
            assertThat(registration(DATATABLE)).containsEntry("application_table_name", "m_client");
            status.setRollbackOnly();
        });

        assertThat(jdbcTemplate.queryForList("select 1 from x_registered_table where registered_table_name = ?", DATATABLE)).isEmpty();
        assertEquals(0, permissionCount());
    }

    // the error code is derived from the message of the most specific cause, so that has to stay the driver's exception
    private void assertSameFailure(final Runnable nativeInsert, final Runnable registration) {
        final DataIntegrityViolationException expected = assertThrows(DataIntegrityViolationException.class, nativeInsert::run);
        final PlatformDataIntegrityException actual = assertThrows(PlatformDataIntegrityException.class, registration::run);

        final String expectedCode = expected.getMostSpecificCause().getMessage().contains("Duplicate entry")
                ? "error.msg.datatable.entry.duplicate"
                : "error.msg.datatable.unknown.data.integrity.issue";
        assertEquals(expectedCode, actual.getGlobalisationMessageCode());
    }

    private void insertNatively(final String datatable, final String entitySubType) {
        final Map<String, Object> params = new HashMap<>();
        params.put("dataTableName", datatable);
        params.put("applicationTableName", "m_client");
        params.put("entitySubType", entitySubType);
        params.put("category", 100);
        namedParameterJdbcTemplate.update(NATIVE_REGISTER_SQL, params);
    }

    private Map<String, Object> registration(final String datatable) {
        return jdbcTemplate.queryForMap(
                "select application_table_name, entity_subtype, category from x_registered_table where registered_table_name = ?",
                datatable);
    }

    private int permissionCount() {
        return jdbcTemplate.queryForObject("select count(*) from m_permission where entity_name = ?", Integer.class, DATATABLE);
    }
}
