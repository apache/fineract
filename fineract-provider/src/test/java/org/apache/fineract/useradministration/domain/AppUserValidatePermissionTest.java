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
package org.apache.fineract.useradministration.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AppUserValidatePermissionTest {

    @Test
    void readAllCoversOnlyReading() {
        final AppUser user = userWith("ALL_FUNCTIONS_READ");

        assertThatCode(() -> user.validateHasReadPermission("LOAN")).doesNotThrowAnyException();
        assertThatThrownBy(() -> user.validateHasCreatePermission("LOAN")).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> user.validateHasUpdatePermission("LOAN")).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> user.validateHasDeletePermission("LOAN")).isInstanceOf(NoAuthorizationException.class);
    }

    @Test
    void theExactPermissionAndAllFunctionsAreAccepted() {
        assertThatCode(() -> userWith("CREATE_LOAN").validateHasCreatePermission("loan")).doesNotThrowAnyException();
        assertThatCode(() -> userWith("ALL_FUNCTIONS").validateHasDeletePermission("LOAN")).doesNotThrowAnyException();
        assertThatThrownBy(() -> userWith("CREATE_LOAN").validateHasReadPermission("LOAN")).isInstanceOf(NoAuthorizationException.class);
    }

    private static AppUser userWith(final String permission) {
        final Role role = mock(Role.class);
        when(role.hasPermissionTo(permission)).thenReturn(true);
        final AppUser user = mock(AppUser.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(user, "roles", Set.of(role));
        return user;
    }
}
