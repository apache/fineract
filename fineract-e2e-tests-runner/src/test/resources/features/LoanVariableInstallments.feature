@LoanVariableInstallmentsFeature
Feature: Loan variable installments

  @TestRailId:C132279
  Scenario: Verify that the schedule variations of a disbursed loan can not be deleted
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data
    And Admin creates a new Loan with variable installments on "01 January 2026" with principal "1000" and 4 monthly repayments
    And Admin removes the installment due on "01 February 2026" with a loan schedule variation
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Customer makes "AUTOPAY" repayment on "15 January 2026" with 300 EUR transaction amount
    Then Admin fails to delete the loan schedule variations because the loan is not pending approval
    And Loan has 700 outstanding amount
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 0        | 0    | 0         | 1000 | 300  | 300        | 0    | 700         |
