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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import feign.FeignException;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetOfficesResponse;
import org.apache.fineract.client.models.PostAuthenticationRequest;
import org.apache.fineract.client.models.PostAuthenticationResponse;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGlobalConfigurationHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRoleHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class LoginLockoutIntegrationTest extends FeignIntegrationTest {

    private static final int MAX_LOGIN_ATTEMPTS = 3;
    private static final String PASSWORD = "Abcdef1#2$3%XYZ";
    private static final String WRONG_PASSWORD = "wrong-password";

    private final List<Long> createdUsers = new ArrayList<>();

    @BeforeEach
    public void enableLockout() {
        updateLockoutConfiguration(MAX_LOGIN_ATTEMPTS, true);
    }

    @AfterEach
    public void restoreLockoutDefaults() {
        updateLockoutConfiguration(5, false);
        createdUsers.forEach(FeignUserHelper::deleteUser);
        createdUsers.clear();
    }

    @Test
    public void shouldLockAccountAfterFailedLoginsOnAuthenticationEndpoint() {
        String username = createUserWithLockoutEnabled();

        failToLogIn(username, MAX_LOGIN_ATTEMPTS);

        CallFailedRuntimeException locked = fail(() -> logIn(username, PASSWORD));
        assertEquals(401, locked.getStatus());
        assertEquals("error.msg.user.account.locked", locked.getUserMessageGlobalisationCode());
    }

    @Test
    public void shouldLockAccountAfterFailedLoginsOverBasicAuth() {
        String username = createUserWithLockoutEnabled();
        ok(() -> retrieveOfficesAs(username, PASSWORD));

        for (int i = 0; i < MAX_LOGIN_ATTEMPTS; i++) {
            assertThrows(FeignException.Unauthorized.class, () -> retrieveOfficesAs(username, WRONG_PASSWORD));
        }

        assertThrows(FeignException.Unauthorized.class, () -> retrieveOfficesAs(username, PASSWORD));
    }

    @Test
    public void shouldResetFailedLoginsAfterSuccessfulLogin() {
        String username = createUserWithLockoutEnabled();

        failToLogIn(username, MAX_LOGIN_ATTEMPTS - 1);
        ok(() -> logIn(username, PASSWORD));
        failToLogIn(username, MAX_LOGIN_ATTEMPTS - 1);
        ok(() -> logIn(username, PASSWORD));

        // the failed logins must have been counted, otherwise the successful logins above prove nothing
        failToLogIn(username, MAX_LOGIN_ATTEMPTS);
        assertEquals("error.msg.user.account.locked", fail(() -> logIn(username, PASSWORD)).getUserMessageGlobalisationCode());
    }

    private void failToLogIn(String username, int times) {
        for (int i = 0; i < times; i++) {
            CallFailedRuntimeException rejected = fail(() -> logIn(username, WRONG_PASSWORD));
            assertEquals(401, rejected.getStatus());
            assertEquals("error.msg.not.authenticated", rejected.getUserMessageGlobalisationCode());
        }
    }

    private PostAuthenticationResponse logIn(String username, String password) {
        return fineractClient().authenticationHttpBasic()
                .authenticate(new PostAuthenticationRequest().username(username).password(password));
    }

    private List<GetOfficesResponse> retrieveOfficesAs(String username, String password) {
        return FineractFeignClientHelper.createNewFineractFeignClient(username, password).offices().retrieveAllOffices(null, null, null);
    }

    private String createUserWithLockoutEnabled() {
        PostUsersRequest request = FeignUserHelper.buildUserRequest(PASSWORD).roles(List.of(FeignRoleHelper.SUPER_USER_ROLE_ID))
                .isLoginRetriesEnabled(true);
        createdUsers.add(FeignUserHelper.createUser(request).getResourceId());
        return request.getUsername();
    }

    private void updateLockoutConfiguration(long maxAttempts, boolean enabled) {
        new FeignGlobalConfigurationHelper(fineractClient()).updateGlobalConfiguration(
                GlobalConfigurationConstants.MAX_LOGIN_RETRY_ATTEMPTS,
                new PutGlobalConfigurationsRequest().value(maxAttempts).enabled(enabled));
    }
}
