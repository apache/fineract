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

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

/**
 * {@link Cache} decorator that executes evictions and clears immediately and, when transaction synchronization is
 * active, repeats them after commit.
 * <p>
 * Immediate eviction keeps reads within the same transaction consistent, while the post-commit eviction removes any
 * stale value that a concurrent read may have reloaded before the transaction committed. Reads and puts are delegated
 * unchanged.
 */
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
        afterCommit(() -> delegate.evict(key));
    }

    @Override
    public boolean evictIfPresent(final Object key) {
        final boolean evicted = delegate.evictIfPresent(key);
        afterCommit(() -> delegate.evict(key));
        return evicted;
    }

    @Override
    public void clear() {
        delegate.clear();
        afterCommit(delegate::clear);
    }

    @Override
    public boolean invalidate() {
        final boolean invalidated = delegate.invalidate();
        afterCommit(delegate::clear);
        return invalidated;
    }

    private static void afterCommit(final Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        }
    }
}
