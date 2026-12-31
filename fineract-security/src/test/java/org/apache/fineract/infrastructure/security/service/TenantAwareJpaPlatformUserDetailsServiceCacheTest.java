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
package org.apache.fineract.infrastructure.security.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.domain.PlatformUser;
import org.apache.fineract.infrastructure.security.domain.PlatformUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * Runs the user lookup through a real Spring cache, so the cache key is checked.
 */
@SpringJUnitConfig(TenantAwareJpaPlatformUserDetailsServiceCacheTest.TestConfig.class)
class TenantAwareJpaPlatformUserDetailsServiceCacheTest {

    @Configuration
    @EnableCaching
    static class TestConfig {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("usersByUsername");
        }

        @Bean
        PlatformUserRepository platformUserRepository() {
            return mock(PlatformUserRepository.class);
        }

        @Bean
        PlatformUserDetailsService userDetailsService() {
            return new TenantAwareJpaPlatformUserDetailsService();
        }
    }

    private final PlatformUserDetailsService underTest;
    private final PlatformUserRepository repository;

    @Autowired
    TenantAwareJpaPlatformUserDetailsServiceCacheTest(final PlatformUserDetailsService underTest, final PlatformUserRepository repository) {
        this.underTest = underTest;
        this.repository = repository;
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void usersAreCachedPerTenant() {
        final PlatformUser userOfBank = mock(PlatformUser.class);
        final PlatformUser userOfBank2 = mock(PlatformUser.class);
        when(repository.findByUsernameAndDeletedAndEnabled("2clerk", false, true)).thenReturn(userOfBank);
        when(repository.findByUsernameAndDeletedAndEnabled("clerk", false, true)).thenReturn(userOfBank2);

        useTenant("bank2");
        assertThat(underTest.loadUserByUsername("clerk")).isSameAs(userOfBank2);
        useTenant("bank");
        assertThat(underTest.loadUserByUsername("2clerk")).isSameAs(userOfBank);
        assertThat(underTest.loadUserByUsername("2clerk")).isSameAs(userOfBank);

        verify(repository, times(1)).findByUsernameAndDeletedAndEnabled("2clerk", false, true);
    }

    private static void useTenant(final String identifier) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, identifier, identifier, "Asia/Kolkata", null));
    }
}
