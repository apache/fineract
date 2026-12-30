@RequestSecurityFeature
Feature: Request security

  @TestRailId:C132493
  Scenario: The API accepts the admin credentials for the configured tenant and opens no session
    When A request for an office is sent with the admin credentials
    Then The request is answered with status 200
    And The response opens no session

  @TestRailId:C132494
  Scenario: The API refuses credentials for a tenant that does not exist
    When A request for an office is sent with the admin credentials for tenant "no-such-tenant"
    Then The request is answered with status 400

  @TestRailId:C132495
  Scenario: The API refuses a bearer token that it did not sign
    When A request for an office is sent with a bearer token that names tenant "default" and is not signed
    Then The request is answered with status 401

  @TestRailId:C132496
  Scenario: The audit trail does not keep the password of a new user
    When Admin creates new user with "REQ_SEC_AUDIT" username, "REQ_SEC_AUDIT_ROLE" role name and given permissions:
      | READ_OFFICE |
    Then The audit trail of the created user does not contain its password
