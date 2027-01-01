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
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecksRepository;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Runs {@link EntityDatatableChecksReadService#retrieveTemplate} through the Spring proxy against a real database, so
 * the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not
 * transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(EntityDatatableChecksReadPlatformServiceDatabaseTest.TestConfig.class)
class EntityDatatableChecksReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final String CLIENT_TABLE = "dt_checks_test_client";
    private static final String OTHER_CLIENT_TABLE = "dt_checks_test_client_2";
    private static final String LOAN_PRODUCT_TABLE = "dt_checks_test_loan_product";
    private static final String WC_LOAN_TABLE = "dt_checks_test_wc_loan";
    // an office has no statuses to check, so its data tables are not offered
    private static final String OFFICE_TABLE = "dt_checks_test_office";

    private final JdbcTemplate jdbcTemplate;
    private final EntityDatatableChecksReadService service;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        EntityDatatableChecksReadService entityDatatableChecksReadService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new EntityDatatableChecksReadPlatformServiceImpl(jdbcTemplate, mock(DatabaseSpecificSQLGenerator.class),
                    mock(EntityDatatableChecksRepository.class), mock(DatatableReadService.class),
                    mock(LoanProductReadPlatformService.class), mock(SavingsProductReadPlatformService.class), mock(PaginationHelper.class),
                    queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        register(CLIENT_TABLE, "m_client");
        register(OTHER_CLIENT_TABLE, "m_client");
        register(LOAN_PRODUCT_TABLE, "m_product_loan");
        register(WC_LOAN_TABLE, "m_wc_loan");
        register(OFFICE_TABLE, "m_office");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from x_registered_table where registered_table_name in (?, ?, ?, ?, ?)", CLIENT_TABLE,
                OTHER_CLIENT_TABLE, LOAN_PRODUCT_TABLE, WC_LOAN_TABLE, OFFICE_TABLE);
    }

    @Test
    void templateListsTheDatatablesOfEntitiesThatSupportChecks() {
        final List<?> datatables = (List<?>) ReflectionTestUtils.getField(service.retrieveTemplate(), "datatables");

        assertThat(datatables).extracting("entity", "dataTableName").containsExactlyInAnyOrder(tuple("m_client", CLIENT_TABLE),
                tuple("m_client", OTHER_CLIENT_TABLE), tuple("m_product_loan", LOAN_PRODUCT_TABLE), tuple("m_wc_loan", WC_LOAN_TABLE));
    }

    private void register(final String datatable, final String entity) {
        jdbcTemplate.update("insert into x_registered_table (registered_table_name, application_table_name, category) values (?, ?, 100)",
                datatable, entity);
    }
}
