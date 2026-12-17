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
  Scenario: Verify working capital loan chargeback - UC2: a chargeback on an overpaid loan is rejected
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 9100.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "OVERPAID"
    And Initiating a chargeback with 150.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                          |
      | 400                | chargeback.not.allowed.for.loan.status |
    When Admin sets the business date to "05 January 2026"
    Then Initiating a chargeback with 150.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                          |
      | 400                | chargeback.not.allowed.for.loan.status |
    And Working Capital loan status will be "OVERPAID"
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 0.0   |
      | principalOutstanding | 0.0   |
      | overpaymentAmount    | 100.0 |

  @TestRailId:C132205
  Scenario: Verify working capital loan chargeback - UC3: a chargeback on a closed loan is rejected
    When Admin sets the business date to "01 January 2026"
    And Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:
      | LoanProduct         | submittedOnDate | expectedDisbursementDate | principalAmount | totalPayment | periodPaymentRate | discount |
      | WCLP_ACC_DEF_REV_AM | 01 January 2026 | 01 January 2026          | 9000            | 100000       | 18                | 0        |
    When Admin sets the business date to "02 January 2026"
    And Customer makes repayment on "02 January 2026" with 9000.0 transaction amount on Working Capital loan
    Then Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Initiating a chargeback with 150.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                          |
      | 400                | chargeback.not.allowed.for.loan.status |
    When Admin sets the business date to "05 January 2026"
    Then Initiating a chargeback with 150.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                          |
      | 400                | chargeback.not.allowed.for.loan.status |
    And Working Capital loan status will be "CLOSED_OBLIGATIONS_MET"
    And Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 0.0   |
      | principalOutstanding | 0.0   |
      | overpaymentAmount    | 0.0   |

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
  Scenario: Verify working capital loan chargeback - UC10: a loan of a RULE_BASED product copies the rule and the chargeback is rejected until rule based allocation is supported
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
    Then Initiating a chargeback with 400.0 transaction amount on the "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan results an error with the following data:
      | HTTP response code | Error message                                                                                                       |
      | 403                | Chargeback is not supported yet on a working capital loan whose chargeback credit allocation strategy is RULE_BASED |
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 0.0    |
      | principalOutstanding | 8000.0 |
    # Closing the loan
    When Customer makes repayment on "03 January 2026" with 8000.0 transaction amount on Working Capital loan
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

  Scenario Outline: Verify working capital loan chargeback - UC20: the product settings control the minimum payments that the chargeback raises - <case>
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

  Scenario: Verify working capital loan chargeback - UC21: the raised minimum payments are met when the customer pays the amount again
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

  Scenario: Verify working capital loan chargeback - UC22: a chargeback in the second period keeps the first period and undo restores the second period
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

  Scenario: Verify working capital loan chargeback - UC23: a product update does not change the minimum payment settings of an existing loan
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

  Scenario: Verify working capital loan chargeback - UC24: an overpayment of a backdated repayment counts only once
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
    # The backdated repayment overpays the loan by 20 before the chargeback, so on replay only 30 is principal owed again
    And Customer makes repayment on "10 January 2026" with 520.0 transaction amount on Working Capital loan
    Then Working Capital loan balance payload contains the following fields:
      | field                | value |
      | principalChargedBack | 30.0  |
      | principalOutstanding | 30.0  |
      | overpaymentAmount    | 0.0   |
    And Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0         | 1020.0     | 30.0              | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0           | 30.0              | null   |
    # A payment of 10 is not enough
    When Customer makes repayment on "20 January 2026" with 10.0 transaction amount on Working Capital loan
    And Admin sets the business date to "01 February 2026"
    And Admin runs inline COB job for Working Capital Loan by loanId
    Then Working Capital loan delinquency range schedule has the following data:
      | periodNumber | fromDate   | toDate     | expectedAmount | paidAmount | outstandingAmount | minPaymentCriteriaMet |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0         | 1030.0     | 20.0              | false                 |
      | 2            | 2026-01-31 | 2026-03-01 | 20.0           | 0.0        | 20.0              | null                  |
    And Working Capital loan breach schedule has the following data:
      | periodNumber | fromDate   | toDate     | minPaymentAmount | outstandingAmount | breach |
      | 1            | 2026-01-01 | 2026-01-30 | 1050.0           | 20.0              | true   |
      | 2            | 2026-01-31 | 2026-03-01 | 20.0             | 20.0              | null   |
