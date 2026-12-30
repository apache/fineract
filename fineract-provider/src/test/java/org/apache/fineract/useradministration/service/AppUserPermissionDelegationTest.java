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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.domain.CommandSourceRepository;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.CommandProcessingService;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformServiceImpl;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.DefaultPlatformPasswordEncoder;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.service.SchedulerJobRunnerReadService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserPreviousPasswordRepository;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.domain.PasswordValidationPolicyRepository;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.apache.fineract.useradministration.domain.UserDomainService;
import org.apache.fineract.useradministration.handler.CreateUserCommandHandler;
import org.apache.fineract.useradministration.handler.UpdateUserCommandHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/** Uses real users, roles and permissions, so the checks run against the real permission evaluation. */
@ExtendWith(MockitoExtension.class)
class AppUserPermissionDelegationTest {

    private static final Long CALLER_ID = 10L;
    private static final Long MANAGED_USER_ID = 20L;
    private static final Long MAKER_ID = 30L;
    private static final Long COMMAND_ID = 40L;
    private static final String PASSWORD_JSON = "{\"password\": \"Zx7#vB2!nM5@q\", \"repeatPassword\": \"Zx7#vB2!nM5@q\"}";
    private static final PasswordEncoder PASSWORD_ENCODER = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final Role superUser = role(1L, new Permission("special", "FUNCTIONS", "ALL"));
    private final Role userAdmin = role(2L, new Permission("authorisation", "USER", "CREATE"),
            new Permission("authorisation", "USER", "UPDATE"));
    private final Role loanOfficer = role(3L, new Permission("loan", "LOAN", "CREATE"));
    private final Role userCreator = role(4L, new Permission("authorisation", "USER", "CREATE"));
    private final Role loanReader = role(5L, new Permission("loan", "LOAN", "READ"));
    private final Role readAll = role(6L, new Permission("special", "FUNCTIONS_READ", "ALL"));
    private final Role userChecker = role(7L, new Permission("authorisation", "USER_CHECKER", "CREATE"),
            new Permission("authorisation", "USER_CHECKER", "UPDATE"));

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private UserDomainService userDomainService;
    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private UserDataValidator userDataValidator;
    @Mock
    private AppUserPreviousPasswordRepository appUserPreviousPasswordRepository;
    @Mock
    private StaffRepository staffRepository;
    @Mock
    private ConfigurationDomainService configurationDomainService;

    private AppUserWritePlatformServiceJpaRepositoryImpl underTest;

    @Mock
    private PasswordValidationPolicyRepository passwordValidationPolicyRepository;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 28))));
        underTest = serviceWith(userDataValidator);
        lenient().when(officeRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(mock(Office.class));
        for (final Role role : List.of(superUser, userAdmin, loanOfficer, userCreator, loanReader, readAll)) {
            lenient().when(roleRepository.findById(role.getId())).thenReturn(Optional.of(role));
        }
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @ValueSource(longs = { 1L, 3L, 5L, 6L })
    void createWithARoleBeyondTheCallersPermissionsIsRejected(final Long roleId) {
        actingAs(userAdmin);

        assertThrows(NoAuthorizationException.class, () -> create("\"4\", \"" + roleId + "\""));

        verify(userDomainService, never()).create(any(), any());
    }

    @Test
    void createWithARoleTheCallerCoversIsAllowed() {
        actingAs(userAdmin);

        create("\"4\"");

        verify(userDomainService).create(any(AppUser.class), eq(false));
    }

    @Test
    void createWithAReadRoleIsAllowedForAHolderOfAllFunctionsRead() {
        actingAs(userAdmin, readAll);

        create("\"5\"");

        verify(userDomainService).create(any(AppUser.class), eq(false));
    }

    @ParameterizedTest
    @ValueSource(longs = { 1L, 3L })
    void approvingAUserWithARoleBeyondTheCheckersPermissionsIsRejected(final Long roleId) {
        actingAs(userChecker);

        final NoAuthorizationException exception = assertThrows(NoAuthorizationException.class, () -> approveCreate("\"" + roleId + "\""));

        assertEquals("User has no authority to assign role: Role " + roleId, exception.getMessage());
        verify(userDomainService, never()).create(any(), any());
    }

    @Test
    void approvingAUserWithARoleTheCheckerCoversIsAllowed() {
        actingAs(userChecker, loanOfficer);

        approveCreate("\"3\"");

        verify(userDomainService).create(any(AppUser.class), eq(false));
    }

    @Test
    void approvingARoleChangeBeyondTheCheckersPermissionsIsRejected() {
        actingAs(userChecker);
        final AppUser managed = managedUser(userCreator);

        final NoAuthorizationException exception = assertThrows(NoAuthorizationException.class,
                () -> approveUpdate(MANAGED_USER_ID, "{\"roles\": [\"4\", \"3\"]}"));

        assertEquals("User has no authority to assign role: Role 3", exception.getMessage());
        assertEquals(Set.of(userCreator), managed.getRoles());
        verify(appUserRepository, never()).saveAndFlush(any(AppUser.class));
    }

    @Test
    void approvingARoleChangeTheCheckerCoversDoesNotNeedThePermissionToUpdateUsers() {
        actingAs(userChecker, loanOfficer);
        final AppUser managed = managedUser(userCreator);

        approveUpdate(MANAGED_USER_ID, "{\"roles\": [\"4\", \"3\"]}");

        assertEquals(Set.of(userCreator, loanOfficer), managed.getRoles());
    }

    @Test
    void approvingAChangeOfTheCheckersOwnAccountStillNeedsThePermissionToUpdateUsers() {
        actingAs(userChecker, loanOfficer);

        assertThrows(PlatformApiDataValidationException.class, () -> approveUpdate(CALLER_ID, "{\"firstname\": \"Jane\"}"));

        verify(appUserRepository, never()).saveAndFlush(any(AppUser.class));
    }

    @Test
    void superUserCanCreateASuperUser() {
        actingAs(superUser);

        create("\"1\"");

        verify(userDomainService).create(any(AppUser.class), eq(false));
    }

    @Test
    void addingARoleBeyondTheCallersPermissionsIsRejected() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(userCreator);

        assertRejectedUpdate("{\"roles\": [\"4\", \"1\"]}");

        assertEquals(Set.of(userCreator), managed.getRoles());
    }

    @Test
    void aRoleTheUserAlreadyHoldsCanBeKept() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(loanOfficer);

        underTest.updateUser(MANAGED_USER_ID, command("{\"roles\": [\"3\", \"4\"]}"));

        assertEquals(Set.of(loanOfficer, userCreator), managed.getRoles());
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"firstname\": \"Jane\"}", "{\"roles\": [\"4\"]}", PASSWORD_JSON })
    void updateOfASuperUserByAnotherUserIsRejected(final String json) {
        actingAs(userAdmin);
        managedUser(superUser);

        assertRejectedUpdate(json);
    }

    @ParameterizedTest
    @ValueSource(strings = { PASSWORD_JSON, "{\"email\": \"attacker@example.org\"}", "{\"username\": \"attacker\"}", "{\"staffId\": 5}",
            "{\"email\": \"attacker@example.org\", \"roles\": [\"4\"]}" })
    void changingTheSignInDetailsOfAUserWithMorePermissionsIsRejected(final String json) {
        actingAs(userAdmin);
        managedUser(loanOfficer);

        assertRejectedUpdate(json);
    }

    @Test
    void sendingTheCurrentPasswordOfAUserWithMorePermissionsIsRejectedLikeAnyOther() {
        actingAs(userAdmin);
        managedUser(loanOfficer);

        assertRejectedUpdate("{\"password\": \"old\", \"repeatPassword\": \"old\"}");
    }

    @Test
    void aPreviousPasswordOfAUserWithMorePermissionsIsNotLookedUp() {
        actingAs(userAdmin);
        managedUser(loanOfficer);

        assertRejectedUpdate(PASSWORD_JSON);

        verifyNoInteractions(appUserPreviousPasswordRepository);
    }

    @Test
    void sendingTheCurrentPasswordOfACoveredUserIsAllowed() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(userCreator);

        underTest.updateUser(MANAGED_USER_ID, command("{\"firstname\": \"Jane\", \"password\": \"old\", \"repeatPassword\": \"old\"}"));

        assertEquals("Jane", managed.getFirstname());
    }

    @Test
    void otherDetailsOfAUserWithMorePermissionsCanBeChanged() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(loanOfficer);

        underTest.updateUser(MANAGED_USER_ID, command("{\"firstname\": \"Jane\"}"));

        assertEquals("Jane", managed.getFirstname());
    }

    @Test
    void sendingNoStaffMemberForAUserWithoutOneIsNotAChangeOfTheSignInDetails() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(loanOfficer);

        underTest.updateUser(MANAGED_USER_ID, command("{\"firstname\": \"Jane\", \"staffId\": null}"));

        assertEquals("Jane", managed.getFirstname());
    }

    @Test
    void theStaffMemberOfACoveredUserCanBeChanged() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(userCreator);
        final Staff staff = mock(Staff.class);
        when(staffRepository.findByOffice(eq(5L), any())).thenReturn(Optional.of(staff));

        underTest.updateUser(MANAGED_USER_ID, command("{\"staffId\": 5}"));

        assertSame(staff, managed.getStaff());
    }

    @Test
    void passwordChangeOfAUserWithMorePermissionsIsRejected() {
        actingAs(userAdmin);
        managedUser(loanOfficer);

        assertThrows(NoAuthorizationException.class, () -> underTest.changeUserPassword(MANAGED_USER_ID, command(PASSWORD_JSON)));

        verify(appUserRepository, never()).saveAndFlush(any(AppUser.class));
    }

    @Test
    void passwordChangeOfACoveredUserIsAllowed() {
        actingAs(userAdmin);
        final AppUser managed = managedUser(userCreator);

        underTest.changeUserPassword(MANAGED_USER_ID, command(PASSWORD_JSON));

        assertTrue(PASSWORD_ENCODER.matches("Zx7#vB2!nM5@q", managed.getPassword()));
    }

    @Test
    void deleteOfASuperUserByAnotherUserIsRejected() {
        actingAs(userAdmin);
        managedUser(superUser);

        assertThrows(NoAuthorizationException.class, () -> underTest.deleteUser(MANAGED_USER_ID));

        verify(appUserRepository, never()).save(any(AppUser.class));
    }

    private void assertRejectedUpdate(final String json) {
        assertThrows(NoAuthorizationException.class, () -> underTest.updateUser(MANAGED_USER_ID, command(json)));
        verify(appUserRepository, never()).saveAndFlush(any(AppUser.class));
    }

    private void create(final String roles) {
        underTest.createUser(command(createJson(roles)));
    }

    private static String createJson(final String roles) {
        return "{\"username\": \"jdoe\", \"firstname\": \"John\", \"lastname\": \"Doe\", "
                + "\"email\": \"jdoe@example.org\", \"officeId\": 1, \"sendPasswordToEmail\": false, "
                + "\"password\": \"Zx7#vB2!nM5@q\", \"repeatPassword\": \"Zx7#vB2!nM5@q\", \"roles\": [" + roles + "]}";
    }

    /**
     * Approves a pending request to create a user, handing the approved command to the real handler and service. Such a
     * request is no longer queued, but one queued by an older version can still be pending.
     */
    private void approveCreate(final String roles) {
        approve("CREATE_USER", null, createJson(roles), command -> new CreateUserCommandHandler(underTest).processCommand(command));
    }

    /** Uses the real validator, because it checks the permissions of the caller as well. */
    private void approveUpdate(final Long userId, final String json) {
        final AppUserWritePlatformService service = serviceWith(new UserDataValidator(fromJsonHelper, passwordValidationPolicyRepository));
        approve("UPDATE_USER", userId, json, command -> new UpdateUserCommandHandler(service).processCommand(command));
    }

    private void approve(final String permissionCode, final Long userId, final String json,
            final Function<JsonCommand, CommandProcessingResult> handler) {
        final AppUser maker = user(MAKER_ID, superUser);
        final CommandSource pending = mock(CommandSource.class);
        when(pending.isAwaitingApproval()).thenReturn(true);
        when(pending.getPermissionCode()).thenReturn(permissionCode);
        lenient().when(pending.getResourceId()).thenReturn(userId);
        when(pending.getMaker()).thenReturn(maker);
        when(pending.getCommandAsJson()).thenReturn(json);
        final CommandSourceRepository commandSourceRepository = mock(CommandSourceRepository.class);
        when(commandSourceRepository.findById(COMMAND_ID)).thenReturn(Optional.of(pending));
        final CommandProcessingService commandProcessingService = mock(CommandProcessingService.class);
        when(commandProcessingService.executeCommand(any(), any(), eq(true)))
                .thenAnswer(invocation -> handler.apply(invocation.getArgument(1)));

        new PortfolioCommandSourceWritePlatformServiceImpl(context, commandSourceRepository, fromJsonHelper, commandProcessingService,
                mock(SchedulerJobRunnerReadService.class), configurationDomainService, List.of()).approveEntry(COMMAND_ID);
    }

    private AppUserWritePlatformServiceJpaRepositoryImpl serviceWith(final UserDataValidator validator) {
        return new AppUserWritePlatformServiceJpaRepositoryImpl(context, userDomainService,
                new DefaultPlatformPasswordEncoder(PASSWORD_ENCODER), appUserRepository, officeRepositoryWrapper, roleRepository, validator,
                appUserPreviousPasswordRepository, staffRepository, configurationDomainService);
    }

    private void actingAs(final Role... roles) {
        final AppUser caller = user(CALLER_ID, roles);
        lenient().when(context.authenticatedUser()).thenReturn(caller);
        lenient().when(context.authenticatedUser(any(CommandWrapper.class))).thenReturn(caller);
    }

    private AppUser managedUser(final Role... roles) {
        final AppUser user = user(MANAGED_USER_ID, roles);
        lenient().when(appUserRepository.findById(MANAGED_USER_ID)).thenReturn(Optional.of(user));
        return user;
    }

    private static AppUser user(final Long id, final Role... roles) {
        final AppUser user = new AppUser(mock(Office.class), new User("user" + id, "{noop}old", List.of()), new HashSet<>(Set.of(roles)),
                "user" + id + "@example.org", "John", "Doe", null, false, false);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Role role(final Long id, final Permission... permissions) {
        final Role role = new Role("Role " + id, "Role " + id);
        ReflectionTestUtils.setField(role, "id", id);
        for (final Permission permission : permissions) {
            role.updatePermission(permission, true);
        }
        return role;
    }

    private JsonCommand command(final String json) {
        return JsonCommand.from(json, fromJsonHelper.parse(json), fromJsonHelper, null, MANAGED_USER_ID, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }
}
