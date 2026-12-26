@ShareAccount
Feature: ShareAccount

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

  Scenario: Two approvals at the same time do not sell more shares than the product issued
    When Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with 100 issued shares
    When Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    And Client creates a "second" new EUR savings account with "01 January 2025" submitted on date
    And Approve "second" EUR savings account on "01 January 2025" date
    And Activate "second" EUR savings account on "01 January 2025" date
    When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    And Admin submits a share account application with 100 shares linked to the "second" EUR savings account on "01 January 2025" date
    When Admin approves the share accounts linked to the "first" and "second" EUR savings accounts at the same time on "01 January 2025" date, only one succeeds
    Then Share accounts linked to the "first" and "second" EUR savings accounts have 100 approved shares in total

  Scenario: Two approvals at the same time are both counted by the product
    When Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with 200 issued shares
    When Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    And Client creates a "second" new EUR savings account with "01 January 2025" submitted on date
    And Approve "second" EUR savings account on "01 January 2025" date
    And Activate "second" EUR savings account on "01 January 2025" date
    And Client creates a "third" new EUR savings account with "01 January 2025" submitted on date
    And Approve "third" EUR savings account on "01 January 2025" date
    And Activate "third" EUR savings account on "01 January 2025" date
    When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    And Admin submits a share account application with 100 shares linked to the "second" EUR savings account on "01 January 2025" date
    And Admin submits a share account application with 100 shares linked to the "third" EUR savings account on "01 January 2025" date
    When Admin approves the share accounts linked to the "first" and "second" EUR savings accounts at the same time on "01 January 2025" date, both succeed
    Then Share accounts linked to the "first" and "second" EUR savings accounts have 200 approved shares in total
    And Admin fails to approve the share account linked to the "third" EUR savings account on "01 January 2025" date because not enough shares are left

  Scenario: Two redemptions at the same time do not redeem the same shares twice
    When Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with 100 issued shares
    When Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    When Admin sets the business date to "01 February 2025"
    And Admin redeems 100 shares twice at the same time from the share account linked to the "first" EUR savings account on "01 February 2025" date, only one succeeds
    Then Share account linked to the "first" EUR savings account has 0 approved shares
