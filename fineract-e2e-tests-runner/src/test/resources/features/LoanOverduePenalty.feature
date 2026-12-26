@LoanOverduePenaltyFeature
Feature: Loan overdue penalty

  @TestRailId:C132277
  Scenario: Verify that a loan no longer owes an overdue penalty after it is deactivated
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data
    And Admin creates a new zero interest Loan on "01 January 2026" with principal "1000" and an overdue penalty of 10.0 EUR on the product
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 February 2026"
    And Admin runs inline COB job for Loan
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 0        | 0    | 10        | 1010 | 0    | 0          | 0    | 1010        |
    When Customer makes "AUTOPAY" repayment on "05 February 2026" with 1000 EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan has 10 outstanding amount
    When Admin deactivates the overdue charges of the loan from "31 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 0 outstanding amount
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      | 1000          | 0        | 0    | 0         | 1000 | 1000 | 0          | 1000 | 0           |
