@ShareAccount
Feature: ShareRedeemAndClose

  Background:
    Given Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with cash based accounting
    And Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    And Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date

  Scenario: Redeem and close are refused before the share account is activated
    Then Redeeming 30 shares of the share account linked to the "first" EUR savings account on "01 January 2025" date is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Closing the share account linked to the "first" EUR savings account on "01 January 2025" date is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Share account linked to the "first" EUR savings account has status "Submitted and pending approval"
    And Share account linked to the "first" EUR savings account has 0 approved shares and 100 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    Then Redeeming 30 shares of the share account linked to the "first" EUR savings account on "01 January 2025" date is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Closing the share account linked to the "first" EUR savings account on "01 January 2025" date is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Share account linked to the "first" EUR savings account has status "Approved"
    And Share account linked to the "first" EUR savings account has 100 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |

  Scenario: Redeem shares and close an active share account
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin redeems 30 shares of the share account linked to the "first" EUR savings account on "02 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Active"
    And Share account linked to the "first" EUR savings account has 70 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share equity    | DEBIT  | 60.0   |
      | 02 January 2025 | Share reference | CREDIT | 60.0   |
    When Admin sets the business date to "03 January 2025"
    And Admin closes the share account linked to the "first" EUR savings account on "03 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Closed"
    And Share account linked to the "first" EUR savings account has 0 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share equity    | DEBIT  | 60.0   |
      | 02 January 2025 | Share reference | CREDIT | 60.0   |
      | 03 January 2025 | Share equity    | DEBIT  | 140.0  |
      | 03 January 2025 | Share reference | CREDIT | 140.0  |

  Scenario: Redeem and a second close are refused after the share account is closed
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin closes the share account linked to the "first" EUR savings account on "02 January 2025" date
    Then Redeeming 30 shares of the share account linked to the "first" EUR savings account on "02 January 2025" date is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Closing the share account linked to the "first" EUR savings account on "02 January 2025" date is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Share account linked to the "first" EUR savings account has status "Closed"
    And Share account linked to the "first" EUR savings account has 0 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share equity    | DEBIT  | 200.0  |
      | 02 January 2025 | Share reference | CREDIT | 200.0  |
