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
package org.apache.fineract.infrastructure.creditbureau.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.service.CreditReportReadPlatformService;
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
 * Runs {@link CreditReportReadPlatformService#retrieveCreditReportDetails} through the Spring proxy against a real
 * database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not
 * transactional. The native query it replaced filtered on the renamed column {@code creditBureauId} and failed on every
 * database.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(CreditReportReadPlatformServiceDatabaseTest.TestConfig.class)
class CreditReportReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 990_901L;
    private static final long OTHER_BUREAU_ID = 990_902L;
    private static final long BUREAU_WITHOUT_REPORTS_ID = 990_903L;

    private final JdbcTemplate jdbcTemplate;
    private final CreditReportReadPlatformService creditReportReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        CreditReportReadPlatformService creditReportReadPlatformService(final SQLQueryFactory queryFactory) {
            return new CreditReportReadPlatformServiceImpl(mock(PlatformSecurityContext.class), queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        insertCreditBureau(BUREAU_ID);
        insertCreditBureau(OTHER_BUREAU_ID);
        insertCreditBureau(BUREAU_WITHOUT_REPORTS_ID);
        insertCreditReport(990_911L, BUREAU_ID, "NRC-1");
        insertCreditReport(990_912L, OTHER_BUREAU_ID, "NRC-2");
        insertCreditReport(990_913L, BUREAU_ID, null);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_creditreport where credit_bureau_id between ? and ?", BUREAU_ID, BUREAU_WITHOUT_REPORTS_ID);
        jdbcTemplate.update("delete from m_creditbureau where id between ? and ?", BUREAU_ID, BUREAU_WITHOUT_REPORTS_ID);
    }

    @Test
    void returnsEveryReportOfTheGivenBureauOnly() {
        final Collection<CreditReportData> reports = creditReportReadPlatformService.retrieveCreditReportDetails(BUREAU_ID);

        // the query sets no order, as before
        assertEquals(2, reports.size());
        assertEquals(Set.of(CreditReportData.instance(990_911L, BUREAU_ID, "NRC-1"), CreditReportData.instance(990_913L, BUREAU_ID, null)),
                Set.copyOf(reports));
    }

    @Test
    void returnsNoReportsForABureauWithoutReports() {
        assertEquals(List.of(), List.copyOf(creditReportReadPlatformService.retrieveCreditReportDetails(BUREAU_WITHOUT_REPORTS_ID)));
    }

    private void insertCreditBureau(final long id) {
        jdbcTemplate.update("insert into m_creditbureau (id, name, product, country, implementation_key) values (?, ?, ?, ?, ?)", id,
                "Test bureau " + id, "Consumer report", "Kenya", "1");
    }

    private void insertCreditReport(final long id, final long creditBureauId, final String nationalId) {
        jdbcTemplate.update("insert into m_creditreport (id, credit_bureau_id, national_id) values (?, ?, ?)", id, creditBureauId,
                nationalId);
    }
}
