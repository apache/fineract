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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.exception.OfficeNotFoundException;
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
 * Runs {@link OfficeReadPlatformService#retrieveAllOffices(boolean, SearchParameters)} and
 * {@link OfficeReadPlatformService#retrieveOffice(Long)} through the Spring proxy against a real database, verifying
 * transactional QueryDSL execution, hierarchy scoping, self-join mapping, decoration, and every whitelisted
 * {@code orderBy} column on both PostgreSQL and MySQL/MariaDB. The single office lookup is also compared with the
 * native SQL it replaced.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(OfficeReadPlatformServiceDatabaseTest.TestConfig.class)
class OfficeReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long NORTH_ID = 990_701L;
    private static final long SOUTH_ID = 990_702L;
    private static final long NORTH_BRANCH_ID = 990_703L;
    private static final long NO_EXTERNAL_ID_ID = 990_704L;
    private static final long UNKNOWN_ID = 990_799L;

    // The native query that retrieveOffice(Long) ran before its migration to QueryDSL.
    private static final String NATIVE_OFFICE_BY_ID_SQL = "select  o.id as id, o.name as name, concat(substring('........................................', 1, ((LENGTH(o.hierarchy) - LENGTH(REPLACE(o.hierarchy, '.', '')) - 1) * 4)), o.name)"
            + " as nameDecorated, o.external_id as externalId, o.opening_date as openingDate, o.hierarchy as hierarchy, parent.id as parentId, parent.name as parentName "
            + "from m_office o LEFT JOIN m_office AS parent ON parent.id = o.parent_id  where o.id = ?";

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
        OfficeReadPlatformService officeReadPlatformService(final PlatformSecurityContext context, final InputValidator inputValidator,
                final SQLQueryFactory queryFactory) {
            return new OfficeReadPlatformServiceImpl(null, null, context, null, inputValidator, null, null, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        authenticateWithHierarchy(".");
        insertOffice(NORTH_ID, 1L, ".990701.", "EXT-B", "North Region", LocalDate.of(2020, 5, 1));
        insertOffice(SOUTH_ID, 1L, ".990702.", "EXT-A", "South Region", LocalDate.of(2019, 3, 15));
        insertOffice(NORTH_BRANCH_ID, NORTH_ID, ".990701.990703.", "EXT-C", "Alpha Branch", LocalDate.of(2021, 7, 10));
    }

    @AfterEach
    void tearDown() {
        // Delete child before parent because MySQL/MariaDB InnoDB checks self-referencing FKs row-by-row.
        jdbcTemplate.update("delete from m_office where id = ?", NORTH_BRANCH_ID);
        jdbcTemplate.update("delete from m_office where id in (?, ?, ?)", NORTH_ID, SOUTH_ID, NO_EXTERNAL_ID_ID);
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
    void retrievesHeadOfficeWithoutParentOrDecoration() {
        assertOffice(1L, "Head Office", "Head Office", "1", LocalDate.of(2009, 1, 1), ".", null, null);
    }

    @Test
    void retrievesChildAndGrandchildOfficesDecoratedByDepth() {
        assertOffice(NORTH_ID, "North Region", "....North Region", "EXT-B", LocalDate.of(2020, 5, 1), ".990701.", 1L, "Head Office");
        assertOffice(NORTH_BRANCH_ID, "Alpha Branch", "........Alpha Branch", "EXT-C", LocalDate.of(2021, 7, 10), ".990701.990703.",
                NORTH_ID, "North Region");
    }

    @Test
    void retrievesOfficeWithNullExternalId() {
        insertOffice(NO_EXTERNAL_ID_ID, 1L, ".990704.", null, "West Region", LocalDate.of(2022, 2, 28));

        assertOffice(NO_EXTERNAL_ID_ID, "West Region", "....West Region", null, LocalDate.of(2022, 2, 28), ".990704.", 1L, "Head Office");
    }

    @Test
    void rejectsUnknownOfficeId() {
        assertThat(nativeOffices(UNKNOWN_ID)).isEmpty();
        assertThatThrownBy(() -> service.retrieveOffice(UNKNOWN_ID)).isInstanceOf(OfficeNotFoundException.class)
                .hasMessage("Office with identifier 990799 does not exist");
    }

    @Test
    void rejectsNullOfficeId() {
        assertThat(nativeOffices(null)).isEmpty();
        assertThatThrownBy(() -> service.retrieveOffice(null)).isInstanceOf(OfficeNotFoundException.class)
                .hasMessage("Office with identifier null does not exist");
    }

    private void assertOffice(final long id, final String name, final String nameDecorated, final String externalId,
            final LocalDate openingDate, final String hierarchy, final Long parentId, final String parentName) {
        final OfficeData office = service.retrieveOffice(id);

        assertThat(office).usingRecursiveComparison().isEqualTo(new OfficeData(id, name, nameDecorated,
                ExternalIdFactory.produce(externalId), openingDate, hierarchy, parentId, parentName, null));
        assertThat(nativeOffices(id)).singleElement().usingRecursiveComparison().isEqualTo(office);
    }

    private List<OfficeData> nativeOffices(final Long id) {
        return jdbcTemplate.query(NATIVE_OFFICE_BY_ID_SQL,
                (rs, rowNum) -> new OfficeData(rs.getLong("id"), rs.getString("name"), rs.getString("nameDecorated"),
                        ExternalIdFactory.produce(rs.getString("externalId")), JdbcSupport.getLocalDate(rs, "openingDate"),
                        rs.getString("hierarchy"), JdbcSupport.getLong(rs, "parentId"), rs.getString("parentName"), null),
                id);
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
