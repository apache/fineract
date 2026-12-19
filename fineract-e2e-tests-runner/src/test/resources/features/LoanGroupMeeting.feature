@LoanGroupMeetingFeature
Feature: Loan group meeting

  @TestRailId:C132280
  Scenario: Verify that moving a group meeting reverses the journal entries of the reversed accrual
    When Admin sets the business date to "05 January 2026"
    And Admin creates a client with random data
    And Admin creates a group for the client with a weekly meeting that starts on "05 January 2026"
    And Admin creates a new JLG Loan on "05 January 2026" with principal "1000", 24% annual interest and 6 weekly repayments on the group meetings
    And Admin successfully approves the loan on "05 January 2026" with "1000" amount and expected disbursement date on "05 January 2026"
    And Admin successfully disburse the loan on "05 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "30 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan has 2 journal entries on "29 January 2026" with a net receivable of 0.99
    When Admin moves the group meeting from "02 February 2026" to "04 February 2026"
    Then Loan has 4 journal entries on "29 January 2026" with a net receivable of 0.0
