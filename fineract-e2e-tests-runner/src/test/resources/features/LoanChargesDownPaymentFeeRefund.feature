@LoanChargesDownPaymentFeeRefundFeature
Feature: LoanChargesDownPaymentFeeRefund

  Background:
    Given Down payment fee charges and loan products exist

  @TestRailId:C119679
  Scenario: Verify Fee Refund is created on Merchant Issued Refund for flat down payment fee - UC1
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 0.0  | 0.0    | 25.0        |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 275.0 | 0.0        | 0.0  | 750.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
    Then Loan Transactions tab has a "DOWN_PAYMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 250.0  |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 25.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 275.0 |        |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        | false    | false    |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 179.17| 179.17     | 0.0  | 70.83       |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 166.67| 166.67     | 0.0  | 83.33       |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 166.66| 166.66     | 0.0  | 83.34       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 787.5  | 512.5      | 0.0  | 237.5       |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
    Then Loan Transactions tab has a "MERCHANT_ISSUED_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 500.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 500.0 |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119680
  Scenario: Verify Fee Refund is NOT created on Merchant Issued Refund when product has no fee refund config - UC2
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119681
  Scenario: Verify Fee Refund is created on Payout Refund for flat down payment fee - UC3
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Payout Refund    | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Fee Refund       | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        | false    | false    |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  | 15 January 2026 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 250.0      | 0.0  | 0.0         |
      | 3  | 15   | 31 January 2026  | 15 January 2026 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 250.0      | 0.0  | 0.0         |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 12.5  | 12.5       | 0.0  | 237.5       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 787.5 | 512.5      | 0.0  | 237.5       |
    Then Loan Transactions tab has a "PAYOUT_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 500.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 500.0 |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119682
  Scenario: Verify multiple refunds create proportional Fee Refunds and the total Fee Refund is capped by the Down Payment fee - UC4
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 275.0 | 0.0        | 0.0  | 750.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    When Admin sets the business date to "10 January 2026"
    When Admin adds "LOAN_NSF_FEE" due date charge with "10 January 2026" due date and 500.0 EUR transaction amount
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    # 1st Fee Refund: 600 / 1000 * 25 = 15.0 (Fee Refund credit is allocated to outstanding NSF penalty)
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 400.0     | 0.0      | 0.0  | 200.0     | 350.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 15.0      | 350.0        | false    | false    |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid   | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0    |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 500.0     | 750.0 | 348.33 | 348.33     | 0.0  | 401.67      |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 133.33 | 133.33     | 0.0  | 116.67      |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 133.34 | 133.34     | 0.0  | 116.66      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 500.0     | 1525.0 | 890.0 | 615.0      | 0.0  | 635.0       |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 15.0   |
      | INCOME | 404007       | Fee Income              | 15.0  |        |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    # 2nd Fee Refund would be 15.0, but only 25 - 15 = 10.0 remains under the DP-fee cap
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 400.0     | 0.0      | 0.0  | 200.0     | 350.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 15.0      | 350.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 350.0     | 0.0      | 0.0  | 250.0     | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 10.0      | 0.0          | false    | false    |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 500.0     | 750.0 | 725.0 | 725.0      | 0.0  | 25.0        |
      | 3  | 15   | 31 January 2026  | 15 January 2026 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 250.0      | 0.0  | 0.0         |
      | 4  | 15   | 15 February 2026 | 15 January 2026 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 250.0      | 0.0  | 0.0         |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 500.0     | 1525.0 | 1500.0 | 1225.0     | 0.0  | 25.0        |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at     | Due as of       | Calculation type | Due   | Paid  | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment       | 01 January 2026 | Flat             | 25.0  | 25.0  | 0.0    | 0.0         |
      | NSF fee          | true      | Specified due date | 10 January 2026 | Flat             | 500.0 | 475.0 | 0.0    | 25.0        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 10.0   |
      | INCOME | 404007       | Fee Income              | 10.0  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119683
  Scenario: Verify Fee Refund with multi-disburse and multiple Down Payment fees - UC5
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 01 January 2026  | Down Payment     | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 375.0        | false    | false    |
    When Admin sets the business date to "02 January 2026"
    When Admin successfully disburse the loan on "02 January 2026" with "500" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "02 January 2026"
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
      | Down Payment Fee | false     | Down Payment   | 02 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 01 January 2026  | Down Payment     | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 375.0        | false    | false    |
      | 02 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    | false    |
      | 02 January 2026  | Down Payment     | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    # 500 / 1000 (total disbursed) * (25 + 25) = 25.0
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 01 January 2026  | Down Payment           | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 375.0        | false    | false    |
      | 02 January 2026  | Disbursement           | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    | false    |
      | 02 January 2026  | Down Payment           | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 25.0   | 25.0      | 0.0      | 0.0  | 0.0       | 225.0        | false    | false    |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 25.0   |
      | INCOME | 404007       | Fee Income       | 25.0  |        |
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119684
  Scenario: Verify Fee Refund with multiple flat fees on the same Down Payment period - UC6
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin adds "LOAN_DOWN_PAYMENT_FEE" due date charge with "01 January 2026" due date and 15.0 EUR transaction amount
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 0.0  | 0.0    | 25.0        |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 15.0 | 0.0  | 0.0    | 15.0        |
    And Customer makes "DOWN_PAYMENT" repayment on "01 January 2026" with 290 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Repayment        | 290.0  | 250.0     | 0.0      | 40.0 | 0.0       | 750.0        |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 15.0 | 15.0 | 0.0    | 0.0         |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    # 500 / 1000 * (25 + 15) = 20.0
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Repayment              | 290.0  | 250.0     | 0.0      | 40.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 20.0   | 20.0      | 0.0      | 0.0  | 0.0       | 230.0        | false    | false    |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 20.0   |
      | INCOME | 404007       | Fee Income       | 20.0  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119685
  Scenario: Verify Fee Refund is created when the Down Payment fee is still unpaid at refund time - UC7
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 0.0  | 0.0    | 25.0        |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 0    | 01 January 2026  |           | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 0.0  | 0.0        | 0.0  | 275.0       |
      | 2  | 15   | 16 January 2026  |           | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 3  | 15   | 31 January 2026  |           | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 4  | 15   | 15 February 2026 |           | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    # Fee refund amount is based on original fee (500/1000*25=12.5). MIR pays overdue fee first, then Fee Refund reduces principal.
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 475.0     | 0.0      | 25.0 | 0.0       | 525.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 512.5        | false    | false    |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 25.0 | 0.0    | 0.0         |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119686
  Scenario: Verify Fee Refund is calculated on the original amount of a waived Down Payment fee - UC8
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    And Admin waives the last unpaid "LOAN_DOWN_PAYMENT_FEE" type charge which is due on "01 January 2026"
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 0.0  | 25.0   | 0.0         |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Waive loan charges     | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 487.5        | false    | false    |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119687
  Scenario: Verify undo of Merchant Issued Refund reverses the linked Fee Refund - UC9
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        | false    | false    |
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "15 January 2026" with linked "Fee Refund" transaction
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | true     | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        | true     | false    |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 275.0 | 0.0        | 0.0  | 750.0       |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119688
  Scenario: Verify Fee Refund is created on backdated Merchant Issued Refund - UC10
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Customer makes "AUTOPAY" repayment on "10 January 2026" with 100 EUR transaction amount
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has a transaction with date: "05 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 05 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 05 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        | false    | false    |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 05 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 05 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        | false    | false    |
      | 10 January 2026  | Repayment              | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 137.5        | false    | false    |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "05 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119689
  Scenario: Verify Fee Refund is created only on Merchant Issued Refund when product supports only MERCHANT_ISSUED_REFUND fee refund type - UC11
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                     | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND_MIR | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    # PAYOUT_REFUND is not in supportedFeeRefundTypes -> no Fee Refund
    Then Loan has 0 "FEE_REFUND" transactions on Transactions tab
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    # 200 / 1000 * 25 = 5.0
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Payout Refund          | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 345.0        | false    | false    |
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "15 January 2026"
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 5.0 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 5.0    |
      | INCOME | 404007       | Fee Income       | 5.0   |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119690
  Scenario: Verify Fee Refund is created only on Payout Refund when product supports only PAYOUT_REFUND fee refund type - UC12
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND_PAYOUT | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    # MERCHANT_ISSUED_REFUND is not in supportedFeeRefundTypes -> no Fee Refund
    Then Loan has 0 "FEE_REFUND" transactions on Transactions tab
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    # 400 / 1000 * 25 = 10.0
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 15 January 2026  | Payout Refund          | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 140.0        | false    | false    |
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "15 January 2026"
    Then Loan has 10.0 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 10.0   |
      | INCOME | 404007       | Fee Income       | 10.0  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119691
  Scenario: Verify Fee Refund is NOT created on Payout Refund when product has no fee refund config - UC13
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan has 0 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 0.0 total fee refund amount
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119692
  Scenario: Verify full Merchant Issued Refund creates full Fee Refund which goes to overpayment when nothing is outstanding - UC14
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    # 1000 / 1000 * 25 = 25.0; principal is fully repaid by the MIR, so the Fee Refund is overpayment
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 1000.0 | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan status will be "OVERPAID"
    Then Loan has 275.0 overpaid amount
    Then Loan has 25.0 total fee refund amount
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "15 January 2026"
    Then Loan Transactions tab has a "MERCHANT_ISSUED_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 750.0  |
      | LIABILITY | l1           | Overpayment account       |        | 250.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 1000.0 |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | LIABILITY | l1           | Overpayment account |       | 25.0   |
      | INCOME    | 404007       | Fee Income          | 25.0  |        |
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 275 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119693
  Scenario: Verify no Fee Refund is created once the cumulative Fee Refund reached the total Down Payment fee amount - UC15
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    # 1st: 600 / 1000 * 25 = 15.0
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    # 2nd: 15.0 calculated, capped to 25 - 15 = 10.0
    When Admin sets the business date to "14 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "14 January 2026" with 100 EUR transaction amount and system-generated Idempotency key
    # 3rd: 2.5 calculated, but cap (25.0) already reached -> no Fee Refund
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        | false    | false    |
      | 12 January 2026  | Merchant Issued Refund | 600.0  | 135.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
      | 14 January 2026  | Merchant Issued Refund | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan has 3 "MERCHANT_ISSUED_REFUND" transactions on Transactions tab
    Then Loan has 2 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 575.0 overpaid amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "12 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | LIABILITY | l1           | Overpayment account |       | 10.0   |
      | INCOME    | 404007       | Fee Income          | 10.0  |        |
    When Admin makes Credit Balance Refund transaction on "14 January 2026" with 575 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119694
  Scenario: Verify Merchant Issued Refund and Payout Refund share the same Fee Refund cap - UC16
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 300 EUR transaction amount and system-generated Idempotency key
    # MIR: 300 / 1000 * 25 = 7.5
    When Admin sets the business date to "12 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 900 EUR transaction amount and system-generated Idempotency key
    # Payout: 900 / 1000 * 25 = 22.5, capped to 25 - 7.5 = 17.5
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 450.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 7.5    | 7.5       | 0.0      | 0.0  | 0.0       | 442.5        | false    | false    |
      | 12 January 2026  | Payout Refund          | 900.0  | 442.5     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Fee Refund             | 17.5   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 475.0 overpaid amount
    When Admin makes Credit Balance Refund transaction on "12 January 2026" with 475 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119695
  Scenario: Verify Fee Refund with multiple disbursements of different amounts and percentage Down Payment fees - UC17
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_PERCENTAGE_FEE" with "PERCENTAGE_AMOUNT" calculation type and 10.0 % of transaction amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type          | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1500           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_PERCENTAGE_FEE | 10.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1500" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment percentage fee" charge due on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    When Admin successfully disburse the loan on "02 January 2026" with "500" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment percentage fee" charge due on "02 January 2026"
    Then Loan Charges tab has the following data:
      | Name                        | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment percentage fee | false     | Down Payment   | 01 January 2026 | % Amount         | 25.0 | 25.0 | 0.0    | 0.0         |
      | Down Payment percentage fee | false     | Down Payment   | 02 January 2026 | % Amount         | 12.5 | 12.5 | 0.0    | 0.0         |
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 750 EUR transaction amount and system-generated Idempotency key
    # ratio = 750 / 1500 = 50%; Fee Refund = 50% * (25 + 12.5) = 18.75 (12.5 from fee 1 + 6.25 from fee 2)
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 02 January 2026  | Disbursement           | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 1250.0       | false    | false    |
      | 02 January 2026  | Down Payment           | 137.5  | 125.0     | 0.0      | 12.5 | 0.0       | 1125.0       | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 375.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 18.75  | 18.75     | 0.0      | 0.0  | 0.0       | 356.25       | false    | false    |
    Then Loan has 18.75 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 18.75  |
      | INCOME | 404007       | Fee Income       | 18.75 |        |
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119696
  Scenario: Verify Fee Refund amount is rounded according to the loan currency - UC18
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 123.45 EUR transaction amount and system-generated Idempotency key
    # 123.45 / 1000 * 25 = 3.08625 -> 3.09
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 123.45 | 123.45    | 0.0      | 0.0  | 0.0       | 626.55       | false    | false    |
      | 15 January 2026  | Fee Refund             | 3.09   | 3.09      | 0.0      | 0.0  | 0.0       | 623.46       | false    | false    |
    Then Loan has 3.09 total fee refund amount
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119697
  Scenario: Verify Fee Refund is allocated to the still outstanding Down Payment fee - UC19
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 20 EUR transaction amount and system-generated Idempotency key
    # MIR pays 20.0 of the overdue Down Payment fee; Fee Refund = 20 / 1000 * 25 = 0.5 is allocated to the same fee
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 20.0   | 0.0       | 0.0      | 20.0 | 0.0       | 1000.0       | false    | false    |
      | 15 January 2026  | Fee Refund             | 0.5    | 0.0       | 0.0      | 0.5  | 0.0       | 1000.0       | false    | false    |
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 20.5 | 0.0    | 4.5         |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 0.5    |
      | INCOME | 404007       | Fee Income              | 0.5   |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119698
  Scenario: Verify Fee Refund is calculated on the original amount of an adjusted Down Payment fee - UC20
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin makes a charge adjustment for the last "LOAN_DOWN_PAYMENT_FEE" type charge which is due on "01 January 2026" with 10 EUR transaction amount and externalId ""
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    # charge adjustment does not reduce the base: 500 / 1000 * 25 = 12.5
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Charge Adjustment      | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 740.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 240.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 227.5        | false    | false    |
    Then Loan has 12.5 total fee refund amount
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119699
  Scenario: Verify fees other than Down Payment fee are not part of the Fee Refund base - UC21
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    When Admin adds "LOAN_SNOOZE_FEE" due date charge with "10 January 2026" due date and 100 EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    # Snooze fee is not refunded: 500 / 1000 * 25 = 12.5
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees  | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0   | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0  | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Payout Refund    | 500.0  | 400.0     | 0.0      | 100.0 | 0.0       | 350.0        | false    | false    |
      | 15 January 2026  | Fee Refund       | 12.5   | 12.5      | 0.0      | 0.0   | 0.0       | 337.5        | false    | false    |
    Then Loan has 12.5 total fee refund amount
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119700
  Scenario: Verify undo of Payout Refund reverses the linked Fee Refund and the reversed amount no longer counts against the cap - UC22
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    When Customer undo "1"th "Payout Refund" transaction made on "15 January 2026" with linked "Fee Refund" transaction
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Payout Refund    | 1000.0 | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 15 January 2026  | Fee Refund       | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 15 January 2026  | Accrual          | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan has 0.0 total fee refund amount
    Then Loan status will be "ACTIVE"
    When Admin sets the business date to "16 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "16 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    # cap is restored after the reversal: 200 / 1000 * 25 = 5.0
    Then Loan Transactions tab has a transaction with date: "16 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 16 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 16 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 545.0        | false    | false    |
    Then Loan has 5.0 total fee refund amount
    When Loan Pay-off is made on "16 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119701
  Scenario: Verify Fee Refund on backdated Payout Refund keeps its amount when later repayments are reverse-replayed - UC23
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Customer makes "AUTOPAY" repayment on "10 January 2026" with 100 EUR transaction amount
    When Admin sets the business date to "12 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has a transaction with date: "05 January 2026", and with the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 05 January 2026  | Payout Refund    | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        |
      | 05 January 2026  | Fee Refund       | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        |
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 137.5        |
    Then Loan has 12.5 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "05 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119702
  @FeeRefundRecalculation
  Scenario: Verify undo of the first refund recalculates the capped Fee Refund of the later refund - UC24
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
  # before undo: 15.0 + 10.0 (capped)
    Then Loan has 25.0 total fee refund amount
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "10 January 2026" with linked "Fee Refund" transaction
  # after undo the later Fee Refund is recalculated: 600 / 1000 * 25 = 15.0
    Then Loan Transactions tab has a transaction with date: "12 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 12 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        |
      | 12 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        |
    Then Loan has 15.0 total fee refund amount

  @TestRailId:C119703
  @FeeRefundRecalculation
  Scenario: Verify backdated Merchant Issued Refund before an existing refund recalculates the Fee Refunds chronologically with the cap - UC25
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    Then Loan has 15.0 total fee refund amount
    When Admin sets the business date to "20 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
  # chronologically: 10 January -> 15.0, 15 January -> capped to 10.0
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        |
      | 10 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        |
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 135.0     | 0.0      | 0.0  | 0.0       | 0.0          |
      | 15 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          |
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 475.0 overpaid amount

  @TestRailId:C119704
  @FeeRefundRecalculation
  Scenario: Verify backdated second disbursement recalculates the Fee Refund ratio and base - UC26
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1500           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1500" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
  # 500 / 1000 * 25 = 12.5
    Then Loan has 12.5 total fee refund amount
    When Admin sets the business date to "20 January 2026"
    When Admin successfully disburse the loan on "10 January 2026" with "500" EUR transaction amount
  # after reverse-replay: 500 / 1500 * (25 + 25) = 16.67
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        |
      | 10 January 2026  | Disbursement           | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 1250.0       |
      | 10 January 2026  | Down Payment           | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 1125.0       |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 625.0        |
      | 15 January 2026  | Fee Refund             | 16.67  | 16.67     | 0.0      | 0.0  | 0.0       | 608.33       |
    Then Loan has 16.67 total fee refund amount

  @TestRailId:C119705
  @FeeRefundCapChronology
  Scenario: Verify backdated refund gets its Fee Refund in date order when the later refund already used up the cap - UC27
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    Then Loan has 25.0 total fee refund amount
    When Admin sets the business date to "20 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
  # in date order: 10 January -> 400 / 1000 * 25 = 10.0, 15 January -> capped to 25 - 10 = 15.0
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        |
      | 10 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        |
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 15 January 2026  | Merchant Issued Refund | 1000.0 | 340.0     | 0.0      | 0.0  | 0.0       | 0.0          |
      | 15 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          |
    Then Loan has 2 "MERCHANT_ISSUED_REFUND" transactions on Transactions tab
    Then Loan has 2 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 675.0 overpaid amount
    When Admin makes Credit Balance Refund transaction on "20 January 2026" with 675 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119706
  @FeeRefundOriginalAmountBase
  Scenario: Verify full refund after a charge adjustment returns more than the Down Payment fee amount - UC28
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin makes a charge adjustment for the last "LOAN_DOWN_PAYMENT_FEE" type charge which is due on "01 January 2026" with 10 EUR transaction amount and externalId ""
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Charge Adjustment      | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 740.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 1000.0 | 740.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 285.0 overpaid amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 10.0   |
      | INCOME | 404007       | Fee Income       | 10.0  |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | LIABILITY | l1           | Overpayment account |       | 25.0   |
      | INCOME    | 404007       | Fee Income          | 25.0  |        |
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 285 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119707
  @FeeRefundOriginalAmountBase
  Scenario: Verify full refund creates Fee Refund for a fully waived Down Payment fee that was never paid - UC29
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin waives the last unpaid "LOAN_DOWN_PAYMENT_FEE" type charge which is due on "01 January 2026"
    Then Loan Charges tab has the following data:
      | Name             | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Down Payment Fee | false     | Down Payment   | 01 January 2026 | Flat             | 25.0 | 0.0  | 25.0   | 0.0         |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Waive loan charges     | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 25.0 overpaid amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | LIABILITY | l1           | Overpayment account |       | 25.0   |
      | INCOME    | 404007       | Fee Income          | 25.0  |        |
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 25 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119708
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund is kept when its Merchant Issued Refund is charged back - UC30
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "12 January 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 400 EUR transaction amount
    #the chargeback restores the 400.0 principal and the linked Fee Refund of 10.0 stays
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 12 January 2026  | Chargeback             | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 740.0        | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan status will be "ACTIVE"
    Then Loan has 740.0 outstanding amount
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119709
  @FeeRefundLoanStates
  Scenario: Verify undo disbursement after a Fee Refund - UC31
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    When Admin successfully undo disbursal
    # undo disbursal is allowed after a Fee Refund; all transactions, including the Fee Refund, are removed
    Then Loan status will be "APPROVED"
    Then Loan has 0.0 total fee refund amount

  @TestRailId:C119710
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund on a charged-off loan - UC32
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Admin does charge-off the loan on "10 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    # Fee Refund is created on a charged-off loan; its credit goes to the fee charge-off income account, as for Interest Refund
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Charge-off             | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404008       | Fee Charge Off            |       | 10.0   |
      | INCOME    | 404007       | Fee Income                | 10.0  |        |

  @TestRailId:C119711
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund on a contract terminated loan - UC33
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Admin successfully terminates loan contract
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    # Fee Refund is created on a contract terminated loan as on an active loan
    Then Loan has sub status "Contract Termination"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Contract Termination   | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 10.0   |
      | INCOME    | 404007       | Fee Income                | 10.0  |        |

  @TestRailId:C119712
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund on an already overpaid loan - UC34
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "AUTOPAY" repayment on "05 January 2026" with 800 EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    # on an already overpaid loan the MIR and its Fee Refund (200 / 1000 * 25 = 5.0) both go to overpayment
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 05 January 2026  | Repayment              | 800.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 05 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 10 January 2026  | Fee Refund             | 5.0    | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan has 5.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 255.0 overpaid amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | l1           | Overpayment account       |       | 5.0    |
      | INCOME    | 404007       | Fee Income                | 5.0   |        |
    When Admin makes Credit Balance Refund transaction on "10 January 2026" with 255 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119713
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund is kept when its Payout Refund is charged back - UC35
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "12 January 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 400 EUR transaction amount
    # the chargeback restores the 400.0 principal, but the linked Fee Refund of 10.0 stays
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Payout Refund          | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 12 January 2026  | Chargeback             | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 740.0        | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 740.0 outstanding amount
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119714
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund on a charged-off fraud loan - UC36
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Admin can successfully set Fraud flag to the loan
    When Admin sets the business date to "10 January 2026"
    And Admin does charge-off the loan on "10 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    # on a charged-off fraud loan the Fee Refund credit goes to the fee charge-off income account, as for Interest Refund
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Charge-off             | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 15 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404008       | Fee Charge Off            |       | 10.0   |
      | INCOME    | 404007       | Fee Income                | 10.0  |        |

  @TestRailId:C119715
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund made before the charge-off is kept after undo of the charge-off - UC37
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "10 January 2026"
    And Admin does charge-off the loan on "10 January 2026"
    When Admin sets the business date to "20 January 2026"
    Then Admin does a charge-off undo the loan
    # undo charge-off is rejected when a refund was made after the charge-off ("User transaction was found after charge-off"),
    # so the refund is made before the charge-off; the charge-off amount (340.0) already includes the Fee Refund, which is kept after the undo
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 05 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 05 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 10 January 2026  | Charge-off             | 340.0  | 340.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan status will be "ACTIVE"
    Then Loan has 340.0 outstanding amount
    When Loan Pay-off is made on "20 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119716
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund made before the contract termination is kept after undo of the contract termination - UC38
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid   | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0    |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 143.33 | 143.33     | 0.0  | 106.67      |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 133.33 | 133.33     | 0.0  | 116.67      |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 133.34 | 133.34     | 0.0  | 116.66      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 685.0 | 410.0      | 0.0  | 340.0       |
    When Admin sets the business date to "10 January 2026"
    And Admin successfully terminates loan contract
    # contract termination takes the Fee Refund into account: 750 - 10 - 400 = 340.0
    Then Loan has sub status "Contract Termination"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 05 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 05 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 10 January 2026  | Contract Termination   | 340.0  | 340.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan Repayment schedule has 2 periods, with the following data for periods:
      | Nr | Days | Date            | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026 |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026 | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 9    | 10 January 2026 |                 | 0.0             | 750.0         | 0.0      | 0.0  | 0.0       | 750.0 | 410.0 | 410.0      | 0.0  | 340.0       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 685.0 | 410.0      | 0.0  | 340.0       |
    Then Loan has 340.0 outstanding amount
    Then Loan has 0.0 total overpaid amount
    Then Loan has 10.0 total fee refund amount
    # the refunds keep their records: no reversal and no overpayment entries
    Then Loan Transactions tab has a "MERCHANT_ISSUED_REFUND" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 400.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 400.0 |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "05 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 10.0   |
      | INCOME | 404007       | Fee Income       | 10.0  |        |
    When Admin sets the business date to "20 January 2026"
    When Admin successfully undoes loan contract termination
    Then Loan has 10.0 total fee refund amount
    Then Loan has 340.0 outstanding amount
    Then Loan has 0.0 total overpaid amount
    Then Loan status will be "ACTIVE"
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid   | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0    |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 143.33 | 143.33     | 0.0  | 106.67      |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 133.33 | 133.33     | 0.0  | 116.67      |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 133.34 | 133.34     | 0.0  | 116.66      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 25.0 | 0.0       | 1025.0 | 685.0 | 410.0      | 0.0  | 340.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 05 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        | false    | false    |
      | 05 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 10 January 2026  | Contract Termination   | 340.0  | 340.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |


  @TestRailId:C119717
  @FeeRefundLoanStates
  Scenario: Verify Fee Refund on a refund made after the loan is closed - UC39
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    When Loan Pay-off is made on "10 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    # a refund on a closed loan creates a Fee Refund (200 / 1000 * 25 = 5.0); both go to overpayment
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Repayment              | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 10 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 5.0    | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan has 5.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 205.0 overpaid amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | l1           | Overpayment account       |       | 5.0    |
      | INCOME    | 404007       | Fee Income                | 5.0   |        |
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 205 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119718
  @FeeRefundWithInterestRefund
  Scenario: Verify Merchant Issued Refund creates both Interest Refund and Fee Refund when both are enabled - UC40
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    # both derived transactions are created and both are linked to the MIR;
    # Interest Refund = 2.3, Fee Refund = 500 / 1000 * 25 = 12.5; the Interest Refund does not take the Fee Refund into account
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Interest Refund        | 2.3    | 2.3       | 0.0      | 0.0  | 0.0       | 247.7        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 235.2        | false    | false    |
    Then Loan has 12.5 total fee refund amount
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 2.3    |
      | INCOME    | 404000       | Interest Income           | 2.3   |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 12.5   |
      | INCOME    | 404007       | Fee Income                | 12.5  |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119719
  @FeeRefundWithInterestRefund
  Scenario: Verify full Payout Refund creates both Interest Refund and Fee Refund which go to overpayment - UC41
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    # the Payout Refund pays principal and accrued interest; Interest Refund (3.45) and Fee Refund (25.0) both go to overpayment
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Payout Refund          | 1000.0 | 750.0     | 3.45     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Interest Refund        | 3.45   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Accrual                | 28.45  | 0.0       | 3.45     | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 275.0 overpaid amount
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | l1           | Overpayment account       |       | 3.45   |
      | INCOME    | 404000       | Interest Income           | 3.45  |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | l1           | Overpayment account       |       | 25.0   |
      | INCOME    | 404007       | Fee Income                | 25.0  |        |
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 275 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119720
  @FeeRefundWithInterestRefund
  Scenario: Verify undo of Merchant Issued Refund reverses both the linked Interest Refund and Fee Refund - UC42
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "16 January 2026"
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "15 January 2026"
    # undo of the MIR reverses both the Interest Refund and the Fee Refund
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | true     | false    |
      | 15 January 2026  | Interest Refund        | 2.3    | 2.3       | 0.0      | 0.0  | 0.0       | 247.7        | true     | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 235.2        | true     | false    |
    Then Loan has 0.0 total fee refund amount
    Then Loan status will be "ACTIVE"
    When Loan Pay-off is made on "16 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119721
  @FeeRefundCashAccounting
  Scenario: Verify Merchant Issued Refund on cash based product creates Interest Refund and Fee Refund without journal entries - UC43
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                                       | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND_CASH_ACCOUNTING | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Interest Refund        | 2.3    | 2.3       | 0.0      | 0.0  | 0.0       | 247.7        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 235.2        | false    | false    |
    Then Loan has 12.5 total fee refund amount
    Then Loan Transactions tab has a "DOWN_PAYMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 250.0  |
      | INCOME    | 404007       | Fee Income                |       | 25.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 275.0 |        |
    Then Loan Transactions tab has a "MERCHANT_ISSUED_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 500.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 500.0 |        |
    # cash based accounting creates no journal entries for Interest Refund, and Fee Refund follows it
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has no Journal entries
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has no Journal entries
    # after the pay-off the loan is closed, but 14.8 (2.3 + 12.5) stays on Loans Receivable in GL
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119722
  @FeeRefundCashAccounting
  Scenario: Verify full Payout Refund on cash based product creates Interest Refund and Fee Refund to overpayment without journal entries - UC44
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                                       | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND_CASH_ACCOUNTING | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Payout Refund          | 1000.0 | 750.0     | 3.45     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Interest Refund        | 3.45   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 25.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan has 25.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 275.0 overpaid amount
    Then Loan Transactions tab has a "PAYOUT_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 750.0  |
      | INCOME    | 404000       | Interest Income           |        | 3.45   |
      | LIABILITY | l1           | Overpayment account       |        | 246.55 |
      | LIABILITY | 145023       | Suspense/Clearing account | 1000.0 |        |
    # cash based accounting creates no journal entries for Interest Refund, and Fee Refund follows it,
    # so the overpayment liability in GL (246.55) differs from the loan overpaid amount (275.0) by 3.45 + 25.0
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has no Journal entries
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has no Journal entries
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 275 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C119723
  @FeeRefundRecalculation
  Scenario: Verify the Down Payment fee of an expected tranche not disbursed yet is not part of the Fee Refund - UC45
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 10.0 EUR amount
    When Admin creates a fully customized loan with charges and disbursements details and following data:
      | LoanProduct                                                     | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount | 1st_tranche_disb_expected_date | 1st_tranche_disb_principal | 2nd_tranche_disb_expected_date | 2nd_tranche_disb_principal |
      | LP2_DOWNPAYMENT_AUTO_ADV_PMT_ALLOC_EXPECTED_TRANCHES_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 10.0          | 01 January 2026                | 600.0                      | 20 January 2026                | 400.0                      |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "600" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 300 EUR transaction amount and system-generated Idempotency key
  # 300 / 600 * 10 = 5.0: the fee of the second tranche is not charged yet
    Then Loan has 5.0 total fee refund amount

  @TestRailId:C119724
  @FeeRefundRecalculation
  Scenario: Verify a disbursement after the refund date does not change the Fee Refund on reverse-replay - UC46
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1500           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1500" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
  # 500 / 1000 * 25 = 12.5
    Then Loan has 12.5 total fee refund amount
    When Admin sets the business date to "10 January 2026"
    When Admin successfully disburse the loan on "10 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "12 January 2026"
    And Customer makes "AUTOPAY" repayment on "03 January 2026" with 100 EUR transaction amount
  # the reverse-replay counts only what existed on the refund date
    Then Loan has 12.5 total fee refund amount

  @TestRailId:C119725
  @FeeRefundRecalculation
  Scenario: Verify undo of a reverse-replayed Merchant Issued Refund reverses the linked Fee Refund - UC47
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    Then Loan has 10.0 total fee refund amount
    When Admin sets the business date to "12 January 2026"
    And Customer makes "AUTOPAY" repayment on "05 January 2026" with 100 EUR transaction amount
    Then Loan has 10.0 total fee refund amount
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "10 January 2026" with linked "Fee Refund" transaction
    Then Loan has 0.0 total fee refund amount

  @TestRailId:C119726
  @FeeRefundRecalculation
  Scenario: Verify undo of a refund after the charge-off recalculates the capped Fee Refund of the later refund - UC48
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Admin does charge-off the loan on "10 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "20 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "20 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
  # 15.0 + 10.0 (capped)
    Then Loan has 25.0 total fee refund amount
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "15 January 2026" with linked "Fee Refund" transaction
    Then Loan Transactions tab has a transaction with date: "20 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 20 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        |
      | 20 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        |
    Then Loan has 15.0 total fee refund amount

  @TestRailId:C119727
  @FeeRefundAllocation
  Scenario: Verify Fee Refund follows its dedicated allocation rule - UC49
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PMT_ALLOC_FEE_REFUND_ALLOCATION_RULE | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
  # Payout Refund goes to the next installments, Fee Refund 400 / 1000 * 25 = 10.0 to the last one
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 25.0 | 0.0       | 275.0 | 275.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 15   | 16 January 2026  | 05 January 2026 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 250.0      | 0.0  | 0.0         |
      | 3  | 15   | 31 January 2026  |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 150.0 | 150.0      | 0.0  | 100.0       |
      | 4  | 15   | 15 February 2026 |                 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 10.0  | 10.0       | 0.0  | 240.0       |
    Then Loan has 10.0 total fee refund amount

  @TestRailId:C119728
  @FeeRefundRecalculation
  Scenario: Verify backdated refund before a charge-off recalculates the capped Fee Refund made before the charge-off - UC50
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "06 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "06 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    Then Loan has 10.0 total fee refund amount
    When Admin sets the business date to "10 January 2026"
    And Admin does charge-off the loan on "10 January 2026"
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 800 EUR transaction amount and system-generated Idempotency key
  # 03 January -> 20.0, 05 January -> 5.0, 06 January -> nothing left: the replay of the charge-off must not bring back the old amounts
    Then Loan has 25.0 total fee refund amount

  @TestRailId:C119729
  @FeeRefundRecalculation
  Scenario: Verify accelerate maturity charge-off keeps the Fee Refund made before it - UC51
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_ACCELERATE_MATURITY_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 300 EUR transaction amount and system-generated Idempotency key
  # 400 / 1000 * 25 = 10.0 and 300 / 1000 * 25 = 7.5
    Then Loan has 17.5 total fee refund amount
    When Admin sets the business date to "15 January 2026"
    And Admin does charge-off the loan on "15 January 2026"
  # the Fee Refund of 10.0 is allocated after the charge-off date, so the charge-off replays it: the amount must stay
    Then Loan has 17.5 total fee refund amount

  @TestRailId:C123825
  @FeeRefundRecalculation
  Scenario: Verify undo of the first refund creates the Fee Refund of a refund that got none because of the cap - UC52
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    When Admin sets the business date to "14 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "14 January 2026" with 100 EUR transaction amount and system-generated Idempotency key
  # 15.0 + 10.0 (capped), the 3rd refund gets no Fee Refund
    Then Loan has 25.0 total fee refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        | false    | false    |
      | 12 January 2026  | Merchant Issued Refund | 600.0  | 135.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
      | 14 January 2026  | Merchant Issued Refund | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "10 January 2026" with linked "Fee Refund" transaction
  # 12 January -> 600 / 1000 * 25 = 15.0, 14 January -> 100 / 1000 * 25 = 2.5 is created now
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | true     | false    |
      | 10 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        | true     | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | true     |
      | 12 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        | false    | true     |
      | 14 January 2026  | Merchant Issued Refund | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 35.0         | false    | true     |
      | 14 January 2026  | Fee Refund             | 2.5    | 2.5       | 0.0      | 0.0  | 0.0       | 32.5         | false    | false    |
    Then Loan has 17.5 total fee refund amount
    Then Loan has 32.5 outstanding amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "14 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 2.5    |
      | INCOME | 404007       | Fee Income       | 2.5   |        |
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "14 January 2026"
  # a backdated repayment replays the loan: the restored Fee Refund stays linked to its refund and is not created again
    When Customer makes "AUTOPAY" repayment on "13 January 2026" with 10 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | true     | false    |
      | 10 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        | true     | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
      | 12 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | true     |
      | 12 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        | false    | true     |
      | 13 January 2026  | Repayment              | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 125.0        | false    | false    |
      | 14 January 2026  | Merchant Issued Refund | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 25.0         | false    | true     |
      | 14 January 2026  | Fee Refund             | 2.5    | 2.5       | 0.0      | 0.0  | 0.0       | 22.5         | false    | false    |
    Then Loan has 17.5 total fee refund amount
    Then Loan has 22.5 outstanding amount

  @TestRailId:C123826
  @FeeRefundRecalculation
  Scenario: Verify undo of a backdated refund creates again the Fee Refund reversed because of the cap - UC53
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "05 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 05 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 05 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 545.0        | false    | false    |
    When Admin sets the business date to "06 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "06 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
    Then Loan has 10.0 total fee refund amount
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 800 EUR transaction amount and system-generated Idempotency key
  # 03 January -> 20.0, 05 January -> 5.0, 06 January -> nothing left: reversed
    Then Loan has 25.0 total fee refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 03 January 2026  | Merchant Issued Refund | 800.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 03 January 2026  | Fee Refund             | 20.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 05 January 2026  | Merchant Issued Refund | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | true     |
      | 05 January 2026  | Fee Refund             | 5.0    | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | true     |
      | 06 January 2026  | Merchant Issued Refund | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | true     |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "03 January 2026" with linked "Fee Refund" transaction
  # 05 January -> 5.0, 06 January -> 200 / 1000 * 25 = 5.0 is created again
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 03 January 2026  | Merchant Issued Refund | 800.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 03 January 2026  | Fee Refund             | 20.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 05 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | true     |
      | 05 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 545.0        | false    | true     |
      | 06 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 345.0        | false    | true     |
      | 06 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan has 340.0 outstanding amount
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "06 January 2026"
  # a backdated repayment replays the loan: the restored Fee Refund stays linked to its refund and is not created again
    When Customer makes "AUTOPAY" repayment on "07 January 2026" with 10 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 03 January 2026  | Merchant Issued Refund | 800.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 03 January 2026  | Fee Refund             | 20.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | true     | false    |
      | 05 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | true     |
      | 05 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 545.0        | false    | true     |
      | 06 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 345.0        | false    | true     |
      | 06 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 340.0        | false    | false    |
      | 07 January 2026  | Repayment              | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 330.0        | false    | false    |
      | 12 January 2026  | Accrual                | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    | false    |
    Then Loan has 10.0 total fee refund amount
    Then Loan has 330.0 outstanding amount

  @FeeRefundOverride
  Scenario: Verify Merchant Issued Refund with feeRefundCalculation false creates no Fee Refund, also after reverse-replay - UC54
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan has 0.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "10 January 2026" has feeRefundCalculation "false"
    When Admin sets the business date to "12 January 2026"
    And Customer makes "AUTOPAY" repayment on "05 January 2026" with 50 EUR transaction amount
  # the replayed Merchant Issued Refund keeps the decision
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 200.0        |
    Then Loan has 0.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "10 January 2026" has feeRefundCalculation "false"
    Then Loan has 200.0 outstanding amount
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @FeeRefundOverride
  Scenario: Verify Payout Refund with feeRefundCalculation false creates no Fee Refund - UC55
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan has 0.0 total fee refund amount
    Then "Payout Refund" transaction made on "10 January 2026" has feeRefundCalculation "false"
    Then Loan has 250.0 outstanding amount
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @FeeRefundOverride
  Scenario: Verify Merchant Issued Refund with feeRefundCalculation true creates the Fee Refund on a product without Fee Refund configuration - UC56
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation true
  # 500 / 1000 * 25 = 12.5
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        |
      | 10 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        |
    Then Loan has 12.5 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "10 January 2026" has feeRefundCalculation "true"
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "10 January 2026"
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @FeeRefundOverride
  Scenario: Verify a refund posted with feeRefundCalculation false does not use up the Fee Refund cap - UC57
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
  # 600 / 1000 * 25 = 15.0: the skipped refund of 10 January is not part of the cap
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 150.0     | 0.0      | 0.0  | 0.0       | 0.0          |
      | 15 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          |
    Then Loan has 15.0 total fee refund amount
    Then Loan has 465.0 overpaid amount
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 465 EUR transaction amount
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @FeeRefundOverride
  Scenario: Verify undo of an earlier refund does not restore the Fee Refund of a refund posted with feeRefundCalculation false - UC58
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 1000 EUR transaction amount and system-generated Idempotency key
    Then Loan has 25.0 total fee refund amount
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "10 January 2026" with linked "Fee Refund" transaction
  # without the stored decision the replay would create 500 / 1000 * 25 = 12.5 for 12 January
    Then Loan has 0.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "12 January 2026" has feeRefundCalculation "false"
    Then Loan has 250.0 outstanding amount
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund for a Merchant Issued Refund posted with feeRefundCalculation false - UC59
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan has 0.0 total fee refund amount
  # 500 / 1000 * 25 = 12.5
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "10 January 2026" has 12.5 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "10 January 2026" with 12.5 EUR fee refund amount
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        |
      | 10 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 237.5        |
    Then Loan has 12.5 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
  # the manual Fee Refund clears the stored decision
    Then "Merchant Issued Refund" transaction made on "10 January 2026" has feeRefundCalculation "null"
    When Admin sets the business date to "12 January 2026"
    And Customer makes "AUTOPAY" repayment on "05 January 2026" with 50 EUR transaction amount
  # the reverse-replay keeps one Fee Refund of 12.5
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 200.0        |
      | 10 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 187.5        |
    Then Loan has 12.5 total fee refund amount
    Then Loan has 187.5 outstanding amount
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund for an earlier skipped refund reduces the capped Fee Refund of the later refund - UC60
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 600 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    Then Loan has 15.0 total fee refund amount
  # 600 / 1000 * 25 = 15.0 for 10 January, the earlier refund comes first in the cap
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "10 January 2026" has 15.0 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "10 January 2026" with 15.0 EUR fee refund amount
  # 15 January is reverse-replayed: 25 - 15 = 10.0 left
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        |
      | 10 January 2026  | Fee Refund             | 15.0   | 15.0      | 0.0      | 0.0  | 0.0       | 135.0        |
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 135.0     | 0.0      | 0.0  | 0.0       | 0.0          |
      | 15 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          |
    Then Loan has 25.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "10 January 2026" has feeRefundCalculation "null"
    Then Loan has 475.0 overpaid amount
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 475 EUR transaction amount
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify undo of the Merchant Issued Refund reverses its manual Fee Refund - UC61
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "10 January 2026" with 12.5 EUR fee refund amount
    Then Loan has 12.5 total fee refund amount
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "10 January 2026" with linked "Fee Refund" transaction
    Then Loan has 0.0 total fee refund amount
    Then Loan has 750.0 outstanding amount
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund validation errors - UC62
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                     | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND_MIR | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "AUTOPAY" repayment on "05 January 2026" with 50 EUR transaction amount
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 100 EUR transaction amount and system-generated Idempotency key
    Then Loan has 12.5 total fee refund amount
    Then Admin fails to add Fee Refund for "Merchant Issued Refund" transaction made on "10 January 2026" with 12.5 EUR fee refund amount due to a validation error:
      | http code     | 403                                            |
      | error message | Fee Refund already exists for this transaction |
    Then Admin fails to add Fee Refund for "Repayment" transaction made on "05 January 2026" with 1.25 EUR fee refund amount due to a validation error:
      | http code     | 403                                                                |
      | error message | Target transaction must be Merchant Issued Refund or Payout Refund |
  # the product supports only Merchant Issued Refund and the Payout Refund was posted without feeRefundCalculation true
    Then Admin fails to add Fee Refund for "Payout Refund" transaction made on "10 January 2026" with 2.5 EUR fee refund amount due to a validation error:
      | http code     | 403                                                   |
      | error message | Fee Refund calculation is not supported for this loan |
    When Admin sets the business date to "12 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 50 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
  # 50 / 1000 * 25 = 1.25
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "12 January 2026" has 1.25 EUR amount
    Then Admin fails to add Fee Refund for "Merchant Issued Refund" transaction made on "12 January 2026" with 1.0 EUR fee refund amount due to a validation error:
      | http code     | 403                                                      |
      | error message | Amount must be equal to the calculated Fee Refund amount |
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "12 January 2026"
  # a reversed refund is rejected as not a refund, as for the manual Interest Refund
    Then Admin fails to add Fee Refund for "Merchant Issued Refund" transaction made on "12 January 2026" with 1.25 EUR fee refund amount due to a validation error:
      | http code     | 403                                                                |
      | error message | Target transaction must be Merchant Issued Refund or Payout Refund |
    Then Loan has 12.5 total fee refund amount
    Then Loan has 87.5 outstanding amount
    When Loan Pay-off is made on "12 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund and its template through the loan external id - UC63
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 400 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
  # 400 / 1000 * 25 = 10.0
    Then Fee Refund template by loan external id for "Payout Refund" transaction made on "10 January 2026" has 10.0 EUR amount
    When Admin manually adds Fee Refund by loan external id for "Payout Refund" transaction made on "10 January 2026" with 10.0 EUR fee refund amount
    Then Loan Transactions tab has a transaction with date: "10 January 2026", and with the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 10 January 2026  | Payout Refund    | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        |
      | 10 January 2026  | Fee Refund       | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        |
    Then Loan has 10.0 total fee refund amount
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @FeeRefundOverride
  Scenario: Verify a Merchant Issued Refund posted with feeRefundCalculation true cannot be adjusted - UC64
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation true
    Then Customer is forbidden to adjust "1"th "Merchant Issued Refund" transaction made on "10 January 2026" with 400.0 EUR transaction amount due to a validation error:
      | http code     | 403                                                                                      |
      | error message | cannot be adjusted as fee refund is enabled for loanTransactionType.merchantIssuedRefund |
    Then Loan has 12.5 total fee refund amount
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund on a multi-disbursement loan uses all Down Payment fees and the total disbursed amount - UC65
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    When Admin successfully disburse the loan on "02 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan has 0.0 total fee refund amount
  # 500 / 1000 (total disbursed) * (25 + 25) = 25.0
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "10 January 2026" has 25.0 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "10 January 2026" with 25.0 EUR fee refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 01 January 2026  | Down Payment           | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 375.0        | false    | false    |
      | 02 January 2026  | Disbursement           | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    | false    |
      | 02 January 2026  | Down Payment           | 150.0  | 125.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 10 January 2026  | Fee Refund             | 25.0   | 25.0      | 0.0      | 0.0  | 0.0       | 225.0        | false    | false    |
    Then Loan has 25.0 total fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 25.0   |
      | INCOME | 404007       | Fee Income       | 25.0  |        |
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund for a Merchant Issued Refund made after the charge-off - UC66
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    And Admin does charge-off the loan on "10 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 400 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan has 0.0 total fee refund amount
  # 400 / 1000 * 25 = 10.0
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "15 January 2026" has 10.0 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "15 January 2026" with 10.0 EUR fee refund amount
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 15 January 2026  | Merchant Issued Refund | 400.0  | 400.0     | 0.0      | 0.0  | 0.0       | 350.0        |
      | 15 January 2026  | Fee Refund             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 340.0        |
    Then Loan has 10.0 total fee refund amount
    Then Loan has 340.0 outstanding amount
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  @FeeRefundCashAccounting
  Scenario: Verify manual Fee Refund on cash based product creates no journal entries - UC67
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND_CASH_ACCOUNTING | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan has 0.0 total fee refund amount
  # 500 / 1000 * 25 = 12.5
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "15 January 2026" has 12.5 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "15 January 2026" with 12.5 EUR fee refund amount
  # the same result as the automatic Fee Refund (UC43)
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 15 January 2026  | Interest Refund        | 2.3    | 2.3       | 0.0      | 0.0  | 0.0       | 247.7        | false    | false    |
      | 15 January 2026  | Fee Refund             | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 235.2        | false    | false    |
    Then Loan has 12.5 total fee refund amount
  # cash based accounting creates no journal entries for Fee Refund, for the manual one too
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has no Journal entries
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund for a skipped refund reduces the capped Fee Refund of a later refund on the same date - UC68
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION_FEE_REFUND | 01 January 2026   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 45                | DAYS                  | 15             | DAYS                   | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
    Then Loan has 15.0 total fee refund amount
  # 600 / 1000 * 25 = 15.0 for the first refund, it comes first in the cap
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "15 January 2026" has 15.0 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "15 January 2026" with 15.0 EUR fee refund amount
  # the second refund of the same date is reverse-replayed too: 25 - 15 = 10.0 left
  # the manual Fee Refund is created last, so on the same date it is processed after the second refund
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 150.0     | 0.0      | 0.0  | 0.0       | 0.0          |
      | 15 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          |
      | 15 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          |
    Then Loan has 25.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "15 January 2026" has feeRefundCalculation "null"
    Then Loan has 475.0 overpaid amount
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 475 EUR transaction amount
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund keeps the manual Interest Refund of the same Payout Refund - UC69
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
  # on the disbursement day the calculated Interest Refund is 0, so no automatic one is created
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "01 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Payout Refund    | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
    Then Loan has 0 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 0 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 0.0 total fee refund amount
    Then "Payout Refund" transaction made on "01 January 2026" has feeRefundCalculation "false"
    When Admin manually adds Interest Refund for "PAYOUT_REFUND" transaction made on "01 January 2026" with 1.0 EUR interest refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Payout Refund    | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 01 January 2026  | Interest Refund  | 1.0    | 1.0       | 0.0      | 0.0  | 0.0       | 249.0        | false    | false    |
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
  # 500 / 1000 * 25 = 12.5
    Then Fee Refund template for "Payout Refund" transaction made on "01 January 2026" has 12.5 EUR amount
    When Admin manually adds Fee Refund for "Payout Refund" transaction made on "01 January 2026" with 12.5 EUR fee refund amount
  # no later refund has a Fee Refund to recalculate, so there is no reverse-replay,
  # which would recalculate the manual Interest Refund to 0 and reverse it
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Payout Refund    | 500.0  | 500.0     | 0.0      | 0.0  | 0.0       | 250.0        | false    | false    |
      | 01 January 2026  | Interest Refund  | 1.0    | 1.0       | 0.0      | 0.0  | 0.0       | 249.0        | false    | false    |
      | 01 January 2026  | Fee Refund       | 12.5   | 12.5      | 0.0      | 0.0  | 0.0       | 236.5        | false    | false    |
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 12.5 total fee refund amount
    Then "Payout Refund" transaction made on "01 January 2026" has feeRefundCalculation "null"
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 1.0    |
      | INCOME | 404000       | Interest Income  | 1.0   |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 12.5   |
      | INCOME | 404007       | Fee Income       | 12.5  |        |
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund keeps the manual Interest Refund of another refund on the same date - UC70
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "01 January 2026" with 300 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "01 January 2026" with 300 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 450.0        | false    | false    |
      | 01 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
    Then Loan has 0 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 0 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 0.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "01 January 2026" has feeRefundCalculation "false"
    When Admin manually adds Interest Refund for "2"th "MERCHANT_ISSUED_REFUND" transaction made on "01 January 2026" with 1.0 EUR interest refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 450.0        | false    | false    |
      | 01 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 01 January 2026  | Interest Refund        | 1.0    | 1.0       | 0.0      | 0.0  | 0.0       | 149.0        | false    | false    |
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
  # 300 / 1000 * 25 = 7.5 for the first refund
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "01 January 2026" has 7.5 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "01 January 2026" with 7.5 EUR fee refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 01 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 450.0        | false    | false    |
      | 01 January 2026  | Merchant Issued Refund | 300.0  | 300.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 01 January 2026  | Interest Refund        | 1.0    | 1.0       | 0.0      | 0.0  | 0.0       | 149.0        | false    | false    |
      | 01 January 2026  | Fee Refund             | 7.5    | 7.5       | 0.0      | 0.0  | 0.0       | 141.5        | false    | false    |
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 7.5 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "01 January 2026" has feeRefundCalculation "null"
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 1.0    |
      | INCOME | 404000       | Interest Income  | 1.0   |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 7.5    |
      | INCOME | 404007       | Fee Income       | 7.5   |        |
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund keeps the automatic Interest Refunds and Fee Refund of the loan - UC71
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    When Admin sets the business date to "10 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
  # Interest Refund = 200 for 9 days = 0.59, Fee Refund = 200 / 1000 * 25 = 5.0
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 10 January 2026  | Interest Refund        | 0.59   | 0.59      | 0.0      | 0.0  | 0.0       | 549.41       | false    | false    |
      | 10 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 544.41       | false    | false    |
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "10 January 2026"
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 5.0 total fee refund amount
    Then Loan Transactions tab has a "MERCHANT_ISSUED_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 200.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 200.0 |        |
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 0.59   |
      | INCOME | 404000       | Interest Income  | 0.59  |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "10 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 5.0    |
      | INCOME | 404007       | Fee Income       | 5.0   |        |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "PAYOUT_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 300 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
  # the Payout Refund pays the accrued interest first: 750 for 9 days + 544.41 for 5 days = 3.11;
  # Interest Refund = 300 for 14 days = 1.38, no Fee Refund
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 10 January 2026  | Interest Refund        | 0.59   | 0.59      | 0.0      | 0.0  | 0.0       | 549.41       | false    | false    |
      | 10 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 544.41       | false    | false    |
      | 15 January 2026  | Payout Refund          | 300.0  | 296.89    | 3.11     | 0.0  | 0.0       | 247.52       | false    | false    |
      | 15 January 2026  | Interest Refund        | 1.38   | 1.38      | 0.0      | 0.0  | 0.0       | 246.14       | false    | false    |
    Then Loan has 2 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 5.0 total fee refund amount
    Then "Payout Refund" transaction made on "15 January 2026" has feeRefundCalculation "false"
  # 300 / 1000 * 25 = 7.5; the earlier refund has its Fee Refund already, the cap has 20.0 left
    Then Fee Refund template for "Payout Refund" transaction made on "15 January 2026" has 7.5 EUR amount
    When Admin manually adds Fee Refund for "Payout Refund" transaction made on "15 January 2026" with 7.5 EUR fee refund amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 10 January 2026  | Merchant Issued Refund | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 550.0        | false    | false    |
      | 10 January 2026  | Interest Refund        | 0.59   | 0.59      | 0.0      | 0.0  | 0.0       | 549.41       | false    | false    |
      | 10 January 2026  | Fee Refund             | 5.0    | 5.0       | 0.0      | 0.0  | 0.0       | 544.41       | false    | false    |
      | 15 January 2026  | Payout Refund          | 300.0  | 296.89    | 3.11     | 0.0  | 0.0       | 247.52       | false    | false    |
      | 15 January 2026  | Interest Refund        | 1.38   | 1.38      | 0.0      | 0.0  | 0.0       | 246.14       | false    | false    |
      | 15 January 2026  | Fee Refund             | 7.5    | 7.5       | 0.0      | 0.0  | 0.0       | 238.64       | false    | false    |
    Then Loan has 2 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 2 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 12.5 total fee refund amount
    Then "Payout Refund" transaction made on "15 January 2026" has feeRefundCalculation "null"
    Then Loan Transactions tab has a "PAYOUT_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 296.89 |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 3.11   |
      | LIABILITY | 145023       | Suspense/Clearing account | 300.0 |        |
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 1.38   |
      | INCOME | 404000       | Interest Income  | 1.38  |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 7.5    |
      | INCOME | 404007       | Fee Income       | 7.5   |        |
    When Loan Pay-off is made on "15 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @ManualFeeRefund
  Scenario: Verify manual Fee Refund recalculates the automatic Fee Refund of a later refund and keeps the automatic Interest Refunds - UC72
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin updates charge "LOAN_DOWN_PAYMENT_FEE" with "FLAT" calculation type and 25.0 EUR amount
    When Admin creates a fully customized loan with charges and following data:
      | LoanProduct                                                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            | charge calculation type | charge amount % |
      | LP2_DOWNPAYMENT_AUTO_ADV_PYMNT_INTEREST_RECALCULATION_INTEREST_REFUND_FEE_REFUND | 01 January 2026   | 1000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION | LOAN_DOWN_PAYMENT_FEE   | 25.00           |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then LoanAddChargeBusinessEvent is raised for the "Down Payment Fee" charge due on "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
    When Admin sets the business date to "15 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
  # Interest Refund: 3.45 interest on 750 for 14 days, 0.69 on 150 if refunded at disbursement, 3.45 - 0.69 = 2.76
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 15 January 2026  | Interest Refund        | 2.76   | 2.76      | 0.0      | 0.0  | 0.0       | 147.24       | false    | false    |
    Then Loan has 1 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 0 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 0.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "15 January 2026" has feeRefundCalculation "false"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 January 2026" with 600 EUR transaction amount and system-generated Idempotency key
  # the second refund pays the rest of the principal and the 3.45 interest; Interest Refund = the rest of the interest 0.69,
  # Fee Refund = 600 / 1000 * 25 = 15.0, both go to overpayment
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement           | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment           | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    | false    |
      | 15 January 2026  | Interest Refund        | 2.76   | 2.76      | 0.0      | 0.0  | 0.0       | 147.24       | false    | false    |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 147.24    | 3.45     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Interest Refund        | 0.69   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 January 2026  | Accrual                | 28.45  | 0.0       | 3.45     | 25.0 | 0.0       | 0.0          | false    | false    |
    Then LoanTransactionFeeRefundPostBusinessEvent is raised on "15 January 2026"
    Then Loan has 2 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 1 "FEE_REFUND" transactions on Transactions tab
    Then Loan has 15.0 total fee refund amount
    Then Loan status will be "OVERPAID"
    Then Loan has 465.0 overpaid amount
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable    |       | 2.76   |
      | INCOME    | 404000       | Interest Income     | 2.76  |        |
      | LIABILITY | l1           | Overpayment account |       | 0.69   |
      | INCOME    | 404000       | Interest Income     | 0.69  |        |
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | LIABILITY | l1           | Overpayment account |       | 15.0   |
      | INCOME    | 404007       | Fee Income          | 15.0  |        |
  # 600 / 1000 * 25 = 15.0 for the first refund, it comes first in the cap
    Then Fee Refund template for "Merchant Issued Refund" transaction made on "15 January 2026" has 15.0 EUR amount
    When Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "15 January 2026" with 15.0 EUR fee refund amount
  # the reverse-replay recalculates the Fee Refund of the second refund to 25 - 15 = 10.0;
    Then Loan Transactions tab has a transaction with date: "15 January 2026", and with the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 600.0     | 0.0      | 0.0  | 0.0       | 150.0        | false    |
      | 15 January 2026  | Interest Refund        | 2.76   | 2.76      | 0.0      | 0.0  | 0.0       | 147.24       | false    |
      | 15 January 2026  | Merchant Issued Refund | 600.0  | 147.24    | 3.45     | 0.0  | 0.0       | 0.0          | false    |
      | 15 January 2026  | Interest Refund        | 0.69   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 15 January 2026  | Fee Refund             | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 15 January 2026  | Fee Refund             | 15.0   | 0.0       | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    Then Loan has 2 "INTEREST_REFUND" transactions on Transactions tab
    Then Loan has 25.0 total fee refund amount
    Then "Merchant Issued Refund" transaction made on "15 January 2026" has feeRefundCalculation "null"
    Then Loan Transactions tab has a "INTEREST_REFUND" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name        | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable    |       | 2.76   |
      | INCOME    | 404000       | Interest Income     | 2.76  |        |
      | LIABILITY | l1           | Overpayment account |       | 0.69   |
      | INCOME    | 404000       | Interest Income     | 0.69  |        |
    Then Loan status will be "OVERPAID"
    Then Loan has 475.0 overpaid amount
    When Admin makes Credit Balance Refund transaction on "15 January 2026" with 475 EUR transaction amount
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
