@LoanChargeAmortizationFeature
Feature: Deferred charge read APIs and loan summary fields

  Scenario: Verify deferred charge list after disbursement shows the stored amount as unrecognized
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 0.0    |

  Scenario: Verify deferred charge list and loan summary after COB match the daily FLAT recognition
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
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify per-charge and combined deferred charge schedules keep booked actual equal to recognized
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and both amortized charges on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Each deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |
    And Combined deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 20.0      | 2.0    |
    And Each deferred charge schedule actual amounts add up to the recognized amount
    And Combined deferred charge schedule amounts equal the sum of the per-charge schedules
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify deferred charge list and schedule by loan and charge external id
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and a generated external id on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list by loan external id contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule by loan external id periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |
    And Deferred charge schedule by charge external id periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |
    And Deferred charge schedule by loan external id actual amounts add up to the recognized amount
    And Deferred charge schedule by charge external id actual amounts add up to the recognized amount

  Scenario: Verify DOWN_PAYMENT tranche fees appear as separate deferred charges and COB books actual on the repayment period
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
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedules by loanChargeId have the following projected and actual amounts:
      | loanCharge       | period | projected | actual |
      | 01 January 2026  | 1      | 0.0       | 0.0    |
      | 01 January 2026  | 2      | 0.0       | 0.0    |
      | 01 January 2026  | 3      | 10.0      | 10.0   |
      | 15 January 2026  | 1      | 0.0       | 0.0    |
      | 15 January 2026  | 2      | 0.0       | 0.0    |
      | 15 January 2026  | 3      | 10.0      | 1.0    |
    And Combined deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.0       | 0.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 20.0      | 11.0   |
    And Each deferred charge schedule actual amounts add up to the recognized amount
    And Combined deferred charge schedule amounts equal the sum of the per-charge schedules
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify payoff still lists the deferred charge and the schedule books the remaining release
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 February 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "15 February 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 0.0    |
      | 2      | 3.34      | 10.0   |
      | 3      | 3.33      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify deferred charge reads fail when charge amortization is disabled and summary totals stay zero
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Fetching deferred charges fails with error containing "is not enabled Charge Amortization feature"
    And Loan summary deferred charge totals are zero

  Scenario: Verify EFFECTIVE_RATE deferred charge list works and the schedule is rejected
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
    And Fetching deferred charge amortization schedule fails with error containing "EFFECTIVE_RATE"

  Scenario: Verify overpay on the same day as payoff keeps the contractual plan
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 February 2026"
    And Admin runs inline COB job for Loan
    When Customer makes "AUTOPAY" repayment on "15 February 2026" with 1100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 0.0    |
      | 2      | 3.34      | 10.0   |
      | 3      | 3.33      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify charge-off in the second period keeps the contractual plan and books charged-off actual
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 February 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "15 February 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 5.11       | 0.0          | 4.89       | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 0.0    |
      | 2      | 3.34      | 10.0   |
      | 3      | 3.33      | 0.0    |
    And Deferred charge schedule actual amounts add up to recognized plus charged off

  Scenario: Verify a charge added after maturity keeps booked actual equal to recognized
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Admin adds the amortized charge to the loan with due date "10 April 2026"
    When Admin sets the business date to "21 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.0       | 0.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
      | 4      | 10.0      | 10.0   |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify waive after amortization reduces the deferred amount and the remaining plan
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
    And Admin waives the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.0       | 0.0    |

  Scenario: Verify charge adjustment after amortization reduces the remaining projected plan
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
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 1.0        | 5.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 1.56       | 4.44         | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 6.0       | 1.56   |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  Scenario: Verify a mid-window charge adjustment reduces the three-period plan from the last period
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Admin sets the business date to "15 February 2026"
    And Admin runs inline COB job for Loan
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 3.33   |
      | 2      | 2.67      | 1.67   |
      | 3      | 0.0       | 0.0    |
    When Admin sets the business date to "16 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 5.02       | 0.98         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 3.33   |
      | 2      | 2.67      | 1.69   |
      | 3      | 0.0       | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify a charge adjustment after full recognition keeps every schedule row non-negative
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    And Admin sets the business date to "10 April 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 3.33   |
      | 2      | 2.67      | 3.34   |
      | 3      | 0.0       | 3.33   |
    When Admin sets the business date to "11 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 3.33   |
      | 2      | 2.67      | 2.67   |
      | 3      | 0.0       | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify a NUMBER_OF_DAYS adjustment after the window carries the negative actual backwards
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    And Admin sets the business date to "15 February 2026"
    And Admin runs inline COB job for Loan
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 6.0       | 10.0   |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
    When Admin sets the business date to "16 February 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 6.0       | 6.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify the combined schedule sums charges after each adjusted charge is kept non-negative
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and both amortized charges on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    And Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    And Admin sets the business date to "10 April 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "11 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge schedules by loanChargeId have the following projected and actual amounts:
      | loanCharge | period | projected | actual |
      | first      | 1      | 3.33      | 3.33   |
      | first      | 2      | 3.34      | 3.34   |
      | first      | 3      | 3.33      | 3.33   |
      | last       | 1      | 3.33      | 3.33   |
      | last       | 2      | 2.67      | 2.67   |
      | last       | 3      | 0.0       | 0.0    |
    And Combined deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 6.66      | 6.66   |
      | 2      | 6.01      | 6.01   |
      | 3      | 3.33      | 3.33   |
    And Combined deferred charge schedule amounts equal the sum of the per-charge schedules

  Scenario: Verify a three-period waive after full recognition clears every schedule row
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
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
    And Admin sets the business date to "02 April 2026"
    And Admin runs inline COB job for Loan
    And Admin waives the added amortized charge
    When Admin sets the business date to "03 April 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.0       | 0.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  Scenario: Verify a future specified due date charge without a deferred balance is omitted from the list
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    Then Deferred charges list is empty
    And Loan summary deferred charge totals are zero
