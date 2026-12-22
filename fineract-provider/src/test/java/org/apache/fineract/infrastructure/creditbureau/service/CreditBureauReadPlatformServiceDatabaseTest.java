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
package org.apache.fineract.infrastructure.creditbureau.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link CreditBureauReadPlatformService#retrieveCreditBureau} through the Spring proxy against a real database,
 * so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not
 * transactional, and checks that it returns what the native query it replaced returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(CreditBureauReadPlatformServiceDatabaseTest.TestConfig.class)
class CreditBureauReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long FIRST_BUREAU_ID = 990_801L;
    private static final long SECOND_BUREAU_ID = 990_802L;
    // the list query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = "select cb.id as creditBureauID,cb.name as creditBureauName,cb.product as creditBureauProduct,"
            + "cb.country as country,concat(cb.product,' - ',cb.name,' - ',cb.country) as cbSummary,cb.implementation_key as implementationKey "
            + "from m_creditbureau cb order by id";
    private static final RowMapper<CreditBureauData> NATIVE_MAPPER = (rs, rowNum) -> CreditBureauData.instance(rs.getLong("creditBureauID"),
            rs.getString("creditBureauName"), rs.getString("country"), rs.getString("creditBureauProduct"), rs.getString("cbSummary"),
            rs.getLong("implementationKey"));

    private final JdbcTemplate jdbcTemplate;
    private final CreditBureauReadPlatformService creditBureauReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        CreditBureauReadPlatformService creditBureauReadPlatformService(final SQLQueryFactory queryFactory) {
            return new CreditBureauReadPlatformServiceImpl(mock(PlatformSecurityContext.class), queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        // inserted out of id order, so the order of the result comes from the query
        insertCreditBureau(SECOND_BUREAU_ID, "Second test bureau", "Consumer report", "Kenya", "7");
        insertCreditBureau(FIRST_BUREAU_ID, "First test bureau", "Business report", "India", "42");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_creditbureau where id between ? and ?", FIRST_BUREAU_ID, SECOND_BUREAU_ID);
    }

    @Test
    void returnsWhatTheNativeQueryReturns() {
        assertEquals(jdbcTemplate.query(NATIVE_SQL, NATIVE_MAPPER), List.copyOf(creditBureauReadPlatformService.retrieveCreditBureau()));
    }

    @Test
    void ordersTheCreditBureausById() {
        final List<Long> ids = creditBureauReadPlatformService.retrieveCreditBureau().stream().map(CreditBureauData::getCreditBureauId)
                .toList();

        assertEquals(ids.stream().sorted().toList(), ids);
        assertEquals(List.of(FIRST_BUREAU_ID, SECOND_BUREAU_ID), ids.stream().filter(id -> id >= FIRST_BUREAU_ID).toList());
    }

    @Test
    void mapsEveryColumnOfTheCreditBureau() {
        final CreditBureauData bureau = creditBureauReadPlatformService.retrieveCreditBureau().stream()
                .filter(data -> data.getCreditBureauId() == FIRST_BUREAU_ID).findFirst().orElseThrow();

        assertEquals("First test bureau", bureau.getCreditBureauName());
        assertEquals("Business report", bureau.getProductName());
        assertEquals("India", bureau.getCountry());
        assertEquals("Business report - First test bureau - India", bureau.getCreditBureauSummary());
        assertEquals(42L, bureau.getImplementationKey());
    }

    private void insertCreditBureau(final long id, final String name, final String product, final String country,
            final String implementationKey) {
        jdbcTemplate.update("insert into m_creditbureau (id, name, product, country, implementation_key) values (?, ?, ?, ?, ?)", id, name,
                product, country, implementationKey);
    }
}
