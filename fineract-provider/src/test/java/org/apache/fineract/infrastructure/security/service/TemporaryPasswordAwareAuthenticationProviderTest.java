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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

class TemporaryPasswordAwareAuthenticationProviderTest {

    private static final Long USER_ID = 42L;

    private PasswordEncoder passwordEncoder;
    private TemporaryPasswordLoginService temporaryPasswordLoginService;

    @BeforeEach
    void setUp() {
        passwordEncoder = mock(PasswordEncoder.class);
        temporaryPasswordLoginService = mock(TemporaryPasswordLoginService.class);
    }

    @Test
    void authenticateShouldSucceedWithPermanentPassword() {
        AppUser user = mockEnabledUser();
        when(user.getPassword()).thenReturn("{bcrypt}main");
        when(passwordEncoder.matches("secret", "{bcrypt}main")).thenReturn(true);

        providerFor(user).authenticate(UsernamePasswordAuthenticationToken.unauthenticated("demo", "secret"));

        verify(temporaryPasswordLoginService, never()).requirePasswordChange(anyLong());
        verify(user, never()).updatePasswordResetRequired(anyBoolean());
    }

    @Test
    void authenticateWithValidTemporaryPasswordShouldRequirePasswordChange() {
        AppUser user = mockUserWithValidTemporaryPassword();

        providerFor(user).authenticate(UsernamePasswordAuthenticationToken.unauthenticated("demo", "temporary-secret"));

        verify(temporaryPasswordLoginService).requirePasswordChange(USER_ID);
        verify(user).updatePasswordResetRequired(true);
    }

    @Test
    void authenticateWithTemporaryPasswordShouldNotStoreAgainWhenChangeIsAlreadyRequired() {
        AppUser user = mockUserWithValidTemporaryPassword();
        when(user.isPasswordResetRequired()).thenReturn(true);

        providerFor(user).authenticate(UsernamePasswordAuthenticationToken.unauthenticated("demo", "temporary-secret"));

        verify(temporaryPasswordLoginService, never()).requirePasswordChange(anyLong());
    }

    @Test
    void authenticateShouldFailWithExpiredTemporaryPassword() {
        AppUser user = mockEnabledUser();
        when(user.getPassword()).thenReturn("{bcrypt}main");
        when(user.hasValidTemporaryPassword()).thenReturn(false);
        when(passwordEncoder.matches("temporary-secret", "{bcrypt}main")).thenReturn(false);

        TemporaryPasswordAwareAuthenticationProvider subject = providerFor(user);
        assertThrows(BadCredentialsException.class,
                () -> subject.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("demo", "temporary-secret")));

        verify(temporaryPasswordLoginService, never()).requirePasswordChange(anyLong());
    }

    @Test
    void authenticateShouldFailWithWrongPasswordWhileTemporaryPasswordIsValid() {
        AppUser user = mockUserWithValidTemporaryPassword();
        when(passwordEncoder.matches("wrong", "{bcrypt}main")).thenReturn(false);
        when(passwordEncoder.matches("wrong", "{bcrypt}temp")).thenReturn(false);

        TemporaryPasswordAwareAuthenticationProvider subject = providerFor(user);
        assertThrows(BadCredentialsException.class,
                () -> subject.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("demo", "wrong")));

        verify(temporaryPasswordLoginService, never()).requirePasswordChange(anyLong());
        verify(user, never()).updatePasswordResetRequired(anyBoolean());
    }

    private TemporaryPasswordAwareAuthenticationProvider providerFor(AppUser user) {
        TemporaryPasswordAwareAuthenticationProvider provider = new TemporaryPasswordAwareAuthenticationProvider(username -> user,
                temporaryPasswordLoginService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    private AppUser mockUserWithValidTemporaryPassword() {
        AppUser user = mockEnabledUser();
        when(user.getId()).thenReturn(USER_ID);
        when(user.getPassword()).thenReturn("{bcrypt}main");
        when(user.hasValidTemporaryPassword()).thenReturn(true);
        when(user.getTemporaryPassword()).thenReturn("{bcrypt}temp");
        when(passwordEncoder.matches("temporary-secret", "{bcrypt}main")).thenReturn(false);
        when(passwordEncoder.matches("temporary-secret", "{bcrypt}temp")).thenReturn(true);
        return user;
    }

    private AppUser mockEnabledUser() {
        AppUser user = mock(AppUser.class);
        when(user.getUsername()).thenReturn("demo");
        when(user.getAuthorities()).thenReturn(Collections.emptyList());
        when(user.isAccountNonExpired()).thenReturn(true);
        when(user.isAccountNonLocked()).thenReturn(true);
        when(user.isCredentialsNonExpired()).thenReturn(true);
        when(user.isEnabled()).thenReturn(true);
        return user;
    }
}
