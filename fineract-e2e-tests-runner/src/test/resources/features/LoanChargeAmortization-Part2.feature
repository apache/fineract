@LoanChargeAmortizationFeature
Feature: Charge amortization configuration on the loan charge

  @TestRailId:C132263
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC1: amortized DOWN_PAYMENT fee creates Deferred Charge on disbursement and is amortized by COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DOWN_PAYMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 250.0  |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 260.0 |        |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 750 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132264
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC2: multi-tranche creates one Deferred Charge per tranche and undo last reverses only that tranche
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "15 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "500" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    |
      | 15 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 15 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "15 January 2026"
    # --- Undo last disbursal ---
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  @TestRailId:C132265
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC3: skipped down payment fee creates no Deferred Charge
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement with skipDownPaymentFee ---
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount skipping down payment fee
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    |
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132266
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC4: downPaymentFeeAmount override defers only the override fee
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement with downPaymentFeeAmount override ---
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount and "25" EUR down payment fee amount
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 25.0   | 0.0       | 0.0      | 25.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 275.0  | 250.0     | 0.0      | 25.0 | 0.0       | 750.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 25.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 25.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132267
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC5: undo disbursal removes the Deferred Charge and re-disburse recreates it on the new date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    # --- Undo disbursal ---
    When Admin successfully undo disbursal
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    # --- Re-disbursement on a later date ---
    And Admin successfully disburse the loan on "05 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 05 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Down Payment     | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "05 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "05 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132268
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC6: amortized down payment fee is rejected on a product without enableChargeAmortization
    When Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        | true              |
    And Admin creates a client with random data
    Then Adding the amortized charge to a new Loan with the charge amortization product results an error:
      | httpCode | errorMessage                                                              |
      | 403      | can be added only to a loan whose product has charge amortization enabled |

  @TestRailId:C132269
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC7: amortized down payment fee is excluded from accrual and accrual activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Admin runs the Accrual Activity Posting job
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    # --- Closing the loan ---
    When Loan Pay-off is made on "02 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132270
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC8: charge-off releases remaining deferred balance to charge-off expense
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    # --- Charge-off ---
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit | Credit |
      | ASSET   | 112601       | Loans Receivable     |       | 750.0  |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 750.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132271
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC9: fraud charge-off releases remaining deferred balance to charge-off fraud expense
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    # --- Fraud flag ---
    When Admin sets the business date to "03 January 2026"
    Then Admin can successfully set Fraud flag to the loan
    # --- Charge-off ---
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit | Credit |
      | ASSET   | 112601       | Loans Receivable           |       | 750.0  |
      | EXPENSE | 744037       | Credit Loss/Bad Debt-Fraud | 750.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744037       | Credit Loss/Bad Debt-Fraud  |       | 7.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132272
  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC10: undisbursed tranche creates no Deferred Charge and only the first fee amortizes
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "15 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |

  Scenario: Verify Deferred Charge for DOWN_PAYMENT - UC11: down payment fee skipped at disbursement and added later creates the Deferred Charge
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount skipping down payment fee
    # --- The skipped fee is added manually ---
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    # --- Closing the loan ---
    When Loan Pay-off is made on "02 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
