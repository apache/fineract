@SavingsAccountInteropFeature
Feature: Savings account interoperation transfers

  @TestRailId:C132499
  Scenario: Interop PREPARE puts the transfer amount on hold for a user with only the PREPARE_INTERTRANSFER permission
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "01 January 2026" submitted on date and a random external id
    And Approve EUR savings account on "01 January 2026" date
    And Activate EUR savings account on "01 January 2026" date
    And Client successfully deposits 1000 EUR to the savings account on "01 January 2026" date
    When Admin creates new user with "INTEROP_PREPARE_USER" username, "INTEROP_PREPARE_ROLE" role name and given permissions:
      | PREPARE_INTERTRANSFER |
    When Created user prepares an interop transfer of 100 EUR from the savings account
    Then The savings account has 100 EUR on hold and 900 EUR available balance

  @TestRailId:C132500
  Scenario: Interop PREPARE is refused and holds nothing when debits are blocked on the savings account
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "01 January 2026" submitted on date and a random external id
    And Approve EUR savings account on "01 January 2026" date
    And Activate EUR savings account on "01 January 2026" date
    And Client successfully deposits 1000 EUR to the savings account on "01 January 2026" date
    And Admin blocks debit transactions on the savings account
    When Admin creates new user with "INTEROP_PREPARE_USER" username, "INTEROP_PREPARE_ROLE" role name and given permissions:
      | PREPARE_INTERTRANSFER |
    Then Created user cannot prepare an interop transfer of 100 EUR from the savings account and gets 403 with "error.msg.savings.account.debit.transaction.not.allowed" error code
    Then The savings account has 0 EUR on hold and 1000 EUR available balance

  @TestRailId:C132501
  Scenario: Interop PREPARE is refused and holds nothing when the savings account is blocked
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "01 January 2026" submitted on date and a random external id
    And Approve EUR savings account on "01 January 2026" date
    And Activate EUR savings account on "01 January 2026" date
    And Client successfully deposits 1000 EUR to the savings account on "01 January 2026" date
    And Admin blocks the savings account
    When Admin creates new user with "INTEROP_PREPARE_USER" username, "INTEROP_PREPARE_ROLE" role name and given permissions:
      | PREPARE_INTERTRANSFER |
    Then Created user cannot prepare an interop transfer of 100 EUR from the savings account and gets 403 with "error.msg.saving.account.blocked.transaction.not.allowed" error code
    Then The savings account has 0 EUR on hold and 1000 EUR available balance

  Scenario: A prepared interop transfer can be committed
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "01 January 2026" submitted on date and a random external id
    And Approve EUR savings account on "01 January 2026" date
    And Activate EUR savings account on "01 January 2026" date
    And Client successfully deposits 1000 EUR to the savings account on "01 January 2026" date
    When Admin prepares an interop transfer of 100 EUR from the savings account
    Then The savings account has 100 EUR on hold and 900 EUR available balance
    When Admin commits the prepared interop transfer
    Then The savings account has 0 EUR on hold and 900 EUR available balance

  Scenario: A released interop transfer has ended and is not committed later
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "01 January 2026" submitted on date and a random external id
    And Approve EUR savings account on "01 January 2026" date
    And Activate EUR savings account on "01 January 2026" date
    And Client successfully deposits 1000 EUR to the savings account on "01 January 2026" date
    When Admin prepares an interop transfer of 100 EUR from the savings account
    Then The savings account has 100 EUR on hold and 900 EUR available balance
    When Admin releases the prepared interop transfer
    Then The savings account has 0 EUR on hold and 1000 EUR available balance
    Then Admin cannot commit the prepared interop transfer and gets 404 with "error.msg.interop.onhold.transfer.missing" error code
    Then The savings account has 0 EUR on hold and 1000 EUR available balance
