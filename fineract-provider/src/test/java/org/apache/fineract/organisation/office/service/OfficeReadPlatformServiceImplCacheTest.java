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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.mapper.OfficeDataMapper;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * Runs {@link OfficeReadPlatformServiceImpl#retrieveAllOffices} through a real Spring cache, so the cache key is
 * checked, not only the query that would be issued without one.
 */
@SpringJUnitConfig(OfficeReadPlatformServiceImplCacheTest.TestConfig.class)
class OfficeReadPlatformServiceImplCacheTest {

    private static final String HIERARCHY = ".branch.";
    private static final String NARROW_SEARCH = HIERARCHY + "%";
    private static final String WIDE_SEARCH = ".%";

    @Configuration
    @EnableCaching
    static class TestConfig {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("offices");
        }

        @Bean
        JdbcTemplate jdbcTemplate() {
            return mock(JdbcTemplate.class);
        }

        @Bean
        PlatformSecurityContext context() {
            return mock(PlatformSecurityContext.class);
        }

        @Bean
        InputValidator inputValidator() {
            return mock(InputValidator.class);
        }

        @Bean
        OfficeReadPlatformService officeReadPlatformService(final JdbcTemplate jdbcTemplate, final PlatformSecurityContext context,
                final InputValidator inputValidator) {
            return new OfficeReadPlatformServiceImpl(jdbcTemplate, mock(DatabaseSpecificSQLGenerator.class), context,
                    mock(CurrencyReadPlatformService.class), inputValidator, mock(OfficeRepository.class), mock(OfficeDataMapper.class));
        }
    }

    @Autowired
    private OfficeReadPlatformService officeReadPlatformService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlatformSecurityContext context;
    @Autowired
    private CacheManager cacheManager;

    private final OfficeData headOffice = mock(OfficeData.class);
    private final OfficeData branchOffice = mock(OfficeData.class);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        cacheManager.getCache("offices").clear();
        reset(jdbcTemplate, context);

        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(HIERARCHY);
        final AppUser user = mock(AppUser.class);
        when(user.getOffice()).thenReturn(office);
        when(context.authenticatedUser()).thenReturn(user);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    /**
     * Returns the offices the bound hierarchy pattern asks for, so a cached answer that was computed for the other
     * value of {@code includeAllOffices} is visible in the result rather than only in the call count.
     */
    private void stubQueryByHierarchy() {
        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper<OfficeData>> any(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    final Object[] arguments = invocation.getArguments();
                    final Object tail = arguments[arguments.length - 1];
                    final String search = tail instanceof Object[] array ? (String) array[0] : (String) tail;
                    return WIDE_SEARCH.equals(search) ? List.of(headOffice, branchOffice) : List.of(branchOffice);
                });
    }

    /**
     * {@code includeAllOffices} widens the query from the caller's own subtree to every office in the tenant, so it has
     * to take part in the cache key. Without it the first call of a request decides what every later call sees.
     */
    @Test
    void aWideRequestIsNotServedTheNarrowCachedList() {
        stubQueryByHierarchy();

        final Collection<OfficeData> narrow = officeReadPlatformService.retrieveAllOffices(false, null);
        final Collection<OfficeData> wide = officeReadPlatformService.retrieveAllOffices(true, null);

        assertEquals(List.of(branchOffice), narrow);
        assertEquals(List.of(headOffice, branchOffice), wide);
    }

    /**
     * The reverse order of {@link #aWideRequestIsNotServedTheNarrowCachedList}: a narrow request must not be handed the
     * wider list that an earlier caller cached.
     */
    @Test
    void aNarrowRequestIsNotServedTheWideCachedList() {
        stubQueryByHierarchy();

        final Collection<OfficeData> wide = officeReadPlatformService.retrieveAllOffices(true, null);
        final Collection<OfficeData> narrow = officeReadPlatformService.retrieveAllOffices(false, null);

        assertEquals(List.of(headOffice, branchOffice), wide);
        assertEquals(List.of(branchOffice), narrow);
    }

    /**
     * {@code orderBy} and {@code sortOrder} are appended to the SQL, so two requests that differ only in the ordering
     * they ask for are two different queries and cannot share one cache entry.
     */
    @Test
    void aDifferentSortOrderIsQueriedRatherThanServedFromCache() {
        final SearchParameters ascending = mock(SearchParameters.class);
        when(ascending.hasOrderBy()).thenReturn(true);
        when(ascending.getOrderBy()).thenReturn("name");
        when(ascending.hasSortOrder()).thenReturn(true);
        when(ascending.getSortOrder()).thenReturn("ASC");
        final SearchParameters descending = mock(SearchParameters.class);
        when(descending.hasOrderBy()).thenReturn(true);
        when(descending.getOrderBy()).thenReturn("name");
        when(descending.hasSortOrder()).thenReturn(true);
        when(descending.getSortOrder()).thenReturn("DESC");

        officeReadPlatformService.retrieveAllOffices(false, ascending);
        officeReadPlatformService.retrieveAllOffices(false, descending);

        verify(jdbcTemplate, times(2)).query(anyString(), ArgumentMatchers.<RowMapper<OfficeData>>any(), any(Object[].class));
    }

    /**
     * Guards the fix from being made by disabling the cache: a repeated identical request must still be answered from
     * the cache entry the first one created.
     */
    @Test
    void anIdenticalRequestIsStillServedFromTheCache() {
        stubQueryByHierarchy();

        officeReadPlatformService.retrieveAllOffices(true, null);
        officeReadPlatformService.retrieveAllOffices(true, null);

        verify(jdbcTemplate, times(1)).query(anyString(), ArgumentMatchers.<RowMapper<OfficeData>>any(), any(Object[].class));
    }
}
