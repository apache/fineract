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
package org.apache.fineract.infrastructure.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.TenantAuthenticationDetails;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;

class AuthorizationServerConfigSignInTest {

    private final AuthorizationServerConfig config = new AuthorizationServerConfig();

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void signInDetailsCarryTheTenantOfTheRequestAndNoPassword() {
        ThreadLocalContextUtil.setTenant(FineractPlatformTenant.builder().tenantIdentifier("default").build());
        final MockHttpServletRequest request = signIn("other");

        final TenantAuthenticationDetails details = config.tenantAuthDetailsSource().buildDetails(request);

        assertThat(details.getTenantId()).isEqualTo("default");
        assertThat(details.getUserName()).isEqualTo("mifos");
        assertThat(details.toString()).doesNotContain("Secret#1");
    }

    @Test
    void signInDetailsHaveNoTenantWhenTheRequestHasNone() {
        final TenantAuthenticationDetails details = config.tenantAuthDetailsSource().buildDetails(signIn("other"));

        assertThat(details.getTenantId()).isNull();
    }

    @Test
    void tokenCarriesTheTenantOfTheSignIn() {
        final AppUser user = mock(AppUser.class);
        when(user.getRoles()).thenReturn(Set.of());
        final JwtClaimsSet.Builder claims = JwtClaimsSet.builder();

        config.tokenCustomizer().customize(context(user, new TenantAuthenticationDetails("mifos", "default"), claims));

        assertThat(claims.build().getClaimAsString("tenant")).isEqualTo("default");
    }

    @Test
    void noTokenIsIssuedWithoutTheTenantOfTheSignIn() {
        final JwtEncodingContext context = context(mock(AppUser.class), new TenantAuthenticationDetails("mifos", null),
                JwtClaimsSet.builder());

        assertThatThrownBy(() -> config.tokenCustomizer().customize(context)).isInstanceOf(OAuth2AuthenticationException.class);
    }

    private static MockHttpServletRequest signIn(final String tenantParameter) {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login");
        request.addParameter("username", "mifos");
        request.addParameter("password", "Secret#1"); // NOSONAR
        request.addParameter("tenantId", tenantParameter);
        return request;
    }

    private static JwtEncodingContext context(final AppUser user, final TenantAuthenticationDetails details,
            final JwtClaimsSet.Builder claims) {
        final UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of());
        authentication.setDetails(details);
        return JwtEncodingContext.with(JwsHeader.with(SignatureAlgorithm.RS256), claims).principal(authentication).build();
    }
}
