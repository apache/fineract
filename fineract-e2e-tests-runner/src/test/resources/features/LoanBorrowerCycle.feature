@LoanBorrowerCycleFeature
Feature: Loan borrower cycle

  # FINERACT-3829
  Scenario: Closing a loan manually keeps its loan cycle and the next loan gets the following one
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data
    And Admin creates a loan product included in the borrower cycle with 5 EUR in arrears tolerance
    And Admin creates a new Loan with the borrower cycle product on "01 January 2026" with 1000 EUR principal
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then The loan has loan cycle 1
    When Admin sets the business date to "15 January 2026"
    And Customer makes "AUTOPAY" repayment on "15 January 2026" with 998 EUR transaction amount
    Then Loan status will be "ACTIVE"
    When Admin creates new user with "LOAN_CLOSE_USER" username, "LOAN_CLOSE_ROLE" role name and given permissions:
      | CLOSE_LOAN |
    And Created user closes the loan on "15 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And The loan has loan cycle 1
    When Admin creates a new Loan with the borrower cycle product on "15 January 2026" with 1000 EUR principal
    And Admin successfully approves the loan on "15 January 2026" with "1000" amount and expected disbursement date on "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "1000" EUR transaction amount
    Then The loan has loan cycle 2
