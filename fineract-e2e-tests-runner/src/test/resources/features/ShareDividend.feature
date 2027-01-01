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
