@WorkingCapital
@WorkingCapitalLoanChargebackFeature
Feature: Working Capital Loan Chargeback

  @TestRailId:C132203
  Scenario: Verify working capital loan chargeback - UC1: chargeback on an active loan makes the principal owed again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | principalOutstanding | 8400.0 |
      | totalPaidPrincipal   | 1000.0 |
      | overpaymentAmount    | 0.0    |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 400.0             | 400.0            | 0.0               | 0.0                   | false    |
    And Working Capital loan "1"th chargeback made on "03 January 2026" is linked to the "1"th "REPAYMENT" transaction made on "02 January 2026" with "1000.0" amount
    And Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          | 400.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 400.0  |
    And a Working Capital Loan Chargeback transaction business event is raised with "400.0" amount
    And a Working Capital Loan Balance Changed business event is raised with transaction type totals:
      | totalRepaymentTransaction | totalChargeback | totalChargebackReversed |
      | 1000.0                    | 400.0           | 0.0                     |

  @TestRailId:C132204
  Scenario: Verify working capital loan chargeback - UC2: the overpayment pays the chargeback back first and undo restores it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 9100.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    When Admin sets the business date to "03 January 2026"
    And Customer makes chargeback with 150.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    # 100 of the chargeback is paid back from the overpayment, the other 50 is principal owed again
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 50.0  |
      | principalOutstanding | 50.0  |
      | overpaymentAmount    | 0.0   |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 9100.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 150.0             | 50.0             | 0.0               | 0.0                   | false    |
    And Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | 245000       | Other Credit Liability    | 100.0 |        |
      | ASSET     | 112601       | Loans Receivable          | 50.0  |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 150.0  |
    When Customer undo "1"th "CHARGEBACK" transaction made on "03 January 2026" on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 0.0   |
      | principalOutstanding | 0.0   |
      | overpaymentAmount    | 100.0 |
    And Working Capital Loan Transactions tab has a reversed "CHARGEBACK" transaction with date "03 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | 245000       | Other Credit Liability    | 100.0 |        |
      | ASSET     | 112601       | Loans Receivable          | 50.0  |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 150.0  |
      | LIABILITY | 245000       | Other Credit Liability    |       | 100.0  |
      | ASSET     | 112601       | Loans Receivable          |       | 50.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 150.0 |        |
    And a Working Capital Loan Balance Changed business event is raised with transaction type totals:
      | totalChargeback | totalChargebackReversed |
      | 0.0             | 150.0                   |

  @TestRailId:C132205
  Scenario: Verify working capital loan chargeback - UC3: chargeback reopens a closed loan and a repayment closes it again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 9000.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    When Admin sets the business date to "05 January 2026"
    And Customer makes chargeback with 300.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 300.0 |
      | principalOutstanding | 300.0 |
    When Customer makes repayment on "05 January 2026" with 300.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 300.0  |
      | principalOutstanding | 0.0    |
      | totalPaidPrincipal   | 9300.0 |

  @TestRailId:C132206
  Scenario: Verify working capital loan chargeback - UC4: invalid chargebacks are rejected
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    Then Initiating a chargeback with 100.0 transaction amount on the "1"th "DISBURSEMENT" transaction made on "01 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                                       |
      | 403                | Chargeback is only allowed on a repayment transaction |
    And Initiating a chargeback with 1000.01 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                                                         |
      | 400                | The chargeback amount cannot exceed the part of the repayment not yet charged back |
    When Customer makes chargeback with 600.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Initiating a chargeback with 500.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                                                         |
      | 400                | The chargeback amount cannot exceed the part of the repayment not yet charged back: 400 |
    When Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 1000.0 |
      | principalOutstanding | 9000.0 |

  @TestRailId:C132207
  Scenario: Verify working capital loan chargeback - UC5: a charged back repayment cannot be undone until its chargeback is
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Customer tries to undo "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan and gets error:
      | httpCode | errorMessage                                      |
      | 403      | has an active chargeback; undo the chargeback first |
    When Customer undo "1"th "CHARGEBACK" transaction made on "03 January 2026" on Working Capital loan
    Then a Working Capital Loan Balance Changed business event is raised with transaction type totals:
      | totalChargeback | totalChargebackReversed |
      | 0.0             | 400.0                   |
    When Customer undo "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 0.0    |
      | principalOutstanding | 9000.0 |
      | totalPaidPrincipal   | 0.0    |

  @TestRailId:C132208
  Scenario: Verify working capital loan chargeback - UC6: a backdated repayment before the chargeback replays it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 400.0 |
    # The backdated repayment overpays the loan before the chargeback, so on replay the overpayment pays it back
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 0.0   |
      | principalOutstanding | 0.0   |
      | overpaymentAmount    | 0.0   |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Repayment    | 8400.0            | 8000.0           | 0.0               | 0.0                   | false    |
      | 05 January 2026 | Chargeback   | 400.0             | 0.0              | 0.0               | 0.0                   | false    |
    # The replay cancels the loan portfolio booking of the chargeback with a mirror and books it against the overpayment
    And Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          | 400.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 400.0  |
      | ASSET     | 112601       | Loans Receivable          |       | 400.0  |
      | LIABILITY | 145023       | Suspense/Clearing account | 400.0 |        |
      | LIABILITY | 245000       | Other Credit Liability    | 400.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 400.0  |

  @TestRailId:C132209
  Scenario: Verify working capital loan chargeback - UC7: chargeback on a charged-off loan expenses the principal
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "10 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin charges off the Working Capital loan on "10 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt      | 400.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 400.0  |

  @TestRailId:C132210
  Scenario: Verify working capital loan chargeback - UC8: chargeback on a fraud charged-off loan expenses the principal to the fraud account
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the fraud flag of the Working Capital loan to true
    And Admin sets the business date to "10 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin charges off the Working Capital loan on "10 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "10 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name               | Debit | Credit |
      | EXPENSE   | 744037       | Credit Loss/Bad Debt-Fraud | 400.0 |        |
      | LIABILITY | 145023       | Suspense/Clearing account  |       | 400.0  |

  @TestRailId:C132211
  Scenario: Verify working capital loan chargeback - UC9: a loan of a PRINCIPAL_ONLY product copies the rule and charges back principal
    When Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "PRINCIPAL_ONLY"
    Then The created Working Capital loan product has chargeback credit allocation strategy "PRINCIPAL_ONLY"
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    Then Working Capital loan has chargeback credit allocation strategy "PRINCIPAL_ONLY"
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | principalOutstanding | 8400.0 |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 400.0             | 400.0            | 0.0               | 0.0                   | false    |
     # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132212
  Scenario: Verify working capital loan chargeback - UC10: a loan of a RULE_BASED product copies the rule and the chargeback of a repayment that paid principal only is principal
    When Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    Then The created Working Capital loan product has chargeback credit allocation strategy "RULE_BASED" with order "PENALTY,FEE,PRINCIPAL"
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    Then Working Capital loan has chargeback credit allocation strategy "RULE_BASED" with order "PENALTY,FEE,PRINCIPAL"
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | feeChargedBack       | 0.0    |
      | penaltyChargedBack   | 0.0    |
      | principalOutstanding | 8400.0 |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132213
  Scenario: Verify working capital loan chargeback - UC11: a product without a rule gives a loan without a rule and the chargeback is principal only
    When Admin sets the business date to "01 January 2026"
    And Admin creates a Working Capital Loan Product without chargeback credit allocation
    Then The created Working Capital loan product has no chargeback credit allocation
    When Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    Then Working Capital loan has no chargeback credit allocation
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | principalOutstanding | 8400.0 |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 400.0             | 400.0            | 0.0               | 0.0                   | false    |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132214
  Scenario: Verify working capital loan chargeback - UC12: a product update does not change the rule of an existing loan
    When Admin sets the business date to "01 January 2026"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "PRINCIPAL_ONLY"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    # --- Product update ---
    When Admin updates the created Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    Then The created Working Capital loan product has chargeback credit allocation strategy "RULE_BASED" with order "PENALTY,FEE,PRINCIPAL"
    And Working Capital loan has chargeback credit allocation strategy "PRINCIPAL_ONLY"
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | principalOutstanding | 8400.0 |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 400.0             | 400.0            | 0.0               | 0.0                   | false    |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    # --- A new loan copies the updated product rule ---
    When Admin creates a client with random data
    And Admin creates a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 03 January 2026 | 03 January 2026          | 9000            | 100000             | 18                | 0        |
    Then Working Capital loan has chargeback credit allocation strategy "RULE_BASED" with order "PENALTY,FEE,PRINCIPAL"

  @TestRailId:C132215
  Scenario: Verify working capital loan chargeback - UC13: a product update without creditAllocation keeps the rule and an empty list removes it
    When Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin updates the created Working Capital Loan Product without changing the chargeback credit allocation
    Then The created Working Capital loan product has chargeback credit allocation strategy "RULE_BASED" with order "PENALTY,FEE,PRINCIPAL"
    When Admin removes the chargeback credit allocation of the created Working Capital Loan Product
    Then The created Working Capital loan product has no chargeback credit allocation

  @TestRailId:C132216
  Scenario: Verify working capital loan chargeback - UC14: a loan override on submit replaces the product rule
    When Admin sets the business date to "01 January 2026"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin creates a client with random data
    # --- Loan override ---
    And Admin creates a working capital loan with chargeback credit allocation strategy "PRINCIPAL_ONLY" and the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000             | 18                | 0        |
    Then Working Capital loan has chargeback credit allocation strategy "PRINCIPAL_ONLY"
    And The created Working Capital loan product has chargeback credit allocation strategy "RULE_BASED" with order "PENALTY,FEE,PRINCIPAL"
    When Admin successfully approves the working capital loan on "01 January 2026" with "9000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the Working Capital loan on "01 January 2026" with "9000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | principalOutstanding | 8400.0 |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 400.0             | 400.0            | 0.0               | 0.0                   | false    |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132217
  Scenario: Verify working capital loan chargeback - UC15: a loan modify overrides the rule and an empty list removes it
    When Admin sets the business date to "01 January 2026"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "PRINCIPAL_ONLY"
    And Admin creates a client with random data
    And Admin creates a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000             | 18                | 0        |
    Then Working Capital loan has chargeback credit allocation strategy "PRINCIPAL_ONLY"
    # --- Loan override ---
    When Admin modifies the working capital loan with chargeback credit allocation strategy "RULE_BASED" and order "FEE,PENALTY,PRINCIPAL"
    Then Working Capital loan has chargeback credit allocation strategy "RULE_BASED" with order "FEE,PENALTY,PRINCIPAL"
    When Admin modifies the working capital loan without changing the chargeback credit allocation
    Then Working Capital loan has chargeback credit allocation strategy "RULE_BASED" with order "FEE,PENALTY,PRINCIPAL"
    When Admin removes the chargeback credit allocation of the working capital loan
    Then Working Capital loan has no chargeback credit allocation
    When Admin successfully approves the working capital loan on "01 January 2026" with "9000" amount and expected disbursement date on "01 January 2026"
    And Admin successfully disburse the Working Capital loan on "01 January 2026" with "9000" EUR transaction amount
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "02 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 400.0  |
      | principalOutstanding | 8400.0 |
    And Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Chargeback   | 400.0             | 400.0            | 0.0               | 0.0                   | false    |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8400.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132218
  Scenario Outline: Verify working capital loan chargeback - UC16: invalid product credit allocation is rejected - <case>
    Then Admin fails to create a Working Capital Loan Product with chargeback credit allocation transaction type "<transactionType>" strategy "<strategy>" and order "<order>" with error "<error>"

    Examples:
      | case                     | transactionType | strategy       | order                 | error                                                                          |
      | unknown transaction type | REPAYMENT       | PRINCIPAL_ONLY |                       | wc-credit-allocation.with.not.valid.transaction.type                           |
      | unknown strategy         | CHARGEBACK      | ALL            |                       | wc-credit-allocation.with.not.valid.credit.allocation.strategy                 |
      | order on PRINCIPAL_ONLY  | CHARGEBACK      | PRINCIPAL_ONLY | PENALTY,FEE,PRINCIPAL | wc-credit-allocation.credit_allocation_order.must.not.be.provided.for.strategy |
      | RULE_BASED without order | CHARGEBACK      | RULE_BASED     |                       | wc-credit-allocation.rule_based.must.contain.credit_allocation_order           |
      | INTEREST                 | CHARGEBACK      | RULE_BASED     | PENALTY,FEE,INTEREST  | wc-credit-allocation.interest.not.supported                                    |
      | missing allocation type  | CHARGEBACK      | RULE_BASED     | PENALTY,FEE           | wc-credit-allocation-order.must.contain.3.entries                              |
      | duplicated allocation    | CHARGEBACK      | RULE_BASED     | PENALTY,FEE,FEE       | wc-credit-allocation.must.not.have.duplicate.allocation.rule                   |

  @TestRailId:C132219
  Scenario: Verify working capital loan chargeback - UC17: a product with a duplicate chargeback credit allocation rule is rejected
    Then Admin fails to create a Working Capital Loan Product with two "PRINCIPAL_ONLY" chargeback credit allocation rules with error "wc-credit-allocation.with.duplicate.transaction.type"

  @TestRailId:C132220
  Scenario: Verify working capital loan chargeback - UC18: an invalid loan credit allocation override is rejected on submit and modify
    When Admin sets the business date to "01 January 2026"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "PRINCIPAL_ONLY"
    And Admin creates a client with random data
    Then Admin fails to create a working capital loan with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,INTEREST" with error "wc-credit-allocation.interest.not.supported" and the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000             | 18                | 0        |
    When Admin creates a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000             | 18                | 0        |
    Then Admin fails to modify the working capital loan with chargeback credit allocation strategy "PRINCIPAL_ONLY" and order "PENALTY,FEE,PRINCIPAL" with error "wc-credit-allocation.credit_allocation_order.must.not.be.provided.for.strategy"
    And Working Capital loan has chargeback credit allocation strategy "PRINCIPAL_ONLY"

  @TestRailId:C132221
  Scenario: Verify working capital loan chargeback - UC19: the product template lists the credit allocation options
    When Admin retrieves the Working Capital Loan Product template
    Then Working Capital Loan Product template has chargeback credit allocation options:
      | creditAllocationTransactionTypes | CHARGEBACK                |
      | creditAllocationStrategyOptions  | RULE_BASED,PRINCIPAL_ONLY |
      | creditAllocationAllocationTypes  | PENALTY,FEE,PRINCIPAL     |

  @TestRailId:C132251
  Scenario: Verify working capital loan chargeback - UC20: the instalment of the chargeback day is paid, so the day nets to nothing and COB posts no amortization
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10000.0   | 100.0              | 19.18          | 980.82           |
    And Customer makes repayment on "04 January 2026" with 50.0 transaction amount on Working Capital loan
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # The repayment earns 9.52 and the chargeback takes 9.52 back: COB posts nothing for 04 January
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10050.0   | 150.0              | 19.18          | 980.82           |
    And Working Capital Loan has transactions:
      | transactionDate | type                                 | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement                         | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee                         | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization            | 9.61              |                  |                   |                       | false    |
      | 03 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization            | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Chargeback                           | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | expectedBalance | expectedAmortizationAmount | actualPaymentAmount | chargebackAmount | actualBalance | actualAmortizationAmount | chargebackAmortizationAmount | actualDiscountFeeBalance |
      | 2         | 2026-01-03 | 50.00                 | 8919.18         | 9.57                       | 50.00               | 0.00             | 8919.18       | 9.57                     | 0.00                         | 980.82                   |
      | 3         | 2026-01-04 | 100.00                | 8878.70         | 9.52                       | 50.00               | 50.00            | 8919.18       | 9.52                     | -9.52                        | 980.82                   |
      | 4         | 2026-01-05 | 50.00                 | 8878.70         | 9.52                       |                     |                  |               |                          |                              |                          |
      | 5         | 2026-01-06 | 50.00                 | 8838.18         | 9.48                       |                     |                  |               |                          |                              |                          |
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 201       | 2026-07-21 | 50.00                 |
    And The retrieved amortization schedule has exactly 202 payment rows
    And The retrieved amortization schedule actual amortization total is "19.18"
    And The retrieved amortization schedule actual amortization is consistent with the loan realized and unrealized income after close of business

  @TestRailId:C132252
  Scenario: Verify working capital loan chargeback - UC21: a chargeback on a day without a repayment takes back the fee of the charged-back repayment
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10000.0   | 100.0              | 19.18          | 980.82           |
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # The day's net is -50: the chargeback takes back 9.57 and COB posts it as an amortization adjustment
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10050.0   | 100.0              | 9.61           | 990.39           |
    And Working Capital Loan has transactions:
      | transactionDate | type                                 | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement                         | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee                         | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization            | 9.61              |                  |                   |                       | false    |
      | 03 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization            | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Chargeback                           | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Discount Fee Amortization Adjustment | 9.57              |                  |                   |                       | false    |
    And Working Capital Loan Transactions tab has a "DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | INCOME    | 404000       | Interest Income           | 9.57  |        |
      | LIABILITY | 240005       | Deferred Interest Revenue |       | 9.57   |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | expectedBalance | expectedAmortizationAmount | actualPaymentAmount | chargebackAmount | actualBalance | actualAmortizationAmount | chargebackAmortizationAmount | actualDiscountFeeBalance |
      | 3         | 2026-01-04 | 100.00                | 8878.70         | 9.52                       | 0.00                | 50.00            | 8959.61       | 0.00                     | -9.57                        | 990.39                   |
      | 4         | 2026-01-05 | 50.00                 | 8919.18         | 9.57                       |                     |                  |               |                          |                              |                          |
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 202       | 2026-07-22 | 50.00                 |
    And The retrieved amortization schedule has exactly 203 payment rows
    And The retrieved amortization schedule actual amortization total is "9.61"
    And The retrieved amortization schedule actual amortization is consistent with the loan realized and unrealized income after close of business

  @TestRailId:C132253
  Scenario: Verify working capital loan chargeback - UC22: the instalment and the chargeback are paid on the chargeback day, so the loan is back on plan
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10000.0   | 100.0              | 19.18          | 980.82           |
    And Customer makes repayment on "04 January 2026" with 100.0 transaction amount on Working Capital loan
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # The repayment earns 19.00 and the chargeback takes 9.48 back: COB posts 9.52, as if nothing was charged back
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10050.0   | 200.0              | 28.7           | 971.3            |
    And Working Capital Loan has transactions:
      | transactionDate | type                                 | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement                         | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee                         | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization            | 9.61              |                  |                   |                       | false    |
      | 03 January 2026 | Repayment                            | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization            | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Repayment                            | 100.0             | 100.0            | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Chargeback                           | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Discount Fee Amortization            | 9.52              |                  |                   |                       | false    |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | expectedBalance | expectedAmortizationAmount | actualPaymentAmount | chargebackAmount | actualBalance | actualAmortizationAmount | chargebackAmortizationAmount | actualDiscountFeeBalance |
      | 3         | 2026-01-04 | 100.00                | 8878.70         | 9.52                       | 100.00              | 50.00            | 8878.70       | 19.00                    | -9.48                        | 971.30                   |
      | 4         | 2026-01-05 | 50.00                 | 8838.18         | 9.48                       |                     |                  |               |                          |                              |                          |
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 200       | 2026-07-20 | 50.00                 |
    And The retrieved amortization schedule has exactly 201 payment rows
    And The retrieved amortization schedule actual amortization total is "28.70"
    And The retrieved amortization schedule actual amortization is consistent with the loan realized and unrealized income after close of business

  @TestRailId:C132254
  Scenario: Verify working capital loan chargeback - UC23: undo of a chargeback gives back the fee it took back
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10000.0   | 100.0              | 19.18          | 980.82           |
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 9.61           | 990.39           |
    When Customer undo "1"th "CHARGEBACK" transaction made on "04 January 2026" on Working Capital loan
    And Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10000.0   | 100.0              | 19.18          | 980.82           |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | chargebackAmount | actualBalance | actualAmortizationAmount | chargebackAmortizationAmount |
      | 3         | 2026-01-04 | 50.00                 | 0.00                | 0.00             | 8919.18       | 0.00                     | 0.00                         |
      | 4         | 2026-01-05 | 50.00                 | 0.00                | 0.00             | 8919.18       | 0.00                     | 0.00                         |
    # 04 and 05 January are unpaid, so maturity moves two periods
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 202       | 2026-07-22 | 50.00                 |
    And The retrieved amortization schedule has exactly 203 payment rows
    And The retrieved amortization schedule actual amortization total is "19.18"

  @TestRailId:C132255
  Scenario: Verify working capital loan chargeback - UC24: a day without a repayment after a chargeback day moves maturity and COB posts nothing on either day
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Repayment and chargeback on the same day ---
    And Customer makes repayment on "04 January 2026" with 50.0 transaction amount on Working Capital loan
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    # 05 January has no repayment
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10050.0   | 150.0              | 19.18          | 980.82           |
    And Working Capital Loan has transactions:
      | transactionDate | type                      | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement              | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee              | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization | 9.61              |                  |                   |                       | false    |
      | 03 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Chargeback                | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | chargebackAmount | actualAmortizationAmount | chargebackAmortizationAmount |
      | 3         | 2026-01-04 | 100.00                | 50.00               | 50.00            | 9.52                     | -9.52                        |
      | 4         | 2026-01-05 | 50.00                 | 0.00                | 0.00             | 0.00                     | 0.00                         |
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 202       | 2026-07-22 | 50.00                 |
    And The retrieved amortization schedule has exactly 203 payment rows
    And The retrieved amortization schedule actual amortization total is "19.18"
    # --- Closing the loan ---
    Then Admin closes the Working Capital loan with all obligations met with a full repayment on "06 January 2026"

  @TestRailId:C132256
  Scenario: Verify working capital loan chargeback - UC25: a partial chargeback with a repayment on the same day takes back only the fee of the charged-back part
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Repayment and partial chargeback ---
    And Customer makes repayment on "04 January 2026" with 50.0 transaction amount on Working Capital loan
    And Customer makes chargeback with 20.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # The repayment earns 9.52 and the chargeback takes 3.81 back: COB posts 5.71
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10020.0   | 150.0              | 24.89          | 975.11           |
    And Working Capital Loan has transactions:
      | transactionDate | type                      | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement              | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee              | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization | 9.61              |                  |                   |                       | false    |
      | 03 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Chargeback                | 20.0              | 20.0             | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Discount Fee Amortization | 5.71              |                  |                   |                       | false    |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | chargebackAmount | actualAmortizationAmount | chargebackAmortizationAmount |
      | 3         | 2026-01-04 | 70.00                 | 50.00               | 20.00            | 9.52                     | -3.81                        |
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 201       | 2026-07-21 | 20.00                 |
    And The retrieved amortization schedule has exactly 202 payment rows
    And The retrieved amortization schedule actual amortization total is "24.89"
    And The retrieved amortization schedule actual amortization is consistent with the loan realized and unrealized income after close of business
    # --- Closing the loan ---
    Then Admin closes the Working Capital loan with all obligations met with a full repayment on "05 January 2026"

  @TestRailId:C132257
  Scenario: Verify working capital loan chargeback - UC26: a backdated repayment on the chargeback day triggers replay and the chargeback stays in the rebuilt model
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback without a repayment ---
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 9.61           | 990.39           |
    # --- Backdated repayment ---
    And Customer makes repayment on "04 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # The day nets to 0 as in the same-day case: the earlier adjustment is earned back
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10050.0   | 150.0              | 19.18          | 980.82           |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | chargebackAmount | actualAmortizationAmount | chargebackAmortizationAmount |
      | 3         | 2026-01-04 | 100.00                | 50.00               | 50.00            | 9.52                     | -9.52                        |
      | 4         | 2026-01-05 | 50.00                 | 0.00                | 0.00             | 0.00                     | 0.00                         |
    And The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount |
      | 202       | 2026-07-22 | 50.00                 |
    And The retrieved amortization schedule has exactly 203 payment rows
    And The retrieved amortization schedule actual amortization total is "19.18"
    And The retrieved amortization schedule actual amortization is consistent with the loan realized and unrealized income after close of business
    # --- Closing the loan ---
    Then Admin closes the Working Capital loan with all obligations met with a full repayment on "06 January 2026"

  @TestRailId:C132258
  Scenario: Verify working capital loan chargeback - UC27: two partial chargebacks of one repayment on the same day add up on the row and undo of one leaves the other
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Repayment and two partial chargebacks ---
    And Customer makes repayment on "04 January 2026" with 50.0 transaction amount on Working Capital loan
    And Customer makes chargeback with 20.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    And Customer makes chargeback with 20.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | chargebackAmount |
      | 3         | 2026-01-04 | 90.00                 | 50.00               | 40.00            |
    # --- Undo transaction ---
    When Customer undo "2"th "CHARGEBACK" transaction made on "04 January 2026" on Working Capital loan
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | chargebackAmount | chargebackAmortizationAmount |
      | 3         | 2026-01-04 | 70.00                 | 50.00               | 20.00            | -3.81                        |
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10020.0   | 150.0              | 24.89          | 975.11           |
    # --- Closing the loan ---
    Then Admin closes the Working Capital loan with all obligations met with a full repayment on "05 January 2026"

  @TestRailId:C132259
  Scenario: Verify working capital loan chargeback - UC28: undo of a chargeback that closes the loan again recognizes the whole discount again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 10000.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 1000.0         | 0.0              |
    When Admin sets the business date to "05 January 2026"
    And Customer makes chargeback with 10000.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 0.0            | 1000.0           |
    # COB does not process a closed loan, so the undo recognizes the discount itself, on the undo date
    When Customer undo "1"th "CHARGEBACK" transaction made on "05 January 2026" on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working capital loan account has the correct data:
      | principal | totalPaidPrincipal | realizedIncome | unrealizedIncome |
      | 10000.0   | 10000.0            | 1000.0         | 0.0              |
    And Working Capital Loan has transactions:
      | transactionDate | type                                 | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement                         | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee                         | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                            | 10000.0           | 10000.0          | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization            | 1000.0            |                  |                   |                       | false    |
      | 05 January 2026 | Chargeback                           | 10000.0           | 10000.0          | 0.0               | 0.0                   | true     |
      | 05 January 2026 | Discount Fee Amortization Adjustment | 1000.0            |                  |                   |                       | false    |
      | 06 January 2026 | Discount Fee Amortization            | 1000.0            |                  |                   |                       | false    |
    And Working Capital Loan Transactions tab has a "DISCOUNT_FEE_AMORTIZATION" transaction with date "06 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | INCOME    | 404000       | Interest Income           |        | 1000.0 |
      | LIABILITY | 240005       | Deferred Interest Revenue | 1000.0 |        |

  @TestRailId:C132260
  Scenario: Verify working capital loan chargeback - UC29: undo of a chargeback that makes the loan overpaid again recognizes the whole discount again
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 10100.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    When Admin sets the business date to "05 January 2026"
    # The overpayment pays back 100, so 300 is principal owed again
    And Customer makes chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 998.88         | 1.12             |
    When Customer undo "1"th "CHARGEBACK" transaction made on "05 January 2026" on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 1000.0         | 0.0              |

  @TestRailId:C132261
  Scenario: Verify working capital loan chargeback - UC30: undo of a discount fee adjustment keeps the amortization adjustment that a chargeback caused
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 500.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin adds Discount fee adjustment with "100" amount on transaction date "03 January 2026" on Working Capital loan account for last discount added on disbursement
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome |
      | 85.84          |
    And Customer makes chargeback with 500.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome |
      | 0.0            |
    When Admin undo the last Discount fee adjustment on Working Capital loan account
    # Only the amortization adjustment that the discount fee adjustment caused is reversed
    Then Working Capital Loan has transactions:
      | transactionDate | type                                 | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement                         | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee                         | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                            | 500.0             | 500.0            | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization            | 94.16             |                  |                   |                       | false    |
      | 03 January 2026 | Discount Fee Adjustment              | 100.0             | 100.0            | 0.0               | 0.0                   | true     |
      | 03 January 2026 | Discount Fee Amortization Adjustment | 8.32              |                  |                   |                       | true     |
      | 04 January 2026 | Chargeback                           | 500.0             | 500.0            | 0.0               | 0.0                   | false    |
      | 04 January 2026 | Discount Fee Amortization Adjustment | 85.84             |                  |                   |                       | false    |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 0.0            | 1000.0           |

  @TestRailId:C132277
  Scenario Outline: Verify working capital loan chargeback - UC31: the product settings control the minimum payments that the chargeback raises - <case>
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency   | breach   |
      | <delinquency> | <breach> |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "06 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "20 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount        |
      | 1            | 2026-01-01 | 2026-01-30 | <expected>     | 1000.0     | <delinquencyOutstanding> |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount   |
      | 1            | 2026-01-01 | 2026-01-30 | <minPayment>     | <breachOutstanding> |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 50.0   |
      | principalOutstanding | 8050.0 |
    # --- The first period ends ---
    When Admin sets the business date to "01 February 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount        | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | <expected>     | 1000.0     | <delinquencyOutstanding> | <criteriaMet>         |
      | 2            | 2026-01-31 | 2026-03-01 | 1000.0         | 0.0        | 1000.0                   | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount   | breach     |
      | 1            | 2026-01-01 | 2026-01-30 | <minPayment>     | <breachOutstanding> | <isBreach> |
      | 2            | 2026-01-31 | 2026-03-01 | 1000.0           | 1000.0              | null       |
    And Working Capital loan balance has breach past due amount "<breachOutstanding>"

    Examples:
      | case                        | delinquency | breach | expected | delinquencyOutstanding | criteriaMet | minPayment | breachOutstanding | isBreach |
      | settings not given          |             |        | 1050.0   | 50.0                   | false       | 1050.0     | 50.0              | true     |
      | both settings on            | true        | true   | 1050.0   | 50.0                   | false       | 1050.0     | 50.0              | true     |
      | only delinquency setting on | true        | false  | 1050.0   | 50.0                   | false       | 1000.0     | 0.0               | false    |
      | only breach setting on      | false       | true   | 1000.0   | 0.0                    | true        | 1050.0     | 50.0              | true     |
      | both settings off           | false       | false  | 1000.0   | 0.0                    | true        | 1000.0     | 0.0               | false    |

  @TestRailId:C132278
  Scenario: Verify working capital loan chargeback - UC32: the raised minimum payments are met when the customer pays the amount again
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "06 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "20 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    When Admin sets the business date to "25 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "25 January 2026" with 50.0 transaction amount on Working Capital loan
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0         | 1050.0     | 0.0               | true                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0           | 0.0               | false  |
    When Admin sets the business date to "01 February 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0         | 1050.0     | 0.0               | true                  |
      | 2            | 2026-01-31 | 2026-03-01 | 1000.0         | 0.0        | 1000.0            | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0           | 0.0               | false  |
      | 2            | 2026-01-31 | 2026-03-01 | 1000.0           | 1000.0            | null   |

  @TestRailId:C132279
  Scenario: Verify working capital loan chargeback - UC33: a chargeback in the second period keeps the first period and undo restores the second period
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "06 January 2026" with 1000.0 transaction amount on Working Capital loan
    When Admin sets the business date to "05 February 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0         | 1000.0     | 0.0               | true                  |
      | 2            | 2026-01-31 | 2026-03-01 | 1050.0         | 0.0        | 1050.0            | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |
      | 2            | 2026-01-31 | 2026-03-01 | 1050.0           | 1050.0            | null   |
    When Customer undo "1"th "CHARGEBACK" transaction made on "05 February 2026" on Working Capital loan
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0         | 1000.0     | 0.0               | true                  |
      | 2            | 2026-01-31 | 2026-03-01 | 1000.0         | 0.0        | 1000.0            | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |
      | 2            | 2026-01-31 | 2026-03-01 | 1000.0           | 1000.0            | null   |

  @TestRailId:C132280
  Scenario: Verify working capital loan chargeback - UC34: a product update does not change the minimum payment settings of an existing loan
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency | breach |
      |             |        |
    Then The created Working Capital loan product has the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    When Admin creates a client with random data
    And Admin creates a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000             | 18                | 0        |
    Then Working Capital loan has the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    When Admin updates the created Working Capital Loan Product with the following chargeback minimum payment settings:
      | delinquency | breach |
      | false       | true   |
    Then The created Working Capital loan product has the following chargeback minimum payment settings:
      | delinquency | breach |
      | false       | true   |
    And Working Capital loan has the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    When Admin creates a client with random data
    And Admin creates a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPaymentVolume | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000             | 18                | 0        |
    Then Working Capital loan has the following chargeback minimum payment settings:
      | delinquency | breach |
      | false       | true   |

  @TestRailId:C132281
  Scenario: Verify working capital loan chargeback - UC35: an overpayment of a backdated repayment counts only once
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 1000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "06 January 2026" with 500.0 transaction amount on Working Capital loan
    When Admin sets the business date to "20 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    # The backdated repayment overpays the loan by 20 before the chargeback, so on replay only 30 is principal owed again.
    # It also pays the loan off before the chargeback, so a new period starts on the chargeback date
    And Customer makes repayment on "10 January 2026" with 520.0 transaction amount on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 30.0  |
      | principalOutstanding | 30.0  |
      | overpaymentAmount    | 0.0   |
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-19 | 1000.0         | 1020.0     | 0.0               | true                  |
      | 2            | 2026-01-20 | 2026-02-18 | 30.0           | 0.0        | 30.0              | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-19 | 1000.0           | 0.0               | false  |
      | 2            | 2026-01-20 | 2026-02-18 | 30.0             | 30.0              | null   |
    # A payment of 10 is not enough
    When Customer makes repayment on "20 January 2026" with 10.0 transaction amount on Working Capital loan
    And Admin sets the business date to "05 February 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin sets the business date to "20 February 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-19 | 1000.0         | 1020.0     | 0.0               | true                  |
      | 2            | 2026-01-20 | 2026-02-18 | 30.0           | 10.0       | 20.0              | false                 |
      | 3            | 2026-02-19 | 2026-03-20 | 20.0           | 0.0        | 20.0              | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-19 | 1000.0           | 0.0               | false  |
      | 2            | 2026-01-20 | 2026-02-18 | 30.0             | 20.0              | true   |
      | 3            | 2026-02-19 | 2026-03-20 | 20.0             | 20.0              | null   |

  @TestRailId:C132282
  Scenario: Verify working capital loan chargeback - UC36: two chargebacks in one period add up and undo of one subtracts only its amount
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency | breach |
      | true        | true   |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "06 January 2026" with 700.0 transaction amount on Working Capital loan
    When Admin sets the business date to "10 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "10 January 2026" with 300.0 transaction amount on Working Capital loan
    # --- Two chargebacks in period 1 ---
    When Admin sets the business date to "20 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    When Admin sets the business date to "25 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 30.0 transaction amount on the "1"th "REPAYMENT" transaction made on "10 January 2026" on Working Capital loan
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1080.0         | 1000.0     | 80.0              | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1080.0           | 80.0              | null   |
    # --- Undo of the second chargeback ---
    When Customer undo "1"th "CHARGEBACK" transaction made on "25 January 2026" on Working Capital loan
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0         | 1000.0     | 50.0              | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0           | 50.0              | null   |

  @TestRailId:C132283
  Scenario: Verify working capital loan chargeback - UC37: undo of a chargeback with the settings off keeps the minimum payments unchanged
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency | breach |
      | false       | false  |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "06 January 2026" with 1000.0 transaction amount on Working Capital loan
    # --- Chargeback with both settings off ---
    When Admin sets the business date to "20 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 50.0   |
      | principalOutstanding | 8050.0 |
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0         | 1000.0     | 0.0               | true                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |
    # --- Undo of the chargeback ---
    When Customer undo "1"th "CHARGEBACK" transaction made on "20 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 0.0    |
      | principalOutstanding | 8000.0 |
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0         | 1000.0     | 0.0               | true                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |

  @TestRailId:C132393
  Scenario Outline: Verify working capital loan chargeback - UC38: a chargeback after the maturity date starts new delinquency and breach periods - <case>
    When Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:
      | delinquency   | breach   |
      | <delinquency> | <breach> |
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 5000            | 100000       | 18                | 0        |
    When Admin sets the business date to "06 January 2026"
    And Customer makes repayment on "06 January 2026" with 5000.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    # --- Chargeback two months after the payoff ---
    When Admin sets the business date to "10 March 2026"
    And Customer makes chargeback with 5000.0 transaction amount on the "1"th "REPAYMENT" transaction made on "06 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount       | paidAmount | outstandingAmount    | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0               | 5000.0     | 0.0                  | true                  |
      | 2            | 2026-03-10 | 2026-04-08 | <delinquencyMinimum> | 0.0        | <delinquencyMinimum> | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |
      | 2            | 2026-03-10 | 2026-04-08 | <breachMinimum>  | <breachMinimum>   | null   |
    # --- COB after the end of the new period ---
    When Admin sets the business date to "09 April 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount       | paidAmount | outstandingAmount    | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0               | 5000.0     | 0.0                  | true                  |
      | 2            | 2026-03-10 | 2026-04-08 | <delinquencyMinimum> | 0.0        | <delinquencyMinimum> | false                 |
      | 3            | 2026-04-09 | 2026-05-08 | 1000.0               | 0.0        | 1000.0               | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |
      | 2            | 2026-03-10 | 2026-04-08 | <breachMinimum>  | <breachMinimum>   | true   |
      | 3            | 2026-04-09 | 2026-05-08 | 1000.0           | 1000.0            | null   |
    # --- Undo of the chargeback ---
    When Customer undo "1"th "CHARGEBACK" transaction made on "10 March 2026" on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0         | 5000.0     | 0.0               | true                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1000.0           | 0.0               | false  |

    Examples:
      | case                   | delinquency | breach | delinquencyMinimum | breachMinimum |
      | both settings on       | true        | true   | 5000.0             | 5000.0        |
      | both settings off      | false       | false  | 1000.0             | 1000.0        |

  @TestRailId:C132394
  Scenario: Verify working capital loan chargeback - UC39: a chargeback after the maturity date is on its own date in the amortization schedule
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 10000.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 1000.0         | 0.0              |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has exactly 2 payment rows
    When Admin sets the business date to "06 January 2026"
    And Customer makes chargeback with 5000.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    When Admin sets the business date to "07 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | expectedPaymentAmount | actualPaymentAmount | actualBalance | actualAmortizationAmount | chargebackAmount | chargebackAmortizationAmount | actualDiscountFeeBalance |
      | 1         | 2026-01-02 | 50.00                 | 10000.00            | 0.00          | 1000.00                  | 0.00             | 0.00                         | 0.00                     |
      | 2         | 2026-01-03 | 0.00                  | 0.00                | 0.00          | 0.00                     | 0.00             | 0.00                         | 0.00                     |
      | 3         | 2026-01-04 | 0.00                  | 0.00                | 0.00          | 0.00                     | 0.00             | 0.00                         | 0.00                     |
      | 4         | 2026-01-05 | 0.00                  | 0.00                | 0.00          | 0.00                     | 0.00             | 0.00                         | 0.00                     |
      | 5         | 2026-01-06 | 5000.00               | 0.00                | 4739.90       | 0.00                     | 5000.00          | -260.10                      | 260.10                   |
      | 6         | 2026-01-07 | 50.00                 |                     |               |                          |                  |                              |                          |
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 739.9          | 260.1            |
    When Customer undo "1"th "CHARGEBACK" transaction made on "06 January 2026" on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 1000.0         | 0.0              |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has exactly 2 payment rows

  @TestRailId:C132395
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC40: a RULE_BASED chargeback makes the fee due again on its original charge without a new accrual
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    And Customer makes repayment on "02 January 2026" with 60.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 60.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan has transactions:
      | transactionDate | type                      | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement              | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee              | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                 | 60.0              | 50.0             | 10.0              | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization | 9.61              |                  |                   |                       | false    |
      | 02 January 2026 | Accrual                   | 10.0              | 0.0              | 10.0              | 0.0                   | false    |
      | 03 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Chargeback                | 60.0              | 50.0             | 10.0              | 0.0                   | false    |
    And Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 10.0                | 10.0               | false | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 50.0   |
      | feeChargedBack       | 10.0   |
      | penaltyChargedBack   | 0.0    |
      | principalOutstanding | 9950.0 |
      | feeOutstanding       | 10.0   |
    And Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          | 50.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable   | 10.0  |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 60.0   |
    And a Working Capital Loan Balance Changed business event is raised with charges:
      | amount | amountChargedBack |
      | 10.0   | 10.0              |
    # --- The next repayment ---
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "05 January 2026" with 50.0 transaction amount on Working Capital loan
    Then Working Capital Loan Transactions tab has a "REPAYMENT" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | 145023       | Suspense/Clearing account | 50.0  |        |
      | ASSET     | 112601       | Loans Receivable          |       | 40.0   |
      | ASSET     | 112603       | Interest/Fee Receivable   |       | 10.0   |
    And Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid | Due Date        |
      | Working Capital Loan Fee | 10.0   | 20.0        | 10.0                | 0.0                | true | 02 January 2026 |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 17.26          | 982.74           |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | actualPaymentAmount | actualAmortizationAmount | chargebackAmount | chargebackAmortizationAmount |
      | 1         | 2026-01-02 | 50.00               | 9.61                     | 0.00             | 0.00                         |
      | 2         | 2026-01-03 | 50.00               | 9.57                     | 0.00             | 0.00                         |
      | 3         | 2026-01-04 | 0.00                | 0.00                     | 50.00            | -9.57                        |
      | 4         | 2026-01-05 | 40.00               | 7.65                     | 0.00             | 0.00                         |
    # Closing the loan
    When Customer makes repayment on "06 January 2026" with 9910.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 1000.0         | 0.0              |

  @TestRailId:C132396
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC41: a PRINCIPAL_ONLY chargeback of a repayment that paid a fee does not change the fee
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "PRINCIPAL_ONLY"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 1000     |
    When Admin sets the business date to "02 January 2026"
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    And Customer makes repayment on "02 January 2026" with 60.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 50.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 60.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan has transactions:
      | transactionDate | type                      | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement              | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 01 January 2026 | Discount Fee              | 1000.0            | 1000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment                 | 60.0              | 50.0             | 10.0              | 0.0                   | false    |
      | 02 January 2026 | Discount Fee Amortization | 9.61              |                  |                   |                       | false    |
      | 02 January 2026 | Accrual                   | 10.0              | 0.0              | 10.0              | 0.0                   | false    |
      | 03 January 2026 | Repayment                 | 50.0              | 50.0             | 0.0               | 0.0                   | false    |
      | 03 January 2026 | Discount Fee Amortization | 9.57              |                  |                   |                       | false    |
      | 04 January 2026 | Chargeback                | 60.0              | 60.0             | 0.0               | 0.0                   | false    |
    And Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 0.0                 | 0.0                | true | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 60.0   |
      | feeChargedBack       | 0.0    |
      | penaltyChargedBack   | 0.0    |
      | principalOutstanding | 9960.0 |
      | feeOutstanding       | 0.0    |
    And Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          | 60.0  |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 60.0   |
    And a Working Capital Loan Balance Changed business event is raised with charges:
      | amount | amountChargedBack |
      | 10.0   | 0.0               |
    # --- The next repayment ---
    When Admin sets the business date to "05 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "05 January 2026" with 50.0 transaction amount on Working Capital loan
    Then Working Capital Loan Transactions tab has a "REPAYMENT" transaction with date "05 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | 145023       | Suspense/Clearing account | 50.0  |        |
      | ASSET     | 112601       | Loans Receivable          |       | 50.0   |
    And Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 0.0                 | 0.0                | true | 02 January 2026 |
    When Admin sets the business date to "06 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 17.26          | 982.74           |
    When Admin retrieves the projected amortization schedule
    Then The retrieved amortization schedule has payments with the following details for the listed payment numbers:
      | paymentNo | date       | actualPaymentAmount | actualAmortizationAmount | chargebackAmount | chargebackAmortizationAmount |
      | 1         | 2026-01-02 | 50.00               | 9.61                     | 0.00             | 0.00                         |
      | 2         | 2026-01-03 | 50.00               | 9.57                     | 0.00             | 0.00                         |
      | 3         | 2026-01-04 | 0.00                | 0.00                     | 60.00            | -11.49                       |
      | 4         | 2026-01-05 | 50.00               | 9.57                     | 0.00             | 0.00                         |
    # Closing the loan
    When Customer makes repayment on "06 January 2026" with 9910.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working capital loan account has the correct data:
      | realizedIncome | unrealizedIncome |
      | 1000.0         | 0.0              |

  @TestRailId:C132397
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC42: partial RULE_BASED chargebacks take only what is left and an undo splits the later chargeback again
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_PENALTY" specified due date charge to working capital loan with "02 January 2026" due date and 5.0 transaction amount
    And Customer makes repayment on "02 January 2026" with 100.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes chargeback with 3.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Customer makes chargeback with 9.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    When Admin sets the business date to "05 January 2026"
    And Customer makes chargeback with 88.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 100.0             | 85.0             | 10.0              | 5.0                   | false    |
      | 02 January 2026 | Accrual      | 10.0              | 0.0              | 10.0              | 0.0                   | false    |
      | 02 January 2026 | Accrual      | 5.0               | 0.0              | 0.0               | 5.0                   | false    |
      | 03 January 2026 | Chargeback   | 3.0               | 0.0              | 0.0               | 3.0                   | false    |
      | 04 January 2026 | Chargeback   | 9.0               | 0.0              | 7.0               | 2.0                   | false    |
      | 05 January 2026 | Chargeback   | 88.0              | 85.0             | 3.0               | 0.0                   | false    |
    And Working Capital Loan has charges with the following data:
      | Charge Name                  | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee     | 10.0   | 10.0        | 10.0                | 10.0               | false | 02 January 2026 |
      | Working Capital Loan Penalty | 5.0    | 5.0         | 5.0                 | 5.0                | false | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalOutstanding | 9000.0 |
      | feeOutstanding       | 10.0   |
      | penaltyOutstanding   | 5.0    |
    And a Working Capital Loan Balance Changed business event is raised with transaction type totals:
      | totalChargeback | principalChargedBack | feeChargedBack | penaltyChargedBack |
      | 100.0           | 85.0                 | 10.0           | 5.0                |
    # --- Undo of the second chargeback ---
    When Customer undo "1"th "CHARGEBACK" transaction made on "04 January 2026" on Working Capital loan
    Then Working Capital Loan has transactions:
      | transactionDate | type         | transactionAmount | principalPortion | feeChargesPortion | penaltyChargesPortion | reversed |
      | 01 January 2026 | Disbursement | 9000.0            | 9000.0           | 0.0               | 0.0                   | false    |
      | 02 January 2026 | Repayment    | 100.0             | 85.0             | 10.0              | 5.0                   | false    |
      | 02 January 2026 | Accrual      | 10.0              | 0.0              | 10.0              | 0.0                   | false    |
      | 02 January 2026 | Accrual      | 5.0               | 0.0              | 0.0               | 5.0                   | false    |
      | 03 January 2026 | Chargeback   | 3.0               | 0.0              | 0.0               | 3.0                   | false    |
      | 04 January 2026 | Chargeback   | 9.0               | 0.0              | 7.0               | 2.0                   | true     |
      | 05 January 2026 | Chargeback   | 88.0              | 76.0             | 10.0              | 2.0                   | false    |
    And Working Capital Loan has charges with the following data:
      | Charge Name                  | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee     | 10.0   | 10.0        | 10.0                | 10.0               | false | 02 January 2026 |
      | Working Capital Loan Penalty | 5.0    | 5.0         | 5.0                 | 5.0                | false | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalOutstanding | 8991.0 |
      | feeOutstanding       | 10.0   |
      | penaltyOutstanding   | 5.0    |
    # Closing the loan
    When Customer makes repayment on "05 January 2026" with 9006.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132398
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC43: a RULE_BASED chargeback on a charged-off loan debits the charge-off income of the fee and the penalty
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_PENALTY" specified due date charge to working capital loan with "02 January 2026" due date and 5.0 transaction amount
    And Customer makes repayment on "02 January 2026" with 100.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin charges off the Working Capital loan on "03 January 2026"
    When Admin sets the business date to "04 January 2026"
    And Customer makes chargeback with 100.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan Transactions tab has a "CHARGEBACK" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt      | 85.0  |        |
      | INCOME    | 404008       | Fee Charge Off            | 10.0  |        |
      | INCOME    | 404008       | Fee Charge Off            | 5.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 100.0  |
    When Customer undo "1"th "CHARGEBACK" transaction made on "04 January 2026" on Working Capital loan
    Then Working Capital Loan Transactions tab has a reversed "CHARGEBACK" transaction with date "04 January 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt      | 85.0  |        |
      | INCOME    | 404008       | Fee Charge Off            | 10.0  |        |
      | INCOME    | 404008       | Fee Charge Off            | 5.0   |        |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 100.0  |
      | EXPENSE   | 744007       | Credit Loss/Bad Debt      |       | 85.0   |
      | INCOME    | 404008       | Fee Charge Off            |       | 10.0   |
      | INCOME    | 404008       | Fee Charge Off            |       | 5.0    |
      | LIABILITY | 145023       | Suspense/Clearing account | 100.0 |        |
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 0.0   |
      | feeChargedBack       | 0.0   |
      | penaltyChargedBack   | 0.0   |
      | feeOutstanding       | 0.0   |
      | penaltyOutstanding   | 0.0   |

  @TestRailId:C132399
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC44: the minimum payment caps keep the charged-back fee near the end of the loan
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin sets the business date to "01 January 2026"
    And Admin creates WC Delinquency Bucket With Values:
      | frequency | frequencyType | minimumPayment | minimumPaymentType |
      | 30        | DAYS          | 1000           | FLAT               |
    And Admin creates a new Working Capital Breach Configuration:
      | breachFrequency | breachFrequencyType | breachAmountCalculationType | breachAmount |
      | 30              | DAYS                | FLAT                        | 1000         |
    And Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 100             | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    # --- Repayment ---
    And Customer makes repayment on "02 January 2026" with 110.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 110.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 100.0 |
      | feeChargedBack       | 10.0  |
      | principalOutstanding | 100.0 |
      | feeOutstanding       | 10.0  |
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount |
      | 1            | 2026-01-01 | 2026-01-02 | 110.0          | 110.0      | 0.0               |
      | 2            | 2026-01-03 | 2026-02-01 | 110.0          | 0.0        | 110.0             |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount |
      | 1            | 2026-01-01 | 2026-01-02 | 110.0            | 0.0               |
      | 2            | 2026-01-03 | 2026-02-01 | 110.0            | 110.0             |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 110.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132400
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC45: an overpayment pays the charged-back fee and principal back at once
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    # --- Repayment ---
    And Customer makes repayment on "02 January 2026" with 9110.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 50.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    And Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 0.0                 | 0.0                | true | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 0.0   |
      | feeChargedBack       | 0.0   |
      | principalOutstanding | 0.0   |
      | feeOutstanding       | 0.0   |
      | overpaymentAmount    | 50.0  |

  @TestRailId:C132401
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC46: a backdated repayment changes the split of the chargeback on replay
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Customer makes repayment on "03 January 2026" with 60.0 transaction amount on Working Capital loan
    When Admin sets the business date to "04 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 60.0 transaction amount on the "1"th "REPAYMENT" transaction made on "03 January 2026" on Working Capital loan
    Then Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 10.0                | 10.0               | false | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 50.0   |
      | feeChargedBack       | 10.0   |
      | principalOutstanding | 9000.0 |
      | feeOutstanding       | 10.0   |
    # --- Backdated repayment ---
    When Customer makes repayment on "02 January 2026" with 5.0 transaction amount on Working Capital loan
    Then Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 5.0                 | 5.0                | false | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 55.0   |
      | feeChargedBack       | 5.0    |
      | principalOutstanding | 9000.0 |
      | feeOutstanding       | 5.0    |
    # Closing the loan
    When Customer makes repayment on "04 January 2026" with 9005.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"

  @TestRailId:C132402
  @SerialChargeAccrualConfig
  Scenario: Verify working capital loan chargeback - UC47: a waiver of a charged-back fee removes the amount that is due again
    When Global config "charge-accrual-date" value set to "due-date"
    And Admin creates a Working Capital Loan Product with chargeback credit allocation strategy "RULE_BASED" and order "PENALTY,FEE,PRINCIPAL"
    And Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct     | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_CHARGEBACK | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    And Admin adds "WORKING_CAPITAL_SPECIFIED_DUE_DATE_FEE" specified due date charge to working capital loan with "02 January 2026" due date and 10.0 transaction amount
    And Customer makes repayment on "02 January 2026" with 60.0 transaction amount on Working Capital loan
    When Admin sets the business date to "03 January 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    # --- Chargeback ---
    And Customer makes chargeback with 60.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 10.0                | 10.0               | false | 02 January 2026 |
    # --- Charge waiver ---
    When Admin waives the last added charge on working capital loan
    Then Working Capital Loan has charges with the following data:
      | Charge Name              | Amount | Amount Paid | Amount Charged Back | Amount Outstanding | Paid  | Due Date        |
      | Working Capital Loan Fee | 10.0   | 10.0        | 10.0                | 0.0                | false | 02 January 2026 |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalOutstanding | 9000.0 |
      | feeOutstanding       | 0.0    |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 9000.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
