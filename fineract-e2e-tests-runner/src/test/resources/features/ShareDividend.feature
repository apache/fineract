@ShareDividend
Feature: ShareDividend

  @TestRailId:C132503
  Scenario: Posting a share dividend settles a zero allocation without a savings transaction
    When Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product
    When Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    And Admin creates an active share account with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    When Admin creates a client with random data
    And Client creates a "second" new EUR savings account with "01 January 2025" submitted on date
    And Approve "second" EUR savings account on "01 January 2025" date
    And Activate "second" EUR savings account on "01 January 2025" date
    And Admin creates an active share account with 100 shares linked to the "second" EUR savings account on "01 January 2025" date
    When Admin sets the business date to "01 March 2025"
    And Admin successfully runs the "UPDATE_SAVINGS_DORMANT_ACCOUNTS" job
    Then "first" EUR savings account has sub-status "Inactive"
    And "second" EUR savings account has sub-status "Inactive"
#   Equal holdings share one cent: the lower share account id gets 0.01 and the other 0.00
    When Admin creates and approves a share dividend of "0.01" for "01 January 2025" to "31 January 2025"
    And Admin successfully runs the "POST_DIVIDENDS_FOR_SHARES" job
    Then Share dividend details have the following data:
      | Savings account | Amount | Status          | Savings transaction |
      | first           | 0.01   | Dividend Posted | true                |
      | second          | 0.00   | Dividend Posted | false               |
    And "first" Savings Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount |
      | 01 March 2025    | Dividend Payout  | 0.01   |
    And "second" EUR savings account has no transactions
    And "second" EUR savings account has sub-status "Inactive"

  Scenario: Create and delete a pending share dividend
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      And Admin creates an active share account with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      When Admin creates a share dividend of "10.00" for "01 January 2025" to "31 January 2025"
      And Admin deletes the pending share dividend
      Then The share dividend is no longer present

  @AccessControlCoverage
  Scenario: Only a holder of approve share dividend permission can approve a share dividend
      When Admin sets the business date to "01 January 2025"
      And Admin creates a EUR savings product with dormancy tracking
      And Admin creates a EUR share product
      When Admin creates a client with random data
      And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
      And Approve "first" EUR savings account on "01 January 2025" date
      And Activate "first" EUR savings account on "01 January 2025" date
      And Admin creates an active share account with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
      When Admin creates a share dividend of "10.00" for "01 January 2025" to "31 January 2025"
      When Admin creates user "dividend reader" holding only the permissions "READ_CLIENT"
      Then "dividend reader" cannot send PUT "shareproduct/{shareProductId}/dividend/{shareDividendId}" with command "approve" and body '{}', with status 403 and the message "APPROVE_DIVIDEND_SHAREPRODUCT"