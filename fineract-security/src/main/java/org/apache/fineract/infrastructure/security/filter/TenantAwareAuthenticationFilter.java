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

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.AuthTenantDetailsService;
import org.jspecify.annotations.NonNull;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sets the tenant of the request: from the {@code tenantId} parameter on the sign-in and OAuth2 endpoints, otherwise
 * from the decoded bearer token, or from the parameter when there is no token.
 */
@RequiredArgsConstructor
public class TenantAwareAuthenticationFilter extends OncePerRequestFilter {

    static final String TENANT_CLAIM = "tenant";

    private final BearerTokenResolver resolver;
    private final AuthTenantDetailsService tenantDetailsService;
    private final JwtDecoder jwtDecoder;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        try {
            final String tenantId = resolveTenantId(request);
            if (tenantId != null) {
                ThreadLocalContextUtil.setTenant(tenantDetailsService.loadTenantById(tenantId, false));
            }
        } catch (DataAccessResourceFailureException | CannotCreateTransactionException | TransientDataAccessResourceException e) {
            ThreadLocalContextUtil.reset();
            throw e; // the database is down: let DatabaseUnavailableFilter answer 503
        } catch (Exception e) {
            // don't block; real auth will fail later if token is bad
            logger.debug("Could not resolve the tenant of the request", e);
        }
        // Outside the try above, so that an exception thrown further down the chain propagates instead of running the
        // request a second time
        try {
            filterChain.doFilter(request, response);
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    private String resolveTenantId(final HttpServletRequest request) {
        if (isSignInEndpoint(request)) {
            return request.getParameter("tenantId");
        }
        final String token = resolver.resolve(request);
        if (token == null) {
            return request.getParameter("tenantId");
        }
        try {
            return jwtDecoder.decode(token).getClaimAsString(TENANT_CLAIM);
        } catch (JwtException e) {
            logger.debug("The bearer token was refused, the request continues without a tenant", e);
            return null;
        }
    }

    static boolean isSignInEndpoint(final HttpServletRequest request) {
        final String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals("/login") || path.startsWith("/oauth2/");
    }
}
