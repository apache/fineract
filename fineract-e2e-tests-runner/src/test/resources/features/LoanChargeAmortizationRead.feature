@LoanChargeAmortizationFeature
Feature: Deferred charge read APIs and loan summary fields

  @TestRailId:C132346
  Scenario: Verify deferred charge read APIs - UC1: deferred charge list after disbursement shows the stored amount as unrecognized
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

  @TestRailId:C132347
  Scenario: Verify deferred charge read APIs - UC2: deferred charge list and loan summary after COB match the daily FLAT recognition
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

  @TestRailId:C132348
  Scenario: Verify deferred charge read APIs - UC3: per-charge and combined deferred charge schedules keep booked actual equal to recognized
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

  @TestRailId:C132349
  Scenario: Verify deferred charge read APIs - UC4: deferred charge list and schedule by loan and charge external id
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

  @TestRailId:C132350
  Scenario: Verify deferred charge read APIs - UC5: DOWN_PAYMENT tranche fees appear as separate deferred charges and COB books actual on the repayment period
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

  @TestRailId:C132351
  Scenario: Verify deferred charge read APIs - UC6: payoff still lists the deferred charge and the schedule books the remaining release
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

  @TestRailId:C132352
  Scenario: Verify deferred charge read APIs - UC7: deferred charge reads fail when charge amortization is disabled and summary totals stay zero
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

  @TestRailId:C132353
  Scenario: Verify deferred charge read APIs - UC8: EFFECTIVE_RATE deferred charge list and schedule return projected amounts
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

  @TestRailId:C132354
  Scenario: Verify deferred charge read APIs - UC9: overpay on the same day as payoff keeps the contractual plan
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

  @TestRailId:C132355
  Scenario: Verify deferred charge read APIs - UC10: charge-off in the second period keeps the contractual plan and books charged-off actual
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

  @TestRailId:C132356
  Scenario: Verify deferred charge read APIs - UC11: a charge added after maturity keeps booked actual equal to recognized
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

  @TestRailId:C132357
  Scenario: Verify deferred charge read APIs - UC12: waive after amortization reduces the deferred amount and the remaining plan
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
      | 10.0   | 9.0        | 1.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 9.0        | 1.0        | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 1.0       | 1.0    |

  @TestRailId:C132358
  Scenario: Verify deferred charge read APIs - UC13: charge adjustment after amortization reduces the remaining projected plan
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

  @TestRailId:C132359
  Scenario: Verify deferred charge read APIs - UC14: a mid-window charge adjustment reduces the three-period plan from the last period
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

  @TestRailId:C132360
  Scenario: Verify deferred charge read APIs - UC15: a charge adjustment after full recognition keeps every schedule row non-negative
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

  @TestRailId:C132361
  Scenario: Verify deferred charge read APIs - UC16: a NUMBER_OF_DAYS adjustment after the window carries the negative actual backwards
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

  @TestRailId:C132362
  Scenario: Verify deferred charge read APIs - UC17: the combined schedule sums charges after each adjusted charge is kept non-negative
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

  @TestRailId:C132363
  Scenario: Verify deferred charge read APIs - UC18: a three-period waive after full recognition keeps booked actual amounts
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
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 3.33   |
      | 2      | 3.34      | 3.34   |
      | 3      | 3.33      | 3.33   |
    And Deferred charge schedule actual amounts add up to the recognized amount

  @TestRailId:C132364
  Scenario: Verify deferred charge read APIs - UC19: a future specified due date charge without a deferred balance is omitted from the list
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

  @TestRailId:C132365
  Scenario: Verify deferred charge read APIs - UC20: write-off releases the remaining balance and books it in the schedule actual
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
    And Admin does write-off the loan on "15 February 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 0.0    |
      | 2      | 3.34      | 10.0   |
      | 3      | 3.33      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list

  @TestRailId:C132366
  Scenario: Verify deferred charge read APIs - UC21: undo charge-off reverses the release and restores the unrecognized balance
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
    When Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 5.11       | 4.89         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 0.0    |
      | 2      | 3.34      | 5.11   |
      | 3      | 3.33      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount

  @TestRailId:C132367
  Scenario: Verify deferred charge read APIs - UC22: undo disbursement removes the deferred charge balance from the list and the summary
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
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    # --- Undo disbursement ---
    When Admin successfully undo disbursal
    Then Deferred charges list is empty

  @TestRailId:C132368
  Scenario: Verify deferred charge read APIs - UC23: combined amortization schedule by loan external id matches the per-charge schedule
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
    Then Combined deferred charge schedule by loan external id periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |

  @TestRailId:C132469
  Scenario: Verify lengthening maturity keeps recognized income and spreads the remaining plan over the new periods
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
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.0        | 4.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026 |                  |                 |            |                 |
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.0        | 4.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 6.0    |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.15       | 3.85         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 6.15   |
    And Deferred charge schedule actual amounts add up to the recognized amount
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132470
  Scenario: Verify the deferred charge schedule after contract termination includes catch-up and the release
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
    And Admin successfully terminates loan contract on "04 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 10.0   |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132471
  Scenario: Verify re-age that lengthens maturity keeps elapsed projected income and spreads the remainder over the new periods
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
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.33      | 0.33   |
      | 2      | 3.34      | 0.0    |
      | 3      | 3.33      | 0.0    |
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.33      | 0.33   |
      | 2      | 4.63      | 0.0    |
      | 3      | 2.56      | 0.0    |
      | 4      | 2.48      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.41       | 9.59         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.33      | 0.33   |
      | 2      | 4.63      | 0.08   |
      | 3      | 2.56      | 0.0    |
      | 4      | 2.48      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132472
  Scenario: Verify re-age that shortens maturity keeps recognized income and spreads the remainder over the shorter periods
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
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate       | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 February 2026 | 2                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.33      | 0.33   |
      | 2      | 4.84      | 0.0    |
      | 3      | 4.83      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.5        | 9.5          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.33      | 0.33   |
      | 2      | 4.84      | 0.17   |
      | 3      | 4.83      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132473
  Scenario: Verify undo re-age restores the contractual periods and the remaining plan on the restored window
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
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    When Admin successfully undo Loan re-aging transaction
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.41       | 9.59         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule actual amounts add up to the recognized amount
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.52       | 9.48         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 3.31      | 0.52   |
      | 2      | 3.34      | 0.0    |
      | 3      | 3.35      | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132474
  Scenario: Verify undo contract termination restores unrecognized income and the daily schedule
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
    And Admin successfully terminates loan contract on "04 January 2026"
    And Admin successfully undoes loan contract termination
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 8.0        | 2.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 8.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 10.0   |
    And Loan summary deferred charge totals match the deferred charges list
    When Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132475
  Scenario: Verify NUMBER_OF_DAYS projected plan stays on the stored window when maturity is extended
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
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 31 January 2026    | 02 January 2026 | 15 February 2026 |                  |                 |            |                 |
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 1.0        | 9.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 1.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 2.0        | 8.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 10.0      | 2.0    |
      | 2      | 0.0       | 0.0    |
      | 3      | 0.0       | 0.0    |
    And Deferred charge schedule actual amounts add up to the recognized amount
    And Loan summary deferred charge totals match the deferred charges list
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132476
  Scenario: Verify charge-off with accelerate maturity remaps the contractual plan onto the shortened installments
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | chargeOffBehaviour   |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | ACCELERATE_MATURITY  |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 30 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 February 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "15 February 2026"
    Then Loan marked as charged-off on "15 February 2026"
    And Loan has the following maturity data:
      | actualMaturityDate | expectedMaturityDate |
      | 15 February 2026   | 15 February 2026     |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 5.11       | 0.0          | 4.89       | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 6.67      | 0.0    |
      | 2      | 3.33      | 10.0   |
    And Deferred charge schedule actual amounts add up to recognized plus charged off
    And Loan summary deferred charge totals match the deferred charges list

  @TestRailId:C132477
  Scenario: Verify the deferred charge schedule keeps the remaining-window plan after income is fully recognized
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
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.33      | 0.33   |
      | 2      | 4.63      | 0.08   |
      | 3      | 2.56      | 0.0    |
      | 4      | 2.48      | 0.0    |
    When Admin sets the business date to "01 June 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Deferred charge schedule periods have the following projected and actual amounts:
      | period | projected | actual |
      | 1      | 0.33      | 0.33   |
      | 2      | 4.63      | 4.63   |
      | 3      | 2.56      | 2.56   |
      | 4      | 2.48      | 2.48   |
    And Deferred charge schedule actual amounts add up to the recognized amount
    When Loan Pay-off is made on "01 June 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
