@ShareAccount
Feature: ShareAccount

  @TestRailId:C132502
  Scenario: Submit, approve, and activate a share account
    When Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product
    When Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Submitted and pending approval"
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Approved"
    When Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Active" and 100 approved shares

  Scenario: Undo approval on an approved share account
        When Admin sets the business date to "01 January 2025"
        And Admin creates a EUR savings product with dormancy tracking
        And Admin creates a EUR share product
        When Admin creates a client with random data
        And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
        And Approve "first" EUR savings account on "01 January 2025" date
        And Activate "first" EUR savings account on "01 January 2025" date
        When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
        And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
        Then Share account linked to the "first" EUR savings account has status "Approved"
        When Admin undoes approval of the share account linked to the "first" EUR savings account
        Then Share account linked to the "first" EUR savings account has status "Submitted and pending approval"

  Scenario: Reject a submitted share account application
        When Admin sets the business date to "01 January 2025"
        And Admin creates a EUR savings product with dormancy tracking
        And Admin creates a EUR share product
        When Admin creates a client with random data
        And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
        And Approve "first" EUR savings account on "01 January 2025" date
        And Activate "first" EUR savings account on "01 January 2025" date
        When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
        When Admin rejects the share account linked to the "first" EUR savings account on "01 January 2025" date
        Then Share account linked to the "first" EUR savings account has status "Rejected"