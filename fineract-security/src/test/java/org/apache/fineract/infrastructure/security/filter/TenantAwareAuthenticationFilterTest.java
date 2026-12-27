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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.TenantAuthenticationDetails;
import org.apache.fineract.infrastructure.security.service.AuthTenantDetailsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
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
        SecurityContextHolder.clearContext();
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
    void sessionUsesTheTenantOfItsLogin() throws Exception {
        logIn(new TenantAuthenticationDetails("user", "first", null));

        assertThat(tenantOfTheRequest()).isEqualTo("first");
        request.addParameter("tenantId", "first");
        assertThat(tenantOfTheRequest()).isEqualTo("first");
    }

    @Test
    void sessionRefusesAnotherTenant() throws Exception {
        logIn(new TenantAuthenticationDetails("user", "first", null));
        request.addParameter("tenantId", "second");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("error.msg.session.tenant.mismatch");
        verifyNoInteractions(chain, tenantDetailsService);
    }

    @Test
    void sessionWithoutATenantRefusesTheParameter() throws Exception {
        logIn(null);
        request.addParameter("tenantId", "second");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        verifyNoInteractions(chain, tenantDetailsService);
    }

    @Test
    void loginUsesTheTenantOfTheForm() throws Exception {
        request.setRequestURI("/login");
        request.addParameter("tenantId", "second");
        when(resolver.resolve(request)).thenReturn(tokenFor("first"));
        logIn(new TenantAuthenticationDetails("user", "first", null));

        assertThat(tenantOfTheRequest()).isEqualTo("second");
    }

    @Test
    void tokenUsesTheTenantOfItsClaims() throws Exception {
        request.addParameter("tenantId", "second");
        when(resolver.resolve(request)).thenReturn(tokenFor("first"));

        assertThat(tenantOfTheRequest()).isEqualTo("first");
    }

    @Test
    void requestWithoutLoginUsesTheParameter() throws Exception {
        request.addParameter("tenantId", "second");

        assertThat(tenantOfTheRequest()).isEqualTo("second");
    }

    private static void logIn(TenantAuthenticationDetails details) {
        final var authentication = new TestingAuthenticationToken("user", null, "ALL_FUNCTIONS");
        authentication.setDetails(details);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private static String tokenFor(String tenantId) {
        return new PlainJWT(new JWTClaimsSet.Builder().claim("tenant", tenantId).build()).serialize();
    }

    /** Runs the filter and returns the tenant that the rest of the chain sees. */
    private String tenantOfTheRequest() throws Exception {
        when(tenantDetailsService.loadTenantById(anyString(), eq(false))).thenAnswer(call -> {
            final FineractPlatformTenant tenant = mock(FineractPlatformTenant.class);
            when(tenant.getTenantIdentifier()).thenReturn(call.getArgument(0));
            return tenant;
        });
        final AtomicReference<String> seen = new AtomicReference<>();
        filter.doFilter(request, response, (req, res) -> seen.set(ThreadLocalContextUtil.getTenant().getTenantIdentifier()));
        return seen.get();
    }

    @Test
    void requestContinuesOnceWhenTheTokenCannotBeParsed() throws Exception {
        when(resolver.resolve(request)).thenReturn("not-a-jwt");

        filter.doFilter(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
    }
}
