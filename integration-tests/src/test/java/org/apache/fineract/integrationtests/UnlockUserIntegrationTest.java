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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AuditData;
import org.apache.fineract.client.models.ChangePwdUsersUserIdRequest;
import org.apache.fineract.client.models.GetUsersResponse;
import org.apache.fineract.client.models.PostAuthenticationRequest;
import org.apache.fineract.client.models.PostAuthenticationResponse;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PostUsersUserIdResponse;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutUsersUserIdRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGlobalConfigurationHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignMakerCheckerHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRoleHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class UnlockUserIntegrationTest extends FeignIntegrationTest {

    private static final int MAX_LOGIN_ATTEMPTS = 3;
    private static final String PASSWORD = "Abcdef1#2$3%XYZ";
    private static final String NEW_PASSWORD = "Zyxwvu9#8$7%CBA";
    private static final String WRONG_PASSWORD = "wrong-password";

    private final List<Long> createdUsers = new ArrayList<>();
    private final List<Long> createdRoles = new ArrayList<>();

    @BeforeEach
    public void enableLockout() {
        updateLockoutConfiguration(MAX_LOGIN_ATTEMPTS, true);
    }

    @AfterEach
    public void restoreLockoutDefaults() {
        updateLockoutConfiguration(5, false);
        createdUsers.forEach(FeignUserHelper::deleteUser);
        createdUsers.clear();
        createdRoles.forEach(FeignRoleHelper::deleteRole);
        createdRoles.clear();
    }

    @Test
    public void unlockLetsTheUserLogInAndKeepsTheLockoutEnabled() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        assertLockedInApi(user, false);
        lock(user);
        assertLockedInApi(user, true);

        PostUsersUserIdResponse response = ok(() -> fineractClient().users().handleCommandsUser(user.id(), "unlock"));

        assertEquals(user.id(), response.getResourceId());
        assertFalse(response.getChanges().getAccountLocked());
        assertLockedInApi(user, false);
        // one failed login must not lock the account again, so the count was reset
        failToLogIn(user, 1);
        ok(() -> logIn(user, PASSWORD));

        lock(user);
        assertLockedInApi(user, true);
    }

    @Test
    public void passwordResetByAnAdminUnlocksTheAccount() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        lock(user);

        ok(() -> fineractClient().users().updateUser(user.id(),
                new PutUsersUserIdRequest().password(NEW_PASSWORD).repeatPassword(NEW_PASSWORD)));

        assertUnlockedWithNewPassword(user);
    }

    @Test
    public void passwordChangeByAnAdminUnlocksTheAccount() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        lock(user);

        ok(() -> fineractClient().users().changePasswordUser(user.id(),
                new ChangePwdUsersUserIdRequest().password(NEW_PASSWORD).repeatPassword(NEW_PASSWORD)));

        assertUnlockedWithNewPassword(user);
    }

    @Test
    public void updateWithoutAPasswordKeepsTheAccountLocked() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        lock(user);

        ok(() -> fineractClient().users().updateUser(user.id(), new PutUsersUserIdRequest().firstname("Renamed")));

        assertLockedInApi(user, true);
        assertLoginRefusedAsLocked(user);
    }

    @Test
    public void unlockNeedsItsOwnPermission() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        lock(user);
        Long roleId = FeignRoleHelper.createRole();
        createdRoles.add(roleId);
        FeignRoleHelper.addPermissionsToRole(roleId, Map.of("UPDATE_USER", true));
        TestUser operator = createUser(roleId);
        FineractFeignClient operatorClient = FineractFeignClientHelper.createNewFineractFeignClient(operator.username(), PASSWORD);

        assertEquals(403, fail(() -> operatorClient.users().handleCommandsUser(user.id(), "unlock")).getStatus());
        assertLockedInApi(user, true);

        FeignRoleHelper.addPermissionsToRole(roleId, Map.of("UNLOCK_USER", true));
        ok(() -> operatorClient.users().handleCommandsUser(user.id(), "unlock"));
        ok(() -> logIn(user, PASSWORD));
    }

    @Test
    public void unlockOfAnUnlockedUserChangesNothing() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);

        PostUsersUserIdResponse response = ok(() -> fineractClient().users().handleCommandsUser(user.id(), "unlock"));

        assertTrue(response.getChanges() == null || response.getChanges().getAccountLocked() == null);
        ok(() -> logIn(user, PASSWORD));
    }

    @Test
    public void unknownCommandAndUnknownUserAreRejected() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);

        assertEquals(400, fail(() -> fineractClient().users().handleCommandsUser(user.id(), "open")).getStatus());
        assertEquals(400, fail(() -> fineractClient().users().handleCommandsUser(user.id(), (String) null)).getStatus());
        assertEquals(404, fail(() -> fineractClient().users().handleCommandsUser(Long.MAX_VALUE, "unlock")).getStatus());
    }

    @Test
    public void accountLockedCanBeRequestedAsAPartialResponse() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        Map<String, Object> onlyTheLock = Map.of("fields", "id,accountLocked");
        Map<String, Object> withoutTheLock = Map.of("fields", "id");

        assertEquals(false, ok(() -> fineractClient().users().retrieveOneUserUniversal(user.id(), onlyTheLock)).getAccountLocked());
        assertEquals(false, listed(user, onlyTheLock).getAccountLocked());
        assertNull(ok(() -> fineractClient().users().retrieveOneUserUniversal(user.id(), withoutTheLock)).getAccountLocked());
        assertNull(listed(user, withoutTheLock).getAccountLocked());
    }

    @Test
    public void accountStaysLockedUntilTheUnlockIsApproved() {
        TestUser user = createUser(FeignRoleHelper.SUPER_USER_ROLE_ID);
        lock(user);
        TestUser maker = createUserWithPermission("UNLOCK_USER");
        TestUser checker = createUserWithPermission("UNLOCK_USER_CHECKER");
        FineractFeignClient makerClient = FineractFeignClientHelper.createNewFineractFeignClient(maker.username(), PASSWORD);
        FineractFeignClient checkerClient = FineractFeignClientHelper.createNewFineractFeignClient(checker.username(), PASSWORD);

        FeignMakerCheckerHelper makerChecker = new FeignMakerCheckerHelper(fineractClient());
        try {
            updateMakerCheckerConfiguration(true);
            makerChecker.setMakerCheckerEnabled("UNLOCK_USER", true);

            ok(() -> makerClient.users().handleCommandsUser(user.id(), "unlock"));
            List<AuditData> pending = makerChecker.pendingCommands("UNLOCK", "USER", user.id(), maker.id());
            assertEquals(1, pending.size());
            assertLockedInApi(user, true);

            new FeignMakerCheckerHelper(checkerClient).approve(pending.getFirst().getId());
            assertLockedInApi(user, false);
            ok(() -> logIn(user, PASSWORD));
        } finally {
            makerChecker.setMakerCheckerEnabled("UNLOCK_USER", false);
            updateMakerCheckerConfiguration(false);
        }
    }

    private void lock(TestUser user) {
        failToLogIn(user, MAX_LOGIN_ATTEMPTS);
        assertLoginRefusedAsLocked(user);
    }

    private void failToLogIn(TestUser user, int times) {
        for (int i = 0; i < times; i++) {
            CallFailedRuntimeException rejected = fail(() -> logIn(user, WRONG_PASSWORD));
            assertEquals(401, rejected.getStatus());
            assertEquals("error.msg.not.authenticated", rejected.getUserMessageGlobalisationCode());
        }
    }

    private void assertLoginRefusedAsLocked(TestUser user) {
        CallFailedRuntimeException locked = fail(() -> logIn(user, PASSWORD));
        assertEquals(401, locked.getStatus());
        assertEquals("error.msg.user.account.locked", locked.getUserMessageGlobalisationCode());
    }

    private void assertUnlockedWithNewPassword(TestUser user) {
        assertLockedInApi(user, false);
        failToLogIn(user, 1);
        ok(() -> logIn(user, NEW_PASSWORD));
    }

    private void assertLockedInApi(TestUser user, boolean locked) {
        assertEquals(locked, ok(() -> fineractClient().users().retrieveOneUser(user.id())).getAccountLocked());
        assertEquals(locked, listed(user, Map.of()).getAccountLocked());
    }

    private GetUsersResponse listed(TestUser user, Map<String, Object> queryParameters) {
        return ok(() -> fineractClient().users().retrieveAllUsersUniversal(queryParameters)).stream()
                .filter(candidate -> user.id().equals(candidate.getId())).findFirst().orElseThrow();
    }

    private PostAuthenticationResponse logIn(TestUser user, String password) {
        return fineractClient().authenticationHttpBasic()
                .authenticate(new PostAuthenticationRequest().username(user.username()).password(password));
    }

    private TestUser createUserWithPermission(String permission) {
        Long roleId = FeignRoleHelper.createRole();
        createdRoles.add(roleId);
        FeignRoleHelper.addPermissionsToRole(roleId, Map.of(permission, true));
        return createUser(roleId);
    }

    private TestUser createUser(Long roleId) {
        PostUsersRequest request = FeignUserHelper.buildUserRequest(PASSWORD).roles(List.of(roleId)).isLoginRetriesEnabled(true);
        Long id = FeignUserHelper.createUser(request).getResourceId();
        createdUsers.add(id);
        return new TestUser(id, request.getUsername());
    }

    private void updateLockoutConfiguration(long maxAttempts, boolean enabled) {
        new FeignGlobalConfigurationHelper(fineractClient()).updateGlobalConfiguration(
                GlobalConfigurationConstants.MAX_LOGIN_RETRY_ATTEMPTS,
                new PutGlobalConfigurationsRequest().value(maxAttempts).enabled(enabled));
    }

    private void updateMakerCheckerConfiguration(boolean enabled) {
        new FeignGlobalConfigurationHelper(fineractClient()).updateGlobalConfiguration(GlobalConfigurationConstants.MAKER_CHECKER,
                new PutGlobalConfigurationsRequest().enabled(enabled));
    }

    private record TestUser(Long id, String username) {
    }
}
