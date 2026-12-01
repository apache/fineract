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
package org.apache.fineract.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.notification.domain.NotificationMapperRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class NotificationReadPlatformServiceImplTest {

    private static final FineractPlatformTenant TENANT = new FineractPlatformTenant(1L, "default", "Default", "UTC", null);

    private NotificationMapperRepository repository;
    private NotificationReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(TENANT);
        repository = mock(NotificationMapperRepository.class);
        service = new NotificationReadPlatformServiceImpl(mock(PlatformSecurityContext.class), repository);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void unreadCheckFetchesAtMostOneRow() {
        NotificationMapperRepository real = mock(NotificationMapperRepository.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        when(real.findUnreadNotificationMapperIds(eq(7L), any(Pageable.class))).thenReturn(List.of(42L));
        when(real.findUnreadNotificationMapperIds(eq(8L), any(Pageable.class))).thenReturn(List.of());

        assertThat(real.hasUnreadNotifications(7L)).isTrue();
        assertThat(real.hasUnreadNotifications(8L)).isFalse();
        verify(real).findUnreadNotificationMapperIds(7L, PageRequest.of(0, 1));
    }

    @Test
    void repeatedChecksWithinTheSameSecondHitTheDatabaseOnce() {
        when(repository.hasUnreadNotifications(5L)).thenReturn(true);

        assertThat(service.hasUnreadNotifications(5L)).isTrue();
        assertThat(service.hasUnreadNotifications(5L)).isTrue();

        verify(repository, times(1)).hasUnreadNotifications(5L);
    }

    @Test
    void usersAreCachedSeparately() {
        when(repository.hasUnreadNotifications(1L)).thenReturn(true);
        when(repository.hasUnreadNotifications(2L)).thenReturn(false);

        assertThat(service.hasUnreadNotifications(1L)).isTrue();
        assertThat(service.hasUnreadNotifications(2L)).isFalse();
    }

    @Test
    void concurrentRequestThreadsDoNotCorruptTheCache() throws Exception {
        when(repository.hasUnreadNotifications(anyLong())).thenAnswer(inv -> ((Long) inv.getArgument(0)) % 2 == 0);
        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            List<Callable<Boolean>> calls = new ArrayList<>();
            for (long user = 0; user < 2000; user++) {
                final long id = user;
                calls.add(() -> {
                    ThreadLocalContextUtil.setTenant(TENANT);
                    try {
                        return service.hasUnreadNotifications(id) == (id % 2 == 0);
                    } finally {
                        ThreadLocalContextUtil.reset();
                    }
                });
            }
            for (Future<Boolean> result : pool.invokeAll(calls)) {
                assertThat(result.get()).isTrue();
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
