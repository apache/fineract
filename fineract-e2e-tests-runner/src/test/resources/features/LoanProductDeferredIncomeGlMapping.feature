@LoanProductDeferredIncomeGlMappingFeature
Feature: Asset or Liability GL mapping for deferred income

  @TestRailId:C132378
  Scenario: Verify deferred income mapping - UC1: capitalized income product accepts an Asset GL
    When Admin creates a capitalized income loan product with deferred income mapped to "ASSET"
    Then The created loan product deferred income mapping is "Deferred Income Asset"

  @TestRailId:C132379
  Scenario: Verify deferred income mapping - UC2: buy down fee product accepts an Asset GL
    When Admin creates a buy down fee loan product with deferred income mapped to "ASSET"
    Then The created loan product deferred income mapping is "Deferred Income Asset"

  @TestRailId:C132380
  Scenario: Verify deferred income mapping - UC3: charge amortization product accepts an Asset GL
    When Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | deferredIncomeAccountType |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | ASSET                     |
    Then The created loan product deferred income mapping is "Deferred Income Asset"

  @TestRailId:C132381
  Scenario: Verify deferred income mapping - UC4: capitalized income product still accepts a Liability GL
    When Admin creates a capitalized income loan product with deferred income mapped to "LIABILITY"
    Then The created loan product deferred income mapping is "Deferred Capitalized Income"

  @TestRailId:C132382
  Scenario: Verify deferred income mapping - UC5: Income GL is rejected for deferred income mapping
    Then Creating a capitalized income loan product with deferred income mapped to "INCOME" results an error:
      | httpCode | errorMessage                                              |
      | 403      | error.msg.deferredIncomeLiabilityAccountId.invalid.account.type |

  @TestRailId:C132383
  Scenario: Verify deferred income mapping - UC6: product update without changing the deferred income mapping keeps the Liability account
    When Admin creates a capitalized income loan product with deferred income mapped to "LIABILITY"
    And Admin updates the created loan product description without changing the deferred income mapping
    And Admin updates the created loan product deferred income mapping to "LIABILITY"
    Then The created loan product deferred income mapping is "Deferred Capitalized Income"

  @TestRailId:C132384
  Scenario: Verify deferred income mapping - UC7: deferred income mapping can be changed from Liability to Asset
    When Admin creates a capitalized income loan product with deferred income mapped to "LIABILITY"
    And Admin updates the created loan product deferred income mapping to "ASSET"
    Then The created loan product deferred income mapping is "Deferred Income Asset"

  @TestRailId:C132385
  Scenario: Verify deferred income mapping - UC8: capitalized income journal entries post to the mapped Asset account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a capitalized income loan product with deferred income mapped to "ASSET"
    And Admin creates a client with random data
    And Admin creates a progressive loan on the created loan product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "900" EUR transaction amount
    And Admin adds capitalized income with "AUTOPAY" payment type to the loan on "01 January 2026" with "100" EUR transaction amount
    Then Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "01 January 2026" which has the following Journal entries:
      | Type  | Account code | Account name          | Debit | Credit |
      | ASSET | 112601       | Loans Receivable      | 100.0 |        |
      | ASSET | 112610       | Deferred Income Asset |       | 100.0  |

  @TestRailId:C132386
  Scenario: Verify deferred income mapping - UC9: buy down fee journal entries post to the mapped Asset account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a buy down fee loan product with deferred income mapped to "ASSET"
    And Admin creates a client with random data
    And Admin creates a progressive loan on the created loan product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds buy down fee with "AUTOPAY" payment type to the loan on "01 January 2026" with "50" EUR transaction amount
    Then Loan Transactions tab has a "BUY_DOWN_FEE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name          | Debit | Credit |
      | EXPENSE | 450280       | Buy Down Expense      | 50.0  |        |
      | ASSET   | 112610       | Deferred Income Asset |       | 50.0   |

  @TestRailId:C132387
  Scenario: Verify deferred income mapping - UC10: deferred charge journal entries post to the mapped Asset account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | deferredIncomeAccountType |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | ASSET                     |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type  | Account code | Account name            | Debit | Credit |
      | ASSET | 112603       | Interest/Fee Receivable | 10.0  |        |
      | ASSET | 112610       | Deferred Income Asset   |       | 10.0   |

  @TestRailId:C132388
  Scenario: Verify deferred income mapping - UC11: remapping Liability to Asset keeps historical journal entries on the old account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a capitalized income loan product with deferred income mapped to "LIABILITY"
    And Admin creates a client with random data
    And Admin creates a progressive loan on the created loan product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "850" EUR transaction amount
    And Admin adds capitalized income with "AUTOPAY" payment type to the loan on "01 January 2026" with "100" EUR transaction amount
    Then Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                 | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable             | 100.0 |        |
      | LIABILITY | 145024       | Deferred Capitalized Income  |       | 100.0  |
    When Admin updates the created loan product deferred income mapping to "ASSET"
    And Admin sets the business date to "02 January 2026"
    And Admin adds capitalized income with "AUTOPAY" payment type to the loan on "02 January 2026" with "50" EUR transaction amount
    Then Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                 | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable             | 100.0 |        |
      | LIABILITY | 145024       | Deferred Capitalized Income  |       | 100.0  |
    And Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "02 January 2026" which has the following Journal entries:
      | Type  | Account code | Account name          | Debit | Credit |
      | ASSET | 112601       | Loans Receivable      | 50.0  |        |
      | ASSET | 112610       | Deferred Income Asset |       | 50.0   |
    And The created loan product deferred income mapping is "Deferred Income Asset"

  @TestRailId:C132389
  Scenario: Verify deferred income mapping - UC12: Expense GL is rejected for deferred income mapping
    Then Creating a capitalized income loan product with deferred income mapped to "EXPENSE" results an error:
      | httpCode | errorMessage                                                    |
      | 403      | error.msg.deferredIncomeLiabilityAccountId.invalid.account.type |

  @TestRailId:C132390
  Scenario: Verify deferred income mapping - UC13: updating the deferred income mapping to an Income GL is rejected
    When Admin creates a capitalized income loan product with deferred income mapped to "LIABILITY"
    Then Updating the created loan product deferred income mapping to "INCOME" results an error:
      | httpCode | errorMessage                                                    |
      | 403      | error.msg.deferredIncomeLiabilityAccountId.invalid.account.type |
    And The created loan product deferred income mapping is "Deferred Capitalized Income"

  @TestRailId:C132391
  Scenario: Verify deferred income mapping - UC14: remapping Asset to Liability keeps historical journal entries on the old account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a capitalized income loan product with deferred income mapped to "ASSET"
    And Admin creates a client with random data
    And Admin creates a progressive loan on the created loan product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "850" EUR transaction amount
    And Admin adds capitalized income with "AUTOPAY" payment type to the loan on "01 January 2026" with "100" EUR transaction amount
    Then Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "01 January 2026" which has the following Journal entries:
      | Type  | Account code | Account name          | Debit | Credit |
      | ASSET | 112601       | Loans Receivable      | 100.0 |        |
      | ASSET | 112610       | Deferred Income Asset |       | 100.0  |
    When Admin updates the created loan product deferred income mapping to "LIABILITY"
    And Admin sets the business date to "02 January 2026"
    And Admin adds capitalized income with "AUTOPAY" payment type to the loan on "02 January 2026" with "50" EUR transaction amount
    Then Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "01 January 2026" which has the following Journal entries:
      | Type  | Account code | Account name          | Debit | Credit |
      | ASSET | 112601       | Loans Receivable      | 100.0 |        |
      | ASSET | 112610       | Deferred Income Asset |       | 100.0  |
    And Loan Transactions tab has a "CAPITALIZED_INCOME" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            | 50.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 50.0   |
    And The created loan product deferred income mapping is "Deferred Capitalized Income"

  @TestRailId:C132392
  Scenario: Verify deferred income mapping - UC15: buy down fee amortization journal entries post to the mapped Asset account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a buy down fee loan product with deferred income mapped to "ASSET"
    And Admin creates a client with random data
    And Admin creates a progressive loan on the created loan product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds buy down fee with "AUTOPAY" payment type to the loan on "01 January 2026" with "50" EUR transaction amount
    Then Loan Transactions tab has a "BUY_DOWN_FEE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name          | Debit | Credit |
      | EXPENSE | 450280       | Buy Down Expense      | 50.0  |        |
      | ASSET   | 112610       | Deferred Income Asset |       | 50.0   |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "BUY_DOWN_FEE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name          | Debit | Credit |
      | INCOME | 450281       | Income From Buy Down  |       | 1.67   |
      | ASSET  | 112610       | Deferred Income Asset | 1.67  |        |
