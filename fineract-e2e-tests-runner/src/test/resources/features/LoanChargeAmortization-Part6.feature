@LoanChargeAmortizationFeature
Feature: Charge amortization configuration on the loan charge

  Scenario: Verify unpaid waive after three recognized days expenses the recognized part and cancels the deferred part
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 3.0        | 7.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 3.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | EXPENSE   | e4           | Written off                 | 3.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.0        | 3.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.0        | 3.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify partly paid waive cancels deferred income when the payment covers recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "04 January 2026" with 4 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 4.0  | 0.0    | 6.0         |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 6.0    | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Repayment                    | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 6.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 6.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 6.0        | 3.0        | 1.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify partly paid waive expenses recognized income that the payment did not cover
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "08 January 2026" with 4 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 7.0        | 3.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 6.0    | 0.0       | 0.0      | 3.0  | 0.0       | 1000.0       | false    |
      | 07 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Repayment                    | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | EXPENSE   | e4           | Written off                 | 3.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 6.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 7.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify charge refund after amortization decreases fee income for the recognized part and deferred income for the rest
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.0        | 6.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "1.0"

  Scenario: Verify fee refund after amortization of a down-payment fee splits recognized income and deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "02 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "02 January 2026" with 5.0 EUR fee refund amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 1.0        | 5.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 5.0    |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "1.0"

  Scenario: Verify waive after sale or termination of a fully recognized unpaid fee is entirely a loss
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit | Credit |
      | EXPENSE | e4           | Written off             | 10.0  |        |
      | ASSET   | 112603       | Interest/Fee Receivable |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  Scenario: Verify unpaid waive after the amortization window is entirely a loss
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 11 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit | Credit |
      | EXPENSE | e4           | Written off             | 10.0  |        |
      | ASSET   | 112603       | Interest/Fee Receivable |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify waive after sale of a fully recognized unpaid fee is entirely a loss
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit | Credit |
      | EXPENSE | e4           | Written off             | 10.0  |        |
      | ASSET   | 112603       | Interest/Fee Receivable |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify charge refund after full recognition decreases fee income for the whole refund
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "12 January 2026" with 10 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "12 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account | 4.0   |        |
      | INCOME    | 404007       | Fee Income                | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 4.0    |
    When Admin sets the business date to "13 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify fee refund after full recognition of a down-payment fee decreases fee income for the whole refund
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "12 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "12 January 2026" with 5.0 EUR fee refund amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "12 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 5.0    |
      | INCOME | 404007       | Fee Income       | 5.0   |        |
    When Admin sets the business date to "13 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify undo of a refund splits the recalculated and the newly created fee refund into recognized income and deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "02 January 2026" with 700 EUR transaction amount and system-generated Idempotency key
  # fee refund 700 / 1000 * 10 = 7.0
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 6.0        | 1.0        | 3.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
  # fee refund 3.0 (capped); the first fee refund already reversed all the recognized income
    When Admin sets the business date to "03 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 9.0        | 1.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
  # the cap is used up, so this refund gets no fee refund
    When Admin sets the business date to "04 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "04 January 2026" with 300 EUR transaction amount and system-generated Idempotency key
    Then Loan has 10.0 total fee refund amount
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "02 January 2026" with linked "Fee Refund" transaction
  # the fee refund of 03 January becomes 4.0 and the fee refund of 04 January is created with 3.0
    Then Loan has 7.0 total fee refund amount
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 6.0        | 1.0        | 3.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  | 2.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | ASSET     | 112601       | Loans Receivable            | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 2.0    |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 3.0    |
      | INCOME    | 404007       | Fee Income                  | 3.0   |        |
      | ASSET     | 112601       | Loans Receivable            | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 3.0    |
      | ASSET     | 112601       | Loans Receivable            |       | 3.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |

  Scenario: Verify a second charge refund reverses only the income left by the first one and is split again after undo of the first one
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.0        | 6.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.67       | 5.33         | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin refunds 2.0 EUR of the added amortized charge
  # 1.0 of the recognized 1.67 was already reversed by the first refund
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.33       | 1.67       | 4.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.33  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.33       | 4.17       | 1.5          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Customer undo "1"th "Charge Refund" transaction made on "02 January 2026"
  # the second refund is split again by the 1.67 recognized before its date, not by the income recognized until today
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.33       | 4.17       | 5.5          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.33  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
      | ASSET     | 112601       | Loans Receivable            | 2.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  |       | 0.67   |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.33   |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  | 1.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.33  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.33       | 9.67       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify a second fee refund reverses only the income left by the first one and is split again after undo of the first one
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "02 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
  # fee refund 400 / 1000 * 10 = 4.0
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.0        | 6.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.67       | 5.33         | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
  # 1.0 of the recognized 1.67 was already reversed by the first refund
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.33       | 1.67       | 4.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.33  |        |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.33       | 4.17       | 1.5          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "02 January 2026" with linked "Fee Refund" transaction
  # the second refund is split again by the 1.67 recognized before its date, not by the income recognized until today
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.33       | 4.17       | 5.5          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.33  |        |
      | ASSET     | 112601       | Loans Receivable            | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.67   |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.33   |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 1.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.33  |        |
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.33       | 9.67       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify fee refund dated before the charge-off cancels deferred income and settles the charge-off release again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "05 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 5.0        | 0.0          | 5.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "06 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
  # fee refund 400 / 1000 * 10 = 4.0, of which 2.0 was recognized before 03 January
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.0        | 4.25       | 0.0          | 3.75       | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  | 2.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 3.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.75  |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 3.75   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 0.75   |
      | INCOME    | 404007       | Fee Income                  | 0.75  |        |

  Scenario: Verify a charge refund changed to another amount is split into recognized income and deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.0        | 6.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Customer adjust 1th "CHARGE_REFUND" transaction made on "02 January 2026" with "AUTOPAY" payment type on "02 January 2026" with 3.0 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.0        | 1.0        | 7.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
  # the old refund, its reversal and the new refund
    And Loan Transactions tab has 2 a "CHARGE_REFUND" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | ASSET     | 112601       | Loans Receivable            | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 3.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 3.0    |
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.0        | 8.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  Scenario: Verify a charge refund dated before the charge-off and changed after it cancels deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    And Admin refunds 4.0 EUR of the added amortized charge
    When Admin sets the business date to "05 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.0        | 4.25       | 0.0          | 3.75       | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "06 January 2026"
    When Customer adjust 1th "CHARGE_REFUND" transaction made on "03 January 2026" with "AUTOPAY" payment type on "03 January 2026" with 6.0 EUR transaction amount
  # 2.0 was recognized before 03 January
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 3.5        | 0.0          | 2.5        | NUMBER_OF_DAYS | FLAT            | FEE        |
  # the old refund, its reversal and the new refund
    And Loan Transactions tab has 2 a "CHARGE_REFUND" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  | 2.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | ASSET     | 112601       | Loans Receivable            | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 6.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 6.0   |        |
      | INCOME    | 404007       | Fee Income                  | 2.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 6.0    |

  Scenario: Verify fee refund allocated to a later installment keeps the down-payment fee fully paid after contract termination
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              | futureInstallmentAllocationRule |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND | LAST_INSTALLMENT                |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 10 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
  # fee refund 400 / 1000 * 10 = 4.0, of which 2.0 was recognized before 03 January
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.0        | 2.0        | 6.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
  # the refunds pay the last installments first, so the installment of the termination date is still unpaid
    And Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date            | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026 |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026 | 01 January 2026 | 750.0           | 250.0         | 0.0      | 10.0 | 0.0       | 260.0 | 260.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 10   | 11 January 2026 |                 | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 3  | 10   | 21 January 2026 |                 | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 154.0 | 154.0      | 0.0  | 96.0        |
      | 4  | 10   | 31 January 2026 | 03 January 2026 | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 250.0      | 0.0  | 0.0         |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "04 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.0        | 8.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
