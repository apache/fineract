@TrialBalance
Feature: Update Trial Balance Details job

  Scenario: The job writes trial balance rows with their own ids
    Given the trial balance table is empty
    When Admin sets the business date to "15 January 2026"
    And Admin posts a manual journal entry of 100 dated "10 January 2026" between two new GL accounts
    And Admin successfully runs the "UPDATE_TRIAL_BALANCE_DETAILS" job
    Then the trial balance rows of those GL accounts have the amounts 100 and -100 and their own ids
