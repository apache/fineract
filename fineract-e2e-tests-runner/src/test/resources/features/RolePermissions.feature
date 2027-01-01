@RolePermissionsFeature
Feature: Role permissions

  @TestRailId:C132497
  Scenario: A user can only grant permissions that the user holds
    When Admin creates a role named "INPUT_VALIDATION_TARGET_ROLE"
    When Admin creates new user with "INPUT_VALIDATION_ROLE_EDITOR" username, "INPUT_VALIDATION_ROLE_EDITOR_ROLE" role name and given permissions:
      | READ_ROLE        |
      | UPDATE_ROLE      |
      | PERMISSIONS_ROLE |
    Then Created user can grant permission "READ_ROLE" to the last created role
    Then Created user cannot grant permission "ALL_FUNCTIONS" to the last created role
    Then Created user cannot grant permission "CREATE_LOAN" to the last created role

  @TestRailId:C132498
  Scenario: The super user role can only be modified by a user holding all functions
    When Admin creates new user with "INPUT_VALIDATION_SUPER_ROLE" username, "INPUT_VALIDATION_SUPER_ROLE_ROLE" role name and given permissions:
      | READ_ROLE        |
      | UPDATE_ROLE      |
      | PERMISSIONS_ROLE |
    Then Created user cannot modify the permissions of the super user role
    Then Admin can modify the permissions of the super user role

  @RestoreUserMakerChecker
  Scenario: With maker-checker enabled a role can only be assigned by a user who holds its permissions
    When Admin creates a role named "ROLE_ASSIGNMENT_TARGET_ROLE"
    When Admin grants permission "CREATE_LOAN" to the last created role
    When Admin creates new user with "ROLE_ASSIGNMENT_MAKER" username, "ROLE_ASSIGNMENT_MAKER_ROLE" role name and given permissions:
      | CREATE_USER |
      | CREATE_LOAN |
    When Created user is remembered as "maker"
    When Admin creates new user with "ROLE_ASSIGNMENT_LIMITED" username, "ROLE_ASSIGNMENT_LIMITED_ROLE" role name and given permissions:
      | CREATE_USER        |
      | CHECKER_SUPER_USER |
    When Created user is remembered as "limited checker super user"
    When Admin creates new user with "ROLE_ASSIGNMENT_CHECKER" username, "ROLE_ASSIGNMENT_CHECKER_ROLE" role name and given permissions:
      | CREATE_USER        |
      | CREATE_LOAN        |
      | CHECKER_SUPER_USER |
    When Created user is remembered as "checker super user"
    Given Global configuration "maker-checker" is enabled
    Given Maker-checker is enabled for permission "CREATE_USER"
# --- A maker is refused the role itself, and a request that carries a password is never queued ---
    Then "maker" cannot submit a user with the super user role
    Then "maker" cannot queue a user with the last created role for approval
# --- The request of a checker super user is not queued but runs at once, with the same role check ---
    Then "limited checker super user" cannot submit a user with the super user role
    Then "limited checker super user" cannot submit a user with the last created role
    Then "checker super user" cannot submit a user with the super user role
    Then "checker super user" can create a user with the last created role

  @RestoreUpdateUserMakerChecker
  Scenario: With maker-checker enabled a queued role assignment is approved only by a checker who holds the role's permissions
    When Admin creates a role named "QUEUED_ROLE_TARGET_ROLE"
    When Admin grants permission "CREATE_LOAN" to the last created role
    When Admin creates new user with "QUEUED_ROLE_MANAGED" username, "QUEUED_ROLE_MANAGED_ROLE" role name and given permissions:
      | READ_ROLE |
    When Created user is the user whose roles are changed
    When Admin creates new user with "QUEUED_ROLE_MAKER" username, "QUEUED_ROLE_MAKER_ROLE" role name and given permissions:
      | UPDATE_USER |
      | CREATE_LOAN |
    When Created user is remembered as "maker"
    When Admin creates new user with "QUEUED_ROLE_BARE_CHECKER" username, "QUEUED_ROLE_BARE_CHECKER_ROLE" role name and given permissions:
      | UPDATE_USER_CHECKER |
    When Created user is remembered as "checker without the role's permissions"
    When Admin creates new user with "QUEUED_ROLE_CHECKER" username, "QUEUED_ROLE_CHECKER_ROLE" role name and given permissions:
      | UPDATE_USER_CHECKER |
      | CREATE_LOAN         |
    When Created user is remembered as "checker"
    Given Global configuration "maker-checker" is enabled
    Given Maker-checker is enabled for permission "UPDATE_USER"
# --- The maker holds only UPDATE_USER and the role's permissions, so the change is queued, not applied ---
    When "maker" submits adding the last created role to the user whose roles are changed
    Then The role change awaits approval and the user does not hold the last created role
# --- Approving needs the checker permission, which the maker does not hold; the request keeps waiting ---
    Then "maker" cannot approve the role change because it is not a checker
    Then The role change awaits approval and the user does not hold the last created role
# --- Approving runs the change as the checker: the checker permission alone does not let it assign the role ---
    Then "checker without the role's permissions" cannot approve the role change because it lacks the permissions of the role
# --- A checker that holds UPDATE_USER_CHECKER and the role's permissions, but not UPDATE_USER, applies it ---
    When "maker" submits adding the last created role to the user whose roles are changed
    Then The role change awaits approval and the user does not hold the last created role
    When "checker" approves the role change
    Then The user whose roles are changed holds the last created role

  @RestoreUpdateUserMakerChecker
  Scenario: With maker-checker enabled a queued role assignment is rejected with only the checker permission, and the maker cannot check it
    When Admin creates a role named "REJECTED_ROLE_TARGET_ROLE"
    When Admin grants permission "CREATE_LOAN" to the last created role
    When Admin creates new user with "REJECTED_ROLE_MANAGED" username, "REJECTED_ROLE_MANAGED_ROLE" role name and given permissions:
      | READ_ROLE |
    When Created user is the user whose roles are changed
    When Admin creates new user with "REJECTED_ROLE_MAKER" username, "REJECTED_ROLE_MAKER_ROLE" role name and given permissions:
      | UPDATE_USER         |
      | UPDATE_USER_CHECKER |
      | CREATE_LOAN         |
    When Created user is remembered as "maker and checker"
    When Admin creates new user with "REJECTED_ROLE_NO_CHECKER" username, "REJECTED_ROLE_NO_CHECKER_ROLE" role name and given permissions:
      | UPDATE_USER |
      | CREATE_LOAN |
    When Created user is remembered as "other maker"
    When Admin creates new user with "REJECTED_ROLE_CHECKER" username, "REJECTED_ROLE_CHECKER_ROLE" role name and given permissions:
      | UPDATE_USER_CHECKER |
    When Created user is remembered as "checker without the role's permissions"
    Given Global configuration "maker-checker" is enabled
    Given Maker-checker is enabled for permission "UPDATE_USER"
    When "maker and checker" submits adding the last created role to the user whose roles are changed
    Then The role change awaits approval and the user does not hold the last created role
# --- Holding the checker permission does not let the maker check its own request ---
    Then "maker and checker" cannot approve its own role change
    Then The role change awaits approval and the user does not hold the last created role
# --- Rejecting needs the checker permission, and nothing else, because the change is never run ---
    Then "other maker" cannot reject the role change because it is not a checker
    When "checker without the role's permissions" rejects the role change
    Then No role change awaits approval and the user does not hold the last created role

  @RestoreUpdateUserMakerChecker
  Scenario: With maker-checker enabled a maker without the role's permissions cannot queue its assignment
    When Admin creates a role named "UNQUEUED_ROLE_TARGET_ROLE"
    When Admin grants permission "CREATE_LOAN" to the last created role
    When Admin creates new user with "UNQUEUED_ROLE_MANAGED" username, "UNQUEUED_ROLE_MANAGED_ROLE" role name and given permissions:
      | READ_ROLE |
    When Created user is the user whose roles are changed
    When Admin creates new user with "UNQUEUED_ROLE_MAKER" username, "UNQUEUED_ROLE_MAKER_ROLE" role name and given permissions:
      | UPDATE_USER |
    When Created user is remembered as "maker without the role's permissions"
    Given Global configuration "maker-checker" is enabled
    Given Maker-checker is enabled for permission "UPDATE_USER"
    Then "maker without the role's permissions" cannot submit adding the last created role to the user whose roles are changed
    Then No role change awaits approval and the user does not hold the last created role
