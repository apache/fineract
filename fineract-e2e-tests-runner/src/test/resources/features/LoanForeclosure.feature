@LoanForeclosureFeature
Feature: Loan foreclosure

  @TestRailId:C132276
  Scenario: Verify that a backdated foreclosure reverses the journal entries of a later accrual
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                             | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30 | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 March 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan has the following Journal entries on "31 March 2026", including reversed transactions:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 24.89 |        |
      | INCOME | 404000       | Interest Income         |       | 24.89  |
    When Admin sets the business date to "01 April 2026"
    And Admin forecloses the loan on "15 March 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has the following Journal entries on "31 March 2026", including reversed transactions:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 24.89 |        |
      | INCOME | 404000       | Interest Income         |       | 24.89  |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 24.89  |
      | INCOME | 404000       | Interest Income         | 24.89 |        |
