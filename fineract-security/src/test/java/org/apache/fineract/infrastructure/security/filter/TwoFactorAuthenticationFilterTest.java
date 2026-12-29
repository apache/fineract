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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.FineractJwtAuthenticationToken;
import org.apache.fineract.infrastructure.security.data.TenantAuthenticationDetails;
import org.apache.fineract.infrastructure.security.domain.TFAccessToken;
import org.apache.fineract.infrastructure.security.service.AuthTenantDetailsService;
import org.apache.fineract.infrastructure.security.service.TwoFactorService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;

class TwoFactorAuthenticationFilterTest {

    private final TwoFactorService twoFactorService = mock(TwoFactorService.class);
    private final AppUser user = mock(AppUser.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/offices");
    private final TwoFactorAuthenticationFilter filter = new TwoFactorAuthenticationFilter(twoFactorService);

    @BeforeEach
    void setUp() {
        final TFAccessToken accessToken = mock(TFAccessToken.class);
        when(accessToken.isValid()).thenReturn(true);
        when(twoFactorService.fetchAccessTokenForUser(user, "code")).thenReturn(accessToken);
        when(user.getUsername()).thenReturn("user");
        request.addHeader("Fineract-Platform-TFA-Token", "code");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        SecurityContextHolder.clearContext();
    }

    @Test
    void sessionKeepsItsDetails() throws Exception {
        assertDetailsAreKept(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @Test
    void bearerTokenKeepsItsDetails() throws Exception {
        final Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("user").build();
        assertDetailsAreKept(new FineractJwtAuthenticationToken(jwt, List.of(), user));
    }

    @Test
    void sessionKeepsItsTenantOnTheNextRequest() throws Exception {
        final var login = new UsernamePasswordAuthenticationToken(user, null, List.of());
        login.setDetails(new TenantAuthenticationDetails("user", "first"));
        SecurityContextHolder.getContext().setAuthentication(login);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        final FineractPlatformTenant tenant = mock(FineractPlatformTenant.class);
        when(tenant.getTenantIdentifier()).thenReturn("first");
        final AuthTenantDetailsService tenantDetailsService = mock(AuthTenantDetailsService.class);
        when(tenantDetailsService.loadTenantById(anyString(), eq(false))).thenReturn(tenant);
        request.addParameter("tenantId", "first");
        final MockHttpServletResponse response = new MockHttpServletResponse();
        final AtomicReference<String> seen = new AtomicReference<>();
        new TenantAwareAuthenticationFilter(mock(BearerTokenResolver.class), tenantDetailsService, mock(JwtDecoder.class)).doFilter(request,
                response, (req, res) -> seen.set(ThreadLocalContextUtil.getTenant().getTenantIdentifier()));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(seen.get()).isEqualTo("first");
    }

    private void assertDetailsAreKept(AbstractAuthenticationToken authentication) throws Exception {
        final Object details = new Object();
        authentication.setDetails(details);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        final Authentication updated = SecurityContextHolder.getContext().getAuthentication();
        assertThat(updated).isNotSameAs(authentication);
        assertThat(updated.getDetails()).isSameAs(details);
        assertThat(updated.getAuthorities()).extracting(GrantedAuthority::getAuthority).contains("TWOFACTOR_AUTHENTICATED");
    }
}
