@LoanChargeAmortizationFeature
Feature: Charge amortization configuration on the loan charge

  @TestRailId:C132439
  Scenario: Verify waive after charge-off still clears deferred income when another fee was already paid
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
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin adds the last created charge to the loan with due date "09 January 2026" and amount 5.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off                   | 1015.0 | 1000.0    | 0.0      | 15.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "09 January 2026"
    And Customer makes "AUTOPAY" repayment on "09 January 2026" with 5.0 EUR transaction amount
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off         | 1005.0 | 1000.0    | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 09 January 2026  | Repayment          | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 1000.0       | false    |
      | 09 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |

  @TestRailId:C132440
  Scenario: Verify a specified due date charge added on the contract termination date is reversed by undo termination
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
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "07 January 2026"
    And Admin successfully undoes loan contract termination
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement         | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Contract Termination | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
    When Loan Pay-off is made on "07 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132441
  Scenario: Verify reverse charge adjustment after a fully recognized charge is restored on the COB date when termination released nothing
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 3                | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 4.0    |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    And Customer undo "1"th "Charge Adjustment" transaction made on "06 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132442
  Scenario: Verify a second waive after undo waive still clears deferred income on a charged-off loan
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
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 0.0          | 10.0       | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "11 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  @TestRailId:C132443
  Scenario: Verify waive dated on the due date after termination and charge-off does not credit fee receivable a second time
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
    And Admin adds the amortized charge to the loan with due date "07 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Contract Termination                    | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 07 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization Adjustment | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "07 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  @TestRailId:C132444
  Scenario: Verify termination releases the unrecognized paid part of a charge that was partly paid and then waived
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
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "06 January 2026" with 5.0 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 03 January 2026 | Flat             | 10.0 | 5.0  | 0.0    | 5.0         |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    And Admin waives the added amortized charge
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "08 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 5.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132445
  Scenario: Verify waive of the remainder after a partial payment on a charged-off loan expenses the paid part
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
    And Admin adds the amortized charge to the loan with due date "09 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Customer makes "AUTOPAY" repayment on "09 January 2026" with 5.0 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 09 January 2026 | Flat             | 10.0 | 5.0  | 0.0    | 5.0         |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 5.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 0.0        | 0.0          | 5.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  @TestRailId:C132446
  Scenario: Verify a second waive of the remainder after a partial payment expenses the paid part only once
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
    And Admin adds the amortized charge to the loan with due date "09 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Customer makes "AUTOPAY" repayment on "09 January 2026" with 5.0 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 09 January 2026 | Flat             | 10.0 | 5.0  | 0.0    | 5.0         |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 5.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 0.0        | 0.0          | 5.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "09 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 0.0          | 10.0       | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    When Admin waives the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 0.0        | 0.0          | 5.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  @TestRailId:C132447
  Scenario: Verify undo waive of a fee without amortization puts the fee back into charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the last created charge to the loan with due date "15 January 2026" and amount 10.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Admin waives the amortized charge due on "15 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | true     |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |

  @TestRailId:C132448
  Scenario: Verify undo waive on a charged-off progressive loan restores the charge-off when charge amortization is disabled
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the last created charge to the loan with due date "15 January 2026" and amount 10.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the amortized charge due on "15 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | true     |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |

  @TestRailId:C132449
  Scenario: Verify undo waive on a charged-off cumulative loan restores the charge-off when charge amortization is disabled
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | CUMULATIVE       | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the last created charge to the loan with due date "15 January 2026" and amount 10.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the amortized charge due on "15 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | true     |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |

  @TestRailId:C132450
  Scenario: Verify Deferred Charge schedule change - UC10: charge-off backdated before two reschedules uses the original window
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" and repayment every 5 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026  |                  |                 |            |                 |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.15       | 3.85         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 31 January 2026    | 05 January 2026 | 15 February 2026 |                  |                 |            |                 |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.24       | 3.76         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "07 January 2026"
    And Admin does charge-off the loan on "02 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.0        | 0.0          | 6.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.0        | 6.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "07 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132451
  Scenario: Verify Deferred Charge schedule change - UC11: undo disbursal after a reschedule and COB removes the deferred charge
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" and repayment every 5 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026  |                  |                 |            |                 |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.15       | 3.85         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin successfully undo disbursal
    Then Loan status will be "APPROVED"
    And Deferred charges list is empty

  @TestRailId:C132403
  Scenario: Verify Deferred Charge COB step - UC1: step is available and configured for the Loan COB job
    Then Admin verifies available business steps for "LOAN_CLOSE_OF_BUSINESS" contain:
      | stepName                     |
      | DEFERRED_CHARGE_AMORTIZATION |
    And Admin verifies configured business steps for "LOAN_CLOSE_OF_BUSINESS" contain:
      | stepName                     |
      | DEFERRED_CHARGE_AMORTIZATION |

  @TestRailId:C132404
  Scenario: Verify Deferred Charge COB step - UC2: scheduled Loan COB job creates the amortization once per business date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    # --- Scheduled COB job ---
    When Admin sets the business date to "02 January 2026"
    And Admin runs COB job
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Next business date ---
    When Admin sets the business date to "03 January 2026"
    And Admin runs COB job
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "02 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132405
  Scenario Outline: Verify charge amortization configuration validation - UC1: unknown calculation or income type is rejected: <case>
    Then Creating a loan charge with "DISBURSEMENT" charge time type, penalty "false" and the following amortization configuration results an error:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType | httpCode | errorMessage    |
      | <period_type>          | <days>           | <calculation_type>          | <income_type>          | 400      | <error_message> |

    Examples:
      | case                     | period_type    | days | calculation_type | income_type | error_message                                              |
      | unknown calculation type | FULL_LOAN_TERM |      | DECLINING        |             | The parameter `amortizationCalculationType` must be one of |
      | unknown income type      | FULL_LOAN_TERM |      |                  | CAPITAL     | The parameter `amortizationIncomeType` must be one of      |

  @TestRailId:C132406
  Scenario: Verify charge amortization configuration validation - UC2: a savings charge cannot be amortized
    Then Creating a savings charge with the following amortization configuration results an error:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType | httpCode | errorMessage                       |
      | FULL_LOAN_TERM         |                  |                             |                        | 400      | Only loan charges can be amortized |

  @TestRailId:C132407
  Scenario: Verify charge amortization configuration validation - UC3: an update that leaves an invalid configuration is rejected
    When Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | FEE                    |
    # --- Only the calculation type is sent: the stored period type is NUMBER_OF_DAYS ---
    Then Updating the charge with the following values results an error:
      | chargeTimeType | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType | httpCode | errorMessage                                                                                   |
      |                |                        |                  | EFFECTIVE_RATE              |                        | 400      | Effective rate amortization is supported only with the FULL_LOAN_TERM amortization period type |
    # --- Only the charge time type is sent: the stored configuration is amortized ---
    And Updating the charge with the following values results an error:
      | chargeTimeType  | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType | httpCode | errorMessage                                                                                          |
      | INSTALLMENT_FEE |                        |                  |                             |                        | 400      | Only Disbursement, Tranche Disbursement, Specified due date and Down Payment charges can be amortized |
    When Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    # --- Only the period type is sent: the stored calculation type is EFFECTIVE_RATE ---
    Then Updating the charge with the following values results an error:
      | chargeTimeType | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType | httpCode | errorMessage                                                                                   |
      |                | NUMBER_OF_DAYS         | 30               |                             |                        | 400      | Effective rate amortization is supported only with the FULL_LOAN_TERM amortization period type |

  @TestRailId:C132408
  Scenario: Verify tranche charge amortization configuration - UC1: the second tranche fee keeps the configuration of the first tranche fee after the charge definition changed
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "07 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    # --- The charge definition changes between the tranches ---
    And Admin updates the amortization configuration of the charge to:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 3                | FLAT                        | FEE                    |
    And Admin successfully disburse the loan on "07 January 2026" with "500" EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.0        | 8.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.33       | 7.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 0.42       | 9.58         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  @TestRailId:C132409
  Scenario: Verify Deferred Charge INTEREST income type - UC1: waive after amortization reverses the recognized income from Interest income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 1.0    |
    # --- Waive ---
    When Admin waives the added amortized charge
    And Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 1.0      | 0.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 1.0      | 0.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404000       | Interest Income             | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132410
  Scenario: Verify Deferred Charge write-off - UC1: INTEREST income type remainder is credited to Written off, not to Interest income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    # --- Write-off ---
    And Admin does write-off the loan on "03 January 2026"
    Then Loan status will be "CLOSED_WRITTEN_OFF"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | EXPENSE   | e4           | Written off                 |       | 8.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | INTEREST   |

  @TestRailId:C132411
  Scenario: Verify Deferred Charge write-off - UC2: write-off after charge-off creates no second release
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    # --- Charge-off ---
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 3.0        | 0.0          | 7.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "04 January 2026"
    # --- Write-off ---
    And Admin does write-off the loan on "04 January 2026"
    Then Loan status will be "CLOSED_WRITTEN_OFF"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Close (as written-off)              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 3.0        | 0.0          | 7.0        | NUMBER_OF_DAYS | FLAT            | FEE        |

  @TestRailId:C132412
  Scenario: Verify Deferred Charge multi-tranche - UC1: pay-off releases the remaining balance of every tranche fee in one transaction
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "07 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully disburse the loan on "07 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.33       | 7.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 0.42       | 9.58         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    # --- Closing the loan ---
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees  | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0   | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0  | 0.0       | 500.0        | false    |
      | 06 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0   | 0.0       | 0.0          | false    |
      | 07 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0   | 0.0       | 1000.0       | false    |
      | 07 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0  | 0.0       | 0.0          | false    |
      | 07 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0  | 0.0       | 1000.0       | false    |
      | 07 January 2026  | Deferred Charge Amortization        | 0.75   | 0.0       | 0.0      | 0.75  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0   | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization        | 17.25  | 0.0       | 0.0      | 17.25 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 17.25 |        |
      | INCOME    | 404007       | Fee Income                  |       | 17.25  |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "08 January 2026"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132413
  Scenario: Verify Deferred Charge multi-tranche - UC2: charge-off releases every tranche fee together and undo charge-off restores each balance
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "07 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully disburse the loan on "07 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    # --- Charge-off ---
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.75  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.75   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 16.5  |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 16.5   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.67       | 0.0          | 7.33       | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 0.83       | 0.0          | 9.17       | FULL_LOAN_TERM | FLAT            | FEE        |
    # --- Undo charge-off ---
    When Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.67       | 7.33         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 0.83       | 9.17         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    # --- Closing the loan ---
    When Loan Pay-off is made on "08 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
