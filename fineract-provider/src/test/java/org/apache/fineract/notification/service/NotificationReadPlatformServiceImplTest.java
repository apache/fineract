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
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.notification.domain.NotificationMapperRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class NotificationReadPlatformServiceImplTest {

    private static final FineractPlatformTenant TENANT = new FineractPlatformTenant(1L, "default", "Default", "UTC", null);

    private NotificationMapperRepository repository;
    private PlatformSecurityContext context;
    private NotificationReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(TENANT);
        repository = mock(NotificationMapperRepository.class);
        context = mock(PlatformSecurityContext.class);
        service = new NotificationReadPlatformServiceImpl(context, repository);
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
    void answerIsReusedWithinTheThirtySecondWindow() {
        when(repository.hasUnreadNotifications(5L)).thenReturn(true);

        assertThat(NotificationReadPlatformServiceImpl.UNREAD_CHECK_CACHE_SECONDS).isEqualTo(30L);
        for (int i = 0; i < 5; i++) {
            assertThat(service.hasUnreadNotifications(5L)).isTrue();
        }

        verify(repository, times(1)).hasUnreadNotifications(5L);
    }

    @Test
    void markingNotificationsReadEvictsTheUsersCachedAnswer() {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(5L);
        when(context.authenticatedUser()).thenReturn(user);
        when(repository.hasUnreadNotifications(5L)).thenReturn(true, false);
        when(repository.hasUnreadNotifications(6L)).thenReturn(true);

        assertThat(service.hasUnreadNotifications(5L)).isTrue();
        assertThat(service.hasUnreadNotifications(6L)).isTrue();
        service.updateNotificationReadStatus();

        assertThat(service.hasUnreadNotifications(5L)).isFalse();
        assertThat(service.hasUnreadNotifications(6L)).isTrue();
        verify(repository).markUnreadNotificationsAsRead(5L);
        verify(repository, times(2)).hasUnreadNotifications(5L);
        verify(repository, times(1)).hasUnreadNotifications(6L);
    }

    @Test
    void aPollThatQueriedBeforeTheMarkReadCannotCacheItsStaleAnswer() {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(5L);
        when(context.authenticatedUser()).thenReturn(user);
        // The poll's query reads "unread"; while it runs, the user marks everything read, then the poll stores its
        // answer.
        final AtomicBoolean markReadDuringQuery = new AtomicBoolean(true);
        when(repository.hasUnreadNotifications(5L)).thenAnswer(inv -> {
            if (markReadDuringQuery.getAndSet(false)) {
                service.updateNotificationReadStatus();
                return true;
            }
            return false;
        });

        assertThat(service.hasUnreadNotifications(5L)).isTrue();

        assertThat(service.hasUnreadNotifications(5L)).isFalse();
        verify(repository, times(2)).hasUnreadNotifications(5L);
    }

    @Test
    void markReadInsideATransaction_invalidatesAgainAfterCommit() {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(5L);
        when(context.authenticatedUser()).thenReturn(user);
        // until the commit, the update is not visible: a poll in between still reads "unread"
        when(repository.hasUnreadNotifications(5L)).thenReturn(true, false);

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.updateNotificationReadStatus();
            assertThat(service.hasUnreadNotifications(5L)).isTrue();

            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertThat(service.hasUnreadNotifications(5L)).isFalse();
        verify(repository, times(2)).hasUnreadNotifications(5L);
    }

    @Test
    void markReadInOneTenantDoesNotEvictTheSameUserIdInAnother() {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(5L);
        when(context.authenticatedUser()).thenReturn(user);
        when(repository.hasUnreadNotifications(5L)).thenReturn(true);

        service.hasUnreadNotifications(5L);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(77L, "other", "Other", "UTC", null));
        service.updateNotificationReadStatus();
        ThreadLocalContextUtil.setTenant(TENANT);
        service.hasUnreadNotifications(5L);

        verify(repository, times(1)).hasUnreadNotifications(5L);
    }

    @Test
    void markingReadBeforeAnyCheckDoesNotFail() {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(9L);
        when(context.authenticatedUser()).thenReturn(user);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(77L, "other", "Other", "UTC", null));

        service.updateNotificationReadStatus();

        verify(repository).markUnreadNotificationsAsRead(9L);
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

    @Test
    void staleEntriesAreSweptSoTheCacheDoesNotHoldEveryUserForever() {
        ClockedService clocked = new ClockedService(context, repository);
        when(repository.hasUnreadNotifications(anyLong())).thenReturn(true);

        for (long user = 1; user <= 50; user++) {
            clocked.hasUnreadNotifications(user);
        }
        assertThat(clocked.cachedEntryCount()).isEqualTo(50);

        // none of those fifty users comes back; the next check by someone else sweeps them
        clocked.advanceSeconds(NotificationReadPlatformServiceImpl.ENTRY_RETENTION_SECONDS + 1);
        clocked.hasUnreadNotifications(99L);

        assertThat(clocked.cachedEntryCount()).isEqualTo(1);
    }

    @Test
    void theEntryLeftBehindByAMarkReadIsSweptToo() {
        ClockedService clocked = new ClockedService(context, repository);
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(5L);
        when(context.authenticatedUser()).thenReturn(user);
        when(repository.hasUnreadNotifications(anyLong())).thenReturn(true);

        clocked.hasUnreadNotifications(5L);
        clocked.updateNotificationReadStatus();
        assertThat(clocked.cachedEntryCount()).isEqualTo(1);

        clocked.advanceSeconds(NotificationReadPlatformServiceImpl.ENTRY_RETENTION_SECONDS + 1);
        clocked.hasUnreadNotifications(99L);

        assertThat(clocked.cachedEntryCount()).isEqualTo(1);
    }

    @Test
    void aUserWhoKeepsCheckingIsNotSwept() {
        ClockedService clocked = new ClockedService(context, repository);
        when(repository.hasUnreadNotifications(anyLong())).thenReturn(true);

        clocked.hasUnreadNotifications(1L);
        clocked.hasUnreadNotifications(2L);

        clocked.advanceSeconds(300L);
        clocked.hasUnreadNotifications(1L);
        clocked.advanceSeconds(400L);
        // user 1 was written 400s ago and stays; user 2 was written 700s ago and goes
        clocked.hasUnreadNotifications(3L);

        assertThat(clocked.cachedEntryCount()).isEqualTo(2);
    }

    @Test
    void sweepingAUserDoesNotLoseTheAnswerOfAnotherStillWithinTheWindow() {
        ClockedService clocked = new ClockedService(context, repository);
        when(repository.hasUnreadNotifications(1L)).thenReturn(true);
        when(repository.hasUnreadNotifications(2L)).thenReturn(false);

        clocked.hasUnreadNotifications(2L);
        clocked.advanceSeconds(NotificationReadPlatformServiceImpl.ENTRY_RETENTION_SECONDS + 1);
        clocked.hasUnreadNotifications(1L);
        assertThat(clocked.hasUnreadNotifications(1L)).isTrue();

        verify(repository, times(1)).hasUnreadNotifications(1L);
    }

    /** The service with a clock the test moves, so the sweep can be driven without waiting. */
    private static final class ClockedService extends NotificationReadPlatformServiceImpl {

        private long currentSeconds = 1_700_000_000L;

        private ClockedService(PlatformSecurityContext context, NotificationMapperRepository repository) {
            super(context, repository);
        }

        private void advanceSeconds(final long seconds) {
            currentSeconds += seconds;
        }

        @Override
        long nowSeconds() {
            return currentSeconds;
        }
    }
}
