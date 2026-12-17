@ExternalEventConfigurationScenario
@LoanOfficerAssignmentEventGatingFeature
Feature: Loan officer assignment business events leave the loan unchanged

  @TestRailId:C128057 @AdvancedPaymentAllocation
  Scenario: Verify that assigning a loan officer with the event enabled keeps the schedule of an overdue progressive loan
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_INTEREST_RECALCULATION_DAILY_TILL_PRECLOSE | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    # the 2nd installment is overdue and COB has not run for the loan
    When Admin sets the business date to "10 March 2024"
    When Admin enables external business event "LoanReassignOfficerBusinessEvent"
    When Admin takes a snapshot of the Loan repayment schedule and transactions
    When Admin assigns a new loan officer to the loan on "10 March 2024"
    Then Loan repayment schedule and transactions are the same as in the snapshot

  @TestRailId:C128058 @AdvancedPaymentAllocation
  Scenario: Verify that unassigning a loan officer with the event enabled keeps the schedule of an overdue progressive loan
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_INTEREST_RECALCULATION_DAILY_TILL_PRECLOSE | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    When Admin disables external business event "LoanReassignOfficerBusinessEvent"
    When Admin assigns a new loan officer to the loan on "01 February 2024"
    # the 2nd installment is overdue and COB has not run for the loan
    When Admin sets the business date to "10 March 2024"
    When Admin enables external business event "LoanRemoveOfficerBusinessEvent"
    When Admin takes a snapshot of the Loan repayment schedule and transactions
    When Admin unassigns the loan officer from the loan on "10 March 2024"
    Then Loan repayment schedule and transactions are the same as in the snapshot
