@LoanInterestWaiverFeature
Feature: Interest waiver transactions on loans

  @TestRailId:C132284
  Scenario: Verify that the payoff of a progressive loan does not accrue waived interest that was never accrued
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                             | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30 | 01 January 2026   | 1000           | 24                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 4                 | MONTHS                | 1              | MONTHS                 | 4                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 February 2026"
    # the principal of the first installment is paid, so the waiver goes to its interest
    And Customer makes "AUTOPAY" repayment on "01 February 2026" with 242.62 EUR transaction amount
    And Admin waives 5 EUR of the loan interest on "03 February 2026"
    And Loan Pay-off is made on "15 February 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 45.5 total Accruals
    And Loan Transactions tab has a "ACCRUAL" transaction with date "15 February 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 45.5  |        |
      | INCOME | 404000       | Interest Income         |       | 45.5   |

  @TestRailId:C132285
  Scenario: Verify that an interest waiver that closes a progressive loan does not accrue the waived interest
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                             | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30 | 01 January 2026   | 1000           | 24                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 4                 | MONTHS                | 1              | MONTHS                 | 4                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 February 2026"
    And Customer makes "AUTOPAY" repayment on "15 February 2026" with 1045.5 EUR transaction amount
    And Admin waives 5 EUR of the loan interest on "15 February 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 45.5 total Accruals
    And Loan Transactions tab has a "ACCRUAL" transaction with date "15 February 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 45.5  |        |
      | INCOME | 404000       | Interest Income         |       | 45.5   |
