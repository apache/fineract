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
package org.apache.fineract.infrastructure.security.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.AuthTenantDetailsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;

class TenantAwareAuthenticationFilterTest {

    private final BearerTokenResolver resolver = mock(BearerTokenResolver.class);
    private final AuthTenantDetailsService tenantDetailsService = mock(AuthTenantDetailsService.class);
    private final FilterChain chain = mock(FilterChain.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/journalentries");
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final TenantAwareAuthenticationFilter filter = new TenantAwareAuthenticationFilter(resolver, tenantDetailsService);

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void downstreamExceptionPropagatesWithoutRunningTheRequestAgain() throws Exception {
        request.addParameter("tenantId", "default");
        when(tenantDetailsService.loadTenantById("default", false)).thenReturn(mock(FineractPlatformTenant.class));
        final RuntimeException failure = new NumberFormatException("downstream");
        doThrow(failure).when(chain).doFilter(any(), any());

        assertThatThrownBy(() -> filter.doFilter(request, response, chain)).isSameAs(failure);

        verify(chain, times(1)).doFilter(any(), any());
        assertThat(ThreadLocalContextUtil.getTenant()).isNull();
    }

    @Test
    void requestContinuesOnceWhenTheTokenCannotBeParsed() throws Exception {
        when(resolver.resolve(request)).thenReturn("not-a-jwt");

        filter.doFilter(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
    }
}
