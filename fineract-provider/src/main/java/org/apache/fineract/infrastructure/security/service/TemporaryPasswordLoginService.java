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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.exception.UserNotFoundException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a login with a forgot-password temporary password. The user must then set a new password before using the
 * rest of the API, so the temporary password cannot be used for anything else. Changing the password clears the
 * requirement and the temporary password.
 */
@Service
@RequiredArgsConstructor
public class TemporaryPasswordLoginService {

    private final AppUserRepository appUserRepository;

    @Transactional
    @Caching(evict = { @CacheEvict(value = "users", allEntries = true), @CacheEvict(value = "usersByUsername", allEntries = true) })
    public void requirePasswordChange(final Long userId) {
        final AppUser user = appUserRepository.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        if (!user.isPasswordResetRequired()) {
            user.updatePasswordResetRequired(true);
            appUserRepository.saveAndFlush(user);
        }
    }
}
