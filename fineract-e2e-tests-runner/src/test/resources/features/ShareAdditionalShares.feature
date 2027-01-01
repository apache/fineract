@ShareAccount
Feature: ShareAdditionalShares

  Background:
    Given Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with cash based accounting
    And Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date
    And Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date

  Scenario: Additional shares are approved only once
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin applies for 50 additional shares on the share account linked to the "first" EUR savings account on "02 January 2025" date
    Then Share account linked to the "first" EUR savings account has 100 approved shares and 50 pending shares
    When Admin approves the last purchase of the share account linked to the "first" EUR savings account as additional shares
    Then Share account linked to the "first" EUR savings account has 150 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 100.0  |
      | 02 January 2025 | Share suspense  | CREDIT | 100.0  |
      | 02 January 2025 | Share suspense  | DEBIT  | 100.0  |
      | 02 January 2025 | Share equity    | CREDIT | 100.0  |
    And Approving the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.requestedShares.is.not.pending.for.approval"
    And Rejecting the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.requestedShares.is.not.pending.for.approval"
    And Share account linked to the "first" EUR savings account has 150 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 100.0  |
      | 02 January 2025 | Share suspense  | CREDIT | 100.0  |
      | 02 January 2025 | Share suspense  | DEBIT  | 100.0  |
      | 02 January 2025 | Share equity    | CREDIT | 100.0  |

  Scenario: The initial purchase is not approved or rejected as additional shares
    Then Approving the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Rejecting the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Share account linked to the "first" EUR savings account has 0 approved shares and 100 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    Then Approving the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Rejecting the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Share account linked to the "first" EUR savings account has 100 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |

  Scenario: A share account is not closed while an additional purchase is pending, and is closed after its rejection
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin applies for 50 additional shares on the share account linked to the "first" EUR savings account on "02 January 2025" date
    And Admin sets the business date to "03 January 2025"
    Then Closing the share account linked to the "first" EUR savings account on "03 January 2025" date is refused with "validation.msg.sharesaccount.share.account.cannot.be.closed.with.pending.purchases"
    And Share account linked to the "first" EUR savings account has status "Active"
    And Share account linked to the "first" EUR savings account has 100 approved shares and 50 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 100.0  |
      | 02 January 2025 | Share suspense  | CREDIT | 100.0  |
    When Admin rejects the last purchase of the share account linked to the "first" EUR savings account as additional shares
    And Admin closes the share account linked to the "first" EUR savings account on "03 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Closed"
    And Approving the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Rejecting the last purchase of the share account linked to the "first" EUR savings account as additional shares is refused with "validation.msg.sharesaccount.is.not.in.active.state"
    And Share account linked to the "first" EUR savings account has 0 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 100.0  |
      | 02 January 2025 | Share suspense  | CREDIT | 100.0  |
      | 02 January 2025 | Share suspense  | DEBIT  | 100.0  |
      | 02 January 2025 | Share reference | CREDIT | 100.0  |
      | 03 January 2025 | Share equity    | DEBIT  | 200.0  |
      | 03 January 2025 | Share reference | CREDIT | 200.0  |

  Scenario: A share account is closed after its additional purchase is approved
    When Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "02 January 2025"
    And Admin applies for 50 additional shares on the share account linked to the "first" EUR savings account on "02 January 2025" date
    And Admin sets the business date to "03 January 2025"
    And Admin approves the last purchase of the share account linked to the "first" EUR savings account as additional shares
    And Admin closes the share account linked to the "first" EUR savings account on "03 January 2025" date
    Then Share account linked to the "first" EUR savings account has status "Closed"
    And Share account linked to the "first" EUR savings account has 0 approved shares and 0 pending shares
    And The share product has only the following journal entries:
      | Date            | Account         | Type   | Amount |
      | 01 January 2025 | Share reference | DEBIT  | 200.0  |
      | 01 January 2025 | Share suspense  | CREDIT | 200.0  |
      | 01 January 2025 | Share suspense  | DEBIT  | 200.0  |
      | 01 January 2025 | Share equity    | CREDIT | 200.0  |
      | 02 January 2025 | Share reference | DEBIT  | 100.0  |
      | 02 January 2025 | Share suspense  | CREDIT | 100.0  |
      | 02 January 2025 | Share suspense  | DEBIT  | 100.0  |
      | 02 January 2025 | Share equity    | CREDIT | 100.0  |
      | 03 January 2025 | Share equity    | DEBIT  | 300.0  |
      | 03 January 2025 | Share reference | CREDIT | 300.0  |
