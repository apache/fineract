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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.portfolio.interestratechart.data.InterestRateChartData;
import org.apache.fineract.portfolio.interestratechart.exception.InterestRateChartNotFoundException;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartReadServiceImpl.InterestRateChartExtractor;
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

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(InterestRateChartReadServiceDatabaseTest.TestConfig.class)
class InterestRateChartReadServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long CHART_ID = 990_821L;
    private static final long EMPTY_CHART_ID = 990_822L;
    private static final long SLAB_ONE_ID = 990_831L;
    private static final long SLAB_TWO_ID = 990_832L;

    private final JdbcTemplate jdbcTemplate;
    private final InterestRateChartReadService service;

    @Configuration
    static class TestConfig {

        @Bean
        InterestRateChartExtractor interestRateChartExtractor(DataSource dataSource) throws SQLException {
            String url;
            try (Connection connection = dataSource.getConnection()) {
                url = connection.getMetaData().getURL();
            }
            boolean isPostgres = url != null && url.startsWith("jdbc:postgresql:");
            DatabaseTypeResolver resolver = mock(DatabaseTypeResolver.class);
            when(resolver.databaseType()).thenReturn(isPostgres ? DatabaseType.POSTGRESQL : DatabaseType.MYSQL);
            when(resolver.isPostgreSQL()).thenReturn(isPostgres);
            when(resolver.isMySQL()).thenReturn(!isPostgres);
            return new InterestRateChartExtractor(new DatabaseSpecificSQLGenerator(resolver, mock(RoutingDataSource.class)));
        }

        @Bean
        InterestRateChartReadService interestRateChartReadService(JdbcTemplate jdbcTemplate, InterestRateChartExtractor chartExtractor) {
            return new InterestRateChartReadServiceImpl(jdbcTemplate, chartExtractor, mock(InterestRateChartDropdownReadService.class),
                    mock(InterestIncentiveDropdownReadService.class), mock(CodeValueReadPlatformService.class));
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update(
                "INSERT INTO m_interest_rate_chart (id, name, description, from_date, end_date, is_primary_grouping_by_amount) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                CHART_ID, "FD Chart", "Test chart", Date.valueOf(LocalDate.of(2026, 1, 1)), null, false);

        jdbcTemplate.update(
                "INSERT INTO m_interest_rate_slab (id, interest_rate_chart_id, description, period_type_enum, from_period, to_period, "
                        + "amount_range_from, amount_range_to, annual_interest_rate, currency_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                SLAB_ONE_ID, CHART_ID, "6-12 Months", 2, 6, 12, BigDecimal.valueOf(1000), BigDecimal.valueOf(10000),
                BigDecimal.valueOf(6.5), "USD");

        jdbcTemplate.update(
                "INSERT INTO m_interest_rate_slab (id, interest_rate_chart_id, description, period_type_enum, from_period, to_period, "
                        + "amount_range_from, amount_range_to, annual_interest_rate, currency_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                SLAB_TWO_ID, CHART_ID, "12-24 Months", 2, 12, 24, BigDecimal.valueOf(1000), BigDecimal.valueOf(10000),
                BigDecimal.valueOf(7.25), "USD");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM m_interest_rate_slab WHERE interest_rate_chart_id IN (?, ?)", CHART_ID, EMPTY_CHART_ID);
        jdbcTemplate.update("DELETE FROM m_interest_rate_chart WHERE id IN (?, ?)", CHART_ID, EMPTY_CHART_ID);
    }

    @Test
    void retrieveOneWithSlabsReturnsChartAndSlabs() {
        InterestRateChartData chart = service.retrieveOneWithSlabs(CHART_ID);

        assertThat(chart.getId()).isEqualTo(CHART_ID);
        assertThat(chart.getName()).isEqualTo("FD Chart");
        assertThat(chart.chartSlabs()).hasSize(2);
    }

    @Test
    void retrieveOneWithSlabsReturnsEmptySlabsWhenChartHasNoSlabs() {
        jdbcTemplate.update(
                "INSERT INTO m_interest_rate_chart (id, name, description, from_date, end_date, is_primary_grouping_by_amount) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                EMPTY_CHART_ID, "Empty Chart", "Chart without slabs", Date.valueOf(LocalDate.of(2026, 1, 1)), null, false);

        InterestRateChartData chart = service.retrieveOneWithSlabs(EMPTY_CHART_ID);

        assertThat(chart.getId()).isEqualTo(EMPTY_CHART_ID);
        assertThat(chart.getName()).isEqualTo("Empty Chart");
        assertThat(chart.chartSlabs()).isEmpty();
    }

    @Test
    void retrieveOneWithSlabsThrowsNotFoundWhenMissing() {
        assertThatThrownBy(() -> service.retrieveOneWithSlabs(999_999_999L)).isInstanceOf(InterestRateChartNotFoundException.class);
    }
}
