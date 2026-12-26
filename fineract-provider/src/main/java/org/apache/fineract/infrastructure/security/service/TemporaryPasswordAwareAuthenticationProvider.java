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

import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * Supports authentication with either the permanent password or a non-expired temporary password. A temporary password
 * only lets the user choose a new password: logging in with it requires a password change before anything else.
 */
public class TemporaryPasswordAwareAuthenticationProvider extends DaoAuthenticationProvider {

    private final TemporaryPasswordLoginService temporaryPasswordLoginService;

    public TemporaryPasswordAwareAuthenticationProvider(UserDetailsService userDetailsService,
            TemporaryPasswordLoginService temporaryPasswordLoginService) {
        super(userDetailsService);
        this.temporaryPasswordLoginService = temporaryPasswordLoginService;
    }

    @Override
    protected void additionalAuthenticationChecks(final UserDetails userDetails, final UsernamePasswordAuthenticationToken authentication)
            throws AuthenticationException {
        if (authentication.getCredentials() == null) {
            throw new BadCredentialsException(
                    messages.getMessage("AbstractUserDetailsAuthenticationProvider.badCredentials", "Bad credentials"));
        }

        final String presentedPassword = authentication.getCredentials().toString();
        if (getPasswordEncoder().matches(presentedPassword, userDetails.getPassword())) {
            return;
        }

        if (userDetails instanceof AppUser appUser && appUser.hasValidTemporaryPassword()
                && getPasswordEncoder().matches(presentedPassword, appUser.getTemporaryPassword())) {
            if (!appUser.isPasswordResetRequired()) {
                temporaryPasswordLoginService.requirePasswordChange(appUser.getId());
                // keep this request's user in step with the stored one, so the change is required straight away
                appUser.updatePasswordResetRequired(true);
            }
            return;
        }

        throw new BadCredentialsException(
                messages.getMessage("AbstractUserDetailsAuthenticationProvider.badCredentials", "Bad credentials"));
    }
}
