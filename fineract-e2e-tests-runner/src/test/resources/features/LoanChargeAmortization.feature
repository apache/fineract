@LoanChargeAmortizationFeature
Feature: Charge amortization configuration on the loan charge

  @TestRailId:C127968
  Scenario: Verify loan charge amortization configuration - UC1: configuration is copied onto the loan charge and frozen
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and adds the amortized charge
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    When Admin updates the amortization configuration of the charge to:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    Then The charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | EFFECTIVE_RATE              | FEE                    |
    And The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |

  @TestRailId:C127969
  Scenario: Verify loan charge amortization configuration - UC2: amortized charge cannot be added to a loan whose product has the flag disabled
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    Then Adding the amortized charge to a new Loan with the charge amortization product results an error:
      | httpCode | errorMessage                                                              |
      | 403      | can be added only to a loan whose product has charge amortization enabled |

  @TestRailId:C127970
  Scenario: Verify loan charge amortization configuration - UC3: non-amortized charge can still be added when the flag is disabled
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and adds the amortized charge
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |

  @TestRailId:C127971
  Scenario: Verify loan charge amortization configuration - UC4: modify loan application does not revalidate existing loan charges against an updated charge definition
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and adds the amortized charge
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |
    When Admin updates the amortization configuration of the charge to:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  |                             |                        |
    And Admin modifies the loan resending its existing charges
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |

  @TestRailId:C127972
  Scenario: Verify loan charge amortization configuration - UC5: modify loan application keeps the frozen configuration when the charge definition is switched back to NONE
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and adds the amortized charge
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    When Admin updates the amortization configuration of the charge to:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |
    Then The charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |
    When Admin modifies the loan resending its existing charges
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |

  @TestRailId:C127973
  Scenario: Verify loan charge amortization configuration - UC6: default calculation and income types are copied onto the loan charge
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and adds the amortized charge
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |

  @TestRailId:C127974
  Scenario: Verify loan charge amortization configuration - UC7: amortized charge in the loan application is copied and validated against the flag
    When Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge in the loan application
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    When Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    Then Creating a new Loan with charge amortization product and the amortized charge in the loan application results an error:
      | httpCode | errorMessage                                                              |
      | 400      | can be added only to a loan whose product has charge amortization enabled |

  @TestRailId:C127975
  Scenario: Verify loan charge amortization configuration - UC8: amortized charge can be added to a disbursed loan and stays frozen
    When Admin sets the business date to "01 January 2024"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2024"
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin disburses the loan on "01 January 2024" with "100" EUR transaction amount
    And Admin adds the amortized charge to the loan on "15 January 2024"
    Then The loan charge has the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 30               | FLAT                        | INTEREST               |

  @TestRailId:C128016
  Scenario: Verify Deferred Charge creation - UC1: amortized disbursement fee creates Deferred Charge on disbursement date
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
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 10.0 |           | 10.0   | 10.0 |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 10.0 | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128017
  Scenario: Verify Deferred Charge creation - UC2: amortized specified due date charge due on the business date creates Deferred Charge on the due date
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
    # --- Add amortized charge due on the business date ---
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at      | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date  | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128018
  Scenario: Verify Deferred Charge creation - UC3: amortized tranche disbursement fee creates one Deferred Charge per tranche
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
    # --- First tranche disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at       | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Tranche Disbursement | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Second tranche disbursement ---
    When Admin sets the business date to "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "500" EUR transaction amount
    Then Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 500.0           |               |          | 10.0 |           | 10.0   | 10.0 |            |      |             |
      |    |      | 15 January 2026  |           | 500.0           |               |          | 10.0 |           | 10.0   | 10.0 |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 20.0 | 0.0       | 1020.0 | 20.0 | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
      | 15 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 15 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 15 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "15 January 2026"
    # --- Undo last disbursal ---
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |

  @TestRailId:C128019
  Scenario: Verify Deferred Charge creation - UC4: amortized specified due date charge from the loan application creates Deferred Charge on disbursement, undo and re-disburse
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized specified due date charge due on "01 January 2026" submitted on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Undo disbursement ---
    When Admin successfully undo disbursal
    Then Loan status will be "APPROVED"
    And Loan Transactions tab has none transaction
    # --- Disbursement again ---
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128020
  Scenario: Verify Deferred Charge creation - UC5: no Deferred Charge is created for an amortized specified due date charge with a future due date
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
    # --- Add amortized charge with a future due date ---
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 15 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128021
  Scenario: Verify Deferred Charge creation - UC6: undo disbursement removes the Deferred Charge transactions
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
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # --- Undo disbursement ---
    When Admin successfully undo disbursal
    Then Loan status will be "APPROVED"
    And Loan Transactions tab has none transaction

  @TestRailId:C128022
  Scenario: Verify Deferred Charge creation - UC7: non-amortized charge does not create a Deferred Charge
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 10.0 |           | 10.0   | 10.0 |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 10.0 | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404007       | Fee Income                |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128023
  Scenario: Verify Deferred Charge creation - UC8: non-amortized specified due date charge of a cumulative upfront accrual loan is still accrued on disbursement
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule  | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | CUMULATIVE       | ACCRUAL_UPFRONT | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized specified due date charge due on "15 January 2026" submitted on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Accrual                             | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "ACCRUAL" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 10.0  |        |
      | INCOME | 404007       | Fee Income              |       | 10.0   |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128024
  Scenario: Verify Deferred Charge creation - UC9: undo last disbursal of a same-day tranche reverses only the Deferred Charge of that tranche
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- First tranche disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    # --- Second tranche disbursement on the same day ---
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # --- Undo last disbursal ---
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |

  @TestRailId:C128025
  Scenario: Verify Deferred Charge creation - UC10: undo last disbursal keeps the Deferred Charge of a specified due date charge added after the last tranche
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "10 January 2026" with principal "2000"
    And Admin successfully approves the loan on "01 January 2026" with "2000" amount and expected disbursement date on "01 January 2026"
    # --- First tranche disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    # --- Second tranche disbursement ---
    When Admin sets the business date to "10 January 2026"
    And Admin successfully disburse the loan on "10 January 2026" with "1000" EUR transaction amount
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    # --- Add amortized charge due on the business date ---
    And Admin adds the amortized charge to the loan with due date "10 January 2026"
    # --- Undo last disbursal ---
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 10 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  @TestRailId:C128026
  Scenario: Verify Deferred Charge creation - UC11: amortized specified due date charge added before disbursement creates Deferred Charge on disbursement
    When Admin sets the business date to "10 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    # --- Add amortized charge before disbursement ---
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    Then Loan Transactions tab has none transaction
    When Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "05 January 2026"
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "10 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128027
  Scenario: Verify Deferred Charge creation - UC12: backdated amortized specified due date charge creates Deferred Charge on its due date
    When Admin sets the business date to "10 January 2026"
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
    # --- Add backdated amortized charge ---
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "05 January 2026"
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "10 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C128028
  Scenario: Verify Deferred Charge creation - UC13: no Deferred Charge is created for an amortized specified due date charge waived before its due date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "20 January 2026" with principal "2000"
    And Admin successfully approves the loan on "01 January 2026" with "2000" amount and expected disbursement date on "01 January 2026"
    # --- First tranche disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    # --- Add amortized charge with a future due date ---
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    # --- Waive charge before its due date ---
    And Admin waives the added amortized charge
    # --- Second tranche disbursement ---
    When Admin sets the business date to "20 January 2026"
    And Admin successfully disburse the loan on "20 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Waive loan charges                  | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 20 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 2000.0       | false    |
      | 20 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 20 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 2000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "20 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "20 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # Waive before Deferred Charge: Accrual unrecognized split → Fees 0, no journal entries.
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has no Journal entries

  @TestRailId:C128029
  Scenario: Verify Deferred Charge creation - UC14: amortized disbursement fee over a number of days creates Deferred Charge for the full charge amount
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 15               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128030
  Scenario: Verify Deferred Charge creation - UC15: two amortized specified due date charges create one Deferred Charge each on their own due dates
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
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    # --- Add first backdated amortized charge ---
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    # --- Add second backdated amortized charge ---
    And Admin adds the amortized charge to the loan with due date "02 January 2026"
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "02 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128031
  Scenario: Verify Deferred Charge creation - UC16: amortized disbursement fee on a product without accounting creates Deferred Charge without journal entries
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | NONE           | true                     | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has no Journal entries
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has no Journal entries
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128032
  Scenario: Verify Deferred Charge creation - UC17: undo disbursement and disburse on a later date creates the Deferred Charge on the new disbursement date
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
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # --- Undo disbursement ---
    When Admin successfully undo disbursal
    Then Loan status will be "APPROVED"
    And Loan Transactions tab has none transaction
    # --- Disbursement on a later date ---
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully disburse the loan on "05 January 2026" with "1000" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 05 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "05 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "05 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128033
  Scenario: Verify Deferred Charge creation - UC18: no future-dated Deferred Charge is created while the business date stays before the due date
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
    # --- Disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    # --- Add amortized charge with a future due date ---
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    # --- Closing the loan ---
    When Loan Pay-off is made on "10 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |

  @TestRailId:C128034
  Scenario: Verify undo last disbursal without amortization - UC19: same-day tranche undo keeps the first tranche repayment and reverses the undone tranche repayment
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- First tranche disbursement ---
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    # --- Second tranche disbursement on the same day ---
    And Admin successfully disburse the loan on "01 January 2026" with "500" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404007       | Fee Income                |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
      | INCOME    | 404007       | Fee Income                |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # --- Undo last disbursal ---
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 500.0        | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404007       | Fee Income                |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |

  @TestRailId:C132152
  Scenario: Verify accrual exclusion for amortized charges - UC1: amortized specified due date charge is excluded from periodic accrual
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan has 0.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    # No Accrual exists for the amortized fee; repayment must not credit Fee Income for it either.
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 1000.0 |
      | ASSET     | 112603       | Interest/Fee Receivable   |        | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 1010.0 |        |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132153
  Scenario: Verify accrual exclusion for amortized charges - UC2: non-amortized specified due date charge on a charge-amortization product is still accrued
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 02 January 2026  | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 02 January 2026  | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Repayment        | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132154
  Scenario: Verify accrual exclusion for amortized charges - UC3: amortized specified due date charge is excluded from accrual activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "31 January 2026"
    And Admin adds the amortized charge to the loan on "31 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "31 January 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 20.0 | 0.0       | 1020.0 | 0.0  | 0.0        | 0.0  | 1020.0      |
    When Admin sets the business date to "01 February 2026"
    And Admin runs the Accrual Activity Posting job
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 31 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 31 January 2026  | Accrual Activity | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "31 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Customer makes "AUTOPAY" repayment on "01 February 2026" with 1020 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 31 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 31 January 2026  | Accrual Activity             | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 31 January 2026  | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 01 February 2026 | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 01 February 2026 | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "31 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132155
  Scenario: Verify accrual exclusion for amortized charges - UC4: amortized charge moved by an equal amortization re-age is excluded from accrual activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin adds the amortized charge to the loan on "15 January 2026"
    When Admin sets the business date to "20 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date            | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026 |                 | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 19   | 20 January 2026 | 20 January 2026 | 1000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 40   | 01 March 2026   |                 | 666.66          | 333.34        | 0.0      | 3.33 | 0.0       | 336.67 | 0.0  | 0.0        | 0.0  | 336.67      |
      | 3  | 31   | 01 April 2026   |                 | 333.32          | 333.34        | 0.0      | 3.33 | 0.0       | 336.67 | 0.0  | 0.0        | 0.0  | 336.67      |
      | 4  | 30   | 01 May 2026     |                 | 0.0             | 333.32        | 0.0      | 3.34 | 0.0       | 336.66 | 0.0  | 0.0        | 0.0  | 336.66      |
    When Admin sets the business date to "02 March 2026"
    And Admin runs the Accrual Activity Posting job
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age           | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Customer makes "AUTOPAY" repayment on "02 March 2026" with 1010 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age                       | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 March 2026    | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 March 2026    | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132156
  Scenario: Verify accrual exclusion for amortized charges - UC5: only the non-amortized fee moved by an equal amortization re-age is in accrual activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin adds the amortized charge to the loan on "15 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "20 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    When Admin sets the business date to "02 March 2026"
    And Admin runs the Accrual Activity Posting job
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age           | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 01 March 2026    | Accrual Activity | 3.34   | 0.0       | 0.0      | 3.34 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Customer makes "AUTOPAY" repayment on "02 March 2026" with 1020 EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age                       | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 01 March 2026    | Accrual Activity             | 3.34   | 0.0       | 0.0      | 3.34 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 March 2026    | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual Activity             | 6.66   | 0.0       | 0.0      | 6.66 | 0.0       | 0.0          |
      | 02 March 2026    | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132157
  Scenario: Verify accrual exclusion for amortized charges - UC6: partial payment of amortized fee before re-age keeps non-amortized fee in accrual activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin adds the amortized charge to the loan on "15 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 January 2026" due date and 10 EUR transaction amount
    When Customer makes "AUTOPAY" repayment on "15 January 2026" with 4 EUR transaction amount
    When Admin sets the business date to "20 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    When Admin sets the business date to "02 March 2026"
    And Admin runs the Accrual Activity Posting job
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan has 10.0 total Accruals
    When Customer makes "AUTOPAY" repayment on "02 March 2026" with 1016 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132158
  Scenario: Verify accrual exclusion for amortized charges - UC7: amortized specified due date charge is not accrued on charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    And Admin does charge-off the loan on "02 January 2026"
    Then Loan marked as charged-off on "02 January 2026"
    Then Loan has 0.0 total Accruals
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 0.67   | 0.0       | 0.0      | 0.67 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 9.33   | 0.0       | 0.0      | 9.33 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  @TestRailId:C132159
  Scenario: Verify accrual exclusion for amortized charges - UC8: non-amortized specified due date charge is accrued before charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    And Admin does charge-off the loan on "02 January 2026"
    Then Loan marked as charged-off on "02 January 2026"
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 02 January 2026  | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Charge-off       | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |

  @TestRailId:C132160
  Scenario: Verify accrual exclusion for amortized charges - UC9: unpaid amortized fee is not accrued on foreclosure
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    When Admin sets the business date to "03 January 2026"
    When Admin forecloses the loan on "03 January 2026"
    Then Loan has 0.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 03 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
      | 03 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 1000.0 |
      | ASSET     | 112603       | Interest/Fee Receivable   |        | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 1010.0 |        |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132161
  Scenario: Verify accrual exclusion for amortized charges - UC10: foreclosure accrues unpaid non-amortized fee once when amortized fee was already paid
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan has 10.0 total Accruals
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 10 EUR transaction amount
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Charges tab has a given charge with the following data:
      | Name        | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee  | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Admin sets the business date to "03 January 2026"
    When Admin forecloses the loan on "03 January 2026"
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Repayment                    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       |
      | 03 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
      | 03 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132162
  Scenario: Verify accrual exclusion for amortized charges - UC11: foreclosure accrues only the non-amortized fee when both fees are unpaid
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    When Admin forecloses the loan on "02 January 2026"
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 January 2026  | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 02 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    # Accrual Fee Income is only the non-amortized 10; amortized fee is not recognized as Fee Income here.
    And Loan Transactions tab has a "ACCRUAL" transaction with date "02 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 10.0  |        |
      | INCOME | 404007       | Fee Income              |       | 10.0   |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 1000.0 |
      | ASSET     | 112603       | Interest/Fee Receivable   |        | 20.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 1020.0 |        |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132163
  Scenario: Verify accrual exclusion for amortized charges - UC12: mid-period foreclosure accrues the current non-amortized installment fee slice
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NONE                   |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin adds "LOAN_INSTALLMENT_FEE_FLAT" installment charge with 10 amount
    When Admin sets the business date to "15 January 2026"
    When Admin forecloses the loan on "15 January 2026"
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 15 January 2026  | Repayment        | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "ACCRUAL" transaction with date "15 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 10.0  |        |
      | INCOME | 404007       | Fee Income              |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132164
  Scenario: Verify accrual exclusion for amortized charges - UC13: foreclosure after re-age accrues the full non-amortized fee and closes the loan
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin adds the amortized charge to the loan on "15 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "20 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date            | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026 |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 19   | 20 January 2026 | 20 January 2026 | 1000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 40   | 01 March 2026   |                 | 666.67          | 333.33        | 0.0      | 6.67 | 0.0       | 340.0 | 0.0  | 0.0        | 0.0  | 340.0       |
      | 3  | 31   | 01 April 2026   |                 | 333.34          | 333.33        | 0.0      | 6.67 | 0.0       | 340.0 | 0.0  | 0.0        | 0.0  | 340.0       |
      | 4  | 30   | 01 May 2026     |                 | 0.0             | 333.34        | 0.0      | 6.66 | 0.0       | 340.0 | 0.0  | 0.0        | 0.0  | 340.0       |
    When Admin sets the business date to "02 March 2026"
    When Admin forecloses the loan on "02 March 2026"
    # Specified-due-date slices after re-age stay in foreclosure detail; Accrual takes only the non-amortized 10.
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age                       | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 March 2026    | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 02 March 2026    | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "ACCRUAL" transaction with date "02 March 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 10.0  |        |
      | INCOME | 404007       | Fee Income              |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132175
  Scenario: Verify accrual exclusion for amortized charges - UC13b: foreclosure after re-age with accrual activity keeps amortized fee out of activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin adds the amortized charge to the loan on "15 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "20 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    # Same open schedule as UC5: equal-amort spreads each 10 fee across 3 periods (~3.33/3.33/3.34). Activity job on
    # 02 March posts only the non-amortized share of the 01 March installment (3.34).
    When Admin sets the business date to "02 March 2026"
    And Admin runs the Accrual Activity Posting job
    And Admin runs the Add Periodic Accrual Transactions job
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age           | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 01 March 2026    | Accrual Activity | 3.34   | 0.0       | 0.0      | 3.34 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    # Closure Accrual Activity posts the remaining non-amortized fee (10 - 3.34 = 6.66), same split as UC5 after
    # repayment. Accrual fee stays 10 (non-amortized only); repayment still collects both fees (20).
    When Admin forecloses the loan on "02 March 2026"
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age                       | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 01 March 2026    | Accrual Activity             | 3.34   | 0.0       | 0.0      | 3.34 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 02 March 2026    | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 02 March 2026    | Accrual Activity             | 6.66   | 0.0       | 0.0      | 6.66 | 0.0       | 0.0          |
      | 02 March 2026    | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "ACCRUAL" transaction with date "02 March 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 10.0  |        |
      | INCOME | 404007       | Fee Income              |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132176
  Scenario: Verify accrual exclusion for amortized charges - UC13c: foreclosure that accelerates a re-aged schedule keeps every amortized fee slice out of accrual activity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableAccrualActivityPosting |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true                         |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin adds the amortized charge to the loan on "15 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "20 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2026 | 3                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    # Foreclosure on 25 January accelerates the 20 Jan - 01 Mar installment and carries the slices of the two later
    # re-aged installments onto it: it holds three slices of each fee. Accrual Activity subtracts all amortized slices
    # (20 - 10), so only the non-amortized fee is recognized.
    When Admin sets the business date to "25 January 2026"
    When Admin forecloses the loan on "25 January 2026"
    Then Loan has 10.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 20 January 2026  | Re-age                       | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 25 January 2026  | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          |
      | 25 January 2026  | Accrual                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 25 January 2026  | Accrual Activity             | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 25 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "ACCRUAL" transaction with date "25 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable | 10.0  |        |
      | INCOME | 404007       | Fee Income              |       | 10.0   |
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132165
  Scenario: Verify accrual exclusion for amortized charges - UC14: amortized disbursement fee is excluded from upfront accrual
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule  | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_UPFRONT | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement ---
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan has 0.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132166
  Scenario: Verify accrual exclusion for amortized charges - UC15: amortized specified due date charge is excluded from upfront accrual
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule  | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_UPFRONT | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized specified due date charge due on "01 January 2026" submitted on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    # --- Disbursement: upfront accrual must not accrue the amortized charge ---
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan has 0.0 total Accruals
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "01 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132167
  Scenario: Verify accrual exclusion for amortized charges - UC16: waiving an amortized charge creates no Accrual
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin disburses the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 January 2026" due date and 10 EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs the Add Periodic Accrual Transactions job
    # Only the non-amortized snooze fee is accrued
    Then Loan has 10.0 total Accruals
    # --- Waive both charges: no new accrual-type transaction may appear, only the Waive rows ---
    When Admin waives the added amortized charge
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Admin waives the last unpaid "LOAN_SNOOZE_FEE" type charge which is due on "01 January 2026"
    Then Loan Transactions tab has the following new accrual data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance |
      | 02 January 2026  | Accrual          | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Charges tab has a given charge with the following data:
      | Name       | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    # --- Repayment ---
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    Then Loan has 0.0 overpaid amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    # Waive already moved deferred liability; closure must not release unrecognized as fee income
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Accrual            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132179
  Scenario: Verify Deferred Charge amortization - UC1: daily COB creates one Deferred Charge Amortization for a disbursement fee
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
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132180
  Scenario: Verify Deferred Charge amortization - UC2: FULL_LOAN_TERM disbursement fee is amortized against current maturity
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
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.33   | 0.0       | 0.0      | 0.33 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.33  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.33   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132181
  Scenario: Verify Deferred Charge amortization - UC3: NUMBER_OF_DAYS window longer than maturity is capped at maturity
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 100              | FLAT                        | FEE                    |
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
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.33  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.33   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132182
  Scenario: Verify Deferred Charge amortization - UC4: two amortized charges produce one amortization transaction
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 1.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
      | INCOME    | 404000       | Interest Income             |       | 1.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1020 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132183
  Scenario: Verify Deferred Charge amortization - UC5: two FEE charges in the same direction produce one amortization with summed fee portion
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1020 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132184
  Scenario: Verify Deferred Charge amortization - UC6: re-running COB for the same business date creates no second amortization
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
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0   |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132185
  Scenario: Verify Deferred Charge amortization - UC7: product flag disabled creates no amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404007       | Fee Income                |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132186
  Scenario: Verify Deferred Charge amortization - UC8: future specified due date is created and amortized on due-date COB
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
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "05 January 2026"
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 05 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "06 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132187
  Scenario: Verify Deferred Charge amortization - UC9: backdated specified due date is catch-up amortized on next COB
    When Admin sets the business date to "05 January 2026"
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "06 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132188
  Scenario: Verify Deferred Charge amortization - UC10: lengthening maturity keeps recognized FEE and the next COB books remaining days
    # After the 5-day window is lengthened, already recognized FEE stays. The next COB spreads the remaining 4.00 over
    # the days left and also amortizes a second FEE charge due that day. No AM_ADJ is posted for the lengthening.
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate  | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026  | 31 January 2026  |                  |                 |            |                 |
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "04 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement)     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.15   | 0.0       | 0.0      | 1.15 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.15 |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.15  |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "04 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement       |                 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
      |      | false     | Specified due date | 04 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "05 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132189
  Scenario: Verify Deferred Charge amortization - UC11: undo last tranche after amortization adjusts only the undone charge
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "TRANCHE_DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | multiDisburse |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true          |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on "01 January 2026" and "15 January 2026" with principal "2000"
    And Admin successfully approves the loan on "01 January 2026" with "2000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 15 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 2000.0       | false    |
      | 15 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 15 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 2000.0       | false    |
      | 15 January 2026  | Deferred Charge Amortization        | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 11.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 11.0   |
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement)     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 15 January 2026  | Deferred Charge Amortization            | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
      | 16 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 11.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 11.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0   |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "16 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at       | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Tranche Disbursement | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Loan Pay-off is made on "16 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132190
  Scenario: Verify Deferred Charge amortization - UC12: lengthening maturity keeps recognized FEE and books INTEREST on the new charge
    # Same setup as UC10 but the second charge recognizes INTEREST income. Lengthening does not claw back FEE.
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate  | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026  | 31 January 2026  |                  |                 |            |                 |
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
    And Admin adds the amortized charge to the loan with due date "04 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement)     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.15   | 0.0       | 1.0      | 0.15 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "04 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement       |                 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
      |      | false     | Specified due date | 04 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "05 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132191
  Scenario: Verify Deferred Charge amortization - UC13: enabled product without amortized charges creates no transaction
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132192
  Scenario: Verify Deferred Charge amortization - UC14: EFFECTIVE_RATE balance is skipped by the COB step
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
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Disbursement   |           | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132193
  Scenario: Verify Deferred Charge amortization - UC15: single COB catch-up recognizes all days since disbursement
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
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"
    When Customer makes "AUTOPAY" repayment on "06 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132194
  Scenario: Verify Deferred Charge amortization - UC16: no amortization after the NUMBER_OF_DAYS window ends
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 2                | FLAT                        | FEE                    |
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
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    When Customer makes "AUTOPAY" repayment on "04 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132222
  Scenario: Verify Deferred Charge journal entries - UC1: charge adjustment of an amortized charge debits deferred income and keeps the credit allocation
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    # --- Charge adjustment ---
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132223
  Scenario: Verify Deferred Charge journal entries - UC2: charge adjustment of a non-amortized charge keeps today's journal entries
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 January 2026" due date and 10 EUR transaction amount
    # --- Charge adjustment ---
    When Admin makes a charge adjustment for the last "LOAN_SNOOZE_FEE" type charge which is due on "01 January 2026" with 4 EUR transaction amount and externalId ""
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 4.0    |
      | INCOME | 404007       | Fee Income              | 4.0   |        |
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132224
  Scenario: Verify Deferred Charge journal entries - UC3: charge adjustment of an amortized charge with accounting rule NONE posts no journal entries
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | NONE           | true                     | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    # --- Charge adjustment ---
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has no Journal entries
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "01 January 2026" which has no Journal entries
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132225
  Scenario: Verify Deferred Charge closure release - UC1: pay-off releases remaining deferred income on the closed date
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
    When Admin sets the business date to "03 January 2026"
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 9.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132226
  Scenario: Verify Deferred Charge closure release - UC2: overpayment releases remaining deferred income on the overpaid date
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
    When Admin sets the business date to "03 January 2026"
    And Customer makes "AUTOPAY" repayment on "03 January 2026" with 1100 EUR transaction amount
    Then Loan status will be "OVERPAID"
    And Loan has 100.0 overpaid amount
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 9.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132227
  Scenario: Verify Deferred Charge closure release - UC3: write-off releases remaining deferred income to Losses written off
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
    When Admin sets the business date to "03 January 2026"
    And Admin does write-off the loan on "03 January 2026"
    Then Loan status will be "CLOSED_WRITTEN_OFF"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | EXPENSE   | e4           | Written off                 |       | 9.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132228
  Scenario: Verify Deferred Charge closure release - UC4: reopen after pay-off keeps the closure amortization without clawback on the next COB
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
    When Admin sets the business date to "03 January 2026"
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    When Customer undo "1"th "Repayment" transaction made on "03 January 2026"
    Then Loan status will be "ACTIVE"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Deferred Charge Amortization        | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132229
  Scenario: Verify Deferred Charge closure release - UC5: product without charge amortization creates no deferred amortization on pay-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132230
  Scenario: Verify Deferred Charge closure release - UC6: NONE accounting still creates closure amortization without journal entries
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | NONE           | true                     | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has no Journal entries

  @TestRailId:C132231
  Scenario: Verify Deferred Charge closure release - UC7: pay-off on disbursement day releases the full deferred amount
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
    # --- Closing the loan ---
    When Loan Pay-off is made on "01 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"

  @TestRailId:C132232
  Scenario: Verify Deferred Charge closure release - UC8: pay-off after the amortization window creates no release transaction
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 2                | FLAT                        | FEE                    |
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
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    # --- Closing the loan ---
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132233
  Scenario: Verify Deferred Charge closure release - UC9: INTEREST income type is released to Interest income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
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
    # --- Closing the loan ---
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 1.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 9.0    | 0.0       | 9.0      | 0.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 9.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132234
  Scenario: Verify Deferred Charge closure release - UC10: two amortized charges release in one combined transaction on pay-off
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    # --- Closing the loan ---
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees  | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0   | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0   | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                    | 1020.0 | 1000.0    | 0.0      | 20.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 18.0   | 0.0       | 0.0      | 18.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 18.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 18.0   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132262
  Scenario: Verify Deferred Charge closure release - UC11: command=close within arrears tolerance releases remaining deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | inArrearsTolerance |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | 5                  |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 999 EUR transaction amount
    And Admin closes the loan on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "02 January 2026"

  @TestRailId:C132235
  Scenario: Verify Deferred Charge charge-off release - UC1: charge-off after partial COB creates catch-up and release to charge-off expense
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "REPAYMENT_AT_DISBURSEMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "03 January 2026"

  @TestRailId:C132236
  Scenario: Verify Deferred Charge charge-off release - UC2: fraud charge-off credits charge-off fraud expense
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
    Then Admin can successfully set Fraud flag to the loan
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable           |        | 1000.0 |
      | EXPENSE | 744037       | Credit Loss/Bad Debt-Fraud | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744037       | Credit Loss/Bad Debt-Fraud  |       | 7.0    |

  @TestRailId:C132237
  Scenario: Verify Deferred Charge charge-off release - UC3: undo charge-off reverses release and next COB continues amortization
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |
    And Admin does a charge-off undo the loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement)     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |

  @TestRailId:C132238
  Scenario: Verify Deferred Charge charge-off release - UC4: product without charge amortization creates no deferred amortization on charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin does charge-off the loan on "02 January 2026"
    Then Loan marked as charged-off on "02 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "02 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |

  @TestRailId:C132239
  Scenario: Verify Deferred Charge charge-off release - UC5: NONE accounting still creates charge-off amortization without journal entries
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | NONE           | true                     | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has no Journal entries
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has no Journal entries

  @TestRailId:C132240
  Scenario: Verify Deferred Charge charge-off release - UC6: charge-off with FRAUD reason credits the reason-mapped expense GL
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan with reason "FRAUD" on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name               | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable           |        | 1000.0 |
      | EXPENSE | 744037       | Credit Loss/Bad Debt-Fraud | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744037       | Credit Loss/Bad Debt-Fraud  |       | 7.0    |

  @TestRailId:C132241
  Scenario: Verify Deferred Charge charge-off release - UC7: INTEREST income type catch-up credits interest income and release credits charge-off expense
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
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
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 1.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 2.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 7.0      | 0.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |

  @TestRailId:C132242
  Scenario: Verify Deferred Charge charge-off release - UC8: FEE and INTEREST charges combine into one release amortization credited to charge-off expense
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 1.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 4.0    | 0.0       | 2.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 14.0   | 0.0       | 7.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 20.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 20.0   |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | INCOME    | 404000       | Interest Income             |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 14.0  |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 14.0   |

  @TestRailId:C132243
  Scenario: Verify Deferred Charge charge-off release - UC9: charge-off creates Deferred Charge for a not-yet-due specified-due-date fee and expenses it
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
    And Admin adds the amortized charge to the loan with due date "10 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 10.0   |

  @TestRailId:C132244
  Scenario: Verify Deferred Charge charge-off release - UC10: undo charge-off then COB creates Deferred Charge for the fee that fell due while charged off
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
    And Admin adds the amortized charge to the loan with due date "10 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    And Admin does a charge-off undo the loan
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | true     |
      | 10 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 11 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "11 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |

  @TestRailId:C132245
  Scenario: Verify Deferred Charge charge-off release - UC11: fee due on the charge-off date is deferred and released before COB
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
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 9.0    |

  @TestRailId:C132246
  Scenario: Verify Deferred Charge charge-off release - UC12: backdated charge-off reverses Deferred Charge created after the charge-off date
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
    And Admin adds the amortized charge to the loan with due date "10 January 2026"
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 10 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |

  @TestRailId:C132247
  Scenario: Verify Deferred Charge charge-off release - UC13: undo after backdated charge-off recreates Deferred Charge on the next COB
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
    And Admin adds the amortized charge to the loan with due date "10 January 2026"
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    And Admin does a charge-off undo the loan
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | true     |
      | 10 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 11 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "11 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |

  @TestRailId:C132248
  Scenario: Verify Deferred Charge charge-off release - UC14: charge-off after the deferred balance is fully recognized creates no release transaction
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
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "12 January 2026"
    Then Loan marked as charged-off on "12 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 10 January 2026  | Deferred Charge Amortization        | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 12 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "12 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |

  @TestRailId:C132249
  Scenario: Verify Deferred Charge charge-off release - UC15: undo charge-off then second charge-off re-releases the restored balance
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    # --- Undo charge-off ---
    And Admin does a charge-off undo the loan
    # --- Second charge-off ---
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
      | ASSET   | 112601       | Loans Receivable     | 1000.0 |        |
      | EXPENSE | 744007       | Credit Loss/Bad Debt |        | 1000.0 |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |

  @TestRailId:C132250
  Scenario: Verify Deferred Charge charge-off release - UC16: release amortization is linked to the charge-off with RELATED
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    Then In Loan Transactions the "7"th Transaction has relationship type=RELATED with the "6"th Transaction

  @TestRailId:C132273
  Scenario: Verify Deferred Charge charge-off release - UC17: backdated charge-off with amortization partly recognized before the charge-off date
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
    # --- Backdated charge-off ---
    When Admin sets the business date to "06 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "05 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 5.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"

  @TestRailId:C132274
  Scenario: Verify Deferred Charge charge-off release - UC18: backdated charge-off after the deferred balance is fully recognized reverse-replays the amortization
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
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    # --- Backdated charge-off ---
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "05 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable     |        | 1000.0 |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 1000.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 5.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "05 January 2026"

  @TestRailId:C132275
  Scenario: Verify Deferred Charge charge-off release - UC19: undo after reverse-replayed backdated charge-off restores amortization on the next COB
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
    When Admin sets the business date to "11 January 2026"
    And Admin runs inline COB job for Loan
    # --- Backdated charge-off reverses the amortization dated after 05 January ---
    When Admin sets the business date to "12 January 2026"
    And Admin does charge-off the loan on "05 January 2026"
    Then Loan marked as charged-off on "05 January 2026"
    # --- Undo charge-off reverses the release ---
    When Admin does a charge-off undo the loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |
    # --- Next COB recognizes the restored balance as fee income ---
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 11 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "11 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |

  @TestRailId:C132276
  Scenario: Verify Deferred Charge charge-off release - UC20: undo after a backdated repayment reverse-replays the charge-off reverses the release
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
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    # --- Backdated repayment reverse-replays the charge-off ---
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 100 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    | false    |
      | 02 January 2026  | Repayment                           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 900.0        | false    | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    | false    |
      | 03 January 2026  | Charge-off                          | 900.0  | 900.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | true     |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "03 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name         | Debit | Credit |
      | ASSET   | 112601       | Loans Receivable     |       | 900.0  |
      | EXPENSE | 744007       | Credit Loss/Bad Debt | 900.0 |        |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |
    # --- Undo charge-off: the release is linked to the replaced charge-off and must still be reversed ---
    When Admin does a charge-off undo the loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    | false    |
      | 02 January 2026  | Repayment                           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 900.0        | false    | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    | false    |
      | 03 January 2026  | Charge-off                          | 900.0  | 900.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     | true     |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement)     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                               | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 900.0        | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 900.0  | 900.0     | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |

  @TestRailId:C132285
  Scenario: Verify Deferred Charge lifecycle - UC1: waive after amortization posts AM_ADJ on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    # --- First COB amortization ---
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "01 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    # --- Waive ---
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    # --- Next COB posts AM_ADJ ---
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Customer makes "AUTOPAY" repayment on "03 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132286
  Scenario: Verify Deferred Charge lifecycle - UC2: day-1 waive creates no deferred amortization on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132287
  Scenario: Verify Deferred Charge lifecycle - UC3: charge adjustment after amortization posts AM_ADJ on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 10.0 | 10.0        | 0.0  | 1000.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 10.0 | 10.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer makes "AUTOPAY" repayment on "03 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132288
  Scenario: Verify Deferred Charge lifecycle - UC4: undo waive restores amortization on later COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Admin makes waive undone for charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132289
  Scenario: Verify Deferred Charge lifecycle - UC5: reverse charge adjustment restores amortization on later COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Customer undo "1"th "Charge Adjustment" transaction made on "01 January 2026"
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 10.0 | 0.0       | 1010.0 | 0.0  | 0.0        | 0.0  | 1010.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge   | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Charge Adjustment | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Charge Adjustment            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132290
  Scenario: Verify Deferred Charge lifecycle - UC6: waive then pay-off posts AM_ADJ on closure and reopen keeps it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 0.0    | 10.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    When Customer undo "1"th "Repayment" transaction made on "02 January 2026"
    Then Loan status will be "ACTIVE"
    # Pay-off already reversed the over-recognized income when the loan closed after the waive.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Admin sets the business date to "03 January 2026"
    And Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132291
  Scenario: Verify Deferred Charge lifecycle - UC7: DOWN_PAYMENT undo last after amortization posts AM_ADJ for the undone tranche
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
    Then Loan status will be "ACTIVE"
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "01 January 2026"
    When Admin sets the business date to "15 January 2026"
    And Admin successfully disburse the loan on "15 January 2026" with "500" EUR transaction amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Disbursement     | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    |
      | 15 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 15 January 2026  | Down Payment     | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Disbursement                 | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 875.0        | false    |
      | 15 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 15 January 2026  | Down Payment                 | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 15 January 2026  | Deferred Charge Amortization | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 11.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 11.0   |
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                            | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Deferred Charge Amortization            | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
      | 16 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "16 January 2026"
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  @TestRailId:C132292
  Scenario: Verify Deferred Charge lifecycle - UC8: DOWN_PAYMENT charge adjustment after amortization posts AM_ADJ on the next COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DOWN_PAYMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | enableDownPayment |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true              |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Down Payment   | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge  | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment     | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                 | 260.0  | 250.0     | 0.0      | 10.0 | 0.0       | 750.0        | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    # Paid DOWN_PAYMENT fee: amortized adjust still debits deferred income; credit follows allocation to Loans Receivable.
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"
    When Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132293
  Scenario: Verify Deferred Charge lifecycle - UC9: partial charge adjustment after amortization continues recognition without AM_ADJ
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 4.0  | 0.0    | 6.0         |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.56  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.56   |
    When Customer makes "AUTOPAY" repayment on "03 January 2026" with 1006 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132294
  Scenario: Verify Deferred Charge lifecycle - UC10: non-amortized charge waive creates no deferred amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 January 2026" due date and 10 EUR transaction amount
    When Admin waives the last unpaid "LOAN_SNOOZE_FEE" type charge which is due on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    # Non-amortized fee not yet accrued: waive amount sits in unrecognized income (Fees column stays 0).
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132295
  Scenario: Verify Deferred Charge lifecycle - UC11: after waive AM_ADJ the next COB does not recognize further deferred income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin waives the added amortized charge
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Customer makes "AUTOPAY" repayment on "04 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132296
  Scenario: Verify Deferred Charge lifecycle - UC12: charge adjustment then pay-off posts AM_ADJ on closure and reopen keeps it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    When Customer undo "1"th "Repayment" transaction made on "02 January 2026"
    Then Loan status will be "ACTIVE"
    # Pay-off already reversed the over-recognized income when the loan closed after the charge adjustment.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    When Admin sets the business date to "03 January 2026"
    And Loan Pay-off is made on "03 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132297
  Scenario: Verify Deferred Charge lifecycle - UC13: waive after catch-up amortization uses due date and posts AM_ADJ for all recognized income
    # Waive API dates the transaction to the charge due date (not business date), so after multi-day catch-up
    # the ADJUSTMENT is from window start and next COB claws back the full already-amortized amount.
    When Admin sets the business date to "05 January 2026"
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    # Waive is dated to due date (01 Jan) but created after catch-up AM — assert by type/date, creation order in tab.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 06 January 2026  | Deferred Charge Amortization Adjustment | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 5.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 5.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "06 January 2026"
    When Customer makes "AUTOPAY" repayment on "07 January 2026" with 1000 EUR transaction amount
    Then Loan has 0.0 outstanding amount
    And Loan has 0.0 overpaid amount
    And Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132298
  Scenario: Verify Deferred Charge lifecycle - UC14: charge adjustment on a rewound business date mid-window posts AM_ADJ for over-recognized income
    # Charge adjustment always uses business date. After catch-up AM, rewind business date into the amortization
    # window, adjust fully, then advance COB — FLAT segments from the adjustment date claw back already recognized income.
    When Admin sets the business date to "05 January 2026"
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 5.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 5.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "06 January 2026"
    When Loan Pay-off is made on "07 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132299
  Scenario: Verify Deferred Charge lifecycle - UC15: waive after COB then pay-off without reopen posts AM_ADJ on closure
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
    When Admin waives the added amortized charge
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"

  @TestRailId:C132300
  Scenario: Verify Deferred Charge lifecycle - UC16: charge adjustment on a closed loan posts AM_ADJ for over-recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 9.0    |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    # On a closed loan the charge adjustment credits Overpayment rather than fee receivable.
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | l1           | Overpayment account         |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 4.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "02 January 2026"

  @TestRailId:C132301
  Scenario: Verify Deferred Charge lifecycle - UC17: waive then undo waive then pay-off keeps total deferred income at full amount
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin waives the added amortized charge
    When Admin makes waive undone for charge
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    # Undoing the waive restores the fee outstanding, so pay-off includes that fee.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132302
  Scenario: Verify Deferred Charge lifecycle - UC18: undo waive after AM_ADJ restores further amortization on later COB
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin waives the added amortized charge
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    When Admin makes waive undone for charge
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 3.0    |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132303
  Scenario: Verify Deferred Charge lifecycle - UC19: DOWN_PAYMENT second tranche COB then charge adjustment then undo last reverses the charge adjustment
    # Undo last reverses the tranche's DOWN_PAYMENT fee, so its charge adjustment is reversed with it (journals reversed);
    # deferred liability nets to zero: +10 deferral, -1 amortization, -10/+10 adjustment and its reversal, -10 deferral reversal, +1 AM_ADJ.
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
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 11.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 11.0   |
    When Admin makes a charge adjustment for the amortized charge due on "15 January 2026" with 10 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable            |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin successfully undo last disbursal
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "16 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "16 January 2026"
    # Reversed CHARGE_ADJUSTMENT (and the undone tranche) are not listed; the row count proves the adjustment is gone.
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 500.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Down Payment                            | 135.0  | 125.0     | 0.0      | 10.0 | 0.0       | 375.0        | false    |
      | 15 January 2026  | Deferred Charge Amortization            | 11.0   | 0.0       | 0.0      | 11.0 | 0.0       | 0.0          | false    |
      | 16 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132304
  Scenario: Verify Deferred Charge lifecycle - UC20: change charge adjustment amount and date then COB posts AM_ADJ for over-recognized income
    # Partial adjust, revert, then full adjust dated earlier in the window so the next COB reverses over-recognized income.
    When Admin sets the business date to "05 January 2026"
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 5.0    |
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin reverts the charge adjustment which was raised on "06 January 2026" with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 5.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 5.0    |
    And LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on "06 January 2026"
    When Loan Pay-off is made on "07 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132305
  Scenario: Verify Deferred Charge lifecycle - UC21: due-date waive while charged off is pre-charge-off in the ledger
    # Existing waive dating (due date) is unchanged. Dated before charge-off → reverse-replay CO without fee; normal
    # amortized waive JE clears receivable; RELATED release is reversed on replay (not re-released for a waived charge).
    # COB does not run while charged off, so the waive itself posts AM_ADJ for income recognized before charge-off,
    # dated on the charge-off date and RELATED to the charge-off.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    When Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 3.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.0    |

  @TestRailId:C132306
  Scenario: Verify Deferred Charge lifecycle - UC22: charge adjustment after charge-off debits fee income and credits fee charge-off
    # Same debit account as non-amortized charged-off charge adjustment (Fee Income), credit Fee Charge Off; P&L nets to zero.
    # Closure on a charged-off loan must not recalculate AM/AM_ADJ (shouldReleaseOnClosure + closure skip; repayment asserts no AM_ADJ).
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin makes a charge adjustment for the added amortized charge with 7 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 7.0  | 0.0    | 3.0         |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name   | Debit | Credit |
      | INCOME | 404007       | Fee Income     | 7.0   |        |
      | INCOME | 404008       | Fee Charge Off |       | 7.0    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "04 January 2026" with 1003 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge Adjustment            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Repayment                    | 1003.0 | 1000.0    | 0.0      | 3.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132307
  Scenario: Verify Deferred Charge lifecycle - UC23: due-date waive while charged off then undo charge-off does not resume amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin waives the added amortized charge
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Admin does a charge-off undo the loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    # Due-date waive → CO reverse-replay without fee; RELATED release reversed on replay (hidden). The waive posts AM_ADJ
    # RELATED to the charge-off, so undo reverses it (hidden); the catch-up COB on undo then claws back the same fee
    # income (AM_ADJ dated 02 January) and does not recognize further deferred income.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |

  @TestRailId:C132308
  Scenario: Verify Deferred Charge lifecycle - UC24: waive dated on the charge-off date clears the fee dropped from the replayed charge-off
    # The waive reverse-replays the charge-off without the fee (1010 -> 1000), so the waive itself clears the fee receivable
    # and the deferred liability, and claws back the income recognized before the charge-off.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 1.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 1.0    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "04 January 2026" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132309
  Scenario: Verify Deferred Charge lifecycle - UC25: waive on the charge-off date, undo charge-off, undo waive resumes amortization of the restored charge only
    # Undo charge-off is allowed only after the second waive replays the charge-off and makes it the last user transaction.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    When Admin waives the amortized charge due on "03 January 2026"
    And Admin waives the amortized charge due on "01 January 2026"
    # The second waive replays the charge-off again: the AM_ADJ of the first waive is reversed and posted again.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    When Admin does a charge-off undo the loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    # Both charges are waived: COB claws back the recognized 4 and recognizes nothing further.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Deferred Charge Amortization Adjustment | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
    When Admin undoes the charge waive dated "03 January 2026"
    And Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "06 January 2026" with 1010 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    # Only the restored charge is recognized: 4 - 4 + 3 + 7 = 10.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 04 January 2026  | Deferred Charge Amortization Adjustment | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Repayment                               | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132310
  Scenario: Verify Deferred Charge lifecycle - UC26: amortized charge deleted on a pending loan creates no Deferred Charge on disbursement
    # Deleting a loan charge is only allowed while the loan is submitted and pending approval, so no deferred
    # balance can exist yet; disbursement afterwards must not create a Deferred Charge for the deleted charge.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    # --- Charge delete while pending ---
    And Admin adds the amortized charge to the loan on "05 January 2026"
    When Admin deletes the added amortized charge
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan status will be "ACTIVE"
    And Loan Repayment schedule has 1 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |           | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 31 January 2026  |           | 0.0             | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 0.0  | 0.0        | 0.0  | 1000.0      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Loan Pay-off is made on "01 January 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C132328
  Scenario: Verify Deferred Charge lifecycle - UC27: charge-off releases the paid part of a partly paid and then waived charge
    # Fee 10: 4 paid and 6 waived, so 4 is recognized in total: 1.2 until the charge-off date and 2.8 released on charge-off.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 4 EUR transaction amount
    And Admin waives the added amortized charge
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.2    | 0.0       | 0.0      | 1.2  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.8    | 0.0       | 0.0      | 2.8  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.2   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.2    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.8   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 2.8    |
    # Undo charge-off puts the paid part back to unrecognized, so amortization continues up to 4.
    When Admin does a charge-off undo the loan
    And Customer makes "AUTOPAY" repayment on "03 January 2026" with 1000 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.2    | 0.0       | 0.0      | 1.2  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 03 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.8    | 0.0       | 0.0      | 2.8  | 0.0       | 0.0          | false    |

  @TestRailId:C132329
  Scenario: Verify Deferred Charge lifecycle - UC28: charge-off replay releases the amount of a charge adjustment made after the charge-off
    # The charge adjustment after the charge-off debits fee income, so the replayed charge-off must release its amount again.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin makes a charge adjustment for the amortized charge due on "01 January 2026" with 7 EUR transaction amount
    # The waive of the other charge replays the charge-off: 7 is released again for the adjusted charge.
    And Admin waives the amortized charge due on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge Adjustment                       | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 1000.0       | false    |
    # The rest of the adjusted charge is waived: 7 is recognized in total, 2.1 until the charge-off date and 4.9 released.
    When Admin waives the amortized charge due on "01 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1007.0 | 1000.0    | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 0.9    | 0.0       | 0.0      | 0.9  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 4.9    | 0.0       | 0.0      | 4.9  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge Adjustment                       | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 1000.0       | false    |

  @TestRailId:C132330
  Scenario: Verify Deferred Charge lifecycle - UC29: change of a charge adjustment made before the charge-off settles the deferred income again
    # The adjustment grows from 4 to 6 after the charge-off, so 4 is recognized in total: 1.67 until the charge-off date and 2.33 released.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan on "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.11   | 0.0       | 0.0      | 2.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1006.0 | 1000.0    | 0.0      | 6.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin changes the charge adjustment which was raised on "02 January 2026" with 4 EUR transaction amount to 6 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Charge Adjustment                       | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.11   | 0.0       | 0.0      | 2.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1004.0 | 1000.0    | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.33   | 0.0       | 0.0      | 2.33 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 0.44   | 0.0       | 0.0      | 0.44 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 0.44   |
      | INCOME    | 404007       | Fee Income                  | 0.44  |        |

  @TestRailId:C132331
  Scenario: Verify Deferred Charge lifecycle - UC30: charge-off replay with accounting rule NONE releases the deferred income again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | NONE           | true                     | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 100 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 100.0  | 90.0      | 0.0      | 10.0 | 0.0       | 910.0        | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 910.0  | 910.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132332
  Scenario: Verify Deferred Charge lifecycle - UC31: waive on a charged-off loan with adjusted and waived amounts above the fee does not release deferred income
    # The charge adjustment is allocated to principal, so the full fee is still outstanding and can be waived.
    # Deferred liability: +10 deferral, -7 adjustment, -1.44 amortization, -10 waive, +8.44 AM_ADJ = 0.
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | principalBeforeFee |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true               |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 7 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge Adjustment                       | 7.0    | 7.0       | 0.0      | 0.0  | 0.0       | 993.0        | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 1.44   | 0.0       | 0.0      | 1.44 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 993.0  | 993.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 8.44   | 0.0       | 0.0      | 8.44 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 8.44   |
      | INCOME    | 404007       | Fee Income                  | 8.44  |        |

  @TestRailId:C132333
  Scenario: Verify Deferred Charge lifecycle - UC32: charge adjustment on the due date before COB defers the charge first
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
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge   | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge Adjustment | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |

  @TestRailId:C132334
  Scenario: Verify Deferred Charge lifecycle - UC33: charge adjustment before the due date moves to deferred income when the charge is deferred
    # Before the due date there is no deferred income, so the adjustment debits fee income. The deferral posts it again.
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
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name            | Debit | Credit |
      | INCOME | 404007       | Fee Income              | 4.0   |        |
      | ASSET  | 112603       | Interest/Fee Receivable |       | 4.0    |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 0.6    | 0.0       | 0.0      | 0.6  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
      | ASSET     | 112603       | Interest/Fee Receivable     | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 4.0    |
    # --- The replayed charge adjustment stays on deferred income ---
    And Customer makes "AUTOPAY" repayment on "01 January 2026" with 8 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment                    | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 2.0       | 0.0      | 2.0  | 0.0       | 998.0        | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 0.6    | 0.0       | 0.0      | 0.6  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 2.0    |

  @TestRailId:C132335
  Scenario: Verify Deferred Charge lifecycle - UC34: replay of a charge adjustment made on the charge-off date before the charge-off stays on deferred income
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 8 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Charge Adjustment            | 4.0    | 2.0       | 0.0      | 2.0  | 0.0       | 998.0        | false    |
      | 03 January 2026  | Deferred Charge Amortization | 2.5    | 0.0       | 0.0      | 2.5  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 998.0  | 998.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.5    | 0.0       | 0.0      | 3.5  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | ASSET     | 112601       | Loans Receivable            |       | 2.0    |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 2.0    |

  @TestRailId:C132336
  Scenario: Verify Deferred Charge lifecycle - UC35: backdated repayment that leaves nothing to charge off reverses the release and recognizes the income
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 1010 EUR transaction amount
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 7.0    |

  @TestRailId:C132337
  Scenario: Verify Deferred Charge lifecycle - UC36: waive that leaves nothing to charge off reverses the release and the recognized income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | principalBeforeFee |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | true               |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 1000 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin waives the added amortized charge
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization Adjustment | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                               | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 3.0    |
      | INCOME    | 404007       | Fee Income                  | 3.0   |        |

  @TestRailId:C132338
  Scenario: Verify Deferred Charge lifecycle - UC37: reversal of a charge adjustment made before the charge-off recognizes the missing fee income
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin reverts the charge adjustment which was raised on "02 January 2026" with 4 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 03 January 2026  | Deferred Charge Amortization | 2.11   | 0.0       | 0.0      | 2.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 0.89   | 0.0       | 0.0      | 0.89 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 3 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.11  |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.11   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.89  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.89   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 7.0    |

  @TestRailId:C132339
  Scenario: Verify Deferred Charge lifecycle - UC38: waive after a charge-off that accelerates the maturity uses the amortization window before the charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge | chargeOffBehaviour  |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        | ACCELERATE_MATURITY |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "02 January 2026"
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 4 EUR transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Repayment                               | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.8    | 0.0       | 0.0      | 2.8  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 1.8    | 0.0       | 0.0      | 1.8  | 0.0       | 0.0          | false    |

  @TestRailId:C132340
  Scenario: Verify Deferred Charge lifecycle - UC39: charge adjustment above the charged-off amount debits fee income in full
    # Recognized 3 + charged off -3 + adjusted 10 = 10.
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    And Loan Transactions tab has a "CHARGE_ADJUSTMENT" transaction with date "04 January 2026" which has the following Journal entries:
      | Type   | Account code | Account name   | Debit | Credit |
      | INCOME | 404007       | Fee Income     | 10.0  |        |
      | INCOME | 404008       | Fee Charge Off |       | 10.0   |
    # --- The replayed charge-off keeps the release ---
    And Customer makes "AUTOPAY" repayment on "02 January 2026" with 2 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                    | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                   | 1008.0 | 1000.0    | 0.0      | 8.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge Adjustment            | 10.0   | 2.0       | 0.0      | 8.0  | 0.0       | 998.0        | false    |

  @TestRailId:C132311
  Scenario: Verify Deferred Charge sale release - UC1: sale to external owner releases remaining deferred income on the settlement date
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    Then Asset externalization response has the correct Loan ID, transferExternalId
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status  | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-02     | 1                  | PENDING | 2026-01-01    | 2026-01-02  | SALE             |
      | 2026-01-02     | 1                  | ACTIVE  | 2026-01-03    | 9999-12-31  | SALE             |
    And Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 8.0    |
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "02 January 2026"
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132312
  Scenario: Verify Deferred Charge sale release - UC2: next COB after sale does not claw back the sale release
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132313
  Scenario: Verify Deferred Charge sale release - UC3: buyback after sale does not reverse the sale release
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | buyback          | 2026-01-03     |                    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132314
  Scenario: Verify Deferred Charge sale release - UC4: pay-off after sale creates no second remainder release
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132315
  Scenario: Verify Deferred Charge sale release - UC5: INTEREST income type remainder is credited to Interest income
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | INTEREST               |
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
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | INCOME    | 404000       | Interest Income             |       | 8.0    |
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132316
  Scenario: Verify Deferred Charge sale release - UC6: two amortized charges release in one combined transaction on sale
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 16.0   | 0.0       | 0.0      | 16.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 16.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 16.0   |
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132317
  Scenario: Verify Deferred Charge sale release - UC7: product without charge amortization creates no deferred amortization on sale
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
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
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132318
  Scenario: Verify Deferred Charge sale release - UC8: pending sale is declined after pay-off and creates no sale remainder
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-03     | 1                  |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status   | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-03     | 1                  | PENDING  | 2026-01-01    | 2026-01-02  | SALE             |
      | 2026-01-03     | 1                  | DECLINED | 2026-01-02    | 2026-01-02  | SALE             |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132319
  Scenario: Verify Deferred Charge sale release - UC9: owner-to-owner sale does not release an already recognized remainder again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin set external asset owner loan product attribute "SETTLEMENT_MODEL" value "DEFAULT_SETTLEMENT" for the charge amortization loan product
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-03     | 1                  |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 8.0    |
    And Loan transaction of type "DEFERRED_CHARGE_AMORTIZATION" on "02 January 2026" has journal entries with external asset owner "none"
    When Loan Pay-off is made on "04 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132320
  Scenario: Verify Deferred Charge sale release - UC10: intermediate-to-final sale releases a charge deferred under the intermediate owner
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin set external asset owner loan product attribute "SETTLEMENT_MODEL" value "DELAYED_SETTLEMENT" for the charge amortization loan product
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | intermediarySale | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status               | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-02     | 1                  | PENDING_INTERMEDIATE | 2026-01-01    | 2026-01-02  | INTERMEDIARYSALE |
      | 2026-01-02     | 1                  | ACTIVE_INTERMEDIATE  | 2026-01-03    | 9999-12-31  | INTERMEDIARYSALE |
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-04     | 1                  |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 4 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status               | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-02     | 1                  | PENDING_INTERMEDIATE | 2026-01-01    | 2026-01-02  | INTERMEDIARYSALE |
      | 2026-01-02     | 1                  | ACTIVE_INTERMEDIATE  | 2026-01-03    | 2026-01-04  | INTERMEDIARYSALE |
      | 2026-01-04     | 1                  | PENDING              | 2026-01-04    | 2026-01-04  | SALE             |
      | 2026-01-04     | 1                  | ACTIVE               | 2026-01-05    | 9999-12-31  | SALE             |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 8.0    | 0.0       | 0.0      | 8.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 1.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 1.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 8.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 8.0    |
    And The previous asset external owner has the following OWNER Journal entries:
      | glAccountType | glAccountCode | glAccountName               | entryType | amount |
      | LIABILITY     | 145024        | Deferred Capitalized Income | DEBIT     | 1.00   |
      | INCOME        | 404007        | Fee Income                  | CREDIT    | 1.00   |
      | LIABILITY     | 145024        | Deferred Capitalized Income | DEBIT     | 8.00   |
      | INCOME        | 404007        | Fee Income                  | CREDIT    | 8.00   |
    When Loan Pay-off is made on "05 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132321
  Scenario: Verify Deferred Charge sale release - UC11: waived amortized charge remainder is not released as fee income on sale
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Admin waives the added amortized charge
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "01 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    When Loan Pay-off is made on "04 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132322
  Scenario: Verify Deferred Charge sale release - UC12: partial payment then waive before sale recognizes only the non-waived amount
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    And Customer makes "AUTOPAY" repayment on "01 January 2026" with 4 EUR transaction amount
    And Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 4.0  | 0.0    | 6.0         |
    And Admin waives the added amortized charge
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 01 January 2026 | Flat             | 10.0 | 4.0  | 6.0    | 0.0         |
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment                    | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Waive loan charges           | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization | 0.8    | 0.0       | 0.0      | 0.8  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 3.2    | 0.0       | 0.0      | 3.2  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "02 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.8   |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.8    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 3.2   |        |
      | INCOME    | 404007       | Fee Income                  |       | 3.2    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment                    | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Waive loan charges           | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization | 0.8    | 0.0       | 0.0      | 0.8  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 3.2    | 0.0       | 0.0      | 3.2  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132323
  Scenario: Verify Deferred Charge sale release - UC13: undo charge-off on a sold loan re-releases the remainder on the undo date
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-05     | 1                  |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 0.0          | false    |
    When Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Admin does a charge-off undo the loan
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 06 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 7.0    |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 06 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "07 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132324
  Scenario: Verify Deferred Charge sale release - UC14: cancelling a pending sale on the settlement date does not release the remainder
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    # --- Cancel the pending sale on its settlement date ---
    When Admin sets the business date to "02 January 2026"
    When Admin send "cancel" command on "SALE" transaction
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId, ignore transactionExternalId and contain the following data:
      | settlementDate | purchasePriceRatio | status    | effectiveFrom | effectiveTo |
      | 2026-01-02     | 1                  | PENDING   | 2026-01-01    | 2026-01-02  |
      | 2026-01-02     | 1                  | CANCELLED | 2026-01-01    | 2026-01-02  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Repayment                           | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132325
  Scenario: Verify Deferred Charge sale release - UC15: sale of a charged-off loan does not release the remainder released at charge-off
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
    # --- Charge-off ---
    When Admin sets the business date to "03 January 2026"
    When Admin does charge-off the loan on "03 January 2026"
    Then Loan marked as charged-off on "03 January 2026"
    # --- Sale of the charged-off loan ---
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-05     | 1                  |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status  | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-05     | 1                  | PENDING | 2026-01-03    | 2026-01-05  | SALE             |
      | 2026-01-05     | 1                  | ACTIVE  | 2026-01-06    | 9999-12-31  | SALE             |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |

  @TestRailId:C132326
  Scenario: Verify Deferred Charge sale release - UC16: specified due date fee due on the settlement date is deferred and released at sale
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
    # --- Add amortized charge with due date on the future settlement date ---
    And Admin adds the amortized charge to the loan with due date "02 January 2026"
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    Then Asset externalization response has the correct Loan ID, transferExternalId
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status  | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-02     | 1                  | PENDING | 2026-01-01    | 2026-01-02  | SALE             |
      | 2026-01-02     | 1                  | ACTIVE  | 2026-01-03    | 9999-12-31  | SALE             |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization | 9.0    | 0.0       | 0.0      | 9.0  | 0.0       | 0.0          | false    |
    And LoanDeferredChargeTransactionCreatedBusinessEvent is created on "02 January 2026"
    And LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on "02 January 2026"
    When Loan Pay-off is made on "03 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132327
  Scenario: Verify Deferred Charge sale release - UC17: amortized charge added after the sale keeps daily COB amortization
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    Then Asset externalization response has the correct Loan ID, transferExternalId
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status  | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-02     | 1                  | PENDING | 2026-01-01    | 2026-01-02  | SALE             |
      | 2026-01-02     | 1                  | ACTIVE  | 2026-01-03    | 9999-12-31  | SALE             |
    # --- Add amortized charge after the sale settled ---
    And Admin adds the amortized charge to the loan with due date "04 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "06 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132341
  Scenario: Verify Deferred Charge sale release - UC18: undo charge-off on a sold loan keeps daily COB amortization for a charge added after the sale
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    # --- Add amortized charge after the sale settled ---
    And Admin adds the amortized charge to the loan with due date "04 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    When Admin does charge-off the loan on "06 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Charge-off                              | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization            | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Admin does a charge-off undo the loan
    # The charge was not part of the sale, so the undo does not release its remainder.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Charge-off                              | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | true     |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 04 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 06 January 2026  | Charge-off                              | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | true     |
      | 07 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "08 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132342
  Scenario: Verify Deferred Charge sale release - UC19: undo charge adjustment after the sale releases the restored income on the undo date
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
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-03     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    # The sale recognizes only the amount that is not adjusted.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
    When Customer undo "1"th "Charge Adjustment" transaction made on "02 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
    # --- Next COB does not reverse the release ---
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization            | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "05 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132343
  Scenario: Verify Deferred Charge sale release - UC20: undo waive after the sale releases the restored income on the undo date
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
    And Admin waives the added amortized charge
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-02     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    When Admin undoes the charge waive dated "01 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 03 January 2026  | Deferred Charge Amortization            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | true     |
      | 03 January 2026  | Deferred Charge Amortization            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "04 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132344
  Scenario: Verify Deferred Charge sale release - UC21: charge-off replay on a sold loan keeps the income that the sale released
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
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-03     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    # The sale recognizes only the amount that is not adjusted.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
    And Admin does charge-off the loan on "04 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge-off                              | 1006.0 | 1000.0    | 0.0      | 6.0  | 0.0       | 0.0          | false    |
    # The backdated repayment replays the charge-off. The sale income stays fee income.
    When Admin sets the business date to "05 January 2026"
    And Customer makes "AUTOPAY" repayment on "03 January 2026" with 100 EUR transaction amount and check external owner
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Repayment                               | 100.0  | 94.0      | 0.0      | 6.0  | 0.0       | 906.0        | false    |
      | 04 January 2026  | Charge-off                              | 906.0  | 906.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    # Only the income above the changed adjustment is reversed.
    And Admin changes the charge adjustment which was raised on "02 January 2026" with 4 EUR transaction amount to 6 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Repayment                               | 100.0  | 96.0      | 0.0      | 4.0  | 0.0       | 904.0        | false    |
      | 04 January 2026  | Charge-off                              | 904.0  | 904.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization Adjustment | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 2.0    |
      | INCOME    | 404007       | Fee Income                  | 2.0   |        |

  @TestRailId:C132345
  Scenario: Verify Deferred Charge sale release - UC22: charge-off and later sale on the same date use the charge-off date target when the charge adjustment changes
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
    When Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-03     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    # The charge-off released the remaining income, thus the sale on the same date releases nothing.
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | false    |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Charge-off                              | 1006.0 | 1000.0    | 0.0      | 6.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 3.89   | 0.0       | 0.0      | 3.89 | 0.0       | 0.0          | false    |
    # Income recognized above the new charge-off date target is reversed, because no sale released it.
    When Admin sets the business date to "05 January 2026"
    And Admin changes the charge adjustment which was raised on "02 January 2026" with 4 EUR transaction amount to 6 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Deferred Charge Amortization            | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 4.0    | 0.0       | 0.0      | 4.0  | 0.0       | 1000.0       | true     |
      | 02 January 2026  | Deferred Charge Amortization            | 0.56   | 0.0       | 0.0      | 0.56 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 0.55   | 0.0       | 0.0      | 0.55 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Charge Adjustment                       | 6.0    | 0.0       | 0.0      | 6.0  | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Charge-off                              | 1004.0 | 1000.0    | 0.0      | 4.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization Adjustment | 0.44   | 0.0       | 0.0      | 0.44 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization            | 2.33   | 0.0       | 0.0      | 2.33 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 0.44   |
      | INCOME    | 404007       | Fee Income                  | 0.44  |        |

  @TestRailId:C132369
  Scenario: Verify Deferred Charge schedule change - UC1: charge-off with accelerate maturity keeps daily catch-up and releases the remainder as charged-off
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
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    And Admin does charge-off the loan on "04 January 2026"
    Then Loan marked as charged-off on "04 January 2026"
    And Loan has the following maturity data:
      | actualMaturityDate | expectedMaturityDate |
      | 04 January 2026    | 04 January 2026      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 9.56   | 0.0       | 0.0      | 9.56 | 0.0       | 0.0          | false    |
    Then In Loan Transactions the "9"th Transaction has relationship type=RELATED with the "8"th Transaction
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 0.11  |        |
      | INCOME    | 404007       | Fee Income                  |       | 0.11   |
      | LIABILITY | 145024       | Deferred Capitalized Income | 9.56  |        |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt        |       | 9.56   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.44       | 0.0          | 9.56       | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Charge-off                          | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 9.56   | 0.0       | 0.0      | 9.56 | 0.0       | 0.0          | false    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.44       | 0.0          | 9.56       | FULL_LOAN_TERM | FLAT            | FEE        |

  @TestRailId:C132370
  Scenario: Verify Deferred Charge schedule change - UC2: reschedule lengthens maturity and the next COB spreads remaining FLAT income over the days left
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026 |                  |                 |            |                 |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.15   | 0.0       | 0.0      | 0.15 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132371
  Scenario: Verify Deferred Charge schedule change - UC3: re-age that extends maturity keeps recognized income and the next COB books remaining days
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
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Re-age                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.08   | 0.0       | 0.0      | 0.08 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132372
  Scenario: Verify Deferred Charge schedule change - UC4: re-amortize posts no amortization on the event day and the next COB continues the window
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product and the amortized charge on "01 January 2026" with principal "1000" with 3 repayments every 5 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "12 January 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a Loan re-amortization transaction on current business date
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 11 January 2026  | Deferred Charge Amortization        | 7.33   | 0.0       | 0.0      | 7.33 | 0.0       | 0.0          | false    |
      | 12 January 2026  | Re-amortize                         | 666.66 | 666.66    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "13 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 11 January 2026  | Deferred Charge Amortization        | 7.33   | 0.0       | 0.0      | 7.33 | 0.0       | 0.0          | false    |
      | 12 January 2026  | Re-amortize                         | 666.66 | 666.66    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 12 January 2026  | Deferred Charge Amortization        | 0.67   | 0.0       | 0.0      | 0.67 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "13 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132373
  Scenario: Verify Deferred Charge schedule change - UC5: NUMBER_OF_DAYS window stays unchanged when maturity is extended past the stored end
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 31 January 2026    | 02 January 2026 | 15 February 2026 |                  |                 |            |                 |
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 1.0    | 0.0       | 0.0      | 1.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "03 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132374
  Scenario: Verify Deferred Charge schedule change - UC6: a specified due date charge after maturity does not change the FULL_LOAN_TERM window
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
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 10               | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "10 April 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132375
  Scenario: Verify Deferred Charge schedule change - UC7: undo re-age restores the window and the next COB spreads remaining income over the days left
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
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Re-age                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 04 January 2026  | Deferred Charge Amortization        | 0.08   | 0.0       | 0.0      | 0.08 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132376
  Scenario: Verify Deferred Charge schedule change - UC8: reschedule on a loan without charge amortization posts no deferred-charge amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000"
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 31 January 2026    | 01 January 2026 | 15 February 2026 |                  |                 |            |                 |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Loan Pay-off is made on "02 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify contract termination catch-up amortizes through the termination date and releases the remainder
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
    Then Loan status will be "ACTIVE"
    And Loan has sub status "Contract Termination"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo contract termination reverses only the related release and the next COB continues daily amortization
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
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 05 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo contract termination then second termination keeps only the second release active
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
    And Admin successfully terminates loan contract on "04 January 2026"
    Then Loan status will be "ACTIVE"
    And Loan has sub status "Contract Termination"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 04 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 2.0    | 0.0       | 0.0      | 2.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has 2 a "DEFERRED_CHARGE_AMORTIZATION" transactions with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
      | LIABILITY | 145024       | Deferred Capitalized Income | 2.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 2.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo contract termination on a sold loan releases the restored income on the undo date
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
    When Admin makes asset externalization request by Loan ID with unique ownerExternalId, system-generated transferExternalId and the following data:
      | Transaction type | settlementDate | purchasePriceRatio |
      | sale             | 2026-01-05     | 1                  |
    When Admin sets the business date to "03 January 2026"
    And Admin successfully terminates loan contract on "03 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Fetching Asset externalization details by loan id gives numberOfElements: 2 with correct ownerExternalId and the following data:
      | settlementDate | purchasePriceRatio | status  | effectiveFrom | effectiveTo | Transaction type |
      | 2026-01-05     | 1                  | PENDING | 2026-01-01    | 2026-01-05  | SALE             |
      | 2026-01-05     | 1                  | ACTIVE  | 2026-01-06    | 9999-12-31  | SALE             |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    And Admin successfully undoes loan contract termination
    Then Loan status will be "ACTIVE"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 06 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 7.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 7.0    |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 3.0    | 0.0       | 0.0      | 3.0  | 0.0       | 0.0          | false    |
      | 03 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
      | 06 January 2026  | Deferred Charge Amortization        | 7.0    | 0.0       | 0.0      | 7.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "07 January 2026" with transfer external owner
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo contract termination after a backdated repayment restores the related release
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
    When Admin sets the business date to "06 January 2026"
    And Customer makes "REPAYMENT" transaction with "AUTOPAY" payment type on "03 January 2026" with 250.0 EUR transaction amount and system-generated Idempotency key
    And Admin successfully undoes loan contract termination
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 8.0        | 2.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify future-dated contract termination keeps daily amortization until the termination date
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
    And Admin successfully terminates loan contract on "08 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.44       | 9.56         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.78       | 9.22         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 0.12   | 0.0       | 0.0      | 0.12 | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 07 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization        | 9.11   | 0.0       | 0.0      | 9.11 | 0.0       | 0.0          | false    |
    And In Loan Transactions the "1"th Transaction of "Deferred Charge Amortization" on "08 January 2026" has "0" relationship with type="RELATED"
    And In Loan Transactions the "2"th Transaction of "Deferred Charge Amortization" on "08 January 2026" has "1" relationship with type="RELATED"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                    | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                        | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge                     | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 01 January 2026  | Repayment (at time of disbursement) | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 01 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 02 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 03 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 04 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization        | 0.12   | 0.0       | 0.0      | 0.12 | 0.0       | 0.0          | false    |
      | 06 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 07 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Contract Termination                | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization        | 0.11   | 0.0       | 0.0      | 0.11 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization        | 9.11   | 0.0       | 0.0      | 9.11 | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo of a future-dated contract termination before the termination date leaves unrecognized income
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
    And Admin successfully terminates loan contract on "08 January 2026"
    And Admin successfully undoes loan contract termination
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.33       | 9.67         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.44       | 9.56         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "05 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify payoff before a future-dated contract termination date releases remaining deferred income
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
    And Admin successfully terminates loan contract on "08 January 2026"
    When Loan Pay-off is made on "04 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  Scenario: Verify specified due date charges due on and after contract termination are deferred and released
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
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "08 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 20.0   | 0.0       | 0.0      | 20.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Contract Termination         | 1020.0 | 1000.0    | 0.0      | 20.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 20.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 20.0   |
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo contract termination reverses a specified due date recognized on the termination date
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
    And Admin adds the amortized charge to the loan with due date "05 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin adds the amortized charge to the loan with due date "08 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully undoes loan contract termination
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132377
  Scenario: Verify Deferred Charge schedule change - UC9: backdated charge-off after reschedule uses the window that was in effect on the charge-off date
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026 |                  |                 |            |                 |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "06 January 2026"
    And Admin does charge-off the loan on "02 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.0        | 0.0          | 6.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.0        | 6.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify charge adjustment after contract termination posts AM_ADJ on the next COB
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
    And Admin adds the amortized charge to the loan with due date "01 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Loan Pay-off is made on "07 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify charge-off after contract termination does not release a specified due date already recognized on termination
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "08 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Contract Termination         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Admin successfully undoes loan contract termination
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 10.0         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify future-dated contract termination recognizes a not-yet-due specified due date charge on the termination date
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
    And Admin adds the amortized charge to the loan with due date "10 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Admin successfully terminates loan contract on "08 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement         | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Contract Termination | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement         | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Contract Termination | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo charge-off keeps a specified due date Deferred Charge already recognized on contract termination
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify charge adjustment after contract termination posts AM_ADJ when the specified due date is still later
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
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 4.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 4.0        | 6.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "07 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify waive of a not-yet-due specified due date charge after charge-off clears deferred income and fee receivable
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 09 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |

  Scenario: Verify a specified due date charge added after contract termination is recognized in one shot on the due date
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
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement         | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Contract Termination | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    When Admin sets the business date to "16 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "15 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |
    When Loan Pay-off is made on "16 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify pay-off before the due date recognizes a specified due date charge added after contract termination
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
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Loan Pay-off is made on "10 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |

  Scenario: Verify backdated pay-off creates a Deferred Charge for a specified due date charge submitted after the close date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "08 January 2026"
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    And Loan Pay-off is made on "06 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |

  Scenario: Verify waive after contract termination and charge-off does not credit fee receivable a second time
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Contract Termination                    | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization Adjustment | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 09 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  Scenario: Verify waive after contract termination and charge-off posts no journal entries when the fee of a later installment stays in charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 4 repayments every 5 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Contract Termination         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off                   | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 09 January 2026  | Waive loan charges           | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has no Journal entries

  Scenario: Verify undo charge-off keeps a termination Deferred Charge after a full waive
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin waives the added amortized charge
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify undo charge-off keeps a termination Deferred Charge after a full charge adjustment
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 10 EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify reverse charge adjustment after contract termination recognizes the restored amount on the COB date
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 4.0    |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    And Customer undo "1"th "Charge Adjustment" transaction made on "06 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify waive after charge-off still clears deferred income when another fee was already paid
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin adds the last created charge to the loan with due date "09 January 2026" and amount 5.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type             | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                 | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Deferred Charge              | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off                   | 1015.0 | 1000.0    | 0.0      | 15.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    When Admin sets the business date to "09 January 2026"
    And Customer makes "AUTOPAY" repayment on "09 January 2026" with 5.0 EUR transaction amount
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Deferred Charge    | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 08 January 2026  | Charge-off         | 1005.0 | 1000.0    | 0.0      | 5.0  | 0.0       | 0.0          | false    |
      | 09 January 2026  | Repayment          | 5.0    | 0.0       | 0.0      | 5.0  | 0.0       | 1000.0       | false    |
      | 09 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |

  Scenario: Verify a specified due date charge added on the contract termination date is reversed by undo termination
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | INCOME    | 404007       | Fee Income                  |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "07 January 2026"
    And Admin successfully undoes loan contract termination
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement         | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Contract Termination | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | true     |
    When Loan Pay-off is made on "07 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify reverse charge adjustment after a fully recognized charge is restored on the COB date when termination released nothing
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "DISBURSEMENT" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | NUMBER_OF_DAYS         | 3                | FLAT                        | FEE                    |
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
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "06 January 2026"
    And Admin makes a charge adjustment for the added amortized charge with 4 EUR transaction amount
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 4.0   |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 4.0    |
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    And Customer undo "1"th "Charge Adjustment" transaction made on "06 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin runs inline COB job for Loan
    Then Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 4.0   |        |
      | INCOME    | 404007       | Fee Income                  |       | 4.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 10.0       | 0.0          | 0.0        | NUMBER_OF_DAYS | FLAT            | FEE        |
    When Loan Pay-off is made on "09 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify a second waive after undo waive still clears deferred income on a charged-off loan
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "15 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 0.0          | 10.0       | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "11 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  Scenario: Verify waive dated on the due date after termination and charge-off does not credit fee receivable a second time
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "07 January 2026"
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "05 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type                        | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement                            | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 05 January 2026  | Deferred Charge                         | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Deferred Charge Amortization            | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 05 January 2026  | Contract Termination                    | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 07 January 2026  | Waive loan charges                      | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off                              | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 08 January 2026  | Deferred Charge Amortization Adjustment | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 10.0       | 0.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "DEFERRED_CHARGE" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | ASSET     | 112603       | Interest/Fee Receivable     | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |
    And Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "07 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 10.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 10.0   |
    And Loan Transactions tab has a "DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT" transaction with date "08 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | INCOME    | 404007       | Fee Income                  | 10.0  |        |
      | LIABILITY | 145024       | Deferred Capitalized Income |       | 10.0   |

  Scenario: Verify termination releases the unrecognized paid part of a charge that was partly paid and then waived
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "03 January 2026"
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "06 January 2026" with 5.0 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 03 January 2026 | Flat             | 10.0 | 5.0  | 0.0    | 5.0         |
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Loan
    And Admin waives the added amortized charge
    When Admin sets the business date to "08 January 2026"
    And Admin runs inline COB job for Loan
    And Admin successfully terminates loan contract on "08 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 5.0        | 0.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "08 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify waive of the remainder after a partial payment on a charged-off loan expenses the paid part
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "09 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Customer makes "AUTOPAY" repayment on "09 January 2026" with 5.0 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 09 January 2026 | Flat             | 10.0 | 5.0  | 0.0    | 5.0         |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 5.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 0.0        | 0.0          | 5.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  Scenario: Verify a second waive of the remainder after a partial payment expenses the paid part only once
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      | FULL_LOAN_TERM         |                  | FLAT                        | FEE                    |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the amortized charge to the loan with due date "09 January 2026"
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "09 January 2026"
    And Customer makes "AUTOPAY" repayment on "09 January 2026" with 5.0 EUR transaction amount
    Then Loan Charges tab has the amortized charge with the following data:
      | Name | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      |      | false     | Specified due date | 09 January 2026 | Flat             | 10.0 | 5.0  | 0.0    | 5.0         |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the added amortized charge
    Then Loan Transactions tab has a "WAIVE_CHARGES" transaction with date "09 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name                | Debit | Credit |
      | LIABILITY | 145024       | Deferred Capitalized Income | 5.0   |        |
      | ASSET     | 112603       | Interest/Fee Receivable     |       | 5.0    |
    And Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 0.0        | 0.0          | 5.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "09 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 0.0        | 0.0          | 10.0       | FULL_LOAN_TERM | FLAT            | FEE        |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    When Admin waives the added amortized charge
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 5.0        | 0.0        | 0.0          | 5.0        | FULL_LOAN_TERM | FLAT            | FEE        |

  Scenario: Verify undo waive of a fee without amortization puts the fee back into charge-off
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | true                     | true                          | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the last created charge to the loan with due date "15 January 2026" and amount 10.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan marked as charged-off on "08 January 2026"
    When Admin sets the business date to "10 January 2026"
    And Admin waives the amortized charge due on "15 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | true     |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |

  Scenario: Verify undo waive on a charged-off progressive loan restores the charge-off when charge amortization is disabled
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | PROGRESSIVE      | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the last created charge to the loan with due date "15 January 2026" and amount 10.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the amortized charge due on "15 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | true     |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |

  Scenario: Verify undo waive on a charged-off cumulative loan restores the charge-off when charge amortization is disabled
    When Admin sets the business date to "01 January 2026"
    And Admin creates a loan fee with "SPECIFIED_DUE_DATE" charge time type and the following amortization configuration:
      | amortizationPeriodType | amortizationDays | amortizationCalculationType | amortizationIncomeType |
      |                        |                  |                             |                        |
    And Admin creates a loan product with the following charge amortization settings:
      | loanScheduleType | accountingRule   | enableChargeAmortization | deferredIncomeLiabilityMapped | attachCharge |
      | CUMULATIVE       | ACCRUAL_PERIODIC | false                    | false                         | false        |
    And Admin creates a client with random data
    And Admin creates a new Loan with charge amortization product on "01 January 2026" with principal "1000" with 1 repayments every 20 days
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    And Admin adds the last created charge to the loan with due date "15 January 2026" and amount 10.0
    When Admin sets the business date to "08 January 2026"
    And Admin does charge-off the loan on "08 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |
    When Admin sets the business date to "10 January 2026"
    And Admin waives the amortized charge due on "15 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1000.0 | 1000.0    | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
    When Admin sets the business date to "11 January 2026"
    And Admin undoes the charge waive dated "10 January 2026"
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2026  | Disbursement       | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 08 January 2026  | Charge-off         | 1010.0 | 1000.0    | 0.0      | 10.0 | 0.0       | 0.0          | false    |
      | 10 January 2026  | Waive loan charges | 10.0   | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | true     |
    And Loan Transactions tab has a "CHARGE_OFF" transaction with date "08 January 2026" which has the following Journal entries:
      | Type    | Account code | Account name            | Debit  | Credit |
      | ASSET   | 112601       | Loans Receivable        |        | 1000.0 |
      | ASSET   | 112603       | Interest/Fee Receivable |        | 10.0   |
      | EXPENSE | 744007       | Credit Loss/Bad Debt    | 1000.0 |        |
      | INCOME  | 404008       | Fee Charge Off          | 10.0   |        |

  Scenario: Verify Deferred Charge schedule change - UC10: charge-off backdated before two reschedules uses the original window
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026  |                  |                 |            |                 |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.15       | 3.85         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 31 January 2026    | 05 January 2026 | 15 February 2026 |                  |                 |            |                 |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.24       | 3.76         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin sets the business date to "07 January 2026"
    And Admin does charge-off the loan on "02 January 2026"
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.0        | 0.0          | 6.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    And Admin does a charge-off undo the loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 4.0        | 6.0          | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Loan Pay-off is made on "07 January 2026"
    Then Loan status will be "CLOSED_OBLIGATIONS_MET"

  Scenario: Verify Deferred Charge schedule change - UC11: undo disbursal after a reschedule and COB removes the deferred charge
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
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 06 January 2026    | 04 January 2026 | 31 January 2026  |                  |                 |            |                 |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Loan
    Then Deferred charges list contains the following data:
      | amount | adjustment | recognized | unrecognized | chargedOff | periodType     | calculationType | incomeType |
      | 10.0   | 0.0        | 6.15       | 3.85         | 0.0        | FULL_LOAN_TERM | FLAT            | FEE        |
    When Admin successfully undo disbursal
    Then Loan status will be "APPROVED"
    And Deferred charges list is empty
