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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.jcache.JCacheCacheManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

class PostCommitEvictingCacheTest {

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(new SimpleTestTransactionManager());
    }

    @Test
    void ehCacheManagerWrapsCachesInPostCommitEvictingCache() {
        final FineractProperties.FineractCacheDetails defaultTemplate = new FineractProperties.FineractCacheDetails();
        defaultTemplate.setTtl(Duration.ofMinutes(5));
        defaultTemplate.setMaximumEntries(100);
        final FineractProperties.FineractCache cacheProperties = new FineractProperties.FineractCache();
        cacheProperties.setDefaultTemplate(defaultTemplate);
        final FineractProperties fineractProperties = new FineractProperties();
        fineractProperties.setCache(cacheProperties);

        final CacheConfig cacheConfig = new CacheConfig();
        ReflectionTestUtils.setField(cacheConfig, "fineractProperties", fineractProperties);

        final JCacheCacheManager ehCacheManager = cacheConfig.ehCacheManager();
        ehCacheManager.afterPropertiesSet();

        final Cache cache = ehCacheManager.getCache(GlobalConfigurationRepositoryWrapper.CONFIG_BY_NAME_CACHE_NAME);
        assertThat(ehCacheManager).isInstanceOf(PostCommitEvictingJCacheCacheManager.class);
        assertThat(cache).isInstanceOf(PostCommitEvictingCache.class);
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
    void clearAndInvalidateRunTwiceOnCommitOnceOnRollbackAndOnceWithoutTransaction() {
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
        verify(delegate, times(4)).clear();
        verify(delegate, times(2)).invalidate();

        // Rollback
        transactionTemplate.executeWithoutResult(status -> {
            decorated.clear();
            assertThat(decorated.invalidate()).isTrue();
            status.setRollbackOnly();
        });
        verify(delegate, times(5)).clear();
        verify(delegate, times(3)).invalidate();
    }

    private static final class SimpleTestTransactionManager extends AbstractPlatformTransactionManager {

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            // no-op for in-memory test transaction
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            // no-op for in-memory test transaction
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            // no-op for in-memory test transaction
        }
    }
}
