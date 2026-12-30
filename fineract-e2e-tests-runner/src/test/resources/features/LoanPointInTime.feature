@LoanPointInTimeFeature
Feature: Loan data as of a past date

  @TestRailId:C132195
  Scenario: Verify that the loan data of a past date leaves out a tranche disbursed after it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "15 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    When Admin sets the business date to "10 January 2026"
    Then Loan data as of "10 January 2026" has the following values:
      | Principal disbursed | Principal outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 500.0               | 500.0                 | 20.0         | 10.0      | 10.0             | 510.0             |
    When Admin sets the business date to "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "500" EUR transaction amount
    Then Loan data as of "10 January 2026" has the following values:
      | Principal disbursed | Principal outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 500.0               | 500.0                 | 20.0         | 10.0      | 10.0             | 510.0             |
    And Loan data as of "15 January 2026" has the following values:
      | Principal disbursed | Principal outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 1000.0              | 1000.0                | 20.0         | 20.0      | 0.0              | 1000.0            |
