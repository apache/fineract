@LoanChargeAmortizationFeature
Feature: Charge amortization configuration on the loan charge

  @TestRailId:C132249
  Scenario: Verify Deferred Charge charge-off release - UC15: undo charge-off then second charge-off re-releases the restored balance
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
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    # --- Undo charge-off ---
    And Admin does a charge-off undo the loan
    # --- Second charge-off ---
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
      | ASSET   | 112601       | Loans Receivable     | 1000.0 |        |
      | EXPENSE | 744007       | Credit Loss/Bad Debt |        | 1000.0 |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |

  @TestRailId:C132250
  Scenario: Verify Deferred Charge charge-off release - UC16: release amortization is linked to the charge-off with RELATED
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
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    Then In Loan Transactions the "7"th Transaction has relationship type=RELATED with the "6"th Transaction

  @TestRailId:C132273
  Scenario: Verify Deferred Charge charge-off release - UC17: backdated charge-off with amortization partly recognized before the charge-off date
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
    # --- Backdated charge-off ---
    When Admin sets the business date to "06 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "05 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 5.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"

  @TestRailId:C132274
  Scenario: Verify Deferred Charge charge-off release - UC18: backdated charge-off after the deferred balance is fully recognized reverse-replays the amortization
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
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    # --- Backdated charge-off ---
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "05 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 5.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"

  @TestRailId:C132275
  Scenario: Verify Deferred Charge charge-off release - UC19: undo after reverse-replayed backdated charge-off restores amortization on the next COB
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
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    # --- Backdated charge-off reverses the amortization dated after 05 January ---
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    # --- Undo charge-off reverses the release ---
    When Admin does a charge-off undo the loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |
    # --- Next COB recognizes the restored balance as fee income ---
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 11 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "11 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |

  @TestRailId:C132276
  Scenario: Verify Deferred Charge charge-off release - UC20: undo after a backdated repayment reverse-replays the charge-off reverses the release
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
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    # --- Backdated repayment reverse-replays the charge-off ---
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 100 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    | false    |
      | 02 January 2026  | Repayment                           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 900.0        | false    | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    | false    |
      | 03 January 2026  | Charge-off                          | 900.0  | 900.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | true     |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit | Credit |
      | ASSET   | 112601       | Loans Receivable     |       | 900.0  |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 900.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |
    # --- Undo charge-off: the release is linked to the replaced charge-off and must still be reversed ---
    When Admin does a charge-off undo the loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    | false    |
      | 02 January 2026  | Repayment                           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 900.0        | false    | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    | false    |
      | 03 January 2026  | Charge-off                          | 900.0  | 900.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | true     |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement)     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                               | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 900.0        | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 900.0  | 900.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |

  @TestRailId:C132285
  Scenario: Verify Deferred Charge lifecycle - UC1: waive after amortization posts AM_ADJ on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- First COB amortization ---
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    # --- Waive ---
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    # --- Next COB posts AM_ADJ ---
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Customer makes "AUTOPAY" repayment on "03 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132286
  Scenario: Verify Deferred Charge lifecycle - UC2: day-1 waive creates no deferred amortization on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132287
  Scenario: Verify Deferred Charge lifecycle - UC3: charge adjustment after amortization posts AM_ADJ on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 10.0 | 10.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 10.0 | 10.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "03 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132288
  Scenario: Verify Deferred Charge lifecycle - UC4: undo waive restores amortization on later COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Admin makes waive undone for charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132289
  Scenario: Verify Deferred Charge lifecycle - UC5: reverse charge adjustment restores amortization on later COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer undo "1"th "Charge Adjustment" transaction made on "01 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge   | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Charge Adjustment | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Charge Adjustment            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132290
  Scenario: Verify Deferred Charge lifecycle - UC6: waive then pay-off posts AM_ADJ on closure and reopen keeps it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    When Customer undo "1"th "Repayment" transaction made on "02 January 2026"
    Then Loan status will be "ACTIVE"
    # Pay-off already reversed the over-recognized income when the loan closed after the waive.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Admin sets the business date to "03 January 2026"
    And Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132291
  Scenario: Verify Deferred Charge lifecycle - UC7: DOWN_PAYMENT undo last after amortization posts AM_ADJ for the undone tranche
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
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Transactions tab has the following data:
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
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Disbursement                 | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 15 January 2026  | Down Payment                 | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 15 January 2026  | Deferred Charge Amortization | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 11.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 11.0   |
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                            | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Deferred Charge Amortization            | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
      | 16 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "16 January 2026"
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  @TestRailId:C132292
  Scenario: Verify Deferred Charge lifecycle - UC8: DOWN_PAYMENT charge adjustment after amortization posts AM_ADJ on the next COB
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
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    # Paid DOWN_PAYMENT fee: amortized adjust still debits deferred income; credit follows allocation to Loans Receivable.
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    When Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132293
  Scenario: Verify Deferred Charge lifecycle - UC9: partial charge adjustment after amortization continues recognition without AM_ADJ
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 4.0  | 0.0    | 6.0         |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.56  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.56   |
    When Customer makes "AUTOPAY" repayment on "03 January 2026" with 1006 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132294
  Scenario: Verify Deferred Charge lifecycle - UC10: non-amortized charge waive creates no deferred amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 January 2026" due date and 10 EUR transaction amount
    When Admin waives the last unpaid "LOAN_SNOOZE_FEE" type charge which is due on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    # Non-amortized fee not yet accrued: waive amount sits in unrecognized income (Fees column stays 0).
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132295
  Scenario: Verify Deferred Charge lifecycle - UC11: after waive AM_ADJ the next COB does not recognize further deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin waives the added amortized charge
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Customer makes "AUTOPAY" repayment on "04 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132296
  Scenario: Verify Deferred Charge lifecycle - UC12: charge adjustment then pay-off posts AM_ADJ on closure and reopen keeps it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    When Customer undo "1"th "Repayment" transaction made on "02 January 2026"
    Then Loan status will be "ACTIVE"
    # Pay-off already reversed the over-recognized income when the loan closed after the charge adjustment.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    When Admin sets the business date to "03 January 2026"
    And Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132297
  Scenario: Verify Deferred Charge lifecycle - UC13: waive after catch-up amortization uses due date and posts AM_ADJ for all recognized income
    # Waive API dates the transaction to the charge due date (not business date), so after multi-day catch-up
    # the ADJUSTMENT is from window start and next COB claws back the full already-amortized amount.
    When Admin sets the business date to "05 January 2026"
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
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    # Waive is dated to due date (01 Jan) but created after catch-up AM — assert by type/date, creation order in tab.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 06 January 2026  | Deferred Charge Amortization Adjustment | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 5.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 5.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "06 January 2026"
    When Customer makes "AUTOPAY" repayment on "07 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132298
  Scenario: Verify Deferred Charge lifecycle - UC14: charge adjustment on a rewound business date mid-window posts AM_ADJ for over-recognized income
    # Charge adjustment always uses business date. After catch-up AM, rewind business date into the amortization
    # window, adjust fully, then advance COB — FLAT segments from the adjustment date claw back already recognized income.
    When Admin sets the business date to "05 January 2026"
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
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 5.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 5.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "06 January 2026"
    When Loan Pay-off is made on "07 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132299
  Scenario: Verify Deferred Charge lifecycle - UC15: waive after COB then pay-off without reopen posts AM_ADJ on closure
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    When Admin waives the added amortized charge
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"

  @TestRailId:C132300
  Scenario: Verify Deferred Charge lifecycle - UC16: charge adjustment on a closed loan posts AM_ADJ for over-recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 9.0    |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    # On a closed loan the charge adjustment credits Overpayment rather than fee receivable.
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | l1           | Overpayment account         |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 4.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"

  @TestRailId:C132301
  Scenario: Verify Deferred Charge lifecycle - UC17: waive then undo waive then pay-off keeps total deferred income at full amount
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin waives the added amortized charge
    When Admin makes waive undone for charge
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    # Undoing the waive restores the fee outstanding, so pay-off includes that fee.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132302
  Scenario: Verify Deferred Charge lifecycle - UC18: undo waive after AM_ADJ restores further amortization on later COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin waives the added amortized charge
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    When Admin makes waive undone for charge
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 3.0    |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132303
  Scenario: Verify Deferred Charge lifecycle - UC19: DOWN_PAYMENT second tranche COB then charge adjustment then undo last reverses the charge adjustment
    # Undo last reverses the tranche's DOWN_PAYMENT fee, so its charge adjustment is reversed with it (journals reversed);
    # deferred liability nets to zero: +10 deferral, -1 amortization, -10/+10 adjustment and its reversal, -10 deferral reversal, +1 AM_ADJ.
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
    When Admin sets the business date to "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 11.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 11.0   |
    When Admin makes a charge adjustment for the amortized charge due on "15 January 2026" with 10 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "16 January 2026"
    # Reversed CHARGE_ADJUSTMENT (and the undone tranche) are not listed; the row count proves the adjustment is gone.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                            | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Deferred Charge Amortization            | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
      | 16 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132304
  Scenario: Verify Deferred Charge lifecycle - UC20: change charge adjustment amount and date then COB posts AM_ADJ for over-recognized income
    # Partial adjust, revert, then full adjust dated earlier in the window so the next COB reverses over-recognized income.
    When Admin sets the business date to "05 January 2026"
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
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin reverts the charge adjustment which was raised on "06 January 2026" with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 5.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 5.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "06 January 2026"
    When Loan Pay-off is made on "07 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132305
  Scenario: Verify Deferred Charge lifecycle - UC21: due-date waive while charged off is pre-charge-off in the ledger
    # Existing waive dating (due date) is unchanged. Dated before charge-off → reverse-replay CO without fee; normal
    # amortized waive JE clears receivable; RELATED release is reversed on replay (not re-released for a waived charge).
    # COB does not run while charged off, so the waive itself posts AM_ADJ for income recognized before charge-off,
    # dated on the charge-off date and RELATED to the charge-off.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 3.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.0    |

  @TestRailId:C132306
  Scenario: Verify Deferred Charge lifecycle - UC22: charge adjustment after charge-off debits fee income and credits fee charge-off
    # Same debit account as non-amortized charged-off charge adjustment (Fee Income), credit Fee Charge Off; P&L nets to zero.
    # Closure on a charged-off loan must not recalculate AM/AM_ADJ (shouldReleaseOnClosure + closure skip; repayment asserts no AM_ADJ).
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin makes a charge adjustment for the added amortized charge with 7 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 7.0  | 0.0    | 3.0         |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name   | Debit | Credit |
      | INCOME | 404007       | Fee Income     | 7.0   |        |
      | INCOME | 404008       | Fee Charge Off |       | 7.0    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "04 January 2026" with 1003 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge Adjustment            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Repayment                    | 1003.0 | 1000.0    | 0.0      | 3.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132307
  Scenario: Verify Deferred Charge lifecycle - UC23: due-date waive while charged off then undo charge-off does not resume amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin waives the added amortized charge
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Admin does a charge-off undo the loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    # Due-date waive → CO reverse-replay without fee; RELATED release reversed on replay (hidden). The waive posts AM_ADJ
    # RELATED to the charge-off, so undo reverses it (hidden); the catch-up COB on undo then claws back the same fee
    # income (AM_ADJ dated 02 January) and does not recognize further deferred income.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |

  @TestRailId:C132308
  Scenario: Verify Deferred Charge lifecycle - UC24: waive dated on the charge-off date clears the fee dropped from the replayed charge-off
    # The waive reverse-replays the charge-off without the fee (1010 -> 1000), so the waive itself clears the fee receivable
    # and the deferred liability, and claws back the income recognized before the charge-off.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "04 January 2026" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132309
  Scenario: Verify Deferred Charge lifecycle - UC25: waive on the charge-off date, undo charge-off, undo waive resumes amortization of the restored charge only
    # Undo charge-off is allowed only after the second waive replays the charge-off and makes it the last user transaction.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin waives the amortized charge due on "03 January 2026"
    And Admin waives the amortized charge due on "01 January 2026"
    # The second waive replays the charge-off again: the AM_ADJ of the first waive is reversed and posted again.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    When Admin does a charge-off undo the loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    # Both charges are waived: COB claws back the recognized 4 and recognizes nothing further.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Deferred Charge Amortization Adjustment | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
    When Admin undoes the charge waive dated "03 January 2026"
    And Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "06 January 2026" with 1010 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    # Only the restored charge is recognized: 4 - 4 + 3 + 7 = 10.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 04 January 2026  | Deferred Charge Amortization Adjustment | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Repayment                               | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132310
  Scenario: Verify Deferred Charge lifecycle - UC26: amortized charge deleted on a pending loan creates no Deferred Charge on disbursement
    # Deleting a loan charge is only allowed while the loan is submitted and pending approval, so no deferred
    # balance can exist yet; disbursement afterwards must not create a Deferred Charge for the deleted charge.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    # --- Charge delete while pending ---
    And Admin adds the amortized charge to the loan on "05 January 2026"
    When Admin deletes the added amortized charge
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132328
  Scenario: Verify Deferred Charge lifecycle - UC27: charge-off releases the paid part of a partly paid and then waived charge
    # Fee 10: 4 paid and 6 waived, so 4 is recognized in total: 1.2 until the charge-off date and 2.8 released on charge-off.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 4 EUR transaction amount
    And Admin waives the added amortized charge
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.2    | 0.0       | 0.0      | 1.2  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.8    | 0.0       | 0.0      | 2.8  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.2   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.2    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.8   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 2.8    |
    # Undo charge-off puts the paid part back to unrecognized, so amortization continues up to 4.
    When Admin does a charge-off undo the loan
    And Customer makes "AUTOPAY" repayment on "03 January 2026" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.2    | 0.0       | 0.0      | 1.2  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.8    | 0.0       | 0.0      | 2.8  | 0.0       | 0.0          | false    |

  @TestRailId:C132329
  Scenario: Verify Deferred Charge lifecycle - UC28: charge-off replay releases the amount of a charge adjustment made after the charge-off
    # The charge adjustment after the charge-off debits fee income, so the replayed charge-off must release its amount again.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin makes a charge adjustment for the amortized charge due on "01 January 2026" with 7 EUR transaction amount
    # The waive of the other charge replays the charge-off: 7 is released again for the adjusted charge.
    And Admin waives the amortized charge due on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge Adjustment                       | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 1000.0       | false    |
    # The rest of the adjusted charge is waived: 7 is recognized in total, 2.1 until the charge-off date and 4.9 released.
    When Admin waives the amortized charge due on "01 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1007.0 | 1000.0    | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 0.9    | 0.0       | 0.0      | 0.9  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.9    | 0.0       | 0.0      | 4.9  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge Adjustment                       | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 1000.0       | false    |

  @TestRailId:C132330
  Scenario: Verify Deferred Charge lifecycle - UC29: change of a charge adjustment made before the charge-off settles the deferred income again
    # The adjustment grows from 4 to 6 after the charge-off, so 4 is recognized in total: 1.67 until the charge-off date and 2.33 released.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.11   | 0.0       | 0.0      | 2.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1006.0 | 1000.0    | 0.0      | 6.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin changes the charge adjustment which was raised on "02 January 2026" with 4 EUR transaction amount to 6 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Charge Adjustment                       | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.11   | 0.0       | 0.0      | 2.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1004.0 | 1000.0    | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.33   | 0.0       | 0.0      | 2.33 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 0.44   | 0.0       | 0.0      | 0.44 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 0.44   |
      | INCOME    | 404007       | Fee Income                  | 0.44  |        |

  @TestRailId:C132331
  Scenario: Verify Deferred Charge lifecycle - UC30: charge-off replay with accounting rule NONE releases the deferred income again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | NONE           | true                     | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 100 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 100.0  | 90.0      | 0.0      | 10.0 | 0.0       | 910.0        | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 910.0  | 910.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132332
  Scenario: Verify Deferred Charge lifecycle - UC31: waive on a charged-off loan with adjusted and waived amounts above the fee does not release deferred income
    # The charge adjustment is allocated to principal, so the full fee is still outstanding and can be waived.
    # Deferred liability: +10 deferral, -7 adjustment, -1.44 amortization, -10 waive, +8.44 AM_ADJ = 0.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | principalBeforeFee |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true               |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 7 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge Adjustment                       | 7.0    | 7.0       | 0.0      | 0.0  | 0.0       | 993.0        | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.44   | 0.0       | 0.0      | 1.44 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 993.0  | 993.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 8.44   | 0.0       | 0.0      | 8.44 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 8.44   |
      | INCOME    | 404007       | Fee Income                  | 8.44  |        |

  @TestRailId:C132333
  Scenario: Verify Deferred Charge lifecycle - UC32: charge adjustment on the due date before COB defers the charge first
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
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge   | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge Adjustment | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |

  @TestRailId:C132334
  Scenario: Verify Deferred Charge lifecycle - UC33: charge adjustment before the due date moves to deferred income when the charge is deferred
    # Before the due date there is no deferred income, so the adjustment debits fee income. The deferral posts it again.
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
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | INCOME | 404007       | Fee Income              | 4.0   |        |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 4.0    |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 0.6    | 0.0       | 0.0      | 0.6  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
      | ASSET     | 112603       | Interest/Fee Receivable     | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
    # --- The replayed charge adjustment stays on deferred income ---
    And Customer makes "AUTOPAY" repayment on "01 January 2026" with 8 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment                    | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 2.0       | 0.0      | 2.0  | 0.0       | 998.0        | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 0.6    | 0.0       | 0.0      | 0.6  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 2.0    |

  @TestRailId:C132335
  Scenario: Verify Deferred Charge lifecycle - UC34: replay of a charge adjustment made on the charge-off date before the charge-off stays on deferred income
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
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 8 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Charge Adjustment            | 4.0    | 2.0       | 0.0      | 2.0  | 0.0       | 998.0        | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.5    | 0.0       | 0.0      | 2.5  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 998.0  | 998.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.5    | 0.0       | 0.0      | 3.5  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 2.0    |

  @TestRailId:C132336
  Scenario: Verify Deferred Charge lifecycle - UC35: backdated repayment that leaves nothing to charge off reverses the release and recognizes the income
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 7.0    |

  @TestRailId:C132337
  Scenario: Verify Deferred Charge lifecycle - UC36: waive that leaves nothing to charge off reverses the release and the recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | principalBeforeFee |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true               |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin waives the added amortized charge
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.0    |
      | INCOME    | 404007       | Fee Income                  | 3.0   |        |

  @TestRailId:C132338
  Scenario: Verify Deferred Charge lifecycle - UC37: reversal of a charge adjustment made before the charge-off recognizes the missing fee income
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
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin reverts the charge adjustment which was raised on "02 January 2026" with 4 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 03 January 2026  | Deferred Charge Amortization | 2.11   | 0.0       | 0.0      | 2.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 0.89   | 0.0       | 0.0      | 0.89 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 3 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.11  |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.11   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.89  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.89   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |

  @TestRailId:C132339
  Scenario: Verify Deferred Charge lifecycle - UC38: waive after a charge-off that accelerates the maturity uses the amortization window before the charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | chargeOffBehaviour  |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | ACCELERATE_MATURITY |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.8    | 0.0       | 0.0      | 2.8  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.8    | 0.0       | 0.0      | 1.8  | 0.0       | 0.0          | false    |

  @TestRailId:C132340
  Scenario: Verify Deferred Charge lifecycle - UC39: charge adjustment above the charged-off amount debits fee income in full
    # Recognized 3 + charged off -3 + adjusted 10 = 10.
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "04 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name   | Debit | Credit |
      | INCOME | 404007       | Fee Income     | 10.0  |        |
      | INCOME | 404008       | Fee Charge Off |       | 10.0   |
    # --- The replayed charge-off keeps the release ---
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 2 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1008.0 | 1000.0    | 0.0      | 8.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge Adjustment            | 10.0   | 2.0       | 0.0      | 8.0  | 0.0       | 998.0        | false    |

  @TestRailId:C132311
  Scenario: Verify Deferred Charge sale release - UC1: sale to external owner releases remaining deferred income on the settlement date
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    Then Asset externalization response has the correct Loan ID, transferExternalId
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status  | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-02     | 1                  | PENDING | 2026-01-01    | 2026-01-02  | SALE             |
      | 2026-01-02     | 1                  | ACTIVE  | 2026-01-03    | 9999-12-31  | SALE             |
    And Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 8.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "02 January 2026"
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132312
  Scenario: Verify Deferred Charge sale release - UC2: next COB after sale does not claw back the sale release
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132313
  Scenario: Verify Deferred Charge sale release - UC3: buyback after sale does not reverse the sale release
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | buyback          | 2026-01-03     |                    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132314
  Scenario: Verify Deferred Charge sale release - UC4: pay-off after sale creates no second remainder release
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132315
  Scenario: Verify Deferred Charge sale release - UC5: INTEREST income type remainder is credited to Interest income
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 8.0    |
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
