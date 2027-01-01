@FixedDepositAccountNote
Feature: FixedDepositAccountNote

  @TestRailId:C132467
  Scenario: As a user I would like the note I send with a fixed deposit to be saved
    When Admin sets the business date to "1 June 2022"
    And Admin creates a client with random data
    And Admin creates a EUR fixed deposit product
    And Client creates a new EUR fixed deposit account with "1 June 2022" submitted on date
    And Approve EUR fixed deposit account on "1 June 2022" date
    And Activate EUR fixed deposit account on "1 June 2022" date
    And Client deposits 1000 EUR to the fixed deposit account on "1 June 2022" date with the note "Deposit made at the branch"
    Then The last fixed deposit transaction has the note "Deposit made at the branch"
