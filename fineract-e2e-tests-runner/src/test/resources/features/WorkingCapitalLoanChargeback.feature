@WorkingCapital
@WorkingCapitalLoanChargebackFeature
Feature: Working Capital Loan Chargeback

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
    And Customer undo "1"th "REPAYMENT" transaction made on "02 January 2026" on Working Capital loan
    Then Working Capital loan status will be "ACTIVE"
    And Working Capital loan balance payload contains the following fields:
      | field                | value  |
      | principalChargedBack | 0.0    |
      | principalOutstanding | 9000.0 |
      | totalPaidPrincipal   | 0.0    |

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

  Scenario: Verify working capital loan chargeback - UC11: the instalment of the chargeback day is paid, so the day nets to nothing and COB posts no amortization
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

  Scenario: Verify working capital loan chargeback - UC12: a chargeback on a day without a repayment takes back the fee of the charged-back repayment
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

  Scenario: Verify working capital loan chargeback - UC13: the instalment and the chargeback are paid on the chargeback day, so the loan is back on plan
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

  Scenario: Verify working capital loan chargeback - UC14: undo of a chargeback gives back the fee it took back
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
