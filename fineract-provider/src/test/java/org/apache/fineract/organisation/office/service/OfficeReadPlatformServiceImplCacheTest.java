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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessReadServiceImpl;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeCreateRequest;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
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

    private static final String TENANT = "default";
    private static final String HIERARCHY = ".branch.";
    private static final String KEY_PREFIX = TENANT + HIERARCHY;
    private static final String NARROW_SEARCH = HIERARCHY + "%";
    private static final String WIDE_SEARCH = ".%";

    @Configuration
    @EnableCaching
    static class TestConfig {

        @Bean
        CacheManager cacheManager() {
            // the other caches an office write evicts, so the real annotations on OfficeWriteServiceImpl resolve
            return new ConcurrentMapCacheManager("offices", "officesForDropdown", "officesById",
                    FineractEntityAccessReadServiceImpl.OFFICE_ENTITY_ACCESS_CACHE_NAME);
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
        OfficeRepositoryWrapper officeRepositoryWrapper() {
            return mock(OfficeRepositoryWrapper.class);
        }

        @Bean
        OfficeWriteService officeWriteService(final PlatformSecurityContext context,
                final OfficeRepositoryWrapper officeRepositoryWrapper) {
            return new OfficeWriteServiceImpl(context, officeRepositoryWrapper);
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
    @Autowired
    private OfficeWriteService officeWriteService;
    @Autowired
    private OfficeRepositoryWrapper officeRepositoryWrapper;

    private final OfficeData headOffice = mock(OfficeData.class);
    private final OfficeData branchOffice = mock(OfficeData.class);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, TENANT, "Default", "Asia/Kolkata", null));
        cacheManager.getCache("offices").clear();
        reset(jdbcTemplate, context, officeRepositoryWrapper);

        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(HIERARCHY);
        when(office.getId()).thenReturn(1L);
        final AppUser user = mock(AppUser.class);
        when(user.getOffice()).thenReturn(office);
        when(context.authenticatedUser()).thenReturn(user);

        // enough of the write path for createOffice to reach its return, which is when the eviction runs: the new
        // office has no parent, so it is created as a root and no hierarchy is derived from one
        when(officeRepositoryWrapper.findOfficeHierarchy(1L)).thenReturn(office);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static RowMapper<OfficeData> anyOfficeRowMapper() {
        return ArgumentMatchers.any();
    }

    /**
     * Returns the offices the bound hierarchy pattern asks for, so a cached answer that was computed for the other
     * value of {@code includeAllOffices} is visible in the result rather than only in the call count.
     */
    private void stubQueryByHierarchy() {
        when(jdbcTemplate.query(anyString(), anyOfficeRowMapper(), any(Object[].class))).thenAnswer(invocation -> {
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
        final SearchParameters ascending = SearchParameters.builder().orderBy("name").sortOrder("ASC").build();
        final SearchParameters descending = SearchParameters.builder().orderBy("name").sortOrder("DESC").build();

        officeReadPlatformService.retrieveAllOffices(false, ascending);
        officeReadPlatformService.retrieveAllOffices(false, descending);

        verify(jdbcTemplate, times(2)).query(anyString(), anyOfficeRowMapper(), any(Object[].class));
    }

    /**
     * {@link SearchParameters#getOrderBy()} validates the value it returns, so an {@code orderBy} that is not a column
     * name throws. The cache key must not be what raises it: an exception thrown while the key is evaluated is wrapped
     * by the expression language and leaves the endpoint answering 500 instead of the 403 the caller should see.
     */
    @Test
    void anInvalidOrderByIsRejectedByTheServiceAndNotByTheCacheKey() {
        final SearchParameters injected = SearchParameters.builder().orderBy("(SELECT 1)").build();

        assertThrows(InputValidationException.class, () -> officeReadPlatformService.retrieveAllOffices(false, injected));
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

        verify(jdbcTemplate, times(1)).query(anyString(), anyOfficeRowMapper(), any(Object[].class));
    }

    /**
     * An office write changes what every cached list would return, and the entries are keyed by the request that
     * produced them, so the write has to clear the whole cache rather than one key. Keyed eviction silently stopped
     * matching when the parameters went into the key.
     */
    @Test
    void anOfficeWriteSendsTheNextReadBackToTheDatabase() {
        stubQueryByHierarchy();
        officeReadPlatformService.retrieveAllOffices(true, null);

        officeWriteService.createOffice(OfficeCreateRequest.builder().name("new branch").build());

        officeReadPlatformService.retrieveAllOffices(true, null);
        verify(jdbcTemplate, times(2)).query(anyString(), anyOfficeRowMapper(), any(Object[].class));
    }

    /**
     * The eviction has to reach the entries of callers other than the one writing, which the old keyed eviction never
     * did: it only named the writer's own hierarchy.
     */
    @Test
    void anOfficeWriteAlsoClearsEntriesOfOtherRequests() {
        stubQueryByHierarchy();
        officeReadPlatformService.retrieveAllOffices(true, null);
        officeReadPlatformService.retrieveAllOffices(false, null);

        officeWriteService.createOffice(OfficeCreateRequest.builder().name("new branch").build());

        assertNull(cacheManager.getCache("offices").get(KEY_PREFIX + "of|true|-"));
        assertNull(cacheManager.getCache("offices").get(KEY_PREFIX + "of|false|-"));
    }

    /**
     * Two spellings of one ordering are one query, so they are one entry: the key carries the ORDER BY the request
     * produces, not the characters it was typed with.
     */
    @Test
    void requestsThatAskForTheSameOrderingShareAnEntry() {
        stubQueryByHierarchy();
        final SearchParameters lower = SearchParameters.builder().orderBy("name").sortOrder("asc").build();
        final SearchParameters upper = SearchParameters.builder().orderBy("name").sortOrder("ASC").build();

        officeReadPlatformService.retrieveAllOffices(false, lower);
        officeReadPlatformService.retrieveAllOffices(false, upper);

        verify(jdbcTemplate, times(1)).query(anyString(), anyOfficeRowMapper(), any(Object[].class));
    }

    /**
     * No SearchParameters means no ORDER BY, while SearchParameters without an orderBy means "order by o.hierarchy".
     * Two different queries, so they must not share an entry.
     */
    @Test
    void absentSearchParametersAndAnAbsentOrderByAreNotTheSameQuery() {
        stubQueryByHierarchy();

        officeReadPlatformService.retrieveAllOffices(false, null);
        officeReadPlatformService.retrieveAllOffices(false, SearchParameters.builder().build());

        verify(jdbcTemplate, times(2)).query(anyString(), anyOfficeRowMapper(), any(Object[].class));
    }
}
