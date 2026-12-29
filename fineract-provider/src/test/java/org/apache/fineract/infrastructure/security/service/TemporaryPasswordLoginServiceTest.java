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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.exception.UserNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TemporaryPasswordLoginServiceTest {

    private static final Long USER_ID = 42L;

    private AppUserRepository appUserRepository;
    private TemporaryPasswordLoginService subject;

    @BeforeEach
    void setUp() {
        appUserRepository = mock(AppUserRepository.class);
        subject = new TemporaryPasswordLoginService(appUserRepository);
    }

    @Test
    void requirePasswordChangeShouldStoreTheRequirement() {
        AppUser user = mock(AppUser.class);
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        subject.requirePasswordChange(USER_ID);

        verify(user).updatePasswordResetRequired(true);
        verify(appUserRepository).saveAndFlush(user);
    }

    @Test
    void requirePasswordChangeShouldNotSaveWhenAlreadyRequired() {
        AppUser user = mock(AppUser.class);
        when(user.isPasswordResetRequired()).thenReturn(true);
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        subject.requirePasswordChange(USER_ID);

        verify(user, never()).updatePasswordResetRequired(anyBoolean());
        verify(appUserRepository, never()).saveAndFlush(any());
    }

    @Test
    void requirePasswordChangeShouldFailForUnknownUser() {
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> subject.requirePasswordChange(USER_ID));
    }
}
