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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.OrganisationCreditBureauData;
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
 * Runs {@link OrganisationCreditBureauReadPlatformService#retrieveOrgCreditBureau} through the Spring proxy against a
 * real database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is
 * not transactional, and checks that it returns what the native query it replaced returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(OrganisationCreditBureauReadPlatformServiceDatabaseTest.TestConfig.class)
class OrganisationCreditBureauReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 990_811L;
    private static final long OTHER_BUREAU_ID = 990_812L;
    private static final long FIRST_ORG_BUREAU_ID = 990_821L;
    private static final long SECOND_ORG_BUREAU_ID = 990_822L;
    private static final long THIRD_ORG_BUREAU_ID = 990_823L;
    // the list query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = "select ocb.id as orgCbId,ocb.alias as orgCbAlias,cb.name as creditbureauName,"
            + "cb.product as creditbureauProduct,cb.country as creditbureauCountry,"
            + "concat(cb.product,' - ',cb.name,' - ',cb.country) as CreditBureauSummary,"
            + "ocb.creditbureau_id as cbid,ocb.is_active  as isActive"
            + " from m_organisation_creditbureau ocb,m_creditbureau cb where ocb.creditbureau_id=cb.id order by ocb.id";
    private static final RowMapper<OrganisationCreditBureauData> NATIVE_MAPPER = (rs, rowNum) -> OrganisationCreditBureauData.instance(
            rs.getLong("orgCbId"), rs.getString("orgCbAlias"), rs.getLong("cbid"), rs.getString("creditbureauName"),
            rs.getString("creditbureauProduct"), rs.getString("creditbureauCountry"), rs.getString("CreditBureauSummary"),
            rs.getBoolean("isActive"));

    private final JdbcTemplate jdbcTemplate;
    private final OrganisationCreditBureauReadPlatformService organisationCreditBureauReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        OrganisationCreditBureauReadPlatformService organisationCreditBureauReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new OrganisationCreditBureauReadPlatformServiceImpl(mock(PlatformSecurityContext.class), jdbcTemplate, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        insertCreditBureau(BUREAU_ID, "First test bureau", "Business report", "India", "42");
        insertCreditBureau(OTHER_BUREAU_ID, "Second test bureau", "Consumer report", "Kenya", "7");
        // inserted out of id order, so the order of the result comes from the query
        insertOrganisationCreditBureau(THIRD_ORG_BUREAU_ID, "Third alias", OTHER_BUREAU_ID, true);
        insertOrganisationCreditBureau(FIRST_ORG_BUREAU_ID, "First alias", BUREAU_ID, true);
        insertOrganisationCreditBureau(SECOND_ORG_BUREAU_ID, "Second alias", BUREAU_ID, false);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_organisation_creditbureau where id between ? and ?", FIRST_ORG_BUREAU_ID, THIRD_ORG_BUREAU_ID);
        jdbcTemplate.update("delete from m_creditbureau where id between ? and ?", BUREAU_ID, OTHER_BUREAU_ID);
    }

    @Test
    void returnsWhatTheNativeQueryReturns() {
        assertEquals(jdbcTemplate.query(NATIVE_SQL, NATIVE_MAPPER),
                List.copyOf(organisationCreditBureauReadPlatformService.retrieveOrgCreditBureau()));
    }

    @Test
    void ordersTheOrganisationCreditBureausById() {
        final List<Long> ids = organisationCreditBureauReadPlatformService.retrieveOrgCreditBureau().stream()
                .map(OrganisationCreditBureauData::getOrganisationCreditBureauId).toList();

        assertEquals(ids.stream().sorted().toList(), ids);
        assertEquals(List.of(FIRST_ORG_BUREAU_ID, SECOND_ORG_BUREAU_ID, THIRD_ORG_BUREAU_ID),
                ids.stream().filter(id -> id >= FIRST_ORG_BUREAU_ID).toList());
    }

    @Test
    void mapsEveryColumnOfTheOrganisationCreditBureauAndItsCreditBureau() {
        final OrganisationCreditBureauData active = retrieve(FIRST_ORG_BUREAU_ID);

        assertEquals("First alias", active.getAlias());
        assertEquals(BUREAU_ID, active.getCreditBureauId());
        assertEquals("First test bureau", active.getCreditBureauName());
        assertEquals("Business report", active.getCreditBureauProduct());
        assertEquals("India", active.getCreditBureauCountry());
        assertEquals("Business report - First test bureau - India", active.getCreditBureauSummary());
        assertTrue(active.isActive());

        final OrganisationCreditBureauData inactive = retrieve(SECOND_ORG_BUREAU_ID);

        assertEquals("Second alias", inactive.getAlias());
        assertFalse(inactive.isActive());
        assertEquals("Consumer report - Second test bureau - Kenya", retrieve(THIRD_ORG_BUREAU_ID).getCreditBureauSummary());
    }

    private OrganisationCreditBureauData retrieve(final long organisationCreditBureauId) {
        return organisationCreditBureauReadPlatformService.retrieveOrgCreditBureau().stream()
                .filter(data -> data.getOrganisationCreditBureauId() == organisationCreditBureauId).findFirst().orElseThrow();
    }

    private void insertCreditBureau(final long id, final String name, final String product, final String country,
            final String implementationKey) {
        jdbcTemplate.update("insert into m_creditbureau (id, name, product, country, implementation_key) values (?, ?, ?, ?, ?)", id, name,
                product, country, implementationKey);
    }

    private void insertOrganisationCreditBureau(final long id, final String alias, final long creditBureauId, final boolean active) {
        jdbcTemplate.update("insert into m_organisation_creditbureau (id, alias, creditbureau_id, is_active) values (?, ?, ?, ?)", id,
                alias, creditBureauId, active);
    }
}
