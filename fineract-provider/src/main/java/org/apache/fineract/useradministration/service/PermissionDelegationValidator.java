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
package org.apache.fineract.useradministration.service;

import java.util.Collection;
import java.util.Locale;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;

/**
 * Checks that a user who manages roles or other users cannot reach permissions that they do not hold themselves.
 */
final class PermissionDelegationValidator {

    private static final String ALL_FUNCTIONS = "ALL_FUNCTIONS";
    private static final String ALL_FUNCTIONS_READ = "ALL_FUNCTIONS_READ";
    private static final String READ_PREFIX = "READ_";

    private PermissionDelegationValidator() {}

    /** Only a holder of ALL_FUNCTIONS may change a role that itself holds ALL_FUNCTIONS. */
    static void validateMayManageRole(final AppUser currentUser, final Role role) {
        if (role.hasPermissionTo(ALL_FUNCTIONS) && !currentUser.hasAnyPermission(ALL_FUNCTIONS)) {
            throw new NoAuthorizationException("User has no authority to modify a role that holds " + ALL_FUNCTIONS);
        }
    }

    /** A permission can only be granted by a user who holds it. */
    static void validateMayGrantPermission(final AppUser currentUser, final String permissionCode) {
        if (!holds(currentUser, permissionCode)) {
            throw new NoAuthorizationException("User has no authority to grant permission: " + permissionCode);
        }
    }

    /** A role can only be assigned to a user by someone who holds every permission of the role. */
    static void validateMayAssignRoles(final AppUser currentUser, final Collection<Role> roles) {
        for (final Role role : roles) {
            if (!holdsAllPermissionsOf(currentUser, role)) {
                throw new NoAuthorizationException("User has no authority to assign role: " + role.getName());
            }
        }
    }

    /** Only a holder of ALL_FUNCTIONS may change or delete another user who holds ALL_FUNCTIONS. */
    static void validateMayManageUser(final AppUser currentUser, final AppUser managedUser) {
        if (!isSameUser(currentUser, managedUser) && managedUser.hasAnyPermission(ALL_FUNCTIONS)
                && !currentUser.hasAnyPermission(ALL_FUNCTIONS)) {
            throw new NoAuthorizationException("User has no authority to modify a user that holds " + ALL_FUNCTIONS);
        }
    }

    /**
     * Whoever controls the sign-in details of an account (password, username, the email that receives a reset password,
     * or the linked staff member whose phone receives one-time passwords) can act as its user, so changing those of
     * another user requires every permission that user holds.
     */
    static void validateMayChangeSignInDetails(final AppUser currentUser, final AppUser managedUser) {
        if (!isSameUser(currentUser, managedUser)
                && !managedUser.getRoles().stream().allMatch(role -> holdsAllPermissionsOf(currentUser, role))) {
            throw new NoAuthorizationException(
                    "User has no authority to change the sign-in details of a user that holds permissions they do not hold");
        }
    }

    private static boolean isSameUser(final AppUser currentUser, final AppUser managedUser) {
        return currentUser.getId() != null && currentUser.getId().equals(managedUser.getId());
    }

    private static boolean holdsAllPermissionsOf(final AppUser currentUser, final Role role) {
        return role.getPermissions().stream().map(Permission::getCode).allMatch(code -> holds(currentUser, code));
    }

    private static boolean holds(final AppUser currentUser, final String permissionCode) {
        return permissionCode.toUpperCase(Locale.ROOT).startsWith(READ_PREFIX)
                ? currentUser.hasAnyPermission(permissionCode, ALL_FUNCTIONS_READ)
                : currentUser.hasAnyPermission(permissionCode);
    }
}
