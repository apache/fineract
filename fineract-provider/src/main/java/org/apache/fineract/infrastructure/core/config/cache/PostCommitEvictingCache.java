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

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

/**
 * {@link Cache} decorator that executes evictions and clears immediately and, when transaction synchronization is
 * active, repeats them in {@link TransactionSynchronization#afterCompletion(int)}.
 * <p>
 * Immediate eviction keeps reads within the same transaction consistent, while repeating the eviction or clear after
 * transaction completion reduces the window where a concurrent read before commit—or an in-transaction read before a
 * rollback—leaves a stale or uncommitted value cached. Because a concurrent read that loaded a value before commit and
 * writes it to the cache after {@code afterCompletion} can still populate a stale entry, the configured cache TTL
 * remains the backstop.
 * <p>
 * Only one synchronization is registered per cache and transaction. {@link #evictIfPresent(Object)} is repeated as
 * {@link #evict(Object)} and {@link #invalidate()} is repeated as {@link #clear()} after completion. Reads and puts are
 * delegated unchanged.
 */
@Slf4j
class PostCommitEvictingCache implements Cache {

    private final Cache delegate;

    PostCommitEvictingCache(final Cache delegate) {
        Assert.notNull(delegate, "Delegate Cache must not be null");
        this.delegate = delegate;
    }

    @Override
    public String getName() {
        return delegate.getName();
    }

    @Override
    public Object getNativeCache() {
        return delegate.getNativeCache();
    }

    @Override
    public @Nullable ValueWrapper get(final Object key) {
        return delegate.get(key);
    }

    @Override
    public <T> @Nullable T get(final Object key, final @Nullable Class<T> type) {
        return delegate.get(key, type);
    }

    @Override
    public <T> @Nullable T get(final Object key, final Callable<T> valueLoader) {
        return delegate.get(key, valueLoader);
    }

    @Override
    public @Nullable CompletableFuture<?> retrieve(final Object key) {
        return delegate.retrieve(key);
    }

    @Override
    public <T> CompletableFuture<T> retrieve(final Object key, final Supplier<CompletableFuture<T>> valueLoader) {
        return delegate.retrieve(key, valueLoader);
    }

    @Override
    public void put(final Object key, final @Nullable Object value) {
        delegate.put(key, value);
    }

    @Override
    public @Nullable ValueWrapper putIfAbsent(final Object key, final @Nullable Object value) {
        return delegate.putIfAbsent(key, value);
    }

    @Override
    public void evict(final Object key) {
        delegate.evict(key);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            getOrRegisterPendingEvictions().addKey(key);
        }
    }

    @Override
    public boolean evictIfPresent(final Object key) {
        final boolean evicted = delegate.evictIfPresent(key);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            getOrRegisterPendingEvictions().addKey(key);
        }
        return evicted;
    }

    @Override
    public void clear() {
        delegate.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            getOrRegisterPendingEvictions().markClearAll();
        }
    }

    @Override
    public boolean invalidate() {
        final boolean invalidated = delegate.invalidate();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            getOrRegisterPendingEvictions().markClearAll();
        }
        return invalidated;
    }

    private PendingEvictions getOrRegisterPendingEvictions() {
        PendingEvictions pendingEvictions = (PendingEvictions) TransactionSynchronizationManager.getResource(this);
        if (pendingEvictions == null) {
            pendingEvictions = new PendingEvictions(this, delegate);
            TransactionSynchronizationManager.bindResource(this, pendingEvictions);
            TransactionSynchronizationManager.registerSynchronization(pendingEvictions);
        }
        return pendingEvictions;
    }

    private static final class PendingEvictions implements TransactionSynchronization {

        private final Object resourceKey;
        private final Cache delegate;
        private final Set<Object> keys = new LinkedHashSet<>();
        private boolean clearAll;

        private PendingEvictions(final Object resourceKey, final Cache delegate) {
            this.resourceKey = resourceKey;
            this.delegate = delegate;
        }

        private void addKey(final Object key) {
            if (!clearAll) {
                keys.add(key);
            }
        }

        private void markClearAll() {
            clearAll = true;
            keys.clear();
        }

        @Override
        public void suspend() {
            TransactionSynchronizationManager.unbindResourceIfPossible(resourceKey);
        }

        @Override
        public void resume() {
            TransactionSynchronizationManager.bindResource(resourceKey, this);
        }

        @Override
        public void afterCompletion(final int status) {
            try {
                if (clearAll) {
                    try {
                        delegate.clear();
                    } catch (final RuntimeException ex) {
                        log.warn("Failed to clear cache '{}' after transaction completion", delegate.getName(), ex);
                    }
                } else {
                    for (final Object key : keys) {
                        try {
                            delegate.evict(key);
                        } catch (final RuntimeException ex) {
                            log.warn("Failed to evict cache '{}' after transaction completion", delegate.getName(), ex);
                        }
                    }
                }
            } finally {
                TransactionSynchronizationManager.unbindResourceIfPossible(resourceKey);
            }
        }
    }
}
