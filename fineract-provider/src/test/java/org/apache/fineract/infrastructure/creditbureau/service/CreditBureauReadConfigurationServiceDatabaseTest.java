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
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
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

/**
 * Runs {@link CreditBureauReadConfigurationService#retrieveConfigMap} through the Spring proxy against a real database,
 * so it fails here, as in production, if the method is not transactional, and checks that it returns what the native
 * query it replaced returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(CreditBureauReadConfigurationServiceDatabaseTest.TestConfig.class)
class CreditBureauReadConfigurationServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 990_901L;
    private static final long OTHER_BUREAU_ID = 990_902L;
    // the query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = "select cbconfig.configkey, cbconfig.value from m_creditbureau_configuration cbconfig "
            + "where cbconfig.organisation_creditbureau_id = ?";

    private final JdbcTemplate jdbcTemplate;
    private final CreditBureauReadConfigurationService service;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        CreditBureauReadConfigurationService creditBureauReadConfigurationService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new CreditBureauReadConfigurationServiceImpl(mock(PlatformSecurityContext.class), jdbcTemplate, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        insertCreditBureau(BUREAU_ID, "Config test bureau");
        insertCreditBureau(OTHER_BUREAU_ID, "Other test bureau");
        insertConfiguration(990_911L, "url", "https://bureau.example", BUREAU_ID);
        insertConfiguration(990_912L, "user", "abc", BUREAU_ID);
        insertConfiguration(990_913L, "url", "https://other.example", OTHER_BUREAU_ID);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_creditbureau_configuration where organisation_creditbureau_id between ? and ?", BUREAU_ID,
                OTHER_BUREAU_ID);
        jdbcTemplate.update("delete from m_creditbureau where id between ? and ?", BUREAU_ID, OTHER_BUREAU_ID);
    }

    @Test
    void returnsWhatTheNativeQueryReturns() {
        final Map<String, String> expected = new HashMap<>();
        jdbcTemplate.query(NATIVE_SQL, rs -> {
            expected.put(rs.getString("configkey"), rs.getString("value"));
        }, BUREAU_ID);

        assertEquals(expected, service.retrieveConfigMap(BUREAU_ID));
    }

    @Test
    void mapsEveryConfigurationOfTheRequestedBureauOnly() {
        assertEquals(Map.of("url", "https://bureau.example", "user", "abc"), service.retrieveConfigMap(BUREAU_ID));
    }

    @Test
    void returnsAnEmptyMapForAnUnknownBureau() {
        assertEquals(Map.of(), service.retrieveConfigMap(990_999L));
    }

    private void insertCreditBureau(final long id, final String name) {
        jdbcTemplate.update("insert into m_creditbureau (id, name, product, country, implementation_key) values (?, ?, ?, ?, ?)", id, name,
                "Consumer report", "India", "1");
    }

    private void insertConfiguration(final long id, final String key, final String value, final long bureauId) {
        jdbcTemplate.update(
                "insert into m_creditbureau_configuration (id, configkey, value, description, organisation_creditbureau_id) values (?, ?, ?, ?, ?)",
                id, key, value, "test", bureauId);
    }
}
