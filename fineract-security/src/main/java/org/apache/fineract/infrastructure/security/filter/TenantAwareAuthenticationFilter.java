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
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.TenantAuthenticationDetails;
import org.apache.fineract.infrastructure.security.service.AuthTenantDetailsService;
import org.jspecify.annotations.NonNull;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sets the tenant of a request:
 * <ol>
 * <li>on the sign-in and OAuth2 endpoints, the {@code tenantId} parameter (the tenant entered in the form)</li>
 * <li>with a bearer token, the tenant in the claims of the token decoded by the {@link JwtDecoder}; none when the token
 * is refused</li>
 * <li>with a logged-in session, the tenant of its login; a different {@code tenantId} parameter is refused</li>
 * <li>otherwise, the {@code tenantId} parameter</li>
 * </ol>
 */
@RequiredArgsConstructor
public class TenantAwareAuthenticationFilter extends OncePerRequestFilter {

    static final String TENANT_CLAIM = "tenant";
    private static final String TENANT_PARAMETER = "tenantId";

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
        } catch (AccessDeniedException e) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter()
                    .write(ApiGlobalErrorResponse
                            .create(HttpServletResponse.SC_FORBIDDEN, "error.msg.session.tenant.mismatch", e.getMessage(), e.getMessage())
                            .toJson());
            return;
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
        final String requested = request.getParameter(TENANT_PARAMETER);
        if (isSignInEndpoint(request)) {
            return requested;
        }
        final String token = resolver.resolve(request);
        if (token != null) {
            try {
                return jwtDecoder.decode(token).getClaimAsString(TENANT_CLAIM);
            } catch (JwtException e) {
                logger.debug("The bearer token was refused, the request continues without a tenant", e);
                return null;
            }
        }
        final Authentication session = SecurityContextHolder.getContext().getAuthentication();
        if (session == null) {
            return requested;
        }
        final String tenantId = session.getDetails() instanceof TenantAuthenticationDetails details ? details.getTenantId() : null;
        if (StringUtils.isNotBlank(requested) && !requested.equals(tenantId)) {
            throw new AccessDeniedException("The tenantId parameter is not the one of this session. Log in to that tenant first.");
        }
        return tenantId;
    }

    static boolean isSignInEndpoint(final HttpServletRequest request) {
        final String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals("/login") || path.startsWith("/oauth2/");
    }
}
