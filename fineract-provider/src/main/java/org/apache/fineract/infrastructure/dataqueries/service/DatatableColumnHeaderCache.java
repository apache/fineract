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

import java.util.List;
import java.util.Locale;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Column headers of a datatable for display only (the datatable listing and the entity templates), cached per tenant
 * and table in the {@value #DATATABLE_COLUMN_HEADERS_CACHE_NAME} platform cache.
 * <p>
 * Reading the headers runs several catalogue queries and one code value query per {@code _cd} column. The cache follows
 * the platform cache mode, like {@code TableColumnReader}: it is a no-op with the default no-cache mode and expires
 * with the configured TTL in single-node mode. Single-node entries are local to each instance, so after a datatable or
 * code change other instances show it once their entry expires.
 * <p>
 * Writes, validation and SQL building must keep calling {@link GenericDataService#fillResultsetColumnHeaders(String)},
 * which always reads the database.
 */
@Component
public class DatatableColumnHeaderCache {

    public static final String DATATABLE_COLUMN_HEADERS_CACHE_NAME = "datatableColumnHeaders";

    private final GenericDataService genericDataService;
    private final CacheManager cacheManager;

    public DatatableColumnHeaderCache(final GenericDataService genericDataService,
            @Qualifier("runtimeDelegatingCacheManager") final CacheManager cacheManager) {
        this.genericDataService = genericDataService;
        this.cacheManager = cacheManager;
    }

    /**
     * Returns the column headers of the datatable as an unmodifiable list, shared with other callers when cached. An
     * empty result (no such table) is not cached.
     */
    @Cacheable(cacheNames = DATATABLE_COLUMN_HEADERS_CACHE_NAME, key = "T(org.apache.fineract.infrastructure.dataqueries.service.DatatableColumnHeaderCache).cacheKey(#tableName)", unless = "#result.isEmpty()")
    public List<ResultsetColumnHeaderData> readColumnHeaders(final String tableName) {
        return List.copyOf(genericDataService.fillResultsetColumnHeaders(tableName));
    }

    /**
     * Drops the cached headers of this table for the current tenant. Called on any DDL or registration change of the
     * table.
     * <p>
     * Inside a transaction the entry is evicted now and again after the commit: on PostgreSQL the DDL is transactional,
     * so a concurrent read before the commit still sees the old columns and would cache them again.
     */
    public void evict(final String tableName) {
        final String key = cacheKey(tableName);
        runNowAndAfterCommit(() -> {
            final Cache cache = cacheManager.getCache(DATATABLE_COLUMN_HEADERS_CACHE_NAME);
            if (cache != null) {
                cache.evict(key);
            }
        });
    }

    /**
     * Drops the cached headers of every table, for every tenant. Called on code and code value changes, since the
     * headers of {@code _cd} columns carry the code's values; codes are not tracked per table.
     */
    public void evictAll() {
        runNowAndAfterCommit(() -> {
            final Cache cache = cacheManager.getCache(DATATABLE_COLUMN_HEADERS_CACHE_NAME);
            if (cache != null) {
                cache.clear();
            }
        });
    }

    /** Cache key of a table for the current tenant; fails when there is no tenant in context. */
    public static String cacheKey(final String tableName) {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        if (tenant == null) {
            throw new IllegalStateException("No tenant in context for the column headers of " + tableName);
        }
        return tenant.getTenantIdentifier() + "_" + tableName.toLowerCase(Locale.ROOT);
    }

    private static void runNowAndAfterCommit(final Runnable eviction) {
        eviction.run();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    eviction.run();
                }
            });
        }
    }
}
