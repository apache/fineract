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
package org.apache.fineract.test.stepdef.common;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AuditData;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PostUsersResponse;
import org.apache.fineract.client.models.PutPermissionsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.PutUsersUserIdRequest;
import org.apache.fineract.test.api.FineractClientConfiguration;
import org.apache.fineract.test.helper.GlobalConfigurationHelper;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class RolePermissionsStepDef extends AbstractStepDef {

    private static final String ROLE_ID = "rolePermissionsRoleId";
    private static final long SUPER_USER_ROLE_ID = 1L;
    private static final String NEW_USER_PASSWORD = "1234567890Aa!";
    private static final String MANAGED_USER_ID = "rolePermissionsManagedUserId";
    private static final String MANAGED_USER_ROLE_IDS = "rolePermissionsManagedUserRoleIds";

    private final FineractFeignClient fineractClient;
    private final FineractClientConfiguration fineractClientConfiguration;
    private final GlobalConfigurationHelper globalConfigurationHelper;

    // restore the defaults even when a scenario fails mid-way, so that maker-checker cannot leak
    @After("@RestoreUserMakerChecker")
    public void restoreUserMakerChecker() {
        ok(() -> fineractClient.permissions().updatePermissions(new PutPermissionsRequest().putPermissionsItem("CREATE_USER", false)));
        globalConfigurationHelper.disableGlobalConfiguration("maker-checker", 0L);
    }

    // a rejected or unapproved role change is left behind otherwise, and would match the next scenario's search
    @After("@RestoreUpdateUserMakerChecker")
    public void restoreUpdateUserMakerChecker() {
        final Long userId = testContext().get(MANAGED_USER_ID);
        if (userId != null) {
            pendingRoleChanges(userId).forEach(
                    entry -> ok(() -> fineractClient.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(entry.getId(), "reject")));
        }
        ok(() -> fineractClient.permissions().updatePermissions(new PutPermissionsRequest().putPermissionsItem("UPDATE_USER", false)));
        globalConfigurationHelper.disableGlobalConfiguration("maker-checker", 0L);
    }

    @When("Admin creates a role named {string}")
    public void createRole(final String name) {
        final PostRolesRequest request = new PostRolesRequest().name(Utils.randomStringGenerator(name, 8)).description(name);
        final Long roleId = ok(() -> fineractClient.roles().createRole(request)).getResourceId();
        testContext().set(ROLE_ID, roleId);
    }

    @Then("Created user cannot grant permission {string} to the last created role")
    public void createdUserCannotGrant(final String permission) {
        final Long roleId = testContext().get(ROLE_ID);
        final CallFailedRuntimeException exception = fail(
                () -> createdUserClient().roles().updateRolePermissions(roleId, permissionRequest(permission)));
        assertThat(exception.getStatus()).isEqualTo(403);
    }

    @Then("Created user can grant permission {string} to the last created role")
    public void createdUserCanGrant(final String permission) {
        final Long roleId = testContext().get(ROLE_ID);
        ok(() -> createdUserClient().roles().updateRolePermissions(roleId, permissionRequest(permission)));
    }

    @Then("Created user cannot modify the permissions of the super user role")
    public void createdUserCannotModifySuperUserRole() {
        final CallFailedRuntimeException exception = fail(
                () -> createdUserClient().roles().updateRolePermissions(SUPER_USER_ROLE_ID, permissionRequest("READ_ROLE")));
        assertThat(exception.getStatus()).isEqualTo(403);
    }

    @Then("Admin can modify the permissions of the super user role")
    public void adminCanModifySuperUserRole() {
        ok(() -> fineractClient.roles().updateRolePermissions(SUPER_USER_ROLE_ID, permissionRequest("READ_ROLE")));
    }

    @When("Admin grants permission {string} to the last created role")
    public void adminGrants(final String permission) {
        final Long roleId = testContext().get(ROLE_ID);
        ok(() -> fineractClient.roles().updateRolePermissions(roleId, permissionRequest(permission)));
    }

    @When("Created user is remembered as {string}")
    public void rememberCreatedUser(final String alias) {
        testContext().set(alias, createdUserClient());
    }

    @Then("{string} cannot submit a user with the super user role")
    public void cannotSubmitUserWithSuperUserRole(final String maker) {
        assertCannotSubmitUser(maker, SUPER_USER_ROLE_ID);
    }

    @Then("{string} cannot submit a user with the last created role")
    public void cannotSubmitUserWithLastCreatedRole(final String maker) {
        assertCannotSubmitUser(maker, testContext().get(ROLE_ID));
    }

    @Then("{string} cannot queue a user with the last created role for approval")
    public void cannotQueueUserForApproval(final String maker) {
        final CallFailedRuntimeException exception = submitUserExpectingFailure(maker, testContext().get(ROLE_ID));
        assertThat(exception.getMessage()).contains("Maker-checker command can not be sanitized");
    }

    @Then("{string} can create a user with the last created role")
    public void canCreateUserWithLastCreatedRole(final String maker) {
        final FineractFeignClient client = testContext().get(maker);
        final PostUsersRequest request = newUserRequest(testContext().get(ROLE_ID));
        ok(() -> client.users().createUser(request));
        assertThat(userExists(request.getUsername())).as("User exists after the submission").isTrue();
    }

    /** The message tells a refused role from a missing CREATE_USER permission, which is a 403 too. */
    private void assertCannotSubmitUser(final String maker, final Long roleId) {
        assertThat(submitUserExpectingFailure(maker, roleId).getMessage()).contains("User has no authority to assign role");
    }

    private CallFailedRuntimeException submitUserExpectingFailure(final String maker, final Long roleId) {
        final FineractFeignClient client = testContext().get(maker);
        final PostUsersRequest request = newUserRequest(roleId);
        final CallFailedRuntimeException exception = fail(() -> client.users().createUser(request));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(userExists(request.getUsername())).as("User exists after the refused submission").isFalse();
        return exception;
    }

    private boolean userExists(final String username) {
        return ok(() -> fineractClient.users().retrieveAllUsers()).stream().anyMatch(user -> username.equals(user.getUsername()));
    }

    private static PostUsersRequest newUserRequest(final Long roleId) {
        return new PostUsersRequest().username(Utils.randomStringGenerator("SUBMITTED_USER", 8)).email("test@test.com")
                .firstname(Utils.randomFirstNameGenerator()).lastname(Utils.randomLastNameGenerator()).sendPasswordToEmail(false)
                .officeId(1L).password(NEW_USER_PASSWORD).repeatPassword(NEW_USER_PASSWORD).roles(List.of(roleId));
    }

    private static PutRolesRoleIdPermissionsRequest permissionRequest(final String permission) {
        return new PutRolesRoleIdPermissionsRequest().permissions(Map.of(permission, true));
    }

    private FineractFeignClient createdUserClient() {
        final String username = testContext().get(TestContextKey.CREATED_SIMPLE_USER_USERNAME);
        final String password = testContext().get(TestContextKey.CREATED_SIMPLE_USER_PASSWORD);
        return fineractClientConfiguration.fineractFeignClientForUser(username, password);
    }

    @When("Created user is the user whose roles are changed")
    public void rememberManagedUser() {
        final PostUsersResponse response = testContext().get(TestContextKey.CREATED_SIMPLE_USER_RESPONSE);
        testContext().set(MANAGED_USER_ID, response.getResourceId());
        testContext().set(MANAGED_USER_ROLE_IDS, roleIdsOf(response.getResourceId()));
    }

    @When("{string} submits adding the last created role to the user whose roles are changed")
    public void submitRoleChange(final String maker) {
        final FineractFeignClient client = testContext().get(maker);
        ok(() -> client.users().updateUser(managedUserId(), roleChangeRequest()));
    }

    @Then("{string} cannot submit adding the last created role to the user whose roles are changed")
    public void cannotSubmitRoleChange(final String maker) {
        final FineractFeignClient client = testContext().get(maker);
        final CallFailedRuntimeException exception = fail(() -> client.users().updateUser(managedUserId(), roleChangeRequest()));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains("User has no authority to assign role");
    }

    @Then("The role change awaits approval and the user does not hold the last created role")
    public void roleChangeAwaitsApproval() {
        assertThat(pendingRoleChanges(managedUserId())).as("Role changes awaiting approval").hasSize(1);
        assertManagedUserRolesUnchanged();
    }

    @Then("No role change awaits approval and the user does not hold the last created role")
    public void noRoleChangeAwaitsApproval() {
        assertThat(pendingRoleChanges(managedUserId())).as("Role changes awaiting approval").isEmpty();
        assertManagedUserRolesUnchanged();
    }

    /**
     * Approving runs the queued change as the checker, so the role check fails inside the command. A command that fails
     * there is stored as failed, so the request no longer awaits approval and has to be submitted again.
     */
    @Then("{string} cannot approve the role change because it lacks the permissions of the role")
    public void cannotApproveWithoutRolePermissions(final String checker) {
        final FineractFeignClient client = testContext().get(checker);
        final Long entryId = pendingRoleChangeId();
        final CallFailedRuntimeException exception = fail(
                () -> client.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(entryId, "approve"));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains("User has no authority to assign role");
        noRoleChangeAwaitsApproval();
    }

    @Then("{string} cannot approve the role change because it is not a checker")
    public void cannotApproveWithoutCheckerPermission(final String user) {
        assertThat(checkRoleChangeExpectingFailure(user, "approve", 403).getMessage())
                .contains("User has no authority to be a checker for: UPDATE_USER");
    }

    @Then("{string} cannot reject the role change because it is not a checker")
    public void cannotRejectWithoutCheckerPermission(final String user) {
        assertThat(checkRoleChangeExpectingFailure(user, "reject", 403).getMessage())
                .contains("User has no authority to be a checker for: UPDATE_USER");
    }

    @Then("{string} cannot approve its own role change")
    public void cannotApproveOwnRoleChange(final String maker) {
        final FineractFeignClient client = testContext().get(maker);
        final Long entryId = pendingRoleChangeId();
        final CallFailedRuntimeException exception = fail(
                () -> client.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(entryId, "approve"));
        assertThat(exception.getMessage()).contains("Can not be checked by the same user");
    }

    @When("{string} approves the role change")
    public void approveRoleChange(final String checker) {
        final FineractFeignClient client = testContext().get(checker);
        final Long entryId = pendingRoleChangeId();
        ok(() -> client.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(entryId, "approve"));
    }

    @When("{string} rejects the role change")
    public void rejectRoleChange(final String checker) {
        final FineractFeignClient client = testContext().get(checker);
        final Long entryId = pendingRoleChangeId();
        ok(() -> client.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(entryId, "reject"));
    }

    @Then("The user whose roles are changed holds the last created role")
    public void managedUserHoldsLastCreatedRole() {
        assertThat(pendingRoleChanges(managedUserId())).as("Role changes awaiting approval").isEmpty();
        assertThat(roleIdsOf(managedUserId())).as("Roles of the user after the approval").contains(testContext().<Long>get(ROLE_ID))
                .containsAll(testContext().<List<Long>>get(MANAGED_USER_ROLE_IDS));
    }

    /** A check refused before the command runs leaves the request waiting and the user's roles as they were. */
    private CallFailedRuntimeException checkRoleChangeExpectingFailure(final String user, final String command, final int status) {
        final FineractFeignClient client = testContext().get(user);
        final Long entryId = pendingRoleChangeId();
        final CallFailedRuntimeException exception = fail(
                () -> client.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(entryId, command));
        assertThat(exception.getStatus()).isEqualTo(status);
        roleChangeAwaitsApproval();
        return exception;
    }

    private void assertManagedUserRolesUnchanged() {
        assertThat(roleIdsOf(managedUserId())).as("Roles of the user whose role change is not approved")
                .containsExactlyInAnyOrderElementsOf(testContext().<List<Long>>get(MANAGED_USER_ROLE_IDS));
    }

    private PutUsersUserIdRequest roleChangeRequest() {
        final List<Long> roles = new ArrayList<>(testContext().<List<Long>>get(MANAGED_USER_ROLE_IDS));
        roles.add(testContext().get(ROLE_ID));
        return new PutUsersUserIdRequest().roles(roles);
    }

    private Long pendingRoleChangeId() {
        final List<AuditData> pending = pendingRoleChanges(managedUserId());
        assertThat(pending).as("Role changes awaiting approval").hasSize(1);
        return pending.get(0).getId();
    }

    private List<AuditData> pendingRoleChanges(final Long userId) {
        return ok(() -> fineractClient.makerCheckerOr4EyeFunctionality()
                .retrieveCommandsUniversal(Map.of("actionName", "UPDATE", "entityName", "USER", "resourceId", userId)));
    }

    private List<Long> roleIdsOf(final Long userId) {
        return ok(() -> fineractClient.users().retrieveOneUser(userId)).getSelectedRoles().stream().map(role -> role.getId()).toList();
    }

    private Long managedUserId() {
        final Long userId = testContext().get(MANAGED_USER_ID);
        assertThat(userId).as("No user whose roles are changed was remembered").isNotNull();
        return userId;
    }
}
