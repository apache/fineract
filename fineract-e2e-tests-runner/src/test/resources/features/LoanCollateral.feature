@LoanCollateralFeature
Feature: LoanCollateral

  Scenario: Verify collateral is returned to the client when the loan is fully repaid - UC1: single repayment
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 6                          |
    Then Client has an available collateral quantity of 4
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    Then Client has an available collateral quantity of 4
    When Admin sets the business date to "02 January 2024"
    And Customer makes "AUTOPAY" repayment on "02 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "02 January 2024" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 1000.0 |
      | LIABILITY | 145023       | Suspense/Clearing account | 1000.0 |        |

  Scenario: Verify collateral is returned only once - UC2: full repayment after undo of the repayment that closed the loan
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 10                         |
    Then Client has an available collateral quantity of 0
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    Then Client has an available collateral quantity of 0
    When Admin sets the business date to "02 January 2024"
    And Customer makes "AUTOPAY" repayment on "02 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10
    When Customer undo "1"th repayment on "02 January 2024"
    Then Loan status will be "ACTIVE"
    When Admin sets the business date to "03 January 2024"
    And Customer makes "AUTOPAY" repayment on "03 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 02 January 2024  | Repayment        | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 03 January 2024  | Repayment        | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "03 January 2024" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 1000.0 |
      | LIABILITY | 145023       | Suspense/Clearing account | 1000.0 |        |

  Scenario: Verify collateral is returned only once - UC3: recovery payments on a written-off loan
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 10                         |
    Then Client has an available collateral quantity of 0
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2024"
    And Admin does write-off the loan on "02 January 2024"
    Then Loan status will be "CLOSED_WRITTEN_OFF"
    When Admin makes a recovery payment of 100 on the loan on "02 January 2024"
    Then Client has an available collateral quantity of 10
    When Admin makes a recovery payment of 200 on the loan on "02 January 2024"
    Then Client has an available collateral quantity of 10
    Then Loan status will be "CLOSED_WRITTEN_OFF"

  Scenario: Verify collateral is returned only once - UC4: refund closes the loan together with an interest refund
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | client collateral quantity |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_ACTUAL_ACTUAL_INTEREST_REFUND_FULL | 01 January 2024   | 1000           | 9.9                    | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 4                 | MONTHS                | 1              | MONTHS                 | 4                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | 10                         |
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    Then Client has an available collateral quantity of 0
    When Admin sets the business date to "22 January 2024"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "22 January 2024" with 1000 EUR transaction amount and system-generated Idempotency key
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 22 January 2024  | Merchant Issued Refund | 1000.0 | 994.32    | 5.68     | 0.0  | 0.0       | 5.68         | false    | false    |
      | 22 January 2024  | Interest Refund        | 5.68   | 5.68      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 22 January 2024  | Accrual                | 5.68   | 0.0       | 5.68     | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Client has an available collateral quantity of 10

  Scenario: Verify collateral is returned only once - UC5: loan collateral is deleted after the loan is closed
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 10                         |
    Then Client has an available collateral quantity of 0
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2024"
    And Customer makes "AUTOPAY" repayment on "02 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10
    When Admin deletes the collateral of the loan
    Then Client has an available collateral quantity of 10

  Scenario: Verify collateral is returned to the client when it is deleted while still pledged
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 6                          |
    Then Client has an available collateral quantity of 4
    When Admin deletes the collateral of the loan
    Then Client has an available collateral quantity of 10

  Scenario: Verify collateral is returned only once - UC6: collateral quantity is changed after the loan is reopened and back in approval
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 4                          |
    Then Client has an available collateral quantity of 6
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2024"
    And Customer makes "AUTOPAY" repayment on "02 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10
    When Customer undo "1"th repayment on "02 January 2024"
    Then Loan status will be "ACTIVE"
    When Admin successfully undo disbursal
    Then Admin can successfully undone the loan approval
    When Admin modifies the loan to pledge a collateral quantity of 6
    Then Client has an available collateral quantity of 4
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    And Customer makes "AUTOPAY" repayment on "02 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10

  Scenario: Verify collateral is returned only once - UC7: loan application is withdrawn after the loan is reopened and back in approval
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin adds a collateral with quantity 10 to the client
    And Admin creates a fully customized loan with the following data:
      | LoanProduct | submitted on date | with Principal | client collateral quantity |
      | LP1         | 01 January 2024   | 1000           | 4                          |
    Then Client has an available collateral quantity of 6
    When Admin successfully approves the loan on "01 January 2024" with "1000" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2024"
    And Customer makes "AUTOPAY" repayment on "02 January 2024" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Client has an available collateral quantity of 10
    When Customer undo "1"th repayment on "02 January 2024"
    Then Loan status will be "ACTIVE"
    When Admin successfully undo disbursal
    Then Admin can successfully undone the loan approval
    When Admin successfully withdrawn the loan on "02 January 2024"
    Then Loan status will be "WITHDRAWN"
    Then Client has an available collateral quantity of 10
