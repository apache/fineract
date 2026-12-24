@SavingsAdjustTransactionEventFeature
Feature: SavingsAdjustTransactionEvent

  Scenario: Verify that the undo of a savings deposit raises the adjust transaction event
    When Admin sets the business date to "1 June 2022"
    And Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 June 2022" submitted on date
    And Approve EUR savings account on "1 June 2022" date
    And Activate EUR savings account on "1 June 2022" date
    And Client successfully deposits 1000 EUR to the savings account on "1 June 2022" date
    And Admin undoes the last EUR deposit of the savings account
    Then SavingsAdjustTransactionBusinessEvent is raised for the last EUR deposit without a new transaction

  Scenario: Verify that the reverse of a savings deposit raises the adjust transaction event with the reversal
    When Admin sets the business date to "1 June 2022"
    And Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 June 2022" submitted on date
    And Approve EUR savings account on "1 June 2022" date
    And Activate EUR savings account on "1 June 2022" date
    And Client successfully deposits 1000 EUR to the savings account on "1 June 2022" date
    And Admin reverses the last EUR deposit of the savings account
    Then SavingsAdjustTransactionBusinessEvent is raised for the last EUR deposit with a new transaction of 1000 EUR

  Scenario: Verify that the modification of a savings deposit raises the adjust transaction event with the replacement
    When Admin sets the business date to "1 June 2022"
    And Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 June 2022" submitted on date
    And Approve EUR savings account on "1 June 2022" date
    And Activate EUR savings account on "1 June 2022" date
    And Client successfully deposits 1000 EUR to the savings account on "1 June 2022" date
    And Admin modifies the last EUR deposit of the savings account to 400 EUR on "1 June 2022" date
    Then SavingsAdjustTransactionBusinessEvent is raised for the last EUR deposit with a new transaction of 400 EUR

  @ExternalEventConfigurationScenario
  Scenario: Verify that the undo of a savings deposit raises no adjust transaction event while the event is disabled
    When Admin sets the business date to "1 June 2022"
    And Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 June 2022" submitted on date
    And Approve EUR savings account on "1 June 2022" date
    And Activate EUR savings account on "1 June 2022" date
    And Client successfully deposits 1000 EUR to the savings account on "1 June 2022" date
    And Admin disables external business event "SavingsAdjustTransactionBusinessEvent"
    And Admin undoes the last EUR deposit of the savings account
    Then SavingsAdjustTransactionBusinessEvent is not raised for the last EUR deposit
