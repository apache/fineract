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
package org.apache.fineract.organisation.office.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.InstanceOfAssertFactories.collection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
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
 * Runs {@link OfficeReadPlatformService#retrieveAllOffices(boolean, SearchParameters)} and the dropdown lookups through
 * the Spring proxy against a real database, verifying transactional QueryDSL execution, hierarchy scoping, self-join
 * mapping, decoration, and every whitelisted {@code orderBy} column on both PostgreSQL and MySQL/MariaDB.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(OfficeReadPlatformServiceDatabaseTest.TestConfig.class)
class OfficeReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long NORTH_ID = 990_701L;
    private static final long SOUTH_ID = 990_702L;
    private static final long NORTH_BRANCH_ID = 990_703L;

    private final JdbcTemplate jdbcTemplate;
    private final OfficeReadPlatformService service;
    private final PlatformSecurityContext context;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        PlatformSecurityContext platformSecurityContext() {
            return mock(PlatformSecurityContext.class);
        }

        @Bean
        InputValidator inputValidator() {
            return mock(InputValidator.class);
        }

        @Bean
        CurrencyReadPlatformService currencyReadPlatformService() {
            return mock(CurrencyReadPlatformService.class);
        }

        @Bean
        OfficeReadPlatformService officeReadPlatformService(final PlatformSecurityContext context,
                final CurrencyReadPlatformService currencyReadPlatformService, final InputValidator inputValidator,
                final SQLQueryFactory queryFactory) {
            return new OfficeReadPlatformServiceImpl(null, null, context, currencyReadPlatformService, inputValidator, null, null,
                    queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        authenticateWithHierarchy(".");
        insertOffice(NORTH_ID, 1L, ".990701.", "EXT-B", "North Region", LocalDate.of(2020, 5, 1));
        insertOffice(SOUTH_ID, 1L, ".990702.", "EXT-A", "South Region", LocalDate.of(2019, 3, 15));
        insertOffice(NORTH_BRANCH_ID, NORTH_ID, ".990701.990703.", "EXT-C", "Alpha Branch", LocalDate.of(2021, 7, 10));
    }

    @AfterEach
    void tearDown() {
        // Delete child before parent because MySQL/MariaDB InnoDB checks self-referencing FKs row-by-row.
        jdbcTemplate.update("delete from m_office where id = ?", NORTH_BRANCH_ID);
        jdbcTemplate.update("delete from m_office where id in (?, ?)", NORTH_ID, SOUTH_ID);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void retrievesAllOfficesWithHierarchyDecorationAndParentFields() {
        final Collection<OfficeData> offices = service.retrieveAllOffices(true, SearchParameters.builder().build());

        assertThat(offices).filteredOn(o -> o.getId() == 1L || o.getId() >= NORTH_ID)
                .extracting(OfficeData::getId, OfficeData::getName, OfficeData::getNameDecorated,
                        o -> o.getExternalId() == null ? null : o.getExternalId().getValue(), OfficeData::getOpeningDate,
                        OfficeData::getHierarchy, OfficeData::getParentId, OfficeData::getParentName)
                .containsExactly(tuple(1L, "Head Office", "Head Office", "1", LocalDate.of(2009, 1, 1), ".", null, null),
                        tuple(NORTH_ID, "North Region", "....North Region", "EXT-B", LocalDate.of(2020, 5, 1), ".990701.", 1L,
                                "Head Office"),
                        tuple(NORTH_BRANCH_ID, "Alpha Branch", "........Alpha Branch", "EXT-C", LocalDate.of(2021, 7, 10),
                                ".990701.990703.", NORTH_ID, "North Region"),
                        tuple(SOUTH_ID, "South Region", "....South Region", "EXT-A", LocalDate.of(2019, 3, 15), ".990702.", 1L,
                                "Head Office"));
    }

    @Test
    void scopesOfficesToUserHierarchyWhenIncludeAllOfficesIsFalse() {
        authenticateWithHierarchy(".990701.");

        final Collection<OfficeData> offices = service.retrieveAllOffices(false, SearchParameters.builder().build());

        assertThat(offices).extracting(OfficeData::getId).containsExactly(NORTH_ID, NORTH_BRANCH_ID);
    }

    @Test
    void sortsByEveryWhitelistedOrderByColumn() {
        assertThat(ids("id", "DESC")).containsSubsequence(NORTH_BRANCH_ID, SOUTH_ID, NORTH_ID, 1L);
        assertThat(ids("name", "ASC")).containsSubsequence(NORTH_BRANCH_ID, 1L, NORTH_ID, SOUTH_ID);
        // Dot-prefix ordering differs between linguistic (e.g. PostgreSQL en_US.utf8) and binary/MySQL collations.
        assertThat(ids("nameDecorated", "ASC")).containsSubsequence(NORTH_BRANCH_ID, NORTH_ID, SOUTH_ID).contains(1L);
        assertThat(ids("externalId", "ASC")).containsSubsequence(1L, SOUTH_ID, NORTH_ID, NORTH_BRANCH_ID);
        assertThat(ids("hierarchy", "DESC")).containsSubsequence(SOUTH_ID, NORTH_BRANCH_ID, NORTH_ID, 1L);
        assertThat(ids("openingDate", "ASC")).containsSubsequence(1L, SOUTH_ID, NORTH_ID, NORTH_BRANCH_ID);
    }

    @Test
    void retrievesDropdownOfficesInHierarchyOrder() {
        assertThat(service.retrieveAllOfficesForDropdown()).filteredOn(o -> o.getId() == 1L || o.getId() >= NORTH_ID)
                .extracting(OfficeData::getId, OfficeData::getName, OfficeData::getNameDecorated)
                .containsExactly(tuple(1L, "Head Office", "Head Office"), tuple(NORTH_ID, "North Region", "....North Region"),
                        tuple(NORTH_BRANCH_ID, "Alpha Branch", "........Alpha Branch"),
                        tuple(SOUTH_ID, "South Region", "....South Region"));
    }

    @Test
    void scopesDropdownOfficesToUserHierarchy() {
        authenticateWithHierarchy(".990701.");

        assertThat(service.retrieveAllOfficesForDropdown()).extracting(OfficeData::getId).containsExactly(NORTH_ID, NORTH_BRANCH_ID);
    }

    // The next two methods call the dropdown query on this, not through the proxy, so they need their own transaction.
    @Test
    void retrievesAllowedParentsWithoutTheOfficeItself() {
        assertThat(service.retrieveAllowedParents(NORTH_ID)).extracting(OfficeData::getId).contains(1L, NORTH_BRANCH_ID, SOUTH_ID)
                .doesNotContain(NORTH_ID);
    }

    @Test
    void retrievesOfficeOptionsForNewOfficeTransaction() {
        assertThat(service.retrieveNewOfficeTransactionDetails()).extracting("allowedOffices").asInstanceOf(collection(OfficeData.class))
                .extracting(OfficeData::getId).contains(1L, NORTH_ID, NORTH_BRANCH_ID, SOUTH_ID);
    }

    private List<Long> ids(final String orderBy, final String sortOrder) {
        final SearchParameters params = SearchParameters.builder().orderBy(orderBy).sortOrder(sortOrder).build();
        return service.retrieveAllOffices(true, params).stream().map(OfficeData::getId).toList();
    }

    private void authenticateWithHierarchy(final String hierarchy) {
        final AppUser user = mock(AppUser.class);
        final Office office = mock(Office.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(user.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(hierarchy);
    }

    private void insertOffice(final long id, final long parentId, final String hierarchy, final String externalId, final String name,
            final LocalDate openingDate) {
        jdbcTemplate.update("insert into m_office (id, parent_id, hierarchy, external_id, name, opening_date) values (?, ?, ?, ?, ?, ?)",
                id, parentId, hierarchy, externalId, name, Date.valueOf(openingDate));
    }
}
