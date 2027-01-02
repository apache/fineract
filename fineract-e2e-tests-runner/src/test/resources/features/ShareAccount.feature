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

  Scenario: Apply and approve additional shares on an active share account
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
      And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
      Then Share account linked to the "first" EUR savings account has status "Active" and 100 approved shares
      When Admin sends POST "accounts/share/{shareAccountId}" with command "applyadditionalshares" and body '{"requestedDate":"01 January 2025","requestedShares":50,"dateFormat":"d MMMM yyyy","locale":"en"}'
      And Admin approves the latest additional shares on the share account linked to the "first" EUR savings account
      Then Share account linked to the "first" EUR savings account has status "Active" and 150 approved shares

  Scenario: Apply and reject additional shares on an active share account
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
      And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
      When Admin sends POST "accounts/share/{shareAccountId}" with command "applyadditionalshares" and body '{"requestedDate":"01 January 2025","requestedShares":50,"dateFormat":"d MMMM yyyy","locale":"en"}'
      And Admin rejects the latest additional shares on the share account linked to the "first" EUR savings account
      Then Share account linked to the "first" EUR savings account has status "Active" and 100 approved shares

  @AccessControlCoverage
  Scenario: Only a holder of approve additional shares permission can approve additional shares
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
      And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
      When Admin sends POST "accounts/share/{shareAccountId}" with command "applyadditionalshares" and body '{"requestedDate":"01 January 2025","requestedShares":50,"dateFormat":"d MMMM yyyy","locale":"en"}'
      When Admin creates user "share reader" holding only the permissions "READ_CLIENT"
      Then "share reader" cannot send POST "accounts/share/{shareAccountId}" with command "approveadditionalshares" and body '{"requestedShares":[{"id":1}]}', with status 403 and the message "APPROVEADDITIONALSHARES_SHAREACCOUNT"
      Then Share account linked to the "first" EUR savings account has status "Active" and 100 approved shares

  Scenario: Redeem partial shares on an active share account
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
      And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
      Then Share account linked to the "first" EUR savings account has status "Active" and 100 approved shares
      When Admin sends POST "accounts/share/{shareAccountId}" with command "redeemshares" and body '{"requestedDate":"01 January 2025","requestedShares":40,"dateFormat":"d MMMM yyyy","locale":"en"}'
      Then Share account linked to the "first" EUR savings account has status "Active" and 60 approved shares

  Scenario: Close an active share account
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
      And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
      When Admin sends POST "accounts/share/{shareAccountId}" with command "close" and body '{"closedDate":"01 January 2025","note":"Closing share account","dateFormat":"d MMMM yyyy","locale":"en"}'
      Then Share account linked to the "first" EUR savings account has status "Closed"

  @AccessControlCoverage
  Scenario: Only a holder of close share account permission can close a share account
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
      And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
      When Admin creates user "share reader" holding only the permissions "READ_CLIENT"
      Then "share reader" cannot send POST "accounts/share/{shareAccountId}" with command "close" and body '{"closedDate":"01 January 2025","note":"Closing share account","dateFormat":"d MMMM yyyy","locale":"en"}', with status 403 and the message "CLOSE_SHAREACCOUNT"
      Then Share account linked to the "first" EUR savings account has status "Active" and 100 approved shares