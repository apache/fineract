@Repayment
Feature: LoanRepayment - Part1

  @TestRailId:C49
  Scenario Outline: Loan repayment functionality with business date setup
    When Admin sets the business date to <businessDate>
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on <approveDate> with "5000" amount and expected disbursement date on <expectedDisbursementDate>
    And Admin successfully disburse the loan on <disbursementDate> with "5000" EUR transaction amount
    And Customer makes "AUTOPAY" repayment on <repaymentDate> with <transactionAmount> EUR transaction amount
    Then Repayment transaction is created with 200 amount and "AUTOPAY" type
    Examples:
      | businessDate  | approveDate   | expectedDisbursementDate | disbursementDate | repaymentDate | transactionAmount |
      | "1 July 2022" | "1 July 2022" | "1 July 2022"            | "1 July 2022"    | "1 July 2022" | 200               |

  @TestRailId:C32
  Scenario: As a user I would like to check that the repayment transaction is failed when the repayment date is after the business date
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "AUTOPAY" repayment on "2 July 2022" with 200 EUR transaction amount (and transaction fails because of wrong date)
    Then Repayment failed because the repayment date is after the business date

  @TestRailId:C44
  Scenario: As a user I would like to check that the repayment is successful if the repayment date is equal to the business date
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "AUTOPAY" repayment on "1 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "AUTOPAY" type

  @TestRailId:C45
  Scenario: As a user I would like to increase the business day by the scheduled job and want to create a repayment transaction on that day
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "AUTOPAY" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "AUTOPAY" type

  @TestRailId:C2430
  Scenario: Verify that as a user I am able to make a repayment with AutoPay type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "AUTOPAY" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "AUTOPAY" type

  @TestRailId:C2431
  Scenario: Verify that as a user I am able to make a repayment with Down payment type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "DOWN_PAYMENT" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "DOWN_PAYMENT" type

  @TestRailId:C2432
  Scenario: Verify that as a user I am able to make a repayment with Real time type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "REAL_TIME" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "REAL_TIME" type

  @TestRailId:C2433
  Scenario: Verify that as a user I am able to make a repayment with Scheduled type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "SCHEDULED" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "SCHEDULED" type

  @TestRailId:C2434
  Scenario: Verify that as a user I am able to make a repayment with Check payment type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "CHECK_PAYMENT" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "CHECK_PAYMENT" type

  @TestRailId:C2435
  Scenario: Verify that as a user I am able to make a repayment with Oca payment type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "OCA_PAYMENT" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "OCA_PAYMENT" type

  @TestRailId:C2436
  Scenario: Verify that as a user I am able to make a repayment with Adjustment chargeback payment type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "Repayment Adjustment Chargeback" type

  @TestRailId:C2437
  Scenario: Verify that as a user I am able to make a repayment with Adjustment refund payment type
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Admin runs the Increase Business Date by 1 day job
    And Customer makes "REPAYMENT_ADJUSTMENT_REFUND" repayment on "2 July 2022" with 200 EUR transaction amount
    Then Repayment transaction is created with 200 amount and "Repayment Adjustment Refund" type

  @TestRailId:C2464
  Scenario: As a user I would like to check the Autopay repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "AUTOPAY" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "AUTOPAY" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "AUTOPAY" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "AUTOPAY" type
    Then Loan has 0 outstanding amount
    When Customer makes "AUTOPAY" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2465
  Scenario: As a user I would like to check the Down payment repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "DOWN_PAYMENT" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "DOWN_PAYMENT" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "DOWN_PAYMENT" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "DOWN_PAYMENT" type
    Then Loan has 0 outstanding amount
    When Customer makes "DOWN_PAYMENT" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2466
  Scenario: As a user I would like to check the real time repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "REAL_TIME" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "REAL_TIME" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "REAL_TIME" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "REAL_TIME" type
    Then Loan has 0 outstanding amount
    When Customer makes "REAL_TIME" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2467
  Scenario: As a user I would like to check the scheduled repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "SCHEDULED" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "SCHEDULED" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "SCHEDULED" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "SCHEDULED" type
    Then Loan has 0 outstanding amount
    When Customer makes "SCHEDULED" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2468
  Scenario: As a user I would like to check the check payment repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "CHECK_PAYMENT" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "CHECK_PAYMENT" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "CHECK_PAYMENT" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "CHECK_PAYMENT" type
    Then Loan has 0 outstanding amount
    When Customer makes "CHECK_PAYMENT" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2469
  Scenario: As a user I would like to check the oca payment repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "OCA_PAYMENT" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "OCA_PAYMENT" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "OCA_PAYMENT" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "OCA_PAYMENT" type
    Then Loan has 0 outstanding amount
    When Customer makes "OCA_PAYMENT" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2470
  Scenario: As a user I would like to check the repayment adjustment chargeback repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "Repayment Adjustment Chargeback" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "Repayment Adjustment Chargeback" type
    Then Loan has 0 outstanding amount
    When Customer makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2471
  Scenario: As a user I would like to check the repayment adjustment refund repayment undo and repayment after loan closed state
    When Admin sets the business date to "1 July 2022"
    When Admin creates a client with random data
    And Admin successfully creates a new customised Loan submitted on date: "1 July 2022", with Principal: "5000", a loanTermFrequency: 24 months, and numberOfRepayments: 24
    And Admin successfully approves the loan on "1 July 2022" with "5000" amount and expected disbursement date on "1 July 2022"
    And Admin successfully disburse the loan on "1 July 2022" with "5000" EUR transaction amount
    And Customer makes "REPAYMENT_ADJUSTMENT_REFUND" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "Repayment Adjustment Refund" type
    And Customer makes a repayment undo on "1 July 2022"
    And Loan has 5000 outstanding amount
    And Customer makes "REPAYMENT_ADJUSTMENT_REFUND" repayment on "1 July 2022" with 5000 EUR transaction amount
    Then Repayment transaction is created with 5000 amount and "Repayment Adjustment Refund" type
    Then Loan has 0 outstanding amount
    When Customer makes "REPAYMENT_ADJUSTMENT_REFUND" repayment on "1 July 2022" with 100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    Then Loan has 100 overpaid amount

  @TestRailId:C2485
  Scenario: Verify that inlineCOB job creates two separate events for LoanRepaymentDueBusinessEvent and LoanRepaymentOverdueBusinessEvent: due and overdue days values from global config
    When Admin sets the business date to "01 January 2023"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "01 January 2023"
    And Admin successfully approves the loan on "01 January 2023" with "1000" amount and expected disbursement date on "01 January 2023"
    And Admin successfully disburse the loan on "01 January 2023" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2023"
    When Admin runs inline COB job for Loan
    Then Loan Repayment Due Business Event is created
    When Admin sets the business date to "03 February 2023"
    When Admin runs inline COB job for Loan
    Then Loan Repayment Overdue Business Event is created

  @TestRailId:C2689
  Scenario: Verify that inlineCOB job creates two separate events for LoanRepaymentDueBusinessEvent and LoanRepaymentOverdueBusinessEvent: due and overdue days values from Loan product
    When Admin sets the business date to "1 January 2023"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct  | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_DUE_DATE | 01 January 2023   | 1000           | 0                      | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 1                 | MONTHS                | 1              | MONTHS                 | 1                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "01 January 2023" with "1000" amount and expected disbursement date on "01 January 2023"
    And Admin successfully disburse the loan on "01 January 2023" with "1000" EUR transaction amount
    When Admin sets the business date to "30 January 2023"
    When Admin runs inline COB job for Loan
    Then Loan Repayment Due Business Event is created
    When Admin sets the business date to "05 February 2023"
    When Admin runs inline COB job for Loan
    Then Loan Repayment Overdue Business Event is created

  @TestRailId:C2490
  Scenario: RS01 - Repayment Schedule with interest type: flat, interest period: Same as payment period, amortization type: Equal installments
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 November 2022   | 5000           | 12                     | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0   |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 4722.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 2  | 31   | 01 January 2023   |           | 4444.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 3  | 31   | 01 February 2023  |           | 4166.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 4  | 28   | 01 March 2023     |           | 3888.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 5  | 31   | 01 April 2023     |           | 3610.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 6  | 30   | 01 May 2023       |           | 3332.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 7  | 31   | 01 June 2023      |           | 3054.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 8  | 30   | 01 July 2023      |           | 2776.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 9  | 31   | 01 August 2023    |           | 2498.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 10 | 31   | 01 September 2023 |           | 2220.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 11 | 30   | 01 October 2023   |           | 1942.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 12 | 31   | 01 November 2023  |           | 1664.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 13 | 30   | 01 December 2023  |           | 1386.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 14 | 31   | 01 January 2024   |           | 1108.0          | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 15 | 31   | 01 February 2024  |           | 830.0           | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 16 | 29   | 01 March 2024     |           | 552.0           | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 17 | 31   | 01 April 2024     |           | 274.0           | 278.0         | 50.0     | 0.0  | 0.0       | 328.0 | 0.0  | 0.0        | 0.0  | 328.0       |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 274.0         | 50.0     | 0.0  | 0.0       | 324.0 | 0.0  | 0.0        | 0.0  | 324.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 5000          | 900      | 0    | 0         | 5900 | 0    | 0          | 0    | 5900        |

  @TestRailId:C2492
  Scenario: RS02 - Repayment Schedule with interest type: Declining Balance, interest period: Same as payment period, amortization type: Equal installments
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_SAME_AS_PAYMENT | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 4745.0          | 255.0         | 50.0     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 2  | 31   | 01 January 2023   |           | 4487.45         | 257.55        | 47.45    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 3  | 31   | 01 February 2023  |           | 4227.32         | 260.13        | 44.87    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 4  | 28   | 01 March 2023     |           | 3964.59         | 262.73        | 42.27    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 5  | 31   | 01 April 2023     |           | 3699.24         | 265.35        | 39.65    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 6  | 30   | 01 May 2023       |           | 3431.23         | 268.01        | 36.99    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 7  | 31   | 01 June 2023      |           | 3160.54         | 270.69        | 34.31    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 8  | 30   | 01 July 2023      |           | 2887.15         | 273.39        | 31.61    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 9  | 31   | 01 August 2023    |           | 2611.02         | 276.13        | 28.87    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 10 | 31   | 01 September 2023 |           | 2332.13         | 278.89        | 26.11    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 11 | 30   | 01 October 2023   |           | 2050.45         | 281.68        | 23.32    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 12 | 31   | 01 November 2023  |           | 1765.95         | 284.5         | 20.5     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 13 | 30   | 01 December 2023  |           | 1478.61         | 287.34        | 17.66    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 14 | 31   | 01 January 2024   |           | 1188.4          | 290.21        | 14.79    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 15 | 31   | 01 February 2024  |           | 895.28          | 293.12        | 11.88    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 16 | 29   | 01 March 2024     |           | 599.23          | 296.05        | 8.95     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 17 | 31   | 01 April 2024     |           | 300.22          | 299.01        | 5.99     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 300.22        | 3.0      | 0.0  | 0.0       | 303.22 | 0.0  | 0.0        | 0.0  | 303.22      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      | 5000          | 488.22   | 0    | 0         | 5488.22 | 0    | 0          | 0    | 5488.22     |

  @TestRailId:C2493
  Scenario: RS03 - Repayment Schedule with interest type: Declining Balance, interest period: Daily, amortization type: Equal installments
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_DAILY | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 4744.32         | 255.68        | 49.32    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 2  | 31   | 01 January 2023   |           | 4487.67         | 256.65        | 48.35    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 3  | 31   | 01 February 2023  |           | 4228.41         | 259.26        | 45.74    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 4  | 28   | 01 March 2023     |           | 3962.33         | 266.08        | 38.92    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 5  | 31   | 01 April 2023     |           | 3697.71         | 264.62        | 40.38    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 6  | 30   | 01 May 2023       |           | 3429.18         | 268.53        | 36.47    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 7  | 31   | 01 June 2023      |           | 3159.13         | 270.05        | 34.95    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 8  | 30   | 01 July 2023      |           | 2885.29         | 273.84        | 31.16    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 9  | 31   | 01 August 2023    |           | 2609.7          | 275.59        | 29.41    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 10 | 31   | 01 September 2023 |           | 2331.3          | 278.4         | 26.6     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 11 | 30   | 01 October 2023   |           | 2049.29         | 282.01        | 22.99    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 12 | 31   | 01 November 2023  |           | 1765.18         | 284.11        | 20.89    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 13 | 30   | 01 December 2023  |           | 1477.59         | 287.59        | 17.41    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 14 | 31   | 01 January 2024   |           | 1187.65         | 289.94        | 15.06    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 15 | 31   | 01 February 2024  |           | 894.72          | 292.93        | 12.07    | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 16 | 29   | 01 March 2024     |           | 598.23          | 296.49        | 8.51     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 17 | 31   | 01 April 2024     |           | 299.31          | 298.92        | 6.08     | 0.0  | 0.0       | 305.0  | 0.0  | 0.0        | 0.0  | 305.0       |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 299.31        | 2.94     | 0.0  | 0.0       | 302.25 | 0.0  | 0.0        | 0.0  | 302.25      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      | 5000          | 487.25   | 0    | 0         | 5487.25 | 0    | 0          | 0    | 5487.25     |

  # Hand check: 10000 * 12% * 31/366 = 101.64 (31/365 would be 101.92). The whole loan is inside 2024.
  @TestRailId:C132478
  Scenario: RS03a - Cumulative Daily Actual, leap year 2024: first period (31 days) is charged at 1/366
    When Admin sets the business date to "1 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_DAILY | 1 January 2024    | 10000          | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |           | 10000.0         |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 31   | 01 February 2024  |           | 8376.64         | 1623.36       | 101.64   | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 2  | 29   | 01 March 2024     |           | 6731.29         | 1645.35       | 79.65    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 3  | 31   | 01 April 2024     |           | 5074.71         | 1656.58       | 68.42    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 4  | 30   | 01 May 2024       |           | 3399.63         | 1675.08       | 49.92    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 5  | 31   | 01 June 2024      |           | 1709.18         | 1690.45       | 34.55    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 6  | 30   | 01 July 2024      |           | 0.0             | 1709.18       | 16.81    | 0.0  | 0.0       | 1725.99 | 0.0  | 0.0        | 0.0  | 1725.99     |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due      | Paid | In advance | Late | Outstanding |
      | 10000         | 350.99   | 0    | 0         | 10350.99 | 0    | 0          | 0    | 10350.99    |

  # Hand check: period 1 = 10000 * 12% * (16/365 + 15/366) = 101.78 (old 31/365 = 101.92).
  @TestRailId:C132479
  Scenario: RS03b - Cumulative Daily Actual, period across Dec 31 into a leap year: 16 days at 1/365 and 15 days at 1/366
    When Admin sets the business date to "15 December 2023"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_DAILY | 15 December 2023  | 10000          | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      |    |      | 15 December 2023  |           | 10000.0         |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 31   | 15 January 2024   |           | 8376.78         | 1623.22       | 101.78   | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 2  | 31   | 15 February 2024  |           | 6736.92         | 1639.86       | 85.14    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 3  | 29   | 15 March 2024     |           | 5075.98         | 1660.94       | 64.06    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 4  | 31   | 15 April 2024     |           | 3402.57         | 1673.41       | 51.59    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 5  | 30   | 15 May 2024       |           | 1711.04         | 1691.53       | 33.47    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 6  | 31   | 15 June 2024      |           | 0.0             | 1711.04       | 17.39    | 0.0  | 0.0       | 1728.43 | 0.0  | 0.0        | 0.0  | 1728.43     |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due      | Paid | In advance | Late | Outstanding |
      | 10000         | 353.43   | 0    | 0         | 10353.43 | 0    | 0          | 0    | 10353.43    |

  # Hand check: 10000 * 12% * 31/365 = 101.92. No 366 day year, so the result equals the former behaviour.
  @TestRailId:C132480
  Scenario: RS03c - Cumulative Daily Actual, non-leap year 2025 control: 31 days at 1/365 as before
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                 | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_DAILY | 1 January 2025    | 10000          | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2025   |           | 10000.0         |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 31   | 01 February 2025  |           | 8376.92         | 1623.08       | 101.92   | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 2  | 28   | 01 March 2025     |           | 6729.03         | 1647.89       | 77.11    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 3  | 31   | 01 April 2025     |           | 5072.61         | 1656.42       | 68.58    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 4  | 30   | 01 May 2025       |           | 3397.64         | 1674.97       | 50.03    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 5  | 31   | 01 June 2025      |           | 1707.27         | 1690.37       | 34.63    | 0.0  | 0.0       | 1725.0  | 0.0  | 0.0        | 0.0  | 1725.0      |
      | 6  | 30   | 01 July 2025      |           | 0.0             | 1707.27       | 16.84    | 0.0  | 0.0       | 1724.11 | 0.0  | 0.0        | 0.0  | 1724.11     |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due      | Paid | In advance | Late | Outstanding |
      | 10000         | 349.11   | 0    | 0         | 10349.11 | 0    | 0          | 0    | 10349.11    |


  # Hand check: 10000 * 12% * (365/366 + 1/365) = 1200.01 (365 days a year would be 1203.29). A day takes the year it ends in,
  # so the day ending on 1 Jan 2025 is charged at 1/365. The total is shared equally over the 12 installments.
  # The product rounds the installment amount to whole units, so only the interest is the point of this scenario.
  @TestRailId:C132481
  Scenario: RS03d - Cumulative Flat Daily Actual, one year from 1 Jan 2024: 365 days at 1/366 and the last day at 1/365
    When Admin sets the business date to "1 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 January 2024    | 10000          | 12                     | FLAT          | DAILY                       | EQUAL_INSTALLMENTS | 12                | MONTHS                | 1              | MONTHS                 | 12                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |           | 10000.0         |               |          | 0.0  |           | 0.0     |      |            |      | 0.0         |
      | 1  | 31   | 01 February 2024  |           | 9167.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 2  | 29   | 01 March 2024     |           | 8334.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 3  | 31   | 01 April 2024     |           | 7501.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 4  | 30   | 01 May 2024       |           | 6668.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 5  | 31   | 01 June 2024      |           | 5835.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 6  | 30   | 01 July 2024      |           | 5002.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 7  | 31   | 01 August 2024    |           | 4169.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 8  | 31   | 01 September 2024 |           | 3336.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 9  | 30   | 01 October 2024   |           | 2503.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 10 | 31   | 01 November 2024  |           | 1670.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 11 | 30   | 01 December 2024  |           | 837.0           | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 12 | 31   | 01 January 2025   |           | 0.0             | 837.0         | 100.01   | 0.0  | 0.0       | 937.01  | 0.0  | 0.0        | 0.0  | 937.01      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due      | Paid | In advance | Late | Outstanding |
      | 10000         | 1200.01  | 0    | 0         | 11200.01 | 0    | 0          | 0    | 11200.01    |

  # Hand check: 10000 * 12% * (16/365 + 350/366) = 1200.14 (365 days a year would be 1203.29).
  @TestRailId:C132482
  Scenario: RS03e - Cumulative Flat Daily Actual, one year across Dec 31 into a leap year: 16 days at 1/365 and 350 days at 1/366
    When Admin sets the business date to "15 December 2023"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 15 December 2023  | 10000          | 12                     | FLAT          | DAILY                       | EQUAL_INSTALLMENTS | 12                | MONTHS                | 1              | MONTHS                 | 12                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      |    |      | 15 December 2023  |           | 10000.0         |               |          | 0.0  |           | 0.0     |      |            |      | 0.0         |
      | 1  | 31   | 15 January 2024   |           | 9167.01         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 2  | 31   | 15 February 2024  |           | 8334.02         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 3  | 29   | 15 March 2024     |           | 7501.03         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 4  | 31   | 15 April 2024     |           | 6668.04         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 5  | 30   | 15 May 2024       |           | 5835.05         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 6  | 31   | 15 June 2024      |           | 5002.06         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 7  | 30   | 15 July 2024      |           | 4169.07         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 8  | 31   | 15 August 2024    |           | 3336.08         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 9  | 31   | 15 September 2024 |           | 2503.09         | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 10 | 30   | 15 October 2024   |           | 1670.1          | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 11 | 31   | 15 November 2024  |           | 837.11          | 832.99        | 100.01   | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 12 | 30   | 15 December 2024  |           | 0.0             | 837.11        | 100.03   | 0.0  | 0.0       | 937.14  | 0.0  | 0.0        | 0.0  | 937.14      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due      | Paid | In advance | Late | Outstanding |
      | 10000         | 1200.14  | 0    | 0         | 11200.14 | 0    | 0          | 0    | 11200.14    |

  # Hand check: 10000 * 12% * 365/365 = 1200.00. No 366 day year, so the result equals the former behaviour.
  @TestRailId:C132483
  Scenario: RS03f - Cumulative Flat Daily Actual, non-leap year 2025 control: 365 days at 1/365 as before
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 January 2025    | 10000          | 12                     | FLAT          | DAILY                       | EQUAL_INSTALLMENTS | 12                | MONTHS                | 1              | MONTHS                 | 12                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2025   |           | 10000.0         |               |          | 0.0  |           | 0.0     |      |            |      | 0.0         |
      | 1  | 31   | 01 February 2025  |           | 9167.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 2  | 28   | 01 March 2025     |           | 8334.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 3  | 31   | 01 April 2025     |           | 7501.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 4  | 30   | 01 May 2025       |           | 6668.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 5  | 31   | 01 June 2025      |           | 5835.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 6  | 30   | 01 July 2025      |           | 5002.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 7  | 31   | 01 August 2025    |           | 4169.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 8  | 31   | 01 September 2025 |           | 3336.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 9  | 30   | 01 October 2025   |           | 2503.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 10 | 31   | 01 November 2025  |           | 1670.0          | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 11 | 30   | 01 December 2025  |           | 837.0           | 833.0         | 100.0    | 0.0  | 0.0       | 933.0   | 0.0  | 0.0        | 0.0  | 933.0       |
      | 12 | 31   | 01 January 2026   |           | 0.0             | 837.0         | 100.0    | 0.0  | 0.0       | 937.0   | 0.0  | 0.0        | 0.0  | 937.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due      | Paid | In advance | Late | Outstanding |
      | 10000         | 1200.0   | 0    | 0         | 11200.0  | 0    | 0          | 0    | 11200.0     |


  @TestRailId:C2494
  Scenario: RS04 - Repayment Schedule with interest type: Declining Balance, interest period: Same as payment period, amortization type: Equal principal payments
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type        | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_SAME_AS_PAYMENT | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_PRINCIPAL_PAYMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 4722.22         | 277.78        | 50.0     | 0.0  | 0.0       | 327.78 | 0.0  | 0.0        | 0.0  | 327.78      |
      | 2  | 31   | 01 January 2023   |           | 4444.44         | 277.78        | 47.22    | 0.0  | 0.0       | 325.0  | 0.0  | 0.0        | 0.0  | 325.0       |
      | 3  | 31   | 01 February 2023  |           | 4166.66         | 277.78        | 44.44    | 0.0  | 0.0       | 322.22 | 0.0  | 0.0        | 0.0  | 322.22      |
      | 4  | 28   | 01 March 2023     |           | 3888.88         | 277.78        | 41.67    | 0.0  | 0.0       | 319.45 | 0.0  | 0.0        | 0.0  | 319.45      |
      | 5  | 31   | 01 April 2023     |           | 3611.1          | 277.78        | 38.89    | 0.0  | 0.0       | 316.67 | 0.0  | 0.0        | 0.0  | 316.67      |
      | 6  | 30   | 01 May 2023       |           | 3333.32         | 277.78        | 36.11    | 0.0  | 0.0       | 313.89 | 0.0  | 0.0        | 0.0  | 313.89      |
      | 7  | 31   | 01 June 2023      |           | 3055.54         | 277.78        | 33.33    | 0.0  | 0.0       | 311.11 | 0.0  | 0.0        | 0.0  | 311.11      |
      | 8  | 30   | 01 July 2023      |           | 2777.76         | 277.78        | 30.56    | 0.0  | 0.0       | 308.34 | 0.0  | 0.0        | 0.0  | 308.34      |
      | 9  | 31   | 01 August 2023    |           | 2499.98         | 277.78        | 27.78    | 0.0  | 0.0       | 305.56 | 0.0  | 0.0        | 0.0  | 305.56      |
      | 10 | 31   | 01 September 2023 |           | 2222.2          | 277.78        | 25.0     | 0.0  | 0.0       | 302.78 | 0.0  | 0.0        | 0.0  | 302.78      |
      | 11 | 30   | 01 October 2023   |           | 1944.42         | 277.78        | 22.22    | 0.0  | 0.0       | 300.0  | 0.0  | 0.0        | 0.0  | 300.0       |
      | 12 | 31   | 01 November 2023  |           | 1666.64         | 277.78        | 19.44    | 0.0  | 0.0       | 297.22 | 0.0  | 0.0        | 0.0  | 297.22      |
      | 13 | 30   | 01 December 2023  |           | 1388.86         | 277.78        | 16.67    | 0.0  | 0.0       | 294.45 | 0.0  | 0.0        | 0.0  | 294.45      |
      | 14 | 31   | 01 January 2024   |           | 1111.08         | 277.78        | 13.89    | 0.0  | 0.0       | 291.67 | 0.0  | 0.0        | 0.0  | 291.67      |
      | 15 | 31   | 01 February 2024  |           | 833.3           | 277.78        | 11.11    | 0.0  | 0.0       | 288.89 | 0.0  | 0.0        | 0.0  | 288.89      |
      | 16 | 29   | 01 March 2024     |           | 555.52          | 277.78        | 8.33     | 0.0  | 0.0       | 286.11 | 0.0  | 0.0        | 0.0  | 286.11      |
      | 17 | 31   | 01 April 2024     |           | 277.74          | 277.78        | 5.56     | 0.0  | 0.0       | 283.34 | 0.0  | 0.0        | 0.0  | 283.34      |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 277.74        | 2.78     | 0.0  | 0.0       | 280.52 | 0.0  | 0.0        | 0.0  | 280.52      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 5000          | 475.0    | 0    | 0         | 5475.0 | 0    | 0          | 0    | 5475.0      |

  @TestRailId:C2495
  Scenario: RS05 - Repayment Schedule with interest type: Declining Balance, interest period: Same as payment period, amortization type: Equal installments, Grace on principal payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_SAME_AS_PAYMENT | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 3                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 2  | 31   | 01 January 2023   |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 3  | 31   | 01 February 2023  |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 4  | 28   | 01 March 2023     |           | 4689.0          | 311.0         | 50.0     | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 5  | 31   | 01 April 2023     |           | 4374.89         | 314.11        | 46.89    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 6  | 30   | 01 May 2023       |           | 4057.64         | 317.25        | 43.75    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 7  | 31   | 01 June 2023      |           | 3737.22         | 320.42        | 40.58    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 8  | 30   | 01 July 2023      |           | 3413.59         | 323.63        | 37.37    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 9  | 31   | 01 August 2023    |           | 3086.73         | 326.86        | 34.14    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 10 | 31   | 01 September 2023 |           | 2756.6          | 330.13        | 30.87    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 11 | 30   | 01 October 2023   |           | 2423.17         | 333.43        | 27.57    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 12 | 31   | 01 November 2023  |           | 2086.4          | 336.77        | 24.23    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 13 | 30   | 01 December 2023  |           | 1746.26         | 340.14        | 20.86    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 14 | 31   | 01 January 2024   |           | 1402.72         | 343.54        | 17.46    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 15 | 31   | 01 February 2024  |           | 1055.75         | 346.97        | 14.03    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 16 | 29   | 01 March 2024     |           | 705.31          | 350.44        | 10.56    | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 17 | 31   | 01 April 2024     |           | 351.36          | 353.95        | 7.05     | 0.0  | 0.0       | 361.0  | 0.0  | 0.0        | 0.0  | 361.0       |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 351.36        | 3.51     | 0.0  | 0.0       | 354.87 | 0.0  | 0.0        | 0.0  | 354.87      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      | 5000          | 558.87   | 0    | 0         | 5558.87 | 0    | 0          | 0    | 5558.87     |

  @TestRailId:C2496
  Scenario: RS06 - Repayment Schedule with interest type: Declining Balance, interest period: Same as payment period, amortization type: Equal installments, Grace on principal payment and interest payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_SAME_AS_PAYMENT | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 6                       | 3                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 5000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023   |           | 5000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 01 February 2023  |           | 5000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 28   | 01 March 2023     |           | 5000.0          | 0.0           | 200.0    | 0.0  | 0.0       | 200.0  | 0.0  | 0.0        | 0.0  | 200.0       |
      | 5  | 31   | 01 April 2023     |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 6  | 30   | 01 May 2023       |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 7  | 31   | 01 June 2023      |           | 4606.0          | 394.0         | 50.0     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 8  | 30   | 01 July 2023      |           | 4208.06         | 397.94        | 46.06    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 9  | 31   | 01 August 2023    |           | 3806.14         | 401.92        | 42.08    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 10 | 31   | 01 September 2023 |           | 3400.2          | 405.94        | 38.06    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 11 | 30   | 01 October 2023   |           | 2990.2          | 410.0         | 34.0     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 12 | 31   | 01 November 2023  |           | 2576.1          | 414.1         | 29.9     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 13 | 30   | 01 December 2023  |           | 2157.86         | 418.24        | 25.76    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 14 | 31   | 01 January 2024   |           | 1735.44         | 422.42        | 21.58    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 15 | 31   | 01 February 2024  |           | 1308.79         | 426.65        | 17.35    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 16 | 29   | 01 March 2024     |           | 877.88          | 430.91        | 13.09    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 17 | 31   | 01 April 2024     |           | 442.66          | 435.22        | 8.78     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 442.66        | 4.43     | 0.0  | 0.0       | 447.09 | 0.0  | 0.0        | 0.0  | 447.09      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      | 5000          | 631.09   | 0    | 0         | 5631.09 | 0    | 0          | 0    | 5631.09     |

  @TestRailId:C2497
  Scenario: RS07 - Repayment Schedule with interest type: Declining Balance, interest period: Same as payment period, amortization type: Equal installments, Grace on principal payment and setting up interest free period
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_SAME_AS_PAYMENT | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 18                | MONTHS                | 1              | MONTHS                 | 18                 | 6                       | 0                      | 3                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    Then Loan Repayment schedule has 18 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 November 2022  |           | 5000.0          |               |          | 0.0  |           | 0.0    |      |            |      | 0.0         |
      | 1  | 30   | 01 December 2022  |           | 5000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023   |           | 5000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 01 February 2023  |           | 5000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 28   | 01 March 2023     |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 5  | 31   | 01 April 2023     |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 6  | 30   | 01 May 2023       |           | 5000.0          | 0.0           | 50.0     | 0.0  | 0.0       | 50.0   | 0.0  | 0.0        | 0.0  | 50.0        |
      | 7  | 31   | 01 June 2023      |           | 4606.0          | 394.0         | 50.0     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 8  | 30   | 01 July 2023      |           | 4208.06         | 397.94        | 46.06    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 9  | 31   | 01 August 2023    |           | 3806.14         | 401.92        | 42.08    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 10 | 31   | 01 September 2023 |           | 3400.2          | 405.94        | 38.06    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 11 | 30   | 01 October 2023   |           | 2990.2          | 410.0         | 34.0     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 12 | 31   | 01 November 2023  |           | 2576.1          | 414.1         | 29.9     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 13 | 30   | 01 December 2023  |           | 2157.86         | 418.24        | 25.76    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 14 | 31   | 01 January 2024   |           | 1735.44         | 422.42        | 21.58    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 15 | 31   | 01 February 2024  |           | 1308.79         | 426.65        | 17.35    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 16 | 29   | 01 March 2024     |           | 877.88          | 430.91        | 13.09    | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 17 | 31   | 01 April 2024     |           | 442.66          | 435.22        | 8.78     | 0.0  | 0.0       | 444.0  | 0.0  | 0.0        | 0.0  | 444.0       |
      | 18 | 30   | 01 May 2024       |           | 0.0             | 442.66        | 4.43     | 0.0  | 0.0       | 447.09 | 0.0  | 0.0        | 0.0  | 447.09      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid | In advance | Late | Outstanding |
      | 5000          | 481.09   | 0    | 0         | 5481.09 | 0    | 0          | 0    | 5481.09     |

  @TestRailId:C2498
  Scenario: As admin I would like to be sure that Edit from Goodwill Credit of on loan transaction can not be done
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 November 2022"
    And Admin successfully approves the loan on "1 November 2022" with "1000" amount and expected disbursement date on "1 November 2022"
    When Admin successfully disburse the loan on "1 November 2022" with "1000" EUR transaction amount
    When Admin sets the business date to "15 November 2022"
    And Customer makes "AUTOPAY" repayment on "15 November 2022" with 1000 EUR transaction amount
    And Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "15 November 2022" with 200 EUR transaction amount and self-generated Idempotency key
    Then Loan "loanPaymentTransactionResponse" transaction adjust amount 900 must return 403 code

  @TestRailId:C2499
  Scenario: As admin I would like to be sure that Edit from Payout Refund of on loan transaction can not be done
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 November 2022"
    And Admin successfully approves the loan on "1 November 2022" with "1000" amount and expected disbursement date on "1 November 2022"
    When Admin successfully disburse the loan on "1 November 2022" with "1000" EUR transaction amount
    When Admin sets the business date to "15 November 2022"
    And Customer makes "AUTOPAY" repayment on "15 November 2022" with 1000 EUR transaction amount
    And Refund happens on "15 November 2022" with 100 EUR transaction amount
    Then Loan "loanRefundResponse" transaction adjust amount 90 must return 403 code

  @TestRailId:C2500
  Scenario: As admin I would like to be sure that Edit from Merchant Issued Refund of on loan transaction can not be done
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 November 2022"
    And Admin successfully approves the loan on "1 November 2022" with "1000" amount and expected disbursement date on "1 November 2022"
    When Admin successfully disburse the loan on "1 November 2022" with "1000" EUR transaction amount
    When Admin sets the business date to "15 November 2022"
    And Customer makes "AUTOPAY" repayment on "15 November 2022" with 1000 EUR transaction amount
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "15 November 2022" with 200 EUR transaction amount and self-generated Idempotency key
    Then Loan "loanPaymentTransactionResponse" transaction adjust amount 190 must return 403 code

  @TestRailId:C2531
  Scenario: As admin I would like to check the last payment amount after a merchant issue refund
    When Admin sets the business date to "9 February 2023"
    And Admin creates a client with random data
    When Admin creates a new default Loan with date: "9 February 2023"
    And Admin successfully approves the loan on "9 February 2023" with "1000" amount and expected disbursement date on "9 February 2023"
    When Admin successfully disburse the loan on "9 February 2023" with "1000" EUR transaction amount
    And Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "9 February 2023" with 50 EUR transaction amount and self-generated Idempotency key
    And Customer makes "AUTOPAY" repayment on "9 February 2023" with 200 EUR transaction amount
    Then Loan has 200 last payment amount

  @TestRailId:C2555
  Scenario: RP01 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with Interest compounding
    When Admin sets the business date to "1 September 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                   | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_1MONTH_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_MONTHLY | 1 September 2022  | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 September 2022" with "5000" amount and expected disbursement date on "1 September 2022"
    When Admin successfully disburse the loan on "1 September 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "4 December 2022"
    And Customer makes "AUTOPAY" repayment on "4 December 2022" with 862 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 September 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 30   | 01 October 2022   | 04 December 2022 | 4187.32         | 812.68        | 49.32    | 0.0  | 0.0       | 862.0  | 862.0 | 0.0        | 862.0 | 0.0         |
      | 2  | 31   | 01 November 2022  |                  | 3368.0          | 819.32        | 42.68    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 3  | 30   | 01 December 2022  |                  | 2539.22         | 828.78        | 33.22    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 4  | 31   | 01 January 2023   |                  | 1705.65         | 833.57        | 28.43    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 5  | 31   | 01 February 2023  |                  | 861.03          | 844.62        | 17.38    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 6  | 28   | 01 March 2023     |                  | 0.0             | 861.03        | 7.93     | 0.0  | 0.0       | 868.96 | 0.0   | 0.0        | 0.0   | 868.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid  | In advance | Late  | Outstanding |
      | 5000.0        | 178.96   | 0.0  | 0.0       | 5178.96 | 862.0 | 0.0        | 862.0 | 4316.96     |

  @TestRailId:C2556
  Scenario: RP02 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with on time exact payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "1 December 2022"
    And Customer makes "AUTOPAY" repayment on "1 December 2022" with 863 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 01 December 2022 | 01 December 2022 | 4186.32         | 813.68        | 49.32    | 0.0  | 0.0       | 863.0  | 863.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023  |                  | 3366.99         | 819.33        | 42.67    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 3  | 31   | 01 February 2023 |                  | 2539.31         | 827.68        | 34.32    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 4  | 28   | 01 March 2023    |                  | 1700.69         | 838.62        | 23.38    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 5  | 31   | 01 April 2023    |                  | 856.02          | 844.67        | 17.33    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 6  | 30   | 01 May 2023      |                  | 0.0             | 856.02        | 8.44     | 0.0  | 0.0       | 864.46 | 0.0   | 0.0        | 0.0  | 864.46      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid  | In advance | Late | Outstanding |
      | 5000.0        | 175.46   | 0.0  | 0.0       | 5175.46 | 863.0 | 0.0        | 0.0  | 4312.46     |

  @TestRailId:C2557
  Scenario: RP03 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with early exact payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "27 November 2022"
    And Customer makes "AUTOPAY" repayment on "27 November 2022" with 863 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |           | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 01 December 2022 |           | 4137.0          | 863.0         | 48.18    | 0.0  | 0.0       | 911.18 | 863.0 | 863.0      | 0.0  | 48.18       |
      | 2  | 31   | 01 January 2023  |           | 3327.16         | 809.84        | 42.16    | 0.0  | 0.0       | 852.0  | 0.0   | 0.0        | 0.0  | 852.0       |
      | 3  | 31   | 01 February 2023 |           | 2509.07         | 818.09        | 33.91    | 0.0  | 0.0       | 852.0  | 0.0   | 0.0        | 0.0  | 852.0       |
      | 4  | 28   | 01 March 2023    |           | 1680.17         | 828.9         | 23.1     | 0.0  | 0.0       | 852.0  | 0.0   | 0.0        | 0.0  | 852.0       |
      | 5  | 31   | 01 April 2023    |           | 845.29          | 834.88        | 17.12    | 0.0  | 0.0       | 852.0  | 0.0   | 0.0        | 0.0  | 852.0       |
      | 6  | 30   | 01 May 2023      |           | 0.0             | 845.29        | 8.34     | 0.0  | 0.0       | 853.63 | 0.0   | 0.0        | 0.0  | 853.63      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid  | In advance | Late | Outstanding |
      | 5000.0        | 172.81   | 0.0  | 0.0       | 5172.81 | 863.0 | 863.0      | 0.0  | 4309.81     |

  @TestRailId:C2558
  Scenario: RP04 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with late exact payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "5 December 2022"
    And Customer makes "AUTOPAY" repayment on "5 December 2022" with 862 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 30   | 01 December 2022 | 05 December 2022 | 4187.32         | 812.68        | 49.32    | 0.0  | 0.0       | 862.0  | 862.0 | 0.0        | 862.0 | 0.0         |
      | 2  | 31   | 01 January 2023  |                  | 3369.07         | 818.25        | 43.75    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 3  | 31   | 01 February 2023 |                  | 2541.41         | 827.66        | 34.34    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 4  | 28   | 01 March 2023    |                  | 1702.8          | 838.61        | 23.39    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 5  | 31   | 01 April 2023    |                  | 858.15          | 844.65        | 17.35    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 6  | 30   | 01 May 2023      |                  | 0.0             | 858.15        | 8.46     | 0.0  | 0.0       | 866.61 | 0.0   | 0.0        | 0.0   | 866.61      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid  | In advance | Late  | Outstanding |
      | 5000.0        | 176.61   | 0.0  | 0.0       | 5176.61 | 862.0 | 0.0        | 862.0 | 4314.61     |

  @TestRailId:C2559
  Scenario: RP05 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with on time partial payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "1 December 2022"
    And Customer makes "AUTOPAY" repayment on "1 December 2022" with 200 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |           | 5000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 30   | 01 December 2022 |           | 4187.32         | 812.68        | 49.32    | 0.0  | 0.0       | 862.0 | 200.0 | 0.0        | 0.0  | 662.0       |
      | 2  | 31   | 01 January 2023  |           | 3368.0          | 819.32        | 42.68    | 0.0  | 0.0       | 862.0 | 0.0   | 0.0        | 0.0  | 862.0       |
      | 3  | 31   | 01 February 2023 |           | 2540.33         | 827.67        | 34.33    | 0.0  | 0.0       | 862.0 | 0.0   | 0.0        | 0.0  | 862.0       |
      | 4  | 28   | 01 March 2023    |           | 1701.71         | 838.62        | 23.38    | 0.0  | 0.0       | 862.0 | 0.0   | 0.0        | 0.0  | 862.0       |
      | 5  | 31   | 01 April 2023    |           | 857.05          | 844.66        | 17.34    | 0.0  | 0.0       | 862.0 | 0.0   | 0.0        | 0.0  | 862.0       |
      | 6  | 30   | 01 May 2023      |           | 0.0             | 857.05        | 8.45     | 0.0  | 0.0       | 865.5 | 0.0   | 0.0        | 0.0  | 865.5       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 5000.0        | 175.5    | 0.0  | 0.0       | 5175.5 | 200.0 | 0.0        | 0.0  | 4975.50     |

  @TestRailId:C2560
  Scenario: RP06 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with early partial payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "27 November 2022"
    And Customer makes "AUTOPAY" repayment on "27 November 2022" with 200 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |           | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 01 December 2022 |           | 4187.05         | 812.95        | 49.05    | 0.0  | 0.0       | 862.0  | 200.0 | 200.0      | 0.0  | 662.0       |
      | 2  | 31   | 01 January 2023  |           | 3367.72         | 819.33        | 42.67    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 3  | 31   | 01 February 2023 |           | 2540.04         | 827.68        | 34.32    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 4  | 28   | 01 March 2023    |           | 1701.42         | 838.62        | 23.38    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 5  | 31   | 01 April 2023    |           | 856.76          | 844.66        | 17.34    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0  | 862.0       |
      | 6  | 30   | 01 May 2023      |           | 0.0             | 856.76        | 8.45     | 0.0  | 0.0       | 865.21 | 0.0   | 0.0        | 0.0  | 865.21      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid  | In advance | Late | Outstanding |
      | 5000.0        | 175.21   | 0.0  | 0.0       | 5175.21 | 200.0 | 200.0      | 0.0  | 4975.21     |

  @TestRailId:C2561
  Scenario: RP07 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with late partial payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "5 December 2022"
    And Customer makes "AUTOPAY" repayment on "5 December 2022" with 200 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 November 2022 |           | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 30   | 01 December 2022 |           | 4187.32         | 812.68        | 49.32    | 0.0  | 0.0       | 862.0  | 200.0 | 0.0        | 200.0 | 662.0       |
      | 2  | 31   | 01 January 2023  |           | 3369.07         | 818.25        | 43.75    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 3  | 31   | 01 February 2023 |           | 2541.41         | 827.66        | 34.34    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 4  | 28   | 01 March 2023    |           | 1702.8          | 838.61        | 23.39    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 5  | 31   | 01 April 2023    |           | 858.15          | 844.65        | 17.35    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 6  | 30   | 01 May 2023      |           | 0.0             | 858.15        | 8.46     | 0.0  | 0.0       | 866.61 | 0.0   | 0.0        | 0.0   | 866.61      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid  | In advance | Late  | Outstanding |
      | 5000.0        | 176.61   | 0.0  | 0.0       | 5176.61 | 200.0 | 0.0        | 200.0 | 4976.61     |

  @TestRailId:C2562
  Scenario: RP08 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with on time excess payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "1 December 2022"
    And Customer makes "AUTOPAY" repayment on "1 December 2022" with 1500 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 01 December 2022 | 01 December 2022 | 3549.32         | 1450.68       | 49.32    | 0.0  | 0.0       | 1500.0 | 1500.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023  |                  | 2854.49         | 694.83        | 36.17    | 0.0  | 0.0       | 731.0  | 0.0    | 0.0        | 0.0  | 731.0       |
      | 3  | 31   | 01 February 2023 |                  | 2152.58         | 701.91        | 29.09    | 0.0  | 0.0       | 731.0  | 0.0    | 0.0        | 0.0  | 731.0       |
      | 4  | 28   | 01 March 2023    |                  | 1441.4          | 711.18        | 19.82    | 0.0  | 0.0       | 731.0  | 0.0    | 0.0        | 0.0  | 731.0       |
      | 5  | 31   | 01 April 2023    |                  | 725.09          | 716.31        | 14.69    | 0.0  | 0.0       | 731.0  | 0.0    | 0.0        | 0.0  | 731.0       |
      | 6  | 30   | 01 May 2023      |                  | 0.0             | 725.09        | 7.15     | 0.0  | 0.0       | 732.24 | 0.0    | 0.0        | 0.0  | 732.24      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late | Outstanding |
      | 5000.0        | 156.24   | 0.0  | 0.0       | 5156.24 | 1500.0 | 0.0        | 0.0  | 3656.24     |

  @TestRailId:C2563
  Scenario: RP09 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with early excess payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "27 November 2022"
    And Customer makes "AUTOPAY" repayment on "27 November 2022" with 1500 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |           | 5000.0          |               |          | 0.0  |           | 0.0     | 0.0    |            |      |             |
      | 1  | 30   | 01 December 2022 |           | 3500.0          | 1500.0        | 47.34    | 0.0  | 0.0       | 1547.34 | 1500.0 | 1500.0     | 0.0  | 47.34       |
      | 2  | 31   | 01 January 2023  |           | 2814.67         | 685.33        | 35.67    | 0.0  | 0.0       | 721.0   | 0.0    | 0.0        | 0.0  | 721.0       |
      | 3  | 31   | 01 February 2023 |           | 2122.36         | 692.31        | 28.69    | 0.0  | 0.0       | 721.0   | 0.0    | 0.0        | 0.0  | 721.0       |
      | 4  | 28   | 01 March 2023    |           | 1420.9          | 701.46        | 19.54    | 0.0  | 0.0       | 721.0   | 0.0    | 0.0        | 0.0  | 721.0       |
      | 5  | 31   | 01 April 2023    |           | 714.38          | 706.52        | 14.48    | 0.0  | 0.0       | 721.0   | 0.0    | 0.0        | 0.0  | 721.0       |
      | 6  | 30   | 01 May 2023      |           | 0.0             | 714.38        | 7.05     | 0.0  | 0.0       | 721.43  | 0.0    | 0.0        | 0.0  | 721.43      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late | Outstanding |
      | 5000.0        | 152.77   | 0.0  | 0.0       | 5152.77 | 1500.0 | 1500.0     | 0.0  | 3652.77     |

  @TestRailId:C2564
  Scenario: RP10 - Repayment Schedule with interest type: Declining Balance and Interest Recalculation with late excess payment
    When Admin sets the business date to "1 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 1 November 2022   | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 November 2022" with "5000" amount and expected disbursement date on "1 November 2023"
    When Admin successfully disburse the loan on "1 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "5 December 2022"
    And Customer makes "AUTOPAY" repayment on "5 December 2022" with 1500 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 30   | 01 December 2022 | 05 December 2022 | 4187.32         | 812.68        | 49.32    | 0.0  | 0.0       | 862.0  | 862.0 | 0.0        | 862.0 | 0.0         |
      | 2  | 31   | 01 January 2023  |                  | 3363.41         | 823.91        | 38.09    | 0.0  | 0.0       | 862.0  | 638.0 | 638.0      | 0.0   | 224.0       |
      | 3  | 31   | 01 February 2023 |                  | 2535.69         | 827.72        | 34.28    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 4  | 28   | 01 March 2023    |                  | 1697.03         | 838.66        | 23.34    | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 5  | 31   | 01 April 2023    |                  | 852.33          | 844.7         | 17.3     | 0.0  | 0.0       | 862.0  | 0.0   | 0.0        | 0.0   | 862.0       |
      | 6  | 30   | 01 May 2023      |                  | 0.0             | 852.33        | 8.41     | 0.0  | 0.0       | 860.74 | 0.0   | 0.0        | 0.0   | 860.74      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late  | Outstanding |
      | 5000.0        | 170.74   | 0.0  | 0.0       | 5170.74 | 1500.0 | 638.0      | 862.0 | 3670.74     |

  @TestRailId:C2625
  Scenario: Verify that the accounting treatment is correct for Goodwill Credit transaction
    When Admin sets the business date to "1 January 2023"
    And Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 January 2023    | 1000           | 12                     | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 January 2023" with "1000" amount and expected disbursement date on "1 January 2023"
    And Admin successfully disburse the loan on "1 January 2023" with "1000" EUR transaction amount
    And Admin adds an NSF fee because of payment bounce with "1 January 2023" transaction date
    And Admin adds a 10 % Processing charge to the loan with "en" locale on date: "1 January 2023"
    When Admin sets the business date to "10 January 2023"
    And Customer makes "AUTOPAY" repayment on "10 January 2023" with 100 EUR transaction amount
    When Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "10 January 2023" with 300 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees  | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2023  |           | 1000.0          |               |          | 0.0   |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2023 |           | 667.0           | 333.0         | 10.0     | 103.0 | 10.0      | 456.0 | 400.0 | 400.0      | 0.0  | 56.0        |
      | 2  | 28   | 01 March 2023    |           | 334.0           | 333.0         | 10.0     | 0.0   | 0.0       | 343.0 | 0.0   | 0.0        | 0.0  | 343.0       |
      | 3  | 31   | 01 April 2023    |           | 0.0             | 334.0         | 10.0     | 0.0   | 0.0       | 344.0 | 0.0   | 0.0        | 0.0  | 344.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 30       | 103  | 10        | 1143 | 400  | 400        | 0    | 743         |
    Then Loan Transactions tab has a "DISBURSEMENT" transaction with date "01 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          | 1000.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |        | 1000.0 |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 100.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 100.0 |        |
    Then Loan Transactions tab has a "GOODWILL_CREDIT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit | Credit |
      | ASSET   | 112601       | Loans Receivable           |       | 277.0  |
      | ASSET   | 112603       | Interest/Fee Receivable    |       | 23.0   |
      | EXPENSE | 744003       | Goodwill Expense Account   | 277.0 |        |
      | INCOME  | 404001       | Interest Income Charge Off | 10.0  |        |
      | INCOME  | 404008       | Fee Charge Off             | 13.0  |        |

  @TestRailId:C2626 @chargeoffOnLoanWithInterest
  Scenario: Verify that the accounting treatment is correct for Goodwill Credit transaction after Charge-off
    When Admin sets the business date to "1 January 2023"
    And Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 January 2023    | 1000           | 12                     | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 January 2023" with "1000" amount and expected disbursement date on "1 January 2023"
    And Admin successfully disburse the loan on "1 January 2023" with "1000" EUR transaction amount
    And Admin adds an NSF fee because of payment bounce with "1 January 2023" transaction date
    And Admin adds a 10 % Processing charge to the loan with "en" locale on date: "1 January 2023"
    When Admin sets the business date to "10 January 2023"
    And Customer makes "AUTOPAY" repayment on "10 January 2023" with 100 EUR transaction amount
    And Admin does charge-off the loan on "10 January 2023"
    When Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "10 January 2023" with 300 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees  | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2023  |           | 1000.0          |               |          | 0.0   |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2023 |           | 667.0           | 333.0         | 10.0     | 103.0 | 10.0      | 456.0 | 400.0 | 400.0      | 0.0  | 56.0        |
      | 2  | 28   | 01 March 2023    |           | 334.0           | 333.0         | 10.0     | 0.0   | 0.0       | 343.0 | 0.0   | 0.0        | 0.0  | 343.0       |
      | 3  | 31   | 01 April 2023    |           | 0.0             | 334.0         | 10.0     | 0.0   | 0.0       | 344.0 | 0.0   | 0.0        | 0.0  | 344.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 30       | 103  | 10        | 1143 | 400  | 400        | 0    | 743         |
    Then Loan Transactions tab has a "DISBURSEMENT" transaction with date "01 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          | 1000.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |        | 1000.0 |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 100.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 100.0 |        |
    Then Loan Transactions tab has a "CHARGE_OFF" transaction with date "10 January 2023" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable           |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable    |        | 43.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt       | 1000.0 |        |
      | INCOME  | 404001       | Interest Income Charge Off | 30.0   |        |
      | INCOME  | 404008       | Fee Charge Off             | 13.0   |        |
    Then Loan Transactions tab has a "GOODWILL_CREDIT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit | Credit |
      | INCOME  | 744008       | Recoveries                 |       | 300.0  |
      | EXPENSE | 744003       | Goodwill Expense Account   | 277.0 |        |
      | INCOME  | 404001       | Interest Income Charge Off | 10.0  |        |
      | INCOME  | 404008       | Fee Charge Off             | 13.0  |        |

  @TestRailId:C2627
  Scenario: Verify that the accounting treatment is correct for Goodwill Credit transaction when undo happened
    When Admin sets the business date to "1 January 2023"
    And Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 January 2023    | 1000           | 12                     | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 January 2023" with "1000" amount and expected disbursement date on "1 January 2023"
    And Admin successfully disburse the loan on "1 January 2023" with "1000" EUR transaction amount
    And Admin adds an NSF fee because of payment bounce with "1 January 2023" transaction date
    And Admin adds a 10 % Processing charge to the loan with "en" locale on date: "1 January 2023"
    When Admin sets the business date to "10 January 2023"
    And Customer makes "AUTOPAY" repayment on "10 January 2023" with 100 EUR transaction amount
    When Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "10 January 2023" with 300 EUR transaction amount and system-generated Idempotency key
    When Customer undo "2"th transaction made on "10 January 2023"
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees  | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2023  |           | 1000.0          |               |          | 0.0   |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2023 |           | 667.0           | 333.0         | 10.0     | 103.0 | 10.0      | 456.0 | 100.0 | 100.0      | 0.0  | 356.0       |
      | 2  | 28   | 01 March 2023    |           | 334.0           | 333.0         | 10.0     | 0.0   | 0.0       | 343.0 | 0.0   | 0.0        | 0.0  | 343.0       |
      | 3  | 31   | 01 April 2023    |           | 0.0             | 334.0         | 10.0     | 0.0   | 0.0       | 344.0 | 0.0   | 0.0        | 0.0  | 344.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 30       | 103  | 10        | 1143 | 100  | 100        | 0    | 1043        |
    Then Loan Transactions tab has a "DISBURSEMENT" transaction with date "01 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          | 1000.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |        | 1000.0 |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 100.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 100.0 |        |
    Then Loan Transactions tab has a "GOODWILL_CREDIT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit | Credit |
      | ASSET   | 112601       | Loans Receivable           |       | 277.0  |
      | ASSET   | 112603       | Interest/Fee Receivable    |       | 23.0   |
      | EXPENSE | 744003       | Goodwill Expense Account   | 277.0 |        |
      | INCOME  | 404001       | Interest Income Charge Off | 10.0  |        |
      | INCOME  | 404008       | Fee Charge Off             | 13.0  |        |
      | ASSET   | 112601       | Loans Receivable           | 277.0 |        |
      | ASSET   | 112603       | Interest/Fee Receivable    | 23.0  |        |
      | EXPENSE | 744003       | Goodwill Expense Account   |       | 277.0  |
      | INCOME  | 404001       | Interest Income Charge Off |       | 10.0   |
      | INCOME  | 404008       | Fee Charge Off             |       | 13.0   |

  @TestRailId:C2628 @chargeoffOnLoanWithInterest
  Scenario: Verify that the accounting treatment is correct for Goodwill Credit transaction when the loan was Charged-off and undo happened for Goodwill
    When Admin sets the business date to "1 January 2023"
    And Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct       | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_FLAT | 1 January 2023    | 1000           | 12                     | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "1 January 2023" with "1000" amount and expected disbursement date on "1 January 2023"
    And Admin successfully disburse the loan on "1 January 2023" with "1000" EUR transaction amount
    And Admin adds an NSF fee because of payment bounce with "1 January 2023" transaction date
    And Admin adds a 10 % Processing charge to the loan with "en" locale on date: "1 January 2023"
    When Admin sets the business date to "10 January 2023"
    And Customer makes "AUTOPAY" repayment on "10 January 2023" with 100 EUR transaction amount
    And Admin does charge-off the loan on "10 January 2023"
    When Admin sets the business date to "11 January 2023"
    When Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "11 January 2023" with 300 EUR transaction amount and system-generated Idempotency key
    When Customer undo "1"th transaction made on "11 January 2023"
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees  | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2023  |           | 1000.0          |               |          | 0.0   |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2023 |           | 667.0           | 333.0         | 10.0     | 103.0 | 10.0      | 456.0 | 100.0 | 100.0      | 0.0  | 356.0       |
      | 2  | 28   | 01 March 2023    |           | 334.0           | 333.0         | 10.0     | 0.0   | 0.0       | 343.0 | 0.0   | 0.0        | 0.0  | 343.0       |
      | 3  | 31   | 01 April 2023    |           | 0.0             | 334.0         | 10.0     | 0.0   | 0.0       | 344.0 | 0.0   | 0.0        | 0.0  | 344.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 30       | 103  | 10        | 1143 | 100  | 100        | 0    | 1043        |
    Then Loan Transactions tab has a "DISBURSEMENT" transaction with date "01 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          | 1000.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |        | 1000.0 |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "10 January 2023" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 100.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 100.0 |        |
    Then Loan Transactions tab has a "CHARGE_OFF" transaction with date "10 January 2023" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable           |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable    |        | 43.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt       | 1000.0 |        |
      | INCOME  | 404001       | Interest Income Charge Off | 30.0   |        |
      | INCOME  | 404008       | Fee Charge Off             | 13.0   |        |
    Then Loan Transactions tab has a "GOODWILL_CREDIT" transaction with date "11 January 2023" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit | Credit |
      | INCOME  | 744008       | Recoveries                 |       | 300.0  |
      | EXPENSE | 744003       | Goodwill Expense Account   | 277.0 |        |
      | INCOME  | 404001       | Interest Income Charge Off | 10.0  |        |
      | INCOME  | 404008       | Fee Charge Off             | 13.0  |        |
      | INCOME  | 744008       | Recoveries                 | 300.0 |        |
      | EXPENSE | 744003       | Goodwill Expense Account   |       | 277.0  |
      | INCOME  | 404001       | Interest Income Charge Off |       | 10.0   |
      | INCOME  | 404008       | Fee Charge Off             |       | 13.0   |

  @TestRailId:C2629
  Scenario: RP11 - Repayment Schedule with interest type: Declining Balance - Prepayment - Reduce number of installments
    When Admin sets the business date to "01 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                                   | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE_RESCHEDULE_REDUCE_NR_INST | 01 November 2022  | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "01 November 2022" with "5000" amount and expected disbursement date on "01 November 2023"
    When Admin successfully disburse the loan on "01 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "01 December 2022"
    And Customer makes "AUTOPAY" repayment on "01 December 2022" with 1000 EUR transaction amount
    When Admin sets the business date to "01 January 2023"
    And Customer makes "AUTOPAY" repayment on "01 January 2023" with 2000 EUR transaction amount
    Then Loan Repayment schedule has 5 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 01 December 2022 | 01 December 2022 | 4049.32         | 950.68        | 49.32    | 0.0  | 0.0       | 1000.0 | 1000.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023  | 01 January 2023  | 2090.59         | 1958.73       | 41.27    | 0.0  | 0.0       | 2000.0 | 2000.0 | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 01 February 2023 |                  | 1249.9          | 840.69        | 21.31    | 0.0  | 0.0       | 862.0  | 0.0    | 0.0        | 0.0  | 862.0       |
      | 4  | 28   | 01 March 2023    |                  | 399.41          | 850.49        | 11.51    | 0.0  | 0.0       | 862.0  | 0.0    | 0.0        | 0.0  | 862.0       |
      | 5  | 31   | 01 April 2023    |                  | 0.0             | 399.41        | 4.07     | 0.0  | 0.0       | 403.48 | 0.0    | 0.0        | 0.0  | 403.48      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late | Outstanding |
      | 5000.0        | 127.48   | 0.0  | 0.0       | 5127.48 | 3000.0 | 0.0        | 0.0  | 2127.48     |

  @TestRailId:C2630
  Scenario: RP12 - Repayment Schedule with interest type: Declining Balance - Prepayment - Reduce Installment amount
    When Admin sets the business date to "01 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                         | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE | 01 November 2022  | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "01 November 2022" with "5000" amount and expected disbursement date on "01 November 2023"
    When Admin successfully disburse the loan on "01 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "01 December 2022"
    And Customer makes "AUTOPAY" repayment on "01 December 2022" with 1000 EUR transaction amount
    When Admin sets the business date to "01 January 2023"
    And Customer makes "AUTOPAY" repayment on "01 January 2023" with 2000 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 01 December 2022 | 01 December 2022 | 4049.32         | 950.68        | 49.32    | 0.0  | 0.0       | 1000.0 | 1000.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023  | 01 January 2023  | 2090.59         | 1958.73       | 41.27    | 0.0  | 0.0       | 2000.0 | 2000.0 | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 01 February 2023 |                  | 1575.9          | 514.69        | 21.31    | 0.0  | 0.0       | 536.0  | 0.0    | 0.0        | 0.0  | 536.0       |
      | 4  | 28   | 01 March 2023    |                  | 1054.41         | 521.49        | 14.51    | 0.0  | 0.0       | 536.0  | 0.0    | 0.0        | 0.0  | 536.0       |
      | 5  | 31   | 01 April 2023    |                  | 529.16          | 525.25        | 10.75    | 0.0  | 0.0       | 536.0  | 0.0    | 0.0        | 0.0  | 536.0       |
      | 6  | 30   | 01 May 2023      |                  | 0.0             | 529.16        | 5.22     | 0.0  | 0.0       | 534.38 | 0.0    | 0.0        | 0.0  | 534.38      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late | Outstanding |
      | 5000.0        | 142.38   | 0.0  | 0.0       | 5142.38 | 3000.0 | 0.0        | 0.0  | 2142.38     |

  @TestRailId:C2631
  Scenario: RP13 - Repayment Schedule with interest type: Declining Balance - Prepayment - Reschedule next repayments
    When Admin sets the business date to "01 November 2022"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                                   | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_DAILY_RECALCULATION_COMPOUNDING_NONE_RESCHEDULE_RESCH_NEXT_REP | 01 November 2022  | 5000           | 12                     | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "01 November 2022" with "5000" amount and expected disbursement date on "01 November 2023"
    When Admin successfully disburse the loan on "01 November 2022" with "5000" EUR transaction amount
    When Admin sets the business date to "01 December 2022"
    And Customer makes "AUTOPAY" repayment on "01 December 2022" with 1000 EUR transaction amount
    When Admin sets the business date to "01 January 2023"
    And Customer makes "AUTOPAY" repayment on "01 January 2023" with 2000 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 01 November 2022 |                  | 5000.0          |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 01 December 2022 | 01 December 2022 | 4049.32         | 950.68        | 49.32    | 0.0  | 0.0       | 1000.0 | 1000.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 January 2023  | 01 January 2023  | 2090.59         | 1958.73       | 41.27    | 0.0  | 0.0       | 2000.0 | 2000.0 | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 01 February 2023 |                  | 2090.59         | 0.0           | 21.31    | 0.0  | 0.0       | 21.31  | 0.0    | 0.0        | 0.0  | 21.31       |
      | 4  | 28   | 01 March 2023    |                  | 1683.14         | 407.45        | 19.24    | 0.0  | 0.0       | 426.69 | 0.0    | 0.0        | 0.0  | 426.69      |
      | 5  | 31   | 01 April 2023    |                  | 838.29          | 844.85        | 17.15    | 0.0  | 0.0       | 862.0  | 0.0    | 0.0        | 0.0  | 862.0       |
      | 6  | 30   | 01 May 2023      |                  | 0.0             | 838.29        | 8.27     | 0.0  | 0.0       | 846.56 | 0.0    | 0.0        | 0.0  | 846.56      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due     | Paid   | In advance | Late | Outstanding |
      | 5000.0        | 156.56   | 0.0  | 0.0       | 5156.56 | 3000.0 | 0.0        | 0.0  | 2156.56     |


  # FINERACT-3442: the 1000 was paid before the 3000 on the same day, so it must keep taking the interest
  # first after the back-dated repayments of 4 and 5 January replay the loan (FINERACT-1946).
  @TestRailId:C132484
  Scenario: Cumulative loan keeps the order of same-date repayments after back-dated repayments
    When Admin sets the business date to "01 January 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                           | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy                        |
      | LP1_INTEREST_DECLINING_BALANCE_PERIOD_SAME_AS_PAYMENT | 01 January 2026   | 10000          | 24                     | DECLINING_BALANCE | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 4                 | MONTHS                | 1              | MONTHS                 | 4                  | 0                       | 0                      | 0                    | PENALTIES_FEES_INTEREST_PRINCIPAL_ORDER |
    And Admin successfully approves the loan on "01 January 2026" with "10000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "10000" EUR transaction amount
    When Admin sets the business date to "08 January 2026"
    When Admin creates new user with "SAME_DAY_REPAYMENT_USER" username, "SAME_DAY_REPAYMENT_ROLE" role name and given permissions:
      | REPAYMENT_LOAN |
    And Created user makes "AUTOPAY" repayment on "08 January 2026" with 1000 EUR transaction amount
    And Created user makes "AUTOPAY" repayment on "08 January 2026" with 3000 EUR transaction amount
    And Created user makes "AUTOPAY" repayment on "05 January 2026" with 100 EUR transaction amount
    And Created user makes "AUTOPAY" repayment on "04 January 2026" with 50 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount  | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 10000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 10000.0      |
      | 04 January 2026  | Repayment        | 50.0    | 0.0       | 50.0     | 0.0  | 0.0       | 10000.0      |
      | 05 January 2026  | Repayment        | 100.0   | 0.0       | 100.0    | 0.0  | 0.0       | 10000.0      |
      | 08 January 2026  | Repayment        | 1000.0  | 950.0     | 50.0     | 0.0  | 0.0       | 9050.0       |
      | 08 January 2026  | Repayment        | 3000.0  | 2848.52   | 151.48   | 0.0  | 0.0       | 6201.48      |
