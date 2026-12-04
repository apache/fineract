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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;

class GenericDataServiceImplColumnHeaderCacheTest {

    private static final String TABLE = "dt_client_extra";

    private JdbcTemplate jdbcTemplate;
    private DatabaseIndependentQueryService queryService;
    private RoutingDataSource dataSource;
    private GenericDataServiceImpl service;
    private final AtomicLong clock = new AtomicLong(1_000_000_000L);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(tenant(1L));
        jdbcTemplate = mock(JdbcTemplate.class);
        queryService = mock(DatabaseIndependentQueryService.class);
        dataSource = mock(RoutingDataSource.class);
        final DatabaseTypeResolver typeResolver = mock(DatabaseTypeResolver.class);
        when(typeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);
        final DatatableKeywordGenerator keywordGenerator = mock(DatatableKeywordGenerator.class);
        when(keywordGenerator.generateUniqueKeyName(anyString(), anyString())).thenReturn("uk_none");
        when(keywordGenerator.generateIndexName(anyString(), anyString())).thenReturn("idx_none");

        // two columns: the client id and a code lookup column, whose code values come from JdbcTemplate
        when(queryService.getTableColumns(any(), eq(TABLE))).thenAnswer(inv -> columns());
        when(queryService.getTableIndexes(any(), eq(TABLE))).thenReturn(List.of());
        when(jdbcTemplate.queryForRowSet(anyString(), eq("Gender"))).thenAnswer(inv -> emptyRowSet());

        service = new GenericDataServiceImpl(jdbcTemplate, dataSource, queryService, keywordGenerator, typeResolver);
        service.nanoClock = clock::get;
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void secondCallForTheSameTable_readsNoMetadataAgain() {
        final List<ResultsetColumnHeaderData> first = service.fillResultsetColumnHeadersForDisplay(TABLE);
        final List<ResultsetColumnHeaderData> second = service.fillResultsetColumnHeadersForDisplay(TABLE);

        assertThat(first).extracting(ResultsetColumnHeaderData::getColumnName).containsExactly("client_id", "Gender_cd_gender");
        assertThat(second).extracting(ResultsetColumnHeaderData::getColumnName).containsExactly("client_id", "Gender_cd_gender");
        verify(queryService, times(1)).getTableColumns(any(), eq(TABLE));
        verify(queryService, times(1)).getTableIndexes(any(), eq(TABLE));
        verify(jdbcTemplate, times(1)).queryForRowSet(anyString(), eq("Gender"));
    }

    @Test
    void evictColumnHeaders_readsAgain() {
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.evictColumnHeaders(TABLE.toUpperCase());
        service.fillResultsetColumnHeadersForDisplay(TABLE);

        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
        verify(jdbcTemplate, times(2)).queryForRowSet(anyString(), eq("Gender"));
    }

    @Test
    void evictAll_readsAgain() {
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.evictAll();
        service.fillResultsetColumnHeadersForDisplay(TABLE);

        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
    }

    @Test
    void afterTheTtl_readsAgain() {
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        clock.addAndGet(TimeUnit.MINUTES.toNanos(5) - 1);
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        verify(queryService, times(1)).getTableColumns(any(), eq(TABLE));

        clock.addAndGet(1);
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
    }

    @Test
    void mutatingAReturnedList_doesNotChangeTheNextResult() {
        final List<ResultsetColumnHeaderData> first = service.fillResultsetColumnHeadersForDisplay(TABLE);
        first.remove(0);
        first.clear();

        final List<ResultsetColumnHeaderData> second = service.fillResultsetColumnHeadersForDisplay(TABLE);
        second.add(second.get(0));

        assertThat(service.fillResultsetColumnHeadersForDisplay(TABLE)).hasSize(2);
    }

    @Test
    void tenantIsPartOfTheKey() {
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        ThreadLocalContextUtil.setTenant(tenant(2L));
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        ThreadLocalContextUtil.setTenant(tenant(1L));
        service.fillResultsetColumnHeadersForDisplay(TABLE);

        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
    }

    @Test
    void noTenantBound_readsEveryTime() {
        ThreadLocalContextUtil.reset();
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.fillResultsetColumnHeadersForDisplay(TABLE);

        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
    }

    @Test
    void uncachedVariant_readsEveryTime_andIgnoresTheDisplayCache() {
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.fillResultsetColumnHeaders(TABLE);
        service.fillResultsetColumnHeaders(TABLE);

        verify(queryService, times(3)).getTableColumns(any(), eq(TABLE));
    }

    @Test
    void evictionDuringARead_theHeadersThatReadPutAreNeverServed() {
        // the first metadata read is overtaken by a datatable DDL eviction before its result reaches the cache
        final AtomicBoolean evictDuringRead = new AtomicBoolean(true);
        when(queryService.getTableColumns(any(), eq(TABLE))).thenAnswer(inv -> {
            if (evictDuringRead.getAndSet(false)) {
                service.evictColumnHeaders(TABLE);
            }
            return columns();
        });

        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));

        // the second read did not overlap an eviction, so it is cached
        service.fillResultsetColumnHeadersForDisplay(TABLE);
        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
    }

    @Test
    void evictAllDuringARead_theHeadersThatReadPutAreNeverServed() {
        final AtomicBoolean evictDuringRead = new AtomicBoolean(true);
        when(queryService.getTableColumns(any(), eq(TABLE))).thenAnswer(inv -> {
            if (evictDuringRead.getAndSet(false)) {
                service.evictAll();
            }
            return columns();
        });

        service.fillResultsetColumnHeadersForDisplay(TABLE);
        service.fillResultsetColumnHeadersForDisplay(TABLE);

        verify(queryService, times(2)).getTableColumns(any(), eq(TABLE));
    }

    private static SqlRowSet columns() {
        final SqlRowSet rs = mock(SqlRowSet.class);
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getString(1)).thenReturn("client_id", "Gender_cd_gender");
        when(rs.getString(2)).thenReturn("NO", "YES");
        when(rs.getString(3)).thenReturn("bigint", "integer");
        when(rs.getLong(4)).thenReturn(0L, 0L);
        when(rs.getString(5)).thenReturn("true", "false");
        return rs;
    }

    private static SqlRowSet emptyRowSet() {
        final SqlRowSet rs = mock(SqlRowSet.class);
        when(rs.next()).thenReturn(false);
        return rs;
    }

    private static FineractPlatformTenant tenant(final Long id) {
        return new FineractPlatformTenant(id, "t" + id, "Tenant " + id, "UTC", null);
    }
}
