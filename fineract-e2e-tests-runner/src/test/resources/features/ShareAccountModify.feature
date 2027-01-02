@ShareAccount
Feature: ShareAccountModify

  Background:
    Given Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with cash based accounting
    And Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date

  Scenario: Changing only the external id of a share application does not charge the fees again
    When Admin submits a share application for 100 shares with a purchase fee of 5 and an activation fee of 10 linked to the "first" EUR savings account on "01 January 2025" date
    Then Share account linked to the "first" EUR savings account has the following transaction amounts:
      | Type                          | Shares | Amount | Fee | Paid  |
      | purchasedSharesType.purchased | 100    | 205.0  | 5.0 | 200.0 |
      | charge.payment                |        | 10.0   | 0.0 | 0.0   |
    When Admin sets the business date to "02 January 2025"
    And Admin changes only the external id of the share application linked to the "first" EUR savings account
    Then Share account linked to the "first" EUR savings account has 0 approved shares and 100 pending shares
    And Share account linked to the "first" EUR savings account has the following transaction amounts:
      | Type                          | Shares | Amount | Fee | Paid  |
      | purchasedSharesType.purchased | 100    | 205.0  | 5.0 | 200.0 |
      | charge.payment                |        | 10.0   | 0.0 | 0.0   |
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 205.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Fee income      | CREDIT | 5.0    |
    When Admin approves the share account linked to the "first" EUR savings account on "02 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "02 January 2025" date
    Then Share account linked to the "first" EUR savings account has 100 approved shares and 0 pending shares
    And Share account linked to the "first" EUR savings account has the following transaction amounts:
      | Type                          | Shares | Amount | Fee | Paid  |
      | purchasedSharesType.purchased | 100    | 205.0  | 5.0 | 205.0 |
      | charge.payment                |        | 10.0   | 0.0 | 10.0  |
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 205.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Fee income      | CREDIT | 5.0    |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 10.0   |
      | 02 January 2025 | Fee income      | CREDIT | 10.0   |

  Scenario: Changing the fees of a share application replaces the fees
    When Admin submits a share application for 100 shares with a purchase fee of 5 and an activation fee of 10 linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin changes the fees of the share application linked to the "first" EUR savings account to a purchase fee of 7 and an activation fee of 12
    Then Share account linked to the "first" EUR savings account has 0 approved shares and 100 pending shares
    And Share account linked to the "first" EUR savings account has the following transaction amounts:
      | Type                          | Shares | Amount | Fee | Paid  |
      | purchasedSharesType.purchased | 100    | 207.0  | 7.0 | 200.0 |
      | charge.payment                |        | 12.0   | 0.0 | 0.0   |
    When Admin approves the share account linked to the "first" EUR savings account on "02 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "02 January 2025" date
    Then The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 205.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Fee income      | CREDIT | 5.0    |
      | 02 January 2025 | Share reference | CREDIT | 205.0  |
      | 02 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 02 January 2025 | Fee income      | DEBIT  | 5.0    |
      | 01 January 2025 | Share reference | DEBIT  | 207.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Fee income      | CREDIT | 7.0    |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 12.0   |
      | 02 January 2025 | Fee income      | CREDIT | 12.0   |

  Scenario: The dividend counts only the current number of shares of a changed share application
    When Admin submits a share application for 100 shares with a purchase fee of 5 and an activation fee of 10 linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin changes the share application linked to the "first" EUR savings account to 200 shares
    Then Share account linked to the "first" EUR savings account has 0 approved shares and 200 pending shares
    And Share account linked to the "first" EUR savings account has the following transaction amounts:
      | Type                          | Shares | Amount | Fee | Paid  |
      | purchasedSharesType.purchased | 200    | 405.0  | 5.0 | 400.0 |
      | charge.payment                |        | 10.0   | 0.0 | 0.0   |
    When Admin approves the share account linked to the "first" EUR savings account on "02 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "02 January 2025" date
    Then Share account linked to the "first" EUR savings account has 200 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 205.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Fee income      | CREDIT | 5.0    |
      | 02 January 2025 | Share reference | CREDIT | 205.0  |
      | 02 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 02 January 2025 | Fee income      | DEBIT  | 5.0    |
      | 01 January 2025 | Share reference | DEBIT  | 405.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 400.0  |
      | 01 January 2025 | Fee income      | CREDIT | 5.0    |
      | 01 January 2025 | Share suspense  | DEBIT  | 400.0  |
      | 01 January 2025 | Share equity    | CREDIT | 400.0  |
      | 02 January 2025 | Share reference | DEBIT  | 10.0   |
      | 02 January 2025 | Fee income      | CREDIT | 10.0   |
    When Admin creates a client with random data
    And Client creates a "second" new EUR savings account with "01 January 2025" submitted on date
    And Approve "second" EUR savings account on "01 January 2025" date
    And Activate "second" EUR savings account on "01 January 2025" date
    And Admin creates an active share account with 200 shares linked to the "second" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "01 February 2025"
    And Admin creates and approves a share dividend of "1000" for "01 January 2025" to "31 January 2025"
    Then Share dividend details have the following data:
      | Savings account | Amount | Status             | Savings transaction |
      | first           | 500.00 | Dividend Initiated | false               |
      | second          | 500.00 | Dividend Initiated | false               |
