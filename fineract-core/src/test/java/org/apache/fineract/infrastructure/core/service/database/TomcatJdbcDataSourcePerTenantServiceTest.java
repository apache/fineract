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
package org.apache.fineract.infrastructure.core.service.database;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import javax.sql.DataSource;
import org.apache.fineract.infrastructure.configuration.service.MoneyHelperInitializationService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.tenant.TenantDetailsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TomcatJdbcDataSourcePerTenantServiceTest {

    @Mock
    private DataSource tenantStoreDataSource;
    @Mock
    private DataSource tenantDataSource;
    @Mock
    private TenantDetailsService tenantDetailsService;
    @Mock
    private DataSourcePerTenantServiceFactory dataSourceFactory;
    @Mock
    private MoneyHelperInitializationService moneyHelperInitializationService;

    private TomcatJdbcDataSourcePerTenantService service;

    @BeforeEach
    void setUp() {
        service = new TomcatJdbcDataSourcePerTenantService(tenantStoreDataSource, tenantDetailsService, dataSourceFactory);
        ReflectionTestUtils.setField(service, "moneyHelperInitializationService", moneyHelperInitializationService);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void returnsTheTenantStoreDataSourceWithoutATenant() {
        assertSame(tenantStoreDataSource, service.retrieveDataSource());

        verifyNoInteractions(dataSourceFactory, moneyHelperInitializationService);
    }

    @Test
    void doesNotInitializeRoundingModeOfAnInitializedTenant() {
        FineractPlatformTenant tenant = tenant("initialized-tenant", 987_651L);
        when(dataSourceFactory.createNewDataSourceFor(any(), any())).thenReturn(tenantDataSource);
        when(moneyHelperInitializationService.isTenantInitialized(tenant)).thenReturn(true);

        assertSame(tenantDataSource, service.retrieveDataSource());

        verify(moneyHelperInitializationService, never()).initializeTenantRoundingMode(tenant);
    }

    @Test
    void retriesRoundingModeInitializationAfterAFailedAttempt() {
        FineractPlatformTenant tenant = tenant("late-tenant", 987_652L);
        when(dataSourceFactory.createNewDataSourceFor(any(), any())).thenReturn(tenantDataSource);
        when(moneyHelperInitializationService.isTenantInitialized(tenant)).thenReturn(false);
        RuntimeException failure = new RuntimeException("database not reachable");
        doThrow(failure).doNothing().when(moneyHelperInitializationService).initializeTenantRoundingMode(tenant);

        assertSame(failure, assertThrows(RuntimeException.class, service::retrieveDataSource));
        assertSame(tenantDataSource, service.retrieveDataSource());

        verify(moneyHelperInitializationService, times(2)).initializeTenantRoundingMode(tenant);
    }

    private static FineractPlatformTenant tenant(String identifier, long connectionId) {
        FineractPlatformTenant tenant = new FineractPlatformTenant(connectionId, identifier, identifier, "UTC",
                FineractPlatformTenantConnection.builder().connectionId(connectionId).build());
        ThreadLocalContextUtil.setTenant(tenant);
        return tenant;
    }
}
