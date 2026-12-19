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
package org.apache.fineract.portfolio.interestratechart.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.portfolio.interestratechart.data.InterestRateChartSlabData;
import org.apache.fineract.portfolio.interestratechart.exception.InterestRateChartSlabNotFoundException;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartSlabsReadServiceImpl.InterestRateChartSlabExtractor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs the interest rate chart slab queries against a real database. Reading one slab used to filter on {@code irc.id},
 * an alias the slab query does not have, so {@code GET /interestratecharts/{chartId}/chartslabs/{id}} failed with HTTP
 * 500 on every database.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(InterestRateChartSlabsReadServiceDatabaseTest.TestConfig.class)
class InterestRateChartSlabsReadServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long CHART_ID = 990_801L;
    private static final long OTHER_CHART_ID = 990_802L;
    private static final long SLAB_ID = 990_811L;
    private static final long SECOND_SLAB_ID = 990_812L;
    private static final long OTHER_CHART_SLAB_ID = 990_813L;

    private final JdbcTemplate jdbcTemplate;
    private final InterestRateChartSlabsReadService interestRateChartSlabsReadService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        InterestRateChartSlabsReadService interestRateChartSlabsReadService(final JdbcTemplate jdbcTemplate) {
            final boolean isPostgreSQL = Boolean.TRUE.equals(jdbcTemplate.execute(
                    (ConnectionCallback<Boolean>) connection -> "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())));
            final DatabaseTypeResolver databaseTypeResolver = mock(DatabaseTypeResolver.class);
            when(databaseTypeResolver.isPostgreSQL()).thenReturn(isPostgreSQL);
            when(databaseTypeResolver.isMySQL()).thenReturn(!isPostgreSQL);
            final DatabaseSpecificSQLGenerator sqlGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
                    mock(RoutingDataSource.class));
            return new InterestRateChartSlabsReadServiceImpl(jdbcTemplate, new InterestRateChartSlabExtractor(sqlGenerator),
                    mock(InterestRateChartDropdownReadService.class), mock(InterestIncentiveDropdownReadService.class),
                    mock(CodeValueReadPlatformService.class));
        }
    }

    @BeforeEach
    void setUp() {
        insertChart(CHART_ID);
        insertChart(OTHER_CHART_ID);
        insertSlab(SLAB_ID, CHART_ID, "5.5");
        insertSlab(SECOND_SLAB_ID, CHART_ID, "6.25");
        insertSlab(OTHER_CHART_SLAB_ID, OTHER_CHART_ID, "7");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_interest_rate_slab where interest_rate_chart_id in (?, ?)", CHART_ID, OTHER_CHART_ID);
        jdbcTemplate.update("delete from m_interest_rate_chart where id in (?, ?)", CHART_ID, OTHER_CHART_ID);
    }

    @Test
    void retrieveOne_returnsTheRequestedSlabOfTheChart() {
        final InterestRateChartSlabData slab = interestRateChartSlabsReadService.retrieveOne(CHART_ID, SECOND_SLAB_ID);

        assertEquals(SECOND_SLAB_ID, slab.getId());
        assertEquals(0, new BigDecimal("6.25").compareTo(slab.getAnnualInterestRate()));
        assertEquals("USD", slab.getCurrency().getCode());
    }

    @Test
    void retrieveOne_throwsNotFoundForASlabOfAnotherChart() {
        assertThrows(InterestRateChartSlabNotFoundException.class,
                () -> interestRateChartSlabsReadService.retrieveOne(CHART_ID, OTHER_CHART_SLAB_ID));
    }

    @Test
    void retrieveOne_throwsNotFoundForAMissingSlab() {
        assertThrows(InterestRateChartSlabNotFoundException.class, () -> interestRateChartSlabsReadService.retrieveOne(CHART_ID, 990_899L));
    }

    @Test
    void retrieveAll_returnsTheSlabsOfTheChartOnly() {
        final List<InterestRateChartSlabData> slabs = interestRateChartSlabsReadService.retrieveAll(CHART_ID);

        assertEquals(List.of(SLAB_ID, SECOND_SLAB_ID), slabs.stream().map(InterestRateChartSlabData::getId).toList());
    }

    private void insertChart(final long id) {
        jdbcTemplate.update("insert into m_interest_rate_chart (id, name, from_date, is_primary_grouping_by_amount) values (?, ?, ?, ?)",
                id, "Test chart " + id, Date.valueOf("2026-01-01"), false);
    }

    private void insertSlab(final long id, final long chartId, final String annualInterestRate) {
        jdbcTemplate.update(
                "insert into m_interest_rate_slab (id, interest_rate_chart_id, period_type_enum, from_period, to_period, annual_interest_rate, currency_code) values (?, ?, ?, ?, ?, ?, ?)",
                id, chartId, 2, 1, 12, new BigDecimal(annualInterestRate), "USD");
    }
}
