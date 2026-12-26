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

import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class StatelessApiFilterTest {

    private final StatelessApiFilter filter = new StatelessApiFilter();
    private final AtomicReference<Authentication> seen = new AtomicReference<>();
    private final FilterChain chain = (req, res) -> seen.set(SecurityContextHolder.getContext().getAuthentication());

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sessionAuthenticationIsDroppedOnTheApi() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(signedInUser());

        filter.doFilter(apiRequest(), new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isNull();
    }

    @Test
    void bearerTokenAuthenticationIsKeptOnTheApi() throws Exception {
        final Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("mifos").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).build();
        final JwtAuthenticationToken token = new JwtAuthenticationToken(jwt);
        SecurityContextHolder.getContext().setAuthentication(token);

        filter.doFilter(apiRequest(), new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isSameAs(token);
    }

    @Test
    void sessionAuthenticationIsKeptOutsideTheApi() throws Exception {
        final Authentication user = signedInUser();
        SecurityContextHolder.getContext().setAuthentication(user);
        final MockHttpServletRequest authorize = new MockHttpServletRequest("GET", "/fineract-provider/oauth2/authorize");
        authorize.setContextPath("/fineract-provider");

        filter.doFilter(authorize, new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isSameAs(user);
    }

    private static MockHttpServletRequest apiRequest() {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/fineract-provider/api/v1/clients/1");
        request.setContextPath("/fineract-provider");
        return request;
    }

    private static Authentication signedInUser() {
        return UsernamePasswordAuthenticationToken.authenticated("mifos", null, List.of(new SimpleGrantedAuthority("ALL_FUNCTIONS")));
    }
}
