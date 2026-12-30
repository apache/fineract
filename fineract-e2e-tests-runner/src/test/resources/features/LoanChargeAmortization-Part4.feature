@LoanChargeAmortizationFeature
Feature: Charge amortization configuration on the loan charge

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

  @TestRailId:C132415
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

  @TestRailId:C132416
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

  @TestRailId:C132417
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

  @TestRailId:C132418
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

  @TestRailId:C132419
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

  @TestRailId:C132420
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

  @TestRailId:C132421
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

  @TestRailId:C132422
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

  @TestRailId:C132423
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

  @TestRailId:C132424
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

  @TestRailId:C132425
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

  @TestRailId:C132426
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

  @TestRailId:C132427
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

  @TestRailId:C132428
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

  @TestRailId:C132429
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

  @TestRailId:C132430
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

  @TestRailId:C132431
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

  @TestRailId:C132432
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

  @TestRailId:C132433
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

  @TestRailId:C132434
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

  @TestRailId:C132435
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

  @TestRailId:C132436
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

  @TestRailId:C132437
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

  @TestRailId:C132438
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
