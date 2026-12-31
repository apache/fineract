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
package org.apache.fineract.portfolio.fund.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.fund.data.FundData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link FundReadPlatformService#retrieveAllFunds()} through the Spring proxy against a real database and verifies
 * that QueryDSL produces the exact same ordered results as the previous native SQL query.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(FundReadPlatformServiceDatabaseTest.TestConfig.class)
class FundReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final String NATIVE_SQL = "select f.id as id, f.name as name, f.external_id as externalId from m_fund f order by f.name";

    private static final long FUND_B_ID = 30_001L;
    private static final long FUND_A_ID = 30_002L;
    private static final long FUND_C_ID = 30_003L;

    private final JdbcTemplate jdbcTemplate;
    private final FundReadPlatformService fundReadPlatformService;

    @Configuration
    static class TestConfig {

        @Bean
        PlatformSecurityContext platformSecurityContext() {
            return mock(PlatformSecurityContext.class);
        }

        @Bean
        FundReadPlatformService fundReadPlatformService(final JdbcTemplate jdbcTemplate, final PlatformSecurityContext context,
                final SQLQueryFactory queryFactory) {
            return new FundReadPlatformServiceImpl(jdbcTemplate, context, queryFactory);
        }
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from m_fund where id in (?, ?, ?)", FUND_B_ID, FUND_A_ID, FUND_C_ID);
    }

    @Test
    void retrieveAllFundsMatchesNativeQueryOrderAndFields() {
        jdbcTemplate.update("insert into m_fund (id, name, external_id) values (?, ?, ?)", FUND_B_ID, "Fund Beta", "EXT-BETA");
        jdbcTemplate.update("insert into m_fund (id, name, external_id) values (?, ?, ?)", FUND_A_ID, "Fund Alpha", null);
        jdbcTemplate.update("insert into m_fund (id, name, external_id) values (?, ?, ?)", FUND_C_ID, "Fund Gamma", "EXT-GAMMA");

        final List<FundData> expected = jdbcTemplate.query(NATIVE_SQL,
                (rs, rowNum) -> FundData.instance(rs.getLong("id"), rs.getString("name"), rs.getString("externalId")));

        final List<FundData> actual = fundReadPlatformService.retrieveAllFunds();

        assertThat(actual).usingRecursiveFieldByFieldElementComparator().containsExactlyElementsOf(expected);
        assertThat(actual).extracting(FundData::getName).containsSubsequence("Fund Alpha", "Fund Beta", "Fund Gamma");
    }
}
