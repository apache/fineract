@LoanChargeAmortizationFeature
Feature: EFFECTIVE_RATE deferred charge amortization

  @TestRailId:C132192
  Scenario: Verify Deferred Charge amortization - UC14: EFFECTIVE_RATE disbursement fee is amortized by the COB step
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.33   | 0.0       | 0.0      | 0.33 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.33  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.33   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan summary deferred charge totals match the deferred charges list
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.67  |        |
      | INCOME    | 404007       | Fee Income                  |       | 9.67   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE charge-off catch-up then remainder release and undo restores unrecognized
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 0.0          | 9.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to recognized plus charged off
    And Loan summary deferred charge totals match the deferred charges list
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE sale releases remaining unrecognized on the settlement date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE contract termination releases remaining unrecognized
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
    And Admin successfully terminates loan contract on "04 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE multi-period schedule totals equal the deferred amount
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 4.99      | 0.0    |
      | 2      | 3.34      | 0.0    |
      | 3      | 1.67      | 0.0    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.17       | 9.83         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE worked example amortizes 300 over six 30/360 monthly periods
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | daysInYearType | daysInMonthType | repaymentFrequencyType | repaymentEvery |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | DAYS360        | DAYS30          | MONTHS                 | 1              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge of "300" on "01 January 2026" with principal "10000", annual interest "12" and 6 monthly repayments
    And Admin successfully approves the loan on "01 January 2026" with "10000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "10000" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees  | Penalties | Due     | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 10000.0         |               |          | 300.0 |           | 300.0   | 300.0 |            |      |             |
      | 1  | 31   | 01 February 2026 |           | 8374.52         | 1625.48       | 100.0    | 0.0   | 0.0       | 1725.48 | 0.0   | 0.0        | 0.0  | 1725.48     |
      | 2  | 28   | 01 March 2026    |           | 6732.79         | 1641.73       | 83.75    | 0.0   | 0.0       | 1725.48 | 0.0   | 0.0        | 0.0  | 1725.48     |
      | 3  | 31   | 01 April 2026    |           | 5074.64         | 1658.15       | 67.33    | 0.0   | 0.0       | 1725.48 | 0.0   | 0.0        | 0.0  | 1725.48     |
      | 4  | 30   | 01 May 2026      |           | 3399.91         | 1674.73       | 50.75    | 0.0   | 0.0       | 1725.48 | 0.0   | 0.0        | 0.0  | 1725.48     |
      | 5  | 31   | 01 June 2026     |           | 1708.43         | 1691.48       | 34.0     | 0.0   | 0.0       | 1725.48 | 0.0   | 0.0        | 0.0  | 1725.48     |
      | 6  | 30   | 01 July 2026     |           | 0.0             | 1708.43       | 17.08    | 0.0   | 0.0       | 1725.51 | 0.0   | 0.0        | 0.0  | 1725.51     |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 300.0  | 0.0        | 0.0        | 300.0        | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 83.67     | 0.0    |
      | 2      | 70.73     | 0.0    |
      | 3      | 57.40     | 0.0    |
      | 4      | 43.67     | 0.0    |
      | 5      | 29.54     | 0.0    |
      | 6      | 14.99     | 0.0    |
    When Admin sets the business date to "01 February 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "01 March 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "01 April 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "01 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "01 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "01 July 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 300.0  | 0.0        | 300.0      | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 83.67     | 83.67  |
      | 2      | 70.73     | 70.73  |
      | 3      | 57.40     | 57.40  |
      | 4      | 43.67     | 43.67  |
      | 5      | 29.54     | 29.54  |
      | 6      | 14.99     | 14.99  |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify two EFFECTIVE_RATE charges split one combined daily amortization transaction
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and both amortized charges on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 20.0   | 0.0       | 0.0      | 20.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.67   | 0.0       | 0.0      | 0.67 | 0.0       | 0.0          | false    |
    And Deferred charges list has 2 entries
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify later specified-due-date EFFECTIVE_RATE charge has no income before the Deferred Charge date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list is empty
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.62       | 9.38         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE INTEREST income remainder is credited to Interest income on pay-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.67  |        |
      | INCOME    | 404000       | Interest Income             |       | 9.67   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType   |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | INTEREST     |

  Scenario: Verify EFFECTIVE_RATE reschedule keeps recognized income and continues amortization going forward
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026 |                  |                 |            |                 |
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.0        | 4.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE deferred charge list and schedule return projected and actual amounts
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 0.0    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 0.33   |
    And Combined deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 0.33   |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify EFFECTIVE_RATE full charge adjustment reverses the recognized income on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "0.0"
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 2.5   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 2.5    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |

  Scenario: Verify EFFECTIVE_RATE partial charge adjustment changes only the income of the days after it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.5        | 7.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "6.0"
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 2.58       | 3.42         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Admin sets the business date to "01 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule projected amounts add up to "6.0"
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify EFFECTIVE_RATE late repayment does not change the stored amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 4.99      | 0.0    |
      | 2      | 3.34      | 0.0    |
      | 3      | 1.67      | 0.0    |
    When Admin sets the business date to "10 February 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "10 February 2026" with 400.0 EUR transaction amount
    When Admin sets the business date to "11 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 4.99      | 0.0    |
      | 2      | 3.34      | 6.21   |
      | 3      | 1.67      | 0.0    |

  Scenario: Verify a FLAT charge and an EFFECTIVE_RATE charge produce one amortization transaction
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and both amortized charges on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "30 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.32  |        |
      | INCOME    | 404007       | Fee Income                  |       | 8.32   |
    And Each deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify two EFFECTIVE_RATE charges share one rate and equal parts of the first period income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and both amortized charges on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "30 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.97  |        |
      | INCOME    | 404007       | Fee Income                  |       | 9.97   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.98       | 5.02         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
      | 10.0   | 0.0        | 4.99       | 5.01         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Combined deferred charge schedule amounts equal the sum of the per-charge schedules

  Scenario: Verify EFFECTIVE_RATE reopen after pay-off keeps the already recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "16 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer undo "1"th "Repayment" transaction made on "16 January 2026"
    Then Loan status will be "ACTIVE"
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan summary deferred charge totals match the deferred charges list
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify EFFECTIVE_RATE write-off releases remaining unrecognized to Losses written off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
    And Admin does write-off the loan on "03 January 2026"
    Then Loan status will be "CLOSED_WRITTEN_OFF"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.67  |        |
      | EXPENSE   | e4           | Written off                 |       | 9.67   |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE waive after amortization keeps recognized income and posts no AM_ADJ on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.5        | 7.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Deferred charge schedule projected amounts add up to "2.5"
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.5        | 2.5        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | EXPENSE   | e4           | Written off                 | 2.5   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.5   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE waive then pay-off keeps recognized income on closure
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    When Admin waives the added amortized charge
    When Loan Pay-off is made on "16 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.5        | 2.5        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify an on-schedule repayment with interest recalculation does not change EFFECTIVE_RATE projected amounts
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule projected amounts are stored
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    And Customer pays the outstanding amount of installment 1 on "31 January 2026"
    Then Deferred charge schedule projected amounts are unchanged
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify a late repayment with interest recalculation does not change EFFECTIVE_RATE projected amounts
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule projected amounts are stored
    When Admin sets the business date to "10 February 2026"
    And Admin runs inline COB job for Loan
    And Customer pays the outstanding amount of installment 1 on "10 February 2026"
    Then Deferred charge schedule projected amounts are unchanged

  Scenario: Verify a prepayment with interest recalculation recalculates EFFECTIVE_RATE going forward
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule projected amounts are stored
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "16 January 2026" with 200.0 EUR transaction amount
    Then Deferred charge schedule projected amounts changed
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify undo of a prepayment with interest recalculation recalculates EFFECTIVE_RATE going forward
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "16 January 2026" with 200.0 EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule projected amounts are stored
    When Customer undo "1"th "Repayment" transaction made on "16 January 2026"
    Then Deferred charge schedule projected amounts changed
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify undo of an on-schedule repayment with interest recalculation does not change EFFECTIVE_RATE projected amounts
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    And Customer pays the outstanding amount of installment 1 on "31 January 2026"
    Then Deferred charge schedule projected amounts are stored
    When Customer undo "1"th "Repayment" transaction made on "31 January 2026"
    Then Deferred charge schedule projected amounts are unchanged
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE undo waive restores amortization on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    When Admin waives the added amortized charge
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.5        | 2.5        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin makes waive undone for charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.5        | 7.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule projected amounts add up to "10.0"
    When Admin sets the business date to "18 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "2.5"
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE waive then sale keeps recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.5        | 7.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    And Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-16     | 1                  |
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.5        | 2.5        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE unpaid waive after amortization expenses the recognized part and cancels the deferred part
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.5        | 7.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 2.5  | 0.0       | 1000.0       | false    |
      | 15 January 2026  | Deferred Charge Amortization | 2.5    | 0.0       | 0.0      | 2.5  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | EXPENSE   | e4           | Written off                 | 2.5   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.5   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.5        | 2.5        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 7.5        | 2.5        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE partly paid waive cancels deferred income when the payment covers recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "16 January 2026" with 4 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 4.0  | 0.0    | 6.0         |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 6.0    | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 15 January 2026  | Deferred Charge Amortization | 2.5    | 0.0       | 0.0      | 2.5  | 0.0       | 0.0          | false    |
      | 16 January 2026  | Repayment                    | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 6.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 6.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 6.0        | 2.5        | 1.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE partly paid waive expenses recognized income that the payment did not cover
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "31 January 2026" with 4 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.99       | 5.01         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 6.0    | 0.0       | 0.0      | 0.99 | 0.0       | 1000.0       | false    |
      | 30 January 2026  | Deferred Charge Amortization | 4.99   | 0.0       | 0.0      | 4.99 | 0.0       | 0.0          | false    |
      | 31 January 2026  | Repayment                    | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | EXPENSE   | e4           | Written off                 | 0.99  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.01  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 6.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.01       | 4.99       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE charge refund after amortization decreases fee income for the recognized part and deferred income for the rest
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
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
      | 10.0   | 0.0        | 0.17       | 9.83         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.83       | 0.17       | 6.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.17  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.83  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "0.17"

  Scenario: Verify EFFECTIVE_RATE fee refund after amortization of a down-payment fee splits recognized income and deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "02 January 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "02 January 2026" with 5.0 EUR fee refund amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.67       | 0.33       | 5.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 5.0    |
      | INCOME    | 404007       | Fee Income                  | 0.33  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.67  |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "0.33"

  Scenario: Verify EFFECTIVE_RATE waive after sale or termination of a fully recognized unpaid fee is entirely a loss
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit | Credit |
      | EXPENSE | e4           | Written off             | 10.0  |        |
      | ASSET   | 112603       | Interest/Fee Receivable |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE unpaid waive after maturity is entirely a loss
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 April 2026    | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit | Credit |
      | EXPENSE | e4           | Written off             | 10.0  |        |
      | ASSET   | 112603       | Interest/Fee Receivable |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE waive after sale of a fully recognized unpaid fee is entirely a loss
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit | Credit |
      | EXPENSE | e4           | Written off             | 10.0  |        |
      | ASSET   | 112603       | Interest/Fee Receivable |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE charge refund after full recognition decreases fee income for the whole refund
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 April 2026" with 10 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "02 April 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account | 4.0   |        |
      | INCOME    | 404007       | Fee Income                | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 4.0    |
    When Admin sets the business date to "03 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE fee refund after full recognition of a down-payment fee decreases fee income for the whole refund
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment | supportedFeeRefundTypes              |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              | MERCHANT_ISSUED_REFUND,PAYOUT_REFUND |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "01 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "01 February 2026" with 500 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "01 February 2026" with 5.0 EUR fee refund amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "01 February 2026" which has the following Journal entries:
      | Type   | Account code | Account name     | Debit | Credit |
      | ASSET  | 112601       | Loans Receivable |       | 5.0    |
      | INCOME | 404007       | Fee Income       | 5.0   |        |
    When Admin sets the business date to "02 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE undo of a refund splits the recalculated and the newly created fee refund into recognized income and deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 6.67       | 0.33       | 3.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
  # fee refund 3.0 (capped); the first fee refund already reversed all the recognized income
    When Admin sets the business date to "03 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 9.67       | 0.33       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
  # the cap is used up, so this refund gets no fee refund
    When Admin sets the business date to "04 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "04 January 2026" with 300 EUR transaction amount and system-generated Idempotency key
    Then Loan has 10.0 total fee refund amount
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "02 January 2026" with linked "Fee Refund" transaction
  # the fee refund of 03 January becomes 4.0 and the fee refund of 04 January is created with 3.0
    Then Loan has 7.0 total fee refund amount
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 6.67       | 0.33       | 3.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  | 1.33  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.67  |        |
      | ASSET     | 112601       | Loans Receivable            | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.33   |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 2.67   |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  | 0.33  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.67  |        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 3.0    |
      | INCOME    | 404007       | Fee Income                  | 3.0   |        |
      | ASSET     | 112601       | Loans Receivable            | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 3.0    |
      | ASSET     | 112601       | Loans Receivable            |       | 3.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |

  Scenario: Verify EFFECTIVE_RATE second charge refund reverses only the income left by the first one and is split again after undo of the first one
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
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
      | 10.0   | 0.0        | 0.17       | 9.83         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.83       | 0.17       | 6.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.83       | 0.27       | 5.9          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin refunds 2.0 EUR of the added amortized charge
  # 0.17 of the recognized 0.27 was already reversed by the first refund
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.73       | 0.27       | 4.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.1   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.9   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "0.27"
    When Customer undo "1"th "Charge Refund" transaction made on "02 January 2026"
  # the second refund is split again by the 0.27 recognized before its date, not by the income recognized until today
    Then Loan Transactions tab has a "CHARGE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.1   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.9   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
      | ASSET     | 112601       | Loans Receivable            | 2.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  |       | 0.1    |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.9    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.27  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.73  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 2.0    |
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 1.73       | 8.27       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE second fee refund reverses only the income left by the first one and is split again after undo of the first one
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 3.67       | 0.33       | 6.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.67       | 0.54       | 5.79         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 200 EUR transaction amount and system-generated Idempotency key
  # 0.33 of the recognized 0.54 was already reversed by the first refund
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.46       | 0.54       | 4.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 0.21  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.79  |        |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.46       | 1.25       | 3.29         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer undo "1"th "Merchant Issued Refund" transaction made on "02 January 2026" with linked "Fee Refund" transaction
  # the second refund is split again by the 0.54 recognized before its date, not by the income recognized until today
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 1.46       | 1.25       | 7.29         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 0.21  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.79  |        |
      | ASSET     | 112601       | Loans Receivable            | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.21   |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.79   |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 0.54  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.46  |        |
    When Admin sets the business date to "01 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 1.46       | 8.54       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE fee refund dated before the charge-off cancels deferred income and settles the charge-off release again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 0.0        | 1.67       | 0.0          | 8.33       | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "06 January 2026"
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "03 January 2026" with 400 EUR transaction amount and system-generated Idempotency key
  # fee refund 400 / 1000 * 10 = 4.0, of which 0.67 was recognized before 03 January
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.33       | 1.67       | 0.0          | 5.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan Transactions tab has a "FEE_REFUND" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.33  |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 5.0    |

  Scenario: Verify EFFECTIVE_RATE charge refund changed to another amount is split into recognized income and deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.83       | 0.17       | 6.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer adjust 1th "CHARGE_REFUND" transaction made on "02 January 2026" with "AUTOPAY" payment type on "02 January 2026" with 3.0 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.83       | 0.17       | 7.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
  # the old refund, its reversal and the new refund
    And Loan Transactions tab has 2 a "CHARGE_REFUND" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.17  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.83  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | ASSET     | 112601       | Loans Receivable            | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  |       | 0.17   |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.83   |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 3.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.17  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.83  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 3.0    |
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 2.83       | 7.17       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify EFFECTIVE_RATE charge refund dated before the charge-off and changed after it cancels deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 3.33       | 1.31       | 0.0          | 5.36       | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "06 January 2026"
    When Customer adjust 1th "CHARGE_REFUND" transaction made on "03 January 2026" with "AUTOPAY" payment type on "03 January 2026" with 6.0 EUR transaction amount
  # 0.67 was recognized before 03 January
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.33       | 1.31       | 0.0          | 3.36       | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
  # the old refund, its reversal and the new refund
    And Loan Transactions tab has 2 a "CHARGE_REFUND" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.33  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | ASSET     | 112601       | Loans Receivable            | 4.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  |       | 0.67   |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.33   |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 6.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 6.0   |        |
      | INCOME    | 404007       | Fee Income                  | 0.67  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.33  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 6.0    |

  Scenario: Verify EFFECTIVE_RATE fee refund allocated to a later installment keeps the down-payment fee fully paid after contract termination
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
  # fee refund 400 / 1000 * 10 = 4.0, of which 1.0 was recognized before 03 January
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.0        | 1.0        | 6.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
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
      | 10.0   | 3.0        | 7.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |

  Scenario: Verify a backdated repayment after several COB days recalculates EFFECTIVE_RATE from the business date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule projected amounts are stored
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 3.14       | 6.86         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Customer makes "AUTOPAY" repayment on "16 January 2026" with 200.0 EUR transaction amount
    Then Deferred charge schedule projected amounts changed
    And Deferred charge schedule projected amounts add up to "10.0"
    When Admin sets the business date to "21 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 3.28       | 6.72         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify EFFECTIVE_RATE sale after a partial charge adjustment keeps the released income on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.5        | 7.5          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "6.0"
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-16     | 1                  |
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "18 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE fee refund that overpays the loan debits the full deferred income part
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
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
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "02 January 2026" with 745 EUR transaction amount and system-generated Idempotency key and feeRefundCalculation false
    And Admin manually adds Fee Refund for "Merchant Issued Refund" transaction made on "02 January 2026" with 7.45 EUR fee refund amount
    Then Loan Transactions tab has a "FEE_REFUND" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 5.0    |
      | LIABILITY | l1           | Overpayment account         |       | 2.45   |
      | INCOME    | 404007       | Fee Income                  | 0.33  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.12  |        |

  Scenario: Verify EFFECTIVE_RATE charge refund of an INTEREST income charge decreases interest income for the recognized part
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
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
      | 10.0   | 0.0        | 0.17       | 9.83         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | INTEREST   |
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.83       | 0.17       | 6.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | INTEREST   |
    And Loan Transactions tab has a "CHARGE_REFUND" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 4.0    |
      | LIABILITY | 145023       | Suspense/Clearing account   | 4.0   |        |
      | INCOME    | 404000       | Interest Income             | 0.17  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.83  |        |
      | LIABILITY | 145023       | Suspense/Clearing account   |       | 4.0    |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge recognized amount is greater than "0.17"

  Scenario: Verify the deletion of an interest pause recalculates EFFECTIVE_RATE going forward
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule projected amounts are stored
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Create an interest pause period with start date "20 January 2026" and end date "25 January 2026"
    Then Deferred charge schedule projected amounts changed
    And Deferred charge schedule projected amounts are stored
    When Delete the interest pause period
    Then Deferred charge schedule projected amounts changed
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify an EFFECTIVE_RATE charge added with a past due date does not treat a later repayment as a prepayment
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "31 January 2026" with 340.02 EUR transaction amount
    When Admin sets the business date to "10 February 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "11 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.56       | 5.44         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 6.18       | 3.82         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify an EFFECTIVE_RATE charge due after maturity is recognized in full on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "10 April 2026"
    And Admin runs inline COB job for Loan
    And Admin adds the amortized charge to the loan with due date "10 April 2026"
    When Admin sets the business date to "11 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule projected amounts add up to "10.0"
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE charge adjustment on the day of a charge-off undo keeps the total income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "16 January 2026"
    And Admin does a charge-off undo the loan
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    And Deferred charge schedule projected amounts add up to "6.0"
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 2.73       | 3.27         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE charge adjustment that is undone on a charged-off loan does not stop the amortization after the charge-off undo
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "16 January 2026"
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin reverts the charge adjustment which was raised on "16 January 2026" with 4 EUR transaction amount
    And Admin does a charge-off undo the loan
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.82       | 7.18         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE amortization uses only the open charge after the undo of a charge-off that deferred a later charge
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin adds the amortized charge to the loan with due date "01 March 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "16 January 2026"
    And Admin does a charge-off undo the loan
    When Admin sets the business date to "27 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.46       | 5.54         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE charge adjustment before the due date decreases the amount to amortize
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "16 January 2026"
    When Admin sets the business date to "05 January 2026"
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "17 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 0.13       | 5.87         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule projected amounts add up to "6.0"
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify EFFECTIVE_RATE re-age of a loan without interest continues the amortization to the new maturity date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments |
      | 1               | MONTHS        | 01 February 2026 | 12                   |
    Then Deferred charge schedule projected amounts add up to "10.0"
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 5.31       | 4.69         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "02 January 2027"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify undo of a charge refund after a sale releases the restored EFFECTIVE_RATE income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    When Admin refunds 4.0 EUR of the added amortized charge
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-03     | 1                  |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 3.83       | 6.17       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Customer undo "1"th "Charge Refund" transaction made on "02 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify undo of a charge refund recalculates EFFECTIVE_RATE going forward
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    When Admin refunds 4.0 EUR of the added amortized charge
    Then Deferred charge schedule projected amounts add up to "6.17"
    When Customer undo "1"th "Charge Refund" transaction made on "02 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.17       | 9.83         | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule projected amounts add up to "10.0"
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify a repayment changed into a prepayment recalculates EFFECTIVE_RATE going forward
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | isInterestRecalculationEnabled |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                           |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000", annual interest "12" and 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "31 January 2026" with 340.02 EUR transaction amount
    And Deferred charge schedule projected amounts are stored
    When Customer adjust "1"th repayment on "31 January 2026" with amount "540.02"
    Then Deferred charge schedule projected amounts changed
    And Deferred charge schedule projected amounts add up to "10.0"
    When Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | EFFECTIVE_RATE  | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
