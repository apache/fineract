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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

class DatatableColumnHeaderCacheTest {

    private static final String TABLE = "dt_client_extra";
    private static final String OTHER_TABLE = "dt_loan_extra";

    @EnableCaching
    static class Config {

        @Bean
        GenericDataService genericDataService() {
            return mock(GenericDataService.class);
        }

        @Bean
        CacheManager runtimeDelegatingCacheManager() {
            return new ConcurrentMapCacheManager(DatatableColumnHeaderCache.DATATABLE_COLUMN_HEADERS_CACHE_NAME);
        }

        @Bean
        DatatableColumnHeaderCache datatableColumnHeaderCache(GenericDataService genericDataService,
                CacheManager runtimeDelegatingCacheManager) {
            return new DatatableColumnHeaderCache(genericDataService, runtimeDelegatingCacheManager);
        }
    }

    private static AnnotationConfigApplicationContext context;

    private DatatableColumnHeaderCache underTest;
    private GenericDataService genericDataService;
    private CacheManager cacheManager;

    @BeforeAll
    static void startContext() {
        context = new AnnotationConfigApplicationContext(Config.class);
    }

    @AfterAll
    static void closeContext() {
        context.close();
    }

    @BeforeEach
    void setUp() {
        underTest = context.getBean(DatatableColumnHeaderCache.class);
        genericDataService = context.getBean(GenericDataService.class);
        cacheManager = context.getBean(CacheManager.class);
        reset(genericDataService);
        cacheManager.getCache(DatatableColumnHeaderCache.DATATABLE_COLUMN_HEADERS_CACHE_NAME).clear();
        setTenant("tenant1");
        when(genericDataService.fillResultsetColumnHeaders(TABLE)).thenAnswer(inv -> headers("id", "client_id"));
        when(genericDataService.fillResultsetColumnHeaders(OTHER_TABLE)).thenAnswer(inv -> headers("id", "loan_id"));
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        ThreadLocalContextUtil.reset();
    }

    @Test
    void readsTheHeadersOnceForRepeatedLookups() {
        assertThat(underTest.readColumnHeaders(TABLE)).extracting(ResultsetColumnHeaderData::getColumnName).containsExactly("id",
                "client_id");
        underTest.readColumnHeaders(TABLE);

        verify(genericDataService, times(1)).fillResultsetColumnHeaders(TABLE);
    }

    @Test
    void returnsAListCallersCannotChange() {
        final List<ResultsetColumnHeaderData> headers = underTest.readColumnHeaders(TABLE);

        assertThatThrownBy(() -> headers.remove(0)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> headers.get(0).getColumnValues().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void evictDropsOnlyThatTable() {
        underTest.readColumnHeaders(TABLE);
        underTest.readColumnHeaders(OTHER_TABLE);

        underTest.evict(TABLE);
        underTest.readColumnHeaders(TABLE);
        underTest.readColumnHeaders(OTHER_TABLE);

        verify(genericDataService, times(2)).fillResultsetColumnHeaders(TABLE);
        verify(genericDataService, times(1)).fillResultsetColumnHeaders(OTHER_TABLE);
    }

    @Test
    void evictIgnoresTheCaseOfTheTableName() {
        underTest.readColumnHeaders(TABLE);

        underTest.evict(TABLE.toUpperCase(Locale.ROOT));
        underTest.readColumnHeaders(TABLE);

        verify(genericDataService, times(2)).fillResultsetColumnHeaders(TABLE);
    }

    @Test
    void evictAllDropsEveryTable() {
        underTest.readColumnHeaders(TABLE);
        underTest.readColumnHeaders(OTHER_TABLE);

        underTest.evictAll();
        underTest.readColumnHeaders(TABLE);
        underTest.readColumnHeaders(OTHER_TABLE);

        verify(genericDataService, times(2)).fillResultsetColumnHeaders(TABLE);
        verify(genericDataService, times(2)).fillResultsetColumnHeaders(OTHER_TABLE);
    }

    @Test
    void evictsAgainAfterCommitWhatALookupBeforeTheCommitCachedAgain() {
        TransactionSynchronizationManager.initSynchronization();
        underTest.readColumnHeaders(TABLE);
        underTest.evict(TABLE);
        // a lookup between the DDL and the commit still sees the old columns and caches them again
        underTest.readColumnHeaders(TABLE);

        TransactionSynchronizationUtils.invokeAfterCommit(TransactionSynchronizationManager.getSynchronizations());
        underTest.readColumnHeaders(TABLE);

        verify(genericDataService, times(3)).fillResultsetColumnHeaders(TABLE);
    }

    @Test
    void evictAllAlsoRunsAgainAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        underTest.evictAll();
        underTest.readColumnHeaders(TABLE);

        TransactionSynchronizationUtils.invokeAfterCommit(TransactionSynchronizationManager.getSynchronizations());
        underTest.readColumnHeaders(TABLE);

        verify(genericDataService, times(2)).fillResultsetColumnHeaders(TABLE);
    }

    @Test
    void doesNotCacheAnUnknownTable() {
        when(genericDataService.fillResultsetColumnHeaders("dt_unknown")).thenReturn(new ArrayList<>());

        assertThat(underTest.readColumnHeaders("dt_unknown")).isEmpty();
        underTest.readColumnHeaders("dt_unknown");

        verify(genericDataService, times(2)).fillResultsetColumnHeaders("dt_unknown");
    }

    @Test
    void keepsTheHeadersOfEachTenantApart() {
        underTest.readColumnHeaders(TABLE);
        setTenant("tenant2");
        underTest.readColumnHeaders(TABLE);

        verify(genericDataService, times(2)).fillResultsetColumnHeaders(TABLE);
    }

    @Test
    void failsWithoutTenant() {
        ThreadLocalContextUtil.reset();

        assertThatThrownBy(() -> underTest.readColumnHeaders(TABLE)).isInstanceOf(IllegalStateException.class);
    }

    private static void setTenant(final String identifier) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, identifier, identifier, "Asia/Kolkata", null));
    }

    private static List<ResultsetColumnHeaderData> headers(final String... names) {
        final List<ResultsetColumnHeaderData> headers = new ArrayList<>();
        for (final String name : names) {
            headers.add(ResultsetColumnHeaderData.detailed(name, "bigint", null, false, "id".equals(name), new ArrayList<>(), null,
                    "id".equals(name), "id".equals(name), DatabaseType.POSTGRESQL));
        }
        return headers;
    }
}
