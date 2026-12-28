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
package org.apache.fineract.infrastructure.core.config.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

class PostCommitEvictingCacheTest {

    private TransactionTemplate transactionTemplate;
    private SuspendingManager suspendingManager;

    @BeforeEach
    void setUp() {
        suspendingManager = new SuspendingManager();
        transactionTemplate = new TransactionTemplate(suspendingManager);
    }

    @Test
    void decorateCacheWrapsCacheInPostCommitEvictingCache() {
        final PostCommitEvictingJCacheCacheManager manager = new PostCommitEvictingJCacheCacheManager();
        final Cache delegate = mock(Cache.class);

        final Cache decorated = manager.decorateCache(delegate);

        assertThat(decorated).isInstanceOf(PostCommitEvictingCache.class);
    }

    @Test
    void evictAndEvictIfPresentRunTwiceOnCommitOnceOnRollbackAndOnceWithoutTransaction() {
        final Cache delegate = mock(Cache.class);
        when(delegate.evictIfPresent("k2")).thenReturn(true);
        final Cache decorated = new PostCommitEvictingCache(delegate);

        // No transaction
        decorated.evict("k0");
        assertThat(decorated.evictIfPresent("k2")).isTrue();
        verify(delegate, times(1)).evict("k0");
        verify(delegate, times(1)).evictIfPresent("k2");

        // Commit
        transactionTemplate.executeWithoutResult(status -> {
            decorated.evict("k1");
            assertThat(decorated.evictIfPresent("k2")).isTrue();
        });
        verify(delegate, times(2)).evict("k1");
        verify(delegate, times(2)).evictIfPresent("k2");
        verify(delegate, times(1)).evict("k2");

        // Rollback
        transactionTemplate.executeWithoutResult(status -> {
            decorated.evict("k3");
            assertThat(decorated.evictIfPresent("k2")).isTrue();
            status.setRollbackOnly();
        });
        verify(delegate, times(1)).evict("k3");
        verify(delegate, times(3)).evictIfPresent("k2");
        verify(delegate, times(1)).evict("k2");
    }

    @Test
    void clearAndInvalidateRunOnCommitOnceOnRollbackAndOnceWithoutTransaction() {
        final Cache delegate = mock(Cache.class);
        when(delegate.invalidate()).thenReturn(true);
        final Cache decorated = new PostCommitEvictingCache(delegate);

        // No transaction
        decorated.clear();
        assertThat(decorated.invalidate()).isTrue();
        verify(delegate, times(1)).clear();
        verify(delegate, times(1)).invalidate();

        // Commit
        transactionTemplate.executeWithoutResult(status -> {
            decorated.clear();
            assertThat(decorated.invalidate()).isTrue();
        });
        verify(delegate, times(3)).clear();
        verify(delegate, times(2)).invalidate();

        // Rollback
        transactionTemplate.executeWithoutResult(status -> {
            decorated.clear();
            assertThat(decorated.invalidate()).isTrue();
            status.setRollbackOnly();
        });
        verify(delegate, times(4)).clear();
        verify(delegate, times(3)).invalidate();
    }

    @Test
    void multipleEvictionsInOneTransactionShareSingleSynchronization() {
        final Cache delegate = mock(Cache.class);
        final Cache decorated = new PostCommitEvictingCache(delegate);

        transactionTemplate.executeWithoutResult(status -> {
            decorated.evict("k1");
            decorated.evict("k1");
            decorated.evict("k2");
            assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
        });
        verify(delegate, times(3)).evict("k1");
        verify(delegate, times(2)).evict("k2");

        transactionTemplate.executeWithoutResult(status -> {
            decorated.evict("k3");
            decorated.clear();
            assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
        });
        verify(delegate, times(1)).evict("k3");
        verify(delegate, times(2)).clear();
    }

    @Test
    void exceptionDuringAfterCommitIsCaughtAndLogged() {
        final Cache delegate = mock(Cache.class);
        doNothing().doThrow(new IllegalStateException("cache failure")).when(delegate).evict("k1");
        final Cache decorated = new PostCommitEvictingCache(delegate);

        transactionTemplate.executeWithoutResult(status -> decorated.evict("k1"));

        verify(delegate, times(2)).evict("k1");
    }

    @Test
    void innerRequiresNewCommitRepeatsItsEviction() {
        final Cache delegate = mock(Cache.class);
        final PostCommitEvictingCache cache = new PostCommitEvictingCache(delegate);
        final TransactionTemplate inner = new TransactionTemplate(suspendingManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(o -> {
            cache.evict("outer");
            inner.executeWithoutResult(i -> cache.evict("inner"));
            verify(delegate, times(2)).evict("inner");
            o.setRollbackOnly();
        });
        verify(delegate, times(1)).evict("outer");
    }

    @Test
    void outerTransactionKeepsSingleSynchronizationAcrossRequiresNew() {
        final Cache delegate = mock(Cache.class);
        final PostCommitEvictingCache cache = new PostCommitEvictingCache(delegate);
        final TransactionTemplate inner = new TransactionTemplate(suspendingManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(o -> {
            cache.evict("before");
            inner.executeWithoutResult(i -> cache.evict("inner"));
            cache.evict("after");
            assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
        });
        verify(delegate, times(2)).evict("before");
        verify(delegate, times(2)).evict("inner");
        verify(delegate, times(2)).evict("after");
    }

    /** Supports suspension, as the JPA and JDBC transaction managers do. */
    static final class SuspendingManager extends AbstractPlatformTransactionManager {

        private int depth;

        @Override
        protected Object doGetTransaction() {
            return depth;
        }

        @Override
        protected boolean isExistingTransaction(final Object transaction) {
            return depth > 0;
        }

        @Override
        protected void doBegin(final Object transaction, final TransactionDefinition definition) {
            depth++;
        }

        @Override
        protected Object doSuspend(final Object transaction) {
            return depth;
        }

        @Override
        protected void doResume(final Object transaction, final Object suspendedResources) {}

        @Override
        protected void doCommit(final DefaultTransactionStatus status) {}

        @Override
        protected void doRollback(final DefaultTransactionStatus status) {}

        @Override
        protected void doCleanupAfterCompletion(final Object transaction) {
            depth--;
        }
    }
}
