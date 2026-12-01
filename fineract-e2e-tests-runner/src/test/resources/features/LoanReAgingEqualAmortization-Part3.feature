@LoanReAgingEqualAmortizationFeature
Feature: LoanReAgingEqualAmortization - Part3

  @TestRailId:C4339 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging on 1st installment after repay and charge on 1st due with partially paid installment; adjust to last - interest bearing loan with equal amortization; outstanding full interest - UC4.2
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |

    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 34.02 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 66.95           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.23           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.41           | 16.82         | 0.19     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 17.01           | 16.4          | 0.1      | 0.0  | 0.0       | 16.5  | 0.0   | 0.0        | 0.0  | 16.5        |
      | 6  | 30   | 01 July 2024     | 01 February 2024 | 0.0             | 17.01         | 0.0      | 0.0  | 0.0       | 17.01 | 17.01 | 17.01      | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.55     | 0.0  | 0.0       | 101.55 | 34.02 | 17.01      | 0.0  | 67.53       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 34.02  | 33.44     | 0.58     | 0.0  | 0.0       | 66.56        | false    | false    |

    When Admin sets the business date to "21 February 2024"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 8 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 20   | 21 February 2024  | 21 February 2024 | 66.56           | 17.01         | 0.0      | 0.0  | 0.0       | 17.01 | 17.01 | 17.01      | 0.0  | 0.0         |
      | 3  | 40   | 01 April 2024     |                  | 55.46           | 11.1          | 0.16     | 0.0  | 0.0       | 11.26 | 0.0   | 0.0        | 0.0  | 11.26       |
      | 4  | 30   | 01 May 2024       |                  | 44.36           | 11.1          | 0.16     | 0.0  | 0.0       | 11.26 | 0.0   | 0.0        | 0.0  | 11.26       |
      | 5  | 31   | 01 June 2024      |                  | 33.26           | 11.1          | 0.16     | 0.0  | 0.0       | 11.26 | 0.0   | 0.0        | 0.0  | 11.26       |
      | 6  | 30   | 01 July 2024      |                  | 22.16           | 11.1          | 0.16     | 0.0  | 0.0       | 11.26 | 0.0   | 0.0        | 0.0  | 11.26       |
      | 7  | 31   | 01 August 2024    |                  | 11.06           | 11.1          | 0.16     | 0.0  | 0.0       | 11.26 | 0.0   | 0.0        | 0.0  | 11.26       |
      | 8  | 31   | 01 September 2024 |                  |  0.0            | 11.06         | 0.17     | 0.0  | 0.0       | 11.23 | 0.0   | 0.0        | 0.0  | 11.23       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.55     | 0.0  | 0.0       | 101.55 | 34.02 | 17.01      | 0.0  | 67.53       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 34.02  | 33.44     | 0.58     | 0.0  | 0.0       | 66.56        | false    | false    |
      | 21 February 2024 | Re-age           | 67.53  | 66.56     | 0.97     | 0.0  |  0.0      | 0.0          | false    | false    |

    When Loan Pay-off is made on "21 February 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4340 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging on date after maturity date after repay and chargeback on 1st due with partially paid installment; adjust to last - interest bearing loan with equal amortization; outstanding full interest - UC4.3
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |

    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 25 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.0            | 16.57         | 0.44     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.33           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.57           | 16.76         | 0.25     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.71           | 16.86         | 0.15     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.71         | 0.05     | 0.0  | 0.0       | 16.76 | 7.99  | 7.99       | 0.0  | 8.77        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 1.81     | 0.0  | 0.0       | 101.81 | 25.0 | 7.99       | 0.0  | 76.81       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 25.0   | 24.42     | 0.58     | 0.0  | 0.0       | 75.58        | false    | false    |

    When Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.1            | 33.48         | 0.54     | 0.0  | 0.0       | 34.02 | 0.0   | 0.0        | 0.0  | 34.02       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.67           | 16.76         | 0.25     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.81           | 16.86         | 0.15     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.81         | 0.05     | 0.0  | 0.0       | 16.86 | 7.99  | 7.99       | 0.0  | 8.87        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 117.01        | 1.91     | 0.0  | 0.0       | 118.92 | 25.0 | 7.99       | 0.0  | 93.92       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 25.0   | 24.42     | 0.58     | 0.0  | 0.0       | 75.58        | false    | false    |
      | 01 February 2024 | Chargeback       | 17.01  | 17.01     | 0.0      | 0.0  | 0.0       | 92.59        | false    | false    |

    When Admin sets the business date to "01 March 2024"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate      | numberOfInstallments | reAgeInterestHandling             |
      | 1               | MONTHS        | 01 August 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 8 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 01 March 2024    | 92.59           |  7.99         | 0.0      | 0.0  | 0.0       | 7.99  | 7.99  | 7.99       | 0.0  | 0.0         |
      | 3  | 153  | 01 August 2024    |                  | 77.16           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 4  | 31   | 01 September 2024 |                  | 61.73           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 5  | 30   | 01 October 2024   |                  | 46.3            | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 6  | 31   | 01 November 2024  |                  | 30.87           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 7  | 30   | 01 December 2024  |                  | 15.44           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 8  | 31   | 01 January 2025   |                  |  0.0            | 15.44         | 0.23     | 0.0  | 0.0       | 15.67 | 0.0   | 0.0        | 0.0  | 15.67       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 117.01        | 1.91     | 0.0  | 0.0       | 118.92 | 25.0  | 7.99       | 0.0  | 93.92       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 25.0   | 24.42     | 0.58     | 0.0  | 0.0       | 75.58        | false    | false    |
      | 01 February 2024 | Chargeback       | 17.01  | 17.01     | 0.0      | 0.0  | 0.0       | 92.59        | false    | false    |
      | 01 March 2024    | Re-age           | 93.92  | 92.59     | 1.33     | 0.0  | 0.0       | 0.0          | false    | false    |

    When Loan Pay-off is made on "01 MArch 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4341 @AdvancedPaymentAllocation
  Scenario: Verify Loan backdated re-aging on 1st installment after repay and chargeback on 1st due with partially paid installment; adjust to next - interest bearing loan with equal amortization; outstanding full interest - UC4.4
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |

    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 25 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.0            | 16.57         | 0.44     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.33           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.57           | 16.76         | 0.25     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.71           | 16.86         | 0.15     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.71         | 0.05     | 0.0  | 0.0       | 16.76 | 7.99  | 7.99       | 0.0  | 8.77        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 1.81     | 0.0  | 0.0       | 101.81 | 25.0 | 7.99       | 0.0  | 76.81       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 25.0   | 24.42     | 0.58     | 0.0  | 0.0       | 75.58        | false    | false    |

    When Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.1            | 33.48         | 0.54     | 0.0  | 0.0       | 34.02 | 0.0   | 0.0        | 0.0  | 34.02       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.67           | 16.76         | 0.25     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.81           | 16.86         | 0.15     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.81         | 0.05     | 0.0  | 0.0       | 16.86 | 7.99  | 7.99       | 0.0  | 8.87        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 117.01        | 1.91     | 0.0  | 0.0       | 118.92 | 25.0 | 7.99       | 0.0  | 93.92       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 25.0   | 24.42     | 0.58     | 0.0  | 0.0       | 75.58        | false    | false    |
      | 01 February 2024 | Chargeback       | 17.01  | 17.01     | 0.0      | 0.0  | 0.0       | 92.59        | false    | false    |

    When Admin sets the business date to "01 March 2024"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 March 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 8 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 01 March 2024    | 92.59           | 7.99          | 0.0      | 0.0  | 0.0       |  7.99 | 7.99  | 7.99       | 0.0  | 0.0         |
      | 3  |  0   | 01 March 2024    |                  | 77.16           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 4  | 31   | 01 April 2024    |                  | 61.73           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 5  | 30   | 01 May 2024      |                  | 46.3            | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 6  | 31   | 01 June 2024     |                  | 30.87           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 7  | 30   | 01 July 2024     |                  | 15.44           | 15.43         | 0.22     | 0.0  | 0.0       | 15.65 | 0.0   | 0.0        | 0.0  | 15.65       |
      | 8  | 31   | 01 August 2024   |                  |  0.0            | 15.44         | 0.23     | 0.0  | 0.0       | 15.67 | 0.0   | 0.0        | 0.0  | 15.67       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 117.01        | 1.91     | 0.0  | 0.0       | 118.92 | 25.0  | 7.99       | 0.0  | 93.92       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 25.0   | 24.42     | 0.58     | 0.0  | 0.0       | 75.58        | false    | false    |
      | 01 February 2024 | Chargeback       | 17.01  | 17.01     | 0.0      | 0.0  | 0.0       | 92.59        | false    | false    |
      | 01 March 2024    | Re-age           | 93.92  | 92.59     | 1.33     | 0.0  | 0.0       | 0.0          | false    | false    |

    When Loan Pay-off is made on "1 March 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4524 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with charge-off with zero interest after re-age - interest bearing loan with equal amortization; outstanding payable interest - UC1.1
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_ZERO_INTEREST_CHARGE_OFF | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
# --- charge-off with zero interest behaviour --- #
    When Admin sets the business date to "01 April 2024"
    And Admin does charge-off the loan on "01 April 2024"
    Then LoanBalanceChangedBusinessEvent is created on "01 April 2024"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement       | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment          | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual            | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age             | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual Adjustment | 0.45   | 0.0       | 0.45     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Charge-off         | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4537 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with charge-off with zero interest after re-age - interest bearing loan with equal amortization; outstanding full interest - UC1.2
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_ZERO_INTEREST_CHARGE_OFF | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
# --- charge-off with zero interest behaviour --- #
    When Admin sets the business date to "01 April 2024"
    And Admin does charge-off the loan on "01 April 2024"
    Then LoanBalanceChangedBusinessEvent is created on "01 April 2024"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement       | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment          | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual            | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age             | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual Adjustment | 0.19   | 0.0       | 0.19     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Charge-off         | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4538 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with charge-off with accelerate maturity after re-age - interest bearing loan with equal amortization; outstanding payable interest - UC2.1
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_ACCELERATE_MATURITY_CHARGE_OFF_BEHAVIOUR | 01 January 2024   | 100            | 7                       | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
# --- charge-off with accelerate maturity behaviour --- #
    When Admin sets the business date to "01 April 2024"
    And Admin does charge-off the loan on "01 April 2024"
    Then LoanBalanceChangedBusinessEvent is created on "01 April 2024"
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024    |                  | 0.0             | 83.57         | 0.71     | 0.0  | 0.0       | 84.28 | 0.0   | 0.0        | 0.0  | 84.28       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual          | 0.02   | 0.0       | 0.02     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Charge-off       | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4525 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with charge-off with accelerate maturity after re-age - interest bearing loan with equal amortization; outstanding full interest - UC2.2
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                                  | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_ACCELERATE_MATURITY_CHARGE_OFF_BEHAVIOUR | 01 January 2024   | 100            | 7                       | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
# --- charge-off with accelerate maturity behaviour --- #
    When Admin sets the business date to "01 April 2024"
    And Admin does charge-off the loan on "01 April 2024"
    Then LoanBalanceChangedBusinessEvent is created on "01 April 2024"
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024    |                  | 0.0             | 83.57         | 1.51     | 0.0  | 0.0       | 85.08 | 0.0   | 0.0        | 0.0  | 85.08       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual          | 0.82   | 0.0       | 0.82     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Charge-off       | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4526 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging trn with charge-off after re-aging - interest bearing loan with equal amortization; outstanding payable interest - UC3.1
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_INTEREST_RECALCULATION_DAILY_TILL_PRECLOSE | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
# --- re-aging transaction with default behaviour --- #
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
# --- charge-off regular --- #
    When Admin sets the business date to "01 April 2024"
    And Admin does charge-off the loan on "01 April 2024"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement       | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment          | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual            | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age             | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual Adjustment | 0.45   | 0.0       | 0.45     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Charge-off         | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4539 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging trn with charge-off after re-aging - interest bearing loan with equal amortization; outstanding full interest - UC3.2
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_INTEREST_RECALCULATION_DAILY_TILL_PRECLOSE | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
# --- repayment transaction --- #
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
# --- charge-off regular --- #
    And Admin does charge-off the loan on "15 March 2024"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type   | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement       | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment          | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual            | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age             | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Accrual Adjustment | 0.44   | 0.0       | 0.44     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Charge-off         | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "15 March 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4527 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with Contract Termination after re-age - interest bearing loan with equal amortization; outstanding payable interest - UC4.1
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_CONTRACT_TERMINATION | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual           | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Admin sets the business date to "01 April 2024"
    And Admin successfully terminates loan contract
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024    |                  | 0.0             | 83.57         | 0.71     | 0.0  | 0.0       | 84.28 | 0.0   | 0.0        | 0.0  | 84.28       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement         | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment            | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual              | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age               | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual              | 0.02   | 0.0       | 0.02     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Contract Termination | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4540 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with Contract Termination after re-age - interest bearing loan with equal amortization; outstanding full interest - UC4.2
    When Admin sets the business date to "01 January 2024"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_CONTRACT_TERMINATION | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    When Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
# --- re-aging transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual          | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age           | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Admin sets the business date to "01 April 2024"
    And Admin successfully terminates loan contract
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024    |                  | 0.0             | 83.57         | 1.51     | 0.0  | 0.0       | 85.08 | 0.0   | 0.0        | 0.0  | 85.08       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type     | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement         | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment            | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 14 March 2024    | Accrual              | 1.27   | 0.0       | 1.27     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 15 March 2024    | Re-age               | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Accrual              | 0.82   | 0.0       | 0.82     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Contract Termination | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "01 April 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C4528 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with Write-Off after re-age - interest bearing loan with equal amortization; outstanding full interest - UC5
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                                                   | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
# --- 1st installment paid --- #
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    |                  | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |                  | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |                  | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |                  | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0   | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |                  | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0   | 0.0        | 0.0  | 17.0        |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 17.01 | 0.0        | 0.0  | 85.04       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
# --- re-age transaction --- #
    When Admin sets the business date to "15 March 2024"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 01 April 2024 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024  | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024     | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 17   | 01 April 2024     |                  | 69.64           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 5  | 30   | 01 May 2024       |                  | 55.71           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 6  | 31   | 01 June 2024      |                  | 41.78           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 7  | 30   | 01 July 2024      |                  | 27.85           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 8  | 31   | 01 August 2024    |                  | 13.92           | 13.93         | 0.25     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
      | 9  | 31   | 01 September 2024 |                  | 0.0             | 13.92         | 0.26     | 0.0  | 0.0       | 14.18 | 0.0   | 0.0        | 0.0  | 14.18       |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 2.09     | 0.0  | 0.0       | 102.09 | 17.01 | 0.0        | 0.0  | 85.08       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 15 March 2024    | Re-age           | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Admin sets the business date to "01 April 2024"
    And Admin does write-off the loan on "01 April 2024"
    Then Loan status will be "CLOSED_WRITTEN_OFF"
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2024  | Disbursement           | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    | false    |
      | 01 February 2024 | Repayment              | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    | false    |
      | 15 March 2024    | Re-age                 | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 01 April 2024    | Close (as written-off) | 85.08  | 83.57     | 1.51     | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan has 0 outstanding amount
    Then Loan's all installments have obligations met


  @TestRailId:C70226 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with after maturity date with charge n+1 - interest bearing loan with equal amortization; outstanding full interest - UC1
    When Admin sets the business date to "10 March 2026"
    And Admin creates a client with random data
    And Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 01 January 2026   | 1000           | 0                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 2                 | MONTHS                | 1              | MONTHS                 | 2                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0  | 375.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0  | 375.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
# --- repayment at current date --- #
    And Customer makes "AUTOPAY" repayment on "10 March 2026" with 100 EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 100.0 | 0.0        | 100.0 | 275.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0   | 375.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 350.0 | 0.0        | 100.0 | 650.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
    And Admin adds "LOAN_NSF_FEE" due date charge with "10 March 2026" due date and 12 EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 100.0 | 0.0        | 100.0 | 275.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0   | 375.0       |
      | 4  | 9    | 10 March 2026    |                 | 0.0             | 0.0           | 0.0      | 0.0  | 12.0      | 12.0  | 0.0   | 0.0        | 0.0   | 12.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 12.0      | 1012.0 | 350.0 | 0.0        | 100.0 | 662.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
    Then Loan Charges tab has the following data:
      | Name    | isPenalty | Payment due at     | Due as of     | Calculation type | Due  | Paid | Waived | Outstanding |
      | NSF fee | true      | Specified due date | 10 March 2026 | Flat             | 12.0 | 0.0  | 0.0    | 12.0        |
# --- re-age transaction --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 10 April 2026 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026   |                 | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026   | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0  | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026  | 10 March 2026   | 650.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 100.0 | 0.0         |
      | 3  | 28   | 01 March 2026     | 10 March 2026   | 650.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0   | 0.0         |
      | 4  | 40   | 10 April 2026     |                 | 541.67          | 108.33        | 0.0      | 0.0  | 2.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 5  | 30   | 10 May 2026       |                 | 433.34          | 108.33        | 0.0      | 0.0  | 2.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 6  | 31   | 10 June 2026      |                 | 325.01          | 108.33        | 0.0      | 0.0  | 2.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 7  | 30   | 10 July 2026      |                 | 216.68          | 108.33        | 0.0      | 0.0  | 2.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 8  | 31   | 10 August 2026    |                 | 108.35          | 108.33        | 0.0      | 0.0  | 2.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 9  | 31   | 10 September 2026 |                 | 0.0             | 108.35        | 0.0      | 0.0  | 2.0       | 110.35 | 0.0   | 0.0        | 0.0   | 110.35      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 12.0      | 1012.0 | 350.0 | 0.0        | 100.0 | 662.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
      | 10 March 2026    | Re-age           | 662.0  | 650.0     | 0.0      | 0.0  | 12.0      | 0.0          | false    | false    |
    When Loan Pay-off is made on "10 March 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C70227 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with after maturity date with charge n+1 - interest bearing loan with equal amortization; outstanding payable interest - UC2
    When Admin sets the business date to "10 March 2026"
    And Admin creates a client with random data
    And Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 01 January 2026   | 1000           | 0                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 2                 | MONTHS                | 1              | MONTHS                 | 2                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0  | 375.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0  | 375.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
# --- repayment at current date --- #
    And Customer makes "AUTOPAY" repayment on "10 March 2026" with 100 EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 100.0 | 0.0        | 100.0 | 275.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0   | 375.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 350.0 | 0.0        | 100.0 | 650.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "10 March 2026" due date and 12 EUR transaction amount
    Then Loan Charges tab has the following data:
      | Name       | isPenalty | Payment due at     | Due as of        | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee | false     | Specified due date | 10 March 2026 | Flat             | 12.0 | 0.0  | 0.0    | 12.0        |
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 100.0 | 0.0        | 100.0 | 275.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0   | 375.0       |
      | 4  | 9    | 10 March 2026    |                 | 0.0             | 0.0           | 0.0      | 12.0 | 0.0       | 12.0  | 0.0   | 0.0        | 0.0   | 12.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 12.0 | 0.0       | 1012.0 | 350.0 | 0.0        | 100.0 | 662.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
# --- re-age transaction --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 10 April 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026   |                 | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026   | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0  | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026  | 10 March 2026   | 650.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 100.0 | 0.0         |
      | 3  | 28   | 01 March 2026     | 10 March 2026   | 650.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0   | 0.0         |
      | 4  | 40   | 10 April 2026     |                 | 541.67          | 108.33        | 0.0      | 2.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 5  | 30   | 10 May 2026       |                 | 433.34          | 108.33        | 0.0      | 2.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 6  | 31   | 10 June 2026      |                 | 325.01          | 108.33        | 0.0      | 2.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 7  | 30   | 10 July 2026      |                 | 216.68          | 108.33        | 0.0      | 2.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 8  | 31   | 10 August 2026    |                 | 108.35          | 108.33        | 0.0      | 2.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 9  | 31   | 10 September 2026 |                 | 0.0             | 108.35        | 0.0      | 2.0  | 0.0       | 110.35 | 0.0   | 0.0        | 0.0   | 110.35      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 12.0 | 0.0       | 1012.0 | 350.0 | 0.0        | 100.0 | 662.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
      | 10 March 2026    | Re-age           | 662.0  | 650.0     | 0.0      | 12.0 | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "10 March 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C70228 @AdvancedPaymentAllocation
  Scenario: Verify Loan re-aging transaction with after maturity date with chargeback n+1 - interest bearing loan with equal amortization; outstanding payable interest - UC3
    When Admin sets the business date to "10 March 2026"
    And Admin creates a client with random data
    And Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 01 January 2026   | 1000           | 0                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 2                 | MONTHS                | 1              | MONTHS                 | 2                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2026" with "1000" amount and expected disbursement date on "01 January 2026"
    When Admin successfully disburse the loan on "01 January 2026" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0  | 375.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0  | 375.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
# --- repayment at current date --- #
    And Customer makes "AUTOPAY" repayment on "10 March 2026" with 100 EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 100.0 | 0.0        | 100.0 | 275.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0   | 375.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 350.0 | 0.0        | 100.0 | 650.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
   # And Admin adds "LOAN_NSF_FEE" due date charge with "10 March 2026" due date and 12 EUR transaction amount
    When Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 12 EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026  | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026 |                 | 375.0           | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 100.0 | 0.0        | 100.0 | 275.0       |
      | 3  | 28   | 01 March 2026    |                 | 0.0             | 375.0         | 0.0      | 0.0  | 0.0       | 375.0 | 0.0   | 0.0        | 0.0   | 375.0       |
      | 4  | 9    | 10 March 2026    |                 | 0.0             | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0   | 0.0        | 0.0   | 12.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1012.0        | 0.0      | 0.0  | 0.0       | 1012.0 | 350.0 | 0.0        | 100.0 | 662.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
      | 10 March 2026    | Chargeback       | 12.0   | 12.0      | 0.0      | 0.0  | 0.0       | 662.0        | false    | false    |
# --- re-age transaction --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 10 April 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2026   |                 | 1000.0          |               |          | 0.0  |           | 0.0    | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2026   | 01 January 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0  | 250.0 | 0.0        | 0.0   | 0.0         |
      | 2  | 31   | 01 February 2026  | 10 March 2026   | 650.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 100.0 | 0.0         |
      | 3  | 28   | 01 March 2026     | 10 March 2026   | 650.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0   | 0.0         |
      | 4  | 40   | 10 April 2026     |                 | 551.67          | 110.33        | 0.0      | 0.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 5  | 30   | 10 May 2026       |                 | 441.34          | 110.33        | 0.0      | 0.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 6  | 31   | 10 June 2026      |                 | 331.01          | 110.33        | 0.0      | 0.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 7  | 30   | 10 July 2026      |                 | 220.68          | 110.33        | 0.0      | 0.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 8  | 31   | 10 August 2026    |                 | 110.35          | 110.33        | 0.0      | 0.0  | 0.0       | 110.33 | 0.0   | 0.0        | 0.0   | 110.33      |
      | 9  | 31   | 10 September 2026 |                 | 0.0             | 110.35        | 0.0      | 0.0  | 0.0       | 110.35 | 0.0   | 0.0        | 0.0   | 110.35      |
    And Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1012.0        | 0.0      | 0.0  | 0.0       | 1012.0 | 350.0 | 0.0        | 100.0 | 662.0       |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 01 January 2026  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    | false    |
      | 01 January 2026  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    | false    |
      | 10 March 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 650.0        | false    | false    |
      | 10 March 2026    | Chargeback       | 12.0   | 12.0      | 0.0      | 0.0  | 0.0       | 662.0        | false    | false    |
      | 10 March 2026    | Re-age           | 662.0  | 662.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "10 March 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C70229 @AdvancedPaymentAllocation
  Scenario: Verify that Loan re-aging trn with backdated repayment and chargeback - N+1 installment after maturity date overlaps with re-aging with equal amortization; outstanding full interest - UC4
    When Admin sets the business date to "01 January 2025"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_ADV_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL | 01 January 2025   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 3                 | MONTHS                 | 1             | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2025" with "1000" amount and expected disbursement date on "01 January 2025"
    When Admin successfully disburse the loan on "01 January 2025" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2025  |           | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 0    | 01 January 2025  |           | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 2  | 31   | 01 February 2025 |           | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 3  | 28   | 01 March 2025    |           | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 4  | 31   | 01 April 2025    |           | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 0.0   | 0.0        | 0.0  | 1000.0      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2025  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
# --- add charge a month later --- #
    When Admin sets the business date to "3 May 2025"
    And Customer makes "AUTOPAY" repayment on "01 March 2025" with 250 EUR transaction amount
    When Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 125 EUR transaction amount
    Then Loan Repayment schedule has 5 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2025  |               | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 0    | 01 January 2025  | 01 March 2025 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0| 0.0        | 250.0|   0.0       |
      | 2  | 31   | 01 February 2025 |               | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 3  | 28   | 01 March 2025    |               | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 4  | 31   | 01 April 2025    |               | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0  | 0.0        | 0.0  | 250.0       |
      | 5  | 32   | 03 May 2025      |               | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0  | 0.0        | 0.0  | 125.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late  | Outstanding |
      | 1125.0        | 0.0      | 0.0  | 0.0       | 1125.0 | 250.0 | 0.0        | 250.0 | 875.0      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2025  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 March 2025    | Repayment         | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    |
      | 03 May 2025      | Chargeback        | 125.0  | 125.0     | 0.0      | 0.0  | 0.0       | 875.0        | false    |
# --- add re-aging trn with start date as maturity date --- #
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling            |
      | 1               | WEEKS         | 01 April 2025 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late  | Outstanding |
      |    |      | 01 January 2025  |               | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |       |             |
      | 1  | 0    | 01 January 2025  | 01 March 2025 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 250.0 | 0.0         |
      | 2  | 31   | 01 February 2025 | 01 April 2025 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0   | 0.0         |
      | 3  | 28   | 01 March 2025    | 01 April 2025 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0   | 0.0         |
      | 4  | 31   | 01 April 2025    | 01 April 2025 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0   | 0.0         |
      | 5  | 0    | 01 April 2025    |               | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0   | 125.0       |
      | 6  | 7    | 08 April 2025    |               | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0   | 125.0       |
      | 7  | 7    | 15 April 2025    |               | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0   | 125.0       |
      | 8  | 7    | 22 April 2025    |               | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0   | 125.0       |
      | 9  | 7    | 29 April 2025    |               | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0   | 125.0       |
      | 10 | 7    | 06 May 2025      |               | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0   | 250.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1125.0        | 0.0      | 0.0  | 0.0       | 1125.0 | 250.0 | 0.0        | 250.0| 875.0      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type  | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2025  | Disbursement      | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 March 2025    | Repayment         | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       |  750.0       | false    |
      | 03 May 2025      | Chargeback        | 125.0  | 125.0     | 0.0      | 0.0  | 0.0       |  875.0       | false    |
      | 01 April 2025    | Re-age            | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       |    0.0       | false    |
    When Loan Pay-off is made on "03 May 2025"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C72348 @AdvancedPaymentAllocation
  Scenario: Verify that post-maturity Re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST succeeds on interest bearing progressive loan with no prior payments
    When Admin sets the business date to "07 September 2025"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                   | submitted on date  | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL | 07 September 2025  | 900            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "07 September 2025" with "900" amount and expected disbursement date on "07 September 2025"
    And Admin successfully disburse the loan on "07 September 2025" with "900" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |           | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    |           | 753.09          | 146.91        | 7.49     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 2  | 31   | 07 November 2025   |           | 604.96          | 148.13        | 6.27     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 3  | 30   | 07 December 2025   |           | 455.6           | 149.36        | 5.04     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 4  | 31   | 07 January 2026    |           | 304.99          | 150.61        | 3.79     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 5  | 31   | 07 February 2026   |           | 153.13          | 151.86        | 2.54     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 6  | 28   | 07 March 2026      |           | 0.0             | 153.13        | 1.27     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 900.0         | 26.4     | 0.0  | 0.0       | 926.4 | 0.0  | 0.0        | 0.0  | 926.4       |
    And Loan Transactions tab has the following data:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
# --- No payments made. Loan matures on 07 March 2026. Move date past maturity. --- #
    When Admin sets the business date to "17 April 2026"
    When Admin runs inline COB job for Loan
# --- Re-age post maturity with EQUAL_AMORTIZATION_PAYABLE_INTEREST --- #
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate      | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 17 May 2026    | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |                 | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 07 November 2025   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 07 December 2025   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 07 January 2026    | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 07 February 2026   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 28   | 07 March 2026      | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 71   | 17 May 2026        |                 | 750.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 8  | 31   | 17 June 2026       |                 | 600.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 9  | 30   | 17 July 2026       |                 | 450.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 10 | 31   | 17 August 2026     |                 | 300.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 11 | 31   | 17 September 2026  |                 | 150.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 12 | 30   | 17 October 2026    |                 | 0.0             | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 900.0         | 44.94    | 0.0  | 0.0       | 944.94 | 0.0  | 0.0        | 0.0  | 944.94      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
      | 17 April 2026     | Re-age           | 944.94 | 900.0     | 44.94    | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C72369 @AdvancedPaymentAllocation
  Scenario: Verify that post-maturity Re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST succeeds and loan can be paid off on interest bearing progressive loan
    When Admin sets the business date to "07 September 2025"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                   | submitted on date  | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL | 07 September 2025  | 100            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "07 September 2025" with "100" amount and expected disbursement date on "07 September 2025"
    And Admin successfully disburse the loan on "07 September 2025" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    |           | 83.67           | 16.33         | 0.83     | 0.0  | 0.0       | 17.16 | 0.0  | 0.0        | 0.0  | 17.16       |
      | 2  | 31   | 07 November 2025   |           | 67.21           | 16.46         | 0.7      | 0.0  | 0.0       | 17.16 | 0.0  | 0.0        | 0.0  | 17.16       |
      | 3  | 30   | 07 December 2025   |           | 50.61           | 16.6          | 0.56     | 0.0  | 0.0       | 17.16 | 0.0  | 0.0        | 0.0  | 17.16       |
      | 4  | 31   | 07 January 2026    |           | 33.87           | 16.74         | 0.42     | 0.0  | 0.0       | 17.16 | 0.0  | 0.0        | 0.0  | 17.16       |
      | 5  | 31   | 07 February 2026   |           | 16.99           | 16.88         | 0.28     | 0.0  | 0.0       | 17.16 | 0.0  | 0.0        | 0.0  | 17.16       |
      | 6  | 28   | 07 March 2026      |           | 0.0             | 16.99         | 0.14     | 0.0  | 0.0       | 17.13 | 0.0  | 0.0        | 0.0  | 17.13       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.93     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
    And Loan Transactions tab has the following data:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
# --- No payments made. Re-age 3 days after maturity (07 March 2026). --- #
    When Admin sets the business date to "10 March 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate      | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 17 April 2026  | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |                 | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    | 10 March 2026   | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 07 November 2025   | 10 March 2026   | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 07 December 2025   | 10 March 2026   | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 07 January 2026    | 10 March 2026   | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 07 February 2026   | 10 March 2026   | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 28   | 07 March 2026      | 10 March 2026   | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 41   | 17 April 2026      |                 | 83.33           | 16.67         | 0.83     | 0.0  | 0.0       | 17.5  | 0.0  | 0.0        | 0.0  | 17.5        |
      | 8  | 30   | 17 May 2026        |                 | 66.66           | 16.67         | 0.83     | 0.0  | 0.0       | 17.5  | 0.0  | 0.0        | 0.0  | 17.5        |
      | 9  | 31   | 17 June 2026       |                 | 49.99           | 16.67         | 0.83     | 0.0  | 0.0       | 17.5  | 0.0  | 0.0        | 0.0  | 17.5        |
      | 10 | 30   | 17 July 2026       |                 | 33.32           | 16.67         | 0.83     | 0.0  | 0.0       | 17.5  | 0.0  | 0.0        | 0.0  | 17.5        |
      | 11 | 31   | 17 August 2026     |                 | 16.65           | 16.67         | 0.83     | 0.0  | 0.0       | 17.5  | 0.0  | 0.0        | 0.0  | 17.5        |
      | 12 | 31   | 17 September 2026  |                 | 0.0             | 16.65         | 0.83     | 0.0  | 0.0       | 17.48 | 0.0  | 0.0        | 0.0  | 17.48       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 4.98     | 0.0  | 0.0       | 104.98 | 0.0  | 0.0        | 0.0  | 104.98      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 10 March 2026     | Re-age           | 104.98 | 100.0     | 4.98     | 0.0  | 0.0       | 0.0          | false    |
# --- Pay-off and verify loan closes cleanly --- #
    When Admin sets the business date to "01 April 2026"
    When Loan Pay-off is made on "01 April 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C72370 @AdvancedPaymentAllocation
  Scenario: Verify that post-maturity Re-aging with EQUAL_AMORTIZATION_FULL_INTEREST succeeds on interest bearing progressive loan with no prior payments
    When Admin sets the business date to "07 September 2025"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                   | submitted on date  | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL | 07 September 2025  | 900            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "07 September 2025" with "900" amount and expected disbursement date on "07 September 2025"
    And Admin successfully disburse the loan on "07 September 2025" with "900" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |           | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    |           | 753.09          | 146.91        | 7.49     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 2  | 31   | 07 November 2025   |           | 604.96          | 148.13        | 6.27     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 3  | 30   | 07 December 2025   |           | 455.6           | 149.36        | 5.04     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 4  | 31   | 07 January 2026    |           | 304.99          | 150.61        | 3.79     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 5  | 31   | 07 February 2026   |           | 153.13          | 151.86        | 2.54     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
      | 6  | 28   | 07 March 2026      |           | 0.0             | 153.13        | 1.27     | 0.0  | 0.0       | 154.4  | 0.0  | 0.0        | 0.0  | 154.4       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 900.0         | 26.4     | 0.0  | 0.0       | 926.4 | 0.0  | 0.0        | 0.0  | 926.4       |
    And Loan Transactions tab has the following data:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
# --- No payments made. Loan matures on 07 March 2026. Move date past maturity. --- #
    When Admin sets the business date to "17 April 2026"
    When Admin runs inline COB job for Loan
# --- Re-age post maturity with EQUAL_AMORTIZATION_FULL_INTEREST --- #
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate      | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 17 May 2026    | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |                 | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 07 November 2025   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 07 December 2025   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 07 January 2026    | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 07 February 2026   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 28   | 07 March 2026      | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 71   | 17 May 2026        |                 | 750.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 8  | 31   | 17 June 2026       |                 | 600.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 9  | 30   | 17 July 2026       |                 | 450.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 10 | 31   | 17 August 2026     |                 | 300.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 11 | 31   | 17 September 2026  |                 | 150.0           | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
      | 12 | 30   | 17 October 2026    |                 | 0.0             | 150.0         | 7.49     | 0.0  | 0.0       | 157.49 | 0.0  | 0.0        | 0.0  | 157.49      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 900.0         | 44.94    | 0.0  | 0.0       | 944.94 | 0.0  | 0.0        | 0.0  | 944.94      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
      | 17 April 2026     | Re-age           | 944.94 | 900.0     | 44.94    | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C72349 @AdvancedPaymentAllocation
  Scenario: Verify repeated re-aging with EQUAL_AMORTIZATION_FULL_INTEREST does not accumulate stub periods on interest bearing progressive loan with interest recalculation
    When Admin sets the business date to "28 January 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_CONTRACT_TERMINATION | 28 January 2026   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "28 January 2026" with "100" amount and expected disbursement date on "28 January 2026"
    When Admin successfully disburse the loan on "28 January 2026" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 28 February 2026  |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 28   | 28 March 2026     |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 28 April 2026     |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 28 May 2026       |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 28 June 2026      |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 28 July 2026      |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
# --- first re-age on disbursement date --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
# --- second re-age on 29 January 2026 --- #
    When Admin sets the business date to "29 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
# --- third re-age on 30 January 2026 --- #
    When Admin sets the business date to "30 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 2    | 30 January 2026   | 30 January 2026  | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 28 February 2026  |                  | 83.33           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 28   | 28 March 2026     |                  | 66.66           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 31   | 28 April 2026     |                  | 49.99           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 30   | 28 May 2026       |                  | 33.32           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 31   | 28 June 2026      |                  | 16.65           | 16.67         | 0.34     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 7  | 30   | 28 July 2026      |                  | 0.0             | 16.65         | 0.35     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 28 January 2026  | Re-age           | 102.05 | 100.0     | 2.05     | 0.0  | 0.0       | 0.0          | false    |
      | 29 January 2026  | Re-age           | 102.05 | 100.0     | 2.05     | 0.0  | 0.0       | 0.0          | false    |
      | 30 January 2026  | Re-age           | 102.05 | 100.0     | 2.05     | 0.0  | 0.0       | 0.0          | false    |
# --- pay-off and verify loan closes cleanly --- #
    When Admin sets the business date to "01 February 2026"
    When Loan Pay-off is made on "01 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C72350 @AdvancedPaymentAllocation
  Scenario: Verify repeated re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST does not accumulate stub periods on interest bearing progressive loan with interest recalculation
    When Admin sets the business date to "28 January 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_CONTRACT_TERMINATION | 28 January 2026   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "28 January 2026" with "100" amount and expected disbursement date on "28 January 2026"
    When Admin successfully disburse the loan on "28 January 2026" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 28 February 2026  |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 28   | 28 March 2026     |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 28 April 2026     |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 28 May 2026       |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 28 June 2026      |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 28 July 2026      |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
# --- first re-age on disbursement date --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- second re-age on 29 January 2026 --- #
    When Admin sets the business date to "29 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- third re-age on 30 January 2026 --- #
    When Admin sets the business date to "30 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 2    | 30 January 2026   | 30 January 2026  | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 28 February 2026  |                  | 83.33           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 3  | 28   | 28 March 2026     |                  | 66.66           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 4  | 31   | 28 April 2026     |                  | 49.99           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 5  | 30   | 28 May 2026       |                  | 33.32           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 6  | 31   | 28 June 2026      |                  | 16.65           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 7  | 30   | 28 July 2026      |                  | 0.0             | 16.65         | 0.0      | 0.0  | 0.0       | 16.65 | 0.0  | 0.0        | 0.0  | 16.65       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 0.0  | 0.0        | 0.0  | 100.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 28 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 29 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 30 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
# --- pay-off and verify loan closes cleanly --- #
    When Admin sets the business date to "01 February 2026"
    When Loan Pay-off is made on "01 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C72351 @AdvancedPaymentAllocation
  Scenario: Verify repeated re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST does not fail on interest bearing progressive loan without interest recalculation
    When Admin sets the business date to "28 January 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                       | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR  | 28 January 2026   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "28 January 2026" with "100" amount and expected disbursement date on "28 January 2026"
    When Admin successfully disburse the loan on "28 January 2026" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 28 February 2026  |           | 83.59           | 16.41         | 0.59     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 2  | 28   | 28 March 2026     |           | 67.04           | 16.55         | 0.45     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 3  | 31   | 28 April 2026     |           | 50.44           | 16.6          | 0.4      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 4  | 30   | 28 May 2026       |           | 33.73           | 16.71         | 0.29     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 5  | 31   | 28 June 2026      |           | 16.93           | 16.8          | 0.2      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 6  | 30   | 28 July 2026      |           | 0.0             | 16.93         | 0.1      | 0.0  | 0.0       | 17.03 | 0.0  | 0.0        | 0.0  | 17.03       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.03     | 0.0  | 0.0       | 102.03 | 0.0  | 0.0        | 0.0  | 102.03      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
# --- first re-age on disbursement date --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- second re-age on 29 January 2026 --- #
    When Admin sets the business date to "29 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- third re-age on 30 January 2026 --- #
    When Admin sets the business date to "30 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 2    | 30 January 2026   | 30 January 2026  | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 28 February 2026  |                  | 83.01           | 16.99         | 0.01     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 3  | 28   | 28 March 2026     |                  | 66.02           | 16.99         | 0.01     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 4  | 31   | 28 April 2026     |                  | 49.03           | 16.99         | 0.01     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 5  | 30   | 28 May 2026       |                  | 32.04           | 16.99         | 0.01     | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
      | 6  | 31   | 28 June 2026      |                  | 15.05           | 16.99         | 0.0      | 0.0  | 0.0       | 16.99 | 0.0  | 0.0        | 0.0  | 16.99       |
      | 7  | 30   | 28 July 2026      |                  | 0.0             | 15.05         | 0.0      | 0.0  | 0.0       | 15.05 | 0.0  | 0.0        | 0.0  | 15.05       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 0.04     | 0.0  | 0.0       | 100.04 | 0.0  | 0.0        | 0.0  | 100.04      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 28 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 29 January 2026  | Re-age           | 100.02 | 100.0     | 0.02     | 0.0  | 0.0       | 0.0          | false    |
      | 30 January 2026  | Re-age           | 100.04 | 100.0     | 0.04     | 0.0  | 0.0       | 0.0          | false    |
# --- pay-off and verify loan closes cleanly --- #
    When Admin sets the business date to "01 February 2026"
    When Loan Pay-off is made on "01 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C72352 @AdvancedPaymentAllocation
  Scenario: Verify repeated re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST does not fail on zero interest progressive loan
    When Admin sets the business date to "28 January 2026"
    When Admin creates a client with random data
    When Admin set "LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 28 January 2026   | 100            | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "28 January 2026" with "100" amount and expected disbursement date on "28 January 2026"
    When Admin successfully disburse the loan on "28 January 2026" with "100" EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 0    | 28 January 2026   | 28 January 2026  | 75.0            | 25.0          | 0.0      | 0.0  | 0.0       | 25.0  | 25.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 28 February 2026  |                  | 63.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 3  | 28   | 28 March 2026     |                  | 51.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 4  | 31   | 28 April 2026     |                  | 39.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 5  | 30   | 28 May 2026       |                  | 27.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 6  | 31   | 28 June 2026      |                  | 15.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 7  | 30   | 28 July 2026      |                  | 0.0             | 15.0          | 0.0      | 0.0  | 0.0       | 15.0  | 0.0  | 0.0        | 0.0  | 15.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 25.0 | 0.0        | 0.0  | 75.0        |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 28 January 2026  | Down Payment     | 25.0   | 25.0      | 0.0      | 0.0  | 0.0       | 75.0         | false    |
# --- first re-age on disbursement date --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- second re-age on 29 January 2026 --- #
    When Admin sets the business date to "29 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- third re-age on 30 January 2026 --- #
    When Admin sets the business date to "30 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 8 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 0    | 28 January 2026   | 28 January 2026  | 75.0            | 25.0          | 0.0      | 0.0  | 0.0       | 25.0  | 25.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 2    | 30 January 2026   | 30 January 2026  | 75.0            | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 29   | 28 February 2026  |                  | 63.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 4  | 28   | 28 March 2026     |                  | 51.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 5  | 31   | 28 April 2026     |                  | 39.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 6  | 30   | 28 May 2026       |                  | 27.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 7  | 31   | 28 June 2026      |                  | 15.0            | 12.0          | 0.0      | 0.0  | 0.0       | 12.0  | 0.0  | 0.0        | 0.0  | 12.0        |
      | 8  | 30   | 28 July 2026      |                  | 0.0             | 15.0          | 0.0      | 0.0  | 0.0       | 15.0  | 0.0  | 0.0        | 0.0  | 15.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 25.0 | 0.0        | 0.0  | 75.0        |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 28 January 2026  | Down Payment     | 25.0   | 25.0      | 0.0      | 0.0  | 0.0       | 75.0         | false    |
      | 28 January 2026  | Re-age           | 75.0   | 75.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 29 January 2026  | Re-age           | 75.0   | 75.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 30 January 2026  | Re-age           | 75.0   | 75.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    |
# --- pay-off and verify loan closes cleanly --- #
    When Admin sets the business date to "01 February 2026"
    When Loan Pay-off is made on "01 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C72353 @AdvancedPaymentAllocation
  Scenario: Verify that post-maturity Re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST succeeds on interest bearing progressive loan without interest recalculation
    When Admin sets the business date to "07 September 2025"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                       | submitted on date  | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR  | 07 September 2025  | 900            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "07 September 2025" with "900" amount and expected disbursement date on "07 September 2025"
    And Admin successfully disburse the loan on "07 September 2025" with "900" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |           | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    |           | 753.39          | 146.61        | 7.39     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 2  | 31   | 07 November 2025   |           | 605.78          | 147.61        | 6.39     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 3  | 30   | 07 December 2025   |           | 456.75          | 149.03        | 4.97     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 4  | 31   | 07 January 2026    |           | 306.63          | 150.12        | 3.88     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 5  | 31   | 07 February 2026   |           | 155.23          | 151.4         | 2.6      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 6  | 28   | 07 March 2026      |           | 0.0             | 155.23        | 1.19     | 0.0  | 0.0       | 156.42 | 0.0  | 0.0        | 0.0  | 156.42      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 900.0         | 26.42    | 0.0  | 0.0       | 926.42 | 0.0  | 0.0        | 0.0  | 926.42      |
    And Loan Transactions tab has the following data:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
# --- No payments made. Loan matures on 07 March 2026. Move date past maturity. --- #
    When Admin sets the business date to "17 April 2026"
    When Admin runs inline COB job for Loan
# --- Re-age post maturity with EQUAL_AMORTIZATION_PAYABLE_INTEREST (no interest recalc) --- #
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate      | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 17 May 2026    | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date               | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025  |                 | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025    | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 07 November 2025   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 07 December 2025   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 07 January 2026    | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 07 February 2026   | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 28   | 07 March 2026      | 17 April 2026   | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 71   | 17 May 2026        |                 | 750.4           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 8  | 31   | 17 June 2026       |                 | 600.8           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 9  | 30   | 17 July 2026       |                 | 451.2           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 10 | 31   | 17 August 2026     |                 | 301.6           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 11 | 31   | 17 September 2026  |                 | 152.0           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 12 | 30   | 17 October 2026    |                 | 0.0             | 152.0         | 4.42     | 0.0  | 0.0       | 156.42 | 0.0  | 0.0        | 0.0  | 156.42      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 900.0         | 26.42    | 0.0  | 0.0       | 926.42 | 0.0  | 0.0        | 0.0  | 926.42      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
      | 17 April 2026     | Re-age           | 926.42 | 900.0     | 26.42    | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C72354 @AdvancedPaymentAllocation
  Scenario: Verify re-aging preview does not accumulate 1-day stub periods after repeated re-aging with EQUAL_AMORTIZATION_PAYABLE_INTEREST across month-end
    When Admin sets the business date to "28 January 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_CONTRACT_TERMINATION | 28 January 2026   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "28 January 2026" with "100" amount and expected disbursement date on "28 January 2026"
    When Admin successfully disburse the loan on "28 January 2026" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 28 February 2026  |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 28   | 28 March 2026     |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 28 April 2026     |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 28 May 2026       |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 28 June 2026      |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 28 July 2026      |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 100.0         | 2.05     | 0.0  | 0.0       | 102.05 | 0.0  | 0.0        | 0.0  | 102.05      |
    And Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
# --- first re-age on disbursement date 28 January 2026 --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- second re-age on 29 January 2026 --- #
    When Admin sets the business date to "29 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- third re-age on 30 January 2026 --- #
    When Admin sets the business date to "30 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- fourth re-age on 31 January 2026 --- #
    When Admin sets the business date to "31 January 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 28 January 2026   |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 3    | 31 January 2026   | 31 January 2026  | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 28   | 28 February 2026  |                  | 83.33           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 3  | 28   | 28 March 2026     |                  | 66.66           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 4  | 31   | 28 April 2026     |                  | 49.99           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 5  | 30   | 28 May 2026       |                  | 33.32           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 6  | 31   | 28 June 2026      |                  | 16.65           | 16.67         | 0.0      | 0.0  | 0.0       | 16.67 | 0.0  | 0.0        | 0.0  | 16.67       |
      | 7  | 30   | 28 July 2026      |                  | 0.0             | 16.65         | 0.0      | 0.0  | 0.0       | 16.65 | 0.0  | 0.0        | 0.0  | 16.65       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 0.0  | 0.0        | 0.0  | 100.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 28 January 2026  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 28 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 29 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 30 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
      | 31 January 2026  | Re-age           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
# --- re-age preview on 01 February 2026: must not accumulate 1-day stub periods --- #
    When Admin sets the business date to "01 February 2026"
    When Admin creates a Loan re-aging preview by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
# --- pay-off and verify loan closes cleanly --- #
    When Loan Pay-off is made on "01 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C83106 @AdvancedPaymentAllocation
  Scenario: Re-aging with equal amortization and payable interest considers the outstanding down payment installment balance
    When Admin sets the business date to "21 April 2026"
    When Admin creates a client with random data
    When Admin set "LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 21 April 2026     | 120            | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 2                 | MONTHS                | 1              | MONTHS                 | 2                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 April 2026" with "120" amount and expected disbursement date on "21 April 2026"
    When Admin successfully disburse the loan on "21 April 2026" with "120" EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date          | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      |    |      | 21 April 2026 |               | 120.0           |               |          | 0.0  |           | 0.0  | 0.0  |            |      |             |
      | 1  | 0    | 21 April 2026 | 21 April 2026 | 90.0            | 30.0          | 0.0      | 0.0  | 0.0       | 30.0 | 30.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026   |               | 45.0            | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
      | 3  | 31   | 21 June 2026  |               | 0.0             | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 120.0         | 0.0      | 0.0  | 0.0       | 120.0  | 30.0  | 0.0        | 0.0  | 90.0        |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 120.0  | 0.0       | 0.0      | 0.0  | 0.0       | 120.0        | false    |
      | 21 April 2026    | Down Payment     | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 90.0         | false    |
    When Admin sets the business date to "19 May 2026"
    When Customer undo "1"th "Down Payment" transaction made on "21 April 2026"
    And Customer makes "AUTOPAY" repayment on "19 May 2026" with 18 EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date          | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      |    |      | 21 April 2026 |           | 120.0           |               |          | 0.0  |           | 0.0  | 0.0  |            |      |             |
      | 1  | 0    | 21 April 2026 |           | 90.0            | 30.0          | 0.0      | 0.0  | 0.0       | 30.0 | 18.0 | 0.0        | 18.0 | 12.0        |
      | 2  | 30   | 21 May 2026   |           | 45.0            | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
      | 3  | 31   | 21 June 2026  |           | 0.0             | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 120.0         | 0.0      | 0.0  | 0.0       | 120.0  | 18.0  | 0.0        | 18.0 | 102.0        |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 120.0  | 0.0       | 0.0      | 0.0  | 0.0       | 120.0        | false    |
      | 21 April 2026    | Down Payment     | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 90.0         | true     |
      | 19 May 2026      | Repayment        | 18.0   | 18.0      | 0.0      | 0.0  | 0.0       | 102.0        | false    |
    When Admin sets the business date to "20 May 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 03 June 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 8 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date   | Balance of loan | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |             | 120.0           |               |          | 0.0  |           | 0.0  | 0.0  |            |      |             |
      | 1  | 0    | 21 April 2026     | 20 May 2026 | 102.0           | 18.0          | 0.0      | 0.0  | 0.0       | 18.0 | 18.0 | 0.0        | 18.0 | 0.0         |
      | 2  | 29   | 20 May 2026       | 20 May 2026 | 102.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0  | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 03 June 2026      |             | 85.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 4  | 30   | 03 July 2026      |             | 68.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 5  | 31   | 03 August 2026    |             | 51.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 6  | 31   | 03 September 2026 |             | 34.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 7  | 30   | 03 October 2026   |             | 17.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 8  | 31   | 03 November 2026  |             | 0.0             | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 120.0         | 0.0      | 0.0  | 0.0       | 120.0 | 18.0 | 0.0        | 18.0 | 102.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 120.0  | 0.0       | 0.0      | 0.0  | 0.0       | 120.0        | false    |
      | 21 April 2026    | Down Payment     | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 90.0         | true     |
      | 19 May 2026      | Repayment        | 18.0   | 18.0      | 0.0      | 0.0  | 0.0       | 102.0        | false    |
      | 20 May 2026      | Re-age           | 102.0  | 102.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C85154 @AdvancedPaymentAllocation
  Scenario: Re-aging with equal amortization and full interest considers the outstanding down payment installment balance
    When Admin sets the business date to "21 April 2026"
    When Admin creates a client with random data
    When Admin set "LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 21 April 2026     | 120            | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 2                 | MONTHS                | 1              | MONTHS                 | 2                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 April 2026" with "120" amount and expected disbursement date on "21 April 2026"
    When Admin successfully disburse the loan on "21 April 2026" with "120" EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date          | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      |    |      | 21 April 2026 |               | 120.0           |               |          | 0.0  |           | 0.0  | 0.0  |            |      |             |
      | 1  | 0    | 21 April 2026 | 21 April 2026 | 90.0            | 30.0          | 0.0      | 0.0  | 0.0       | 30.0 | 30.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026   |               | 45.0            | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
      | 3  | 31   | 21 June 2026  |               | 0.0             | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 120.0         | 0.0      | 0.0  | 0.0       | 120.0  | 30.0  | 0.0        | 0.0  | 90.0        |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 120.0  | 0.0       | 0.0      | 0.0  | 0.0       | 120.0        | false    |
      | 21 April 2026    | Down Payment     | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 90.0         | false    |
    When Admin sets the business date to "19 May 2026"
    When Customer undo "1"th "Down Payment" transaction made on "21 April 2026"
    And Customer makes "AUTOPAY" repayment on "19 May 2026" with 18 EUR transaction amount
    Then Loan Repayment schedule has 3 periods, with the following data for periods:
      | Nr | Days | Date          | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      |    |      | 21 April 2026 |           | 120.0           |               |          | 0.0  |           | 0.0  | 0.0  |            |      |             |
      | 1  | 0    | 21 April 2026 |           | 90.0            | 30.0          | 0.0      | 0.0  | 0.0       | 30.0 | 18.0 | 0.0        | 18.0 | 12.0        |
      | 2  | 30   | 21 May 2026   |           | 45.0            | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
      | 3  | 31   | 21 June 2026  |           | 0.0             | 45.0          | 0.0      | 0.0  | 0.0       | 45.0 | 0.0  | 0.0        | 0.0  | 45.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 120.0         | 0.0      | 0.0  | 0.0       | 120.0  | 18.0  | 0.0        | 18.0 | 102.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 120.0  | 0.0       | 0.0      | 0.0  | 0.0       | 120.0        | false    |
      | 21 April 2026    | Down Payment     | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 90.0         | true     |
      | 19 May 2026      | Repayment        | 18.0   | 18.0      | 0.0      | 0.0  | 0.0       | 102.0        | false    |
    When Admin sets the business date to "20 May 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 03 June 2026 | 6                    | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 8 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date   | Balance of loan | Principal due | Interest | Fees | Penalties | Due  | Paid | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |             | 120.0           |               |          | 0.0  |           | 0.0  | 0.0  |            |      |             |
      | 1  | 0    | 21 April 2026     | 20 May 2026 | 102.0           | 18.0          | 0.0      | 0.0  | 0.0       | 18.0 | 18.0 | 0.0        | 18.0 | 0.0         |
      | 2  | 29   | 20 May 2026       | 20 May 2026 | 102.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0  | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 03 June 2026      |             | 85.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 4  | 30   | 03 July 2026      |             | 68.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 5  | 31   | 03 August 2026    |             | 51.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 6  | 31   | 03 September 2026 |             | 34.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 7  | 30   | 03 October 2026   |             | 17.0            | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
      | 8  | 31   | 03 November 2026  |             | 0.0             | 17.0          | 0.0      | 0.0  | 0.0       | 17.0 | 0.0  | 0.0        | 0.0  | 17.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      | 120.0         | 0.0      | 0.0  | 0.0       | 120.0 | 18.0 | 0.0        | 18.0 | 102.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 120.0  | 0.0       | 0.0      | 0.0  | 0.0       | 120.0        | false    |
      | 21 April 2026    | Down Payment     | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 90.0         | true     |
      | 19 May 2026      | Repayment        | 18.0   | 18.0      | 0.0      | 0.0  | 0.0       | 102.0        | false    |
      | 20 May 2026      | Re-age           | 102.0  | 102.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |

  @TestRailId:C102411 @AdvancedPaymentAllocation
  Scenario: Re-aging with equal amortization payable interest behaviour considers the down payment installment while having added goodwill credit transaction previously - UC4
    When Admin sets the business date to "21 May 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 21 May 2026       | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 May 2026" with "600" amount and expected disbursement date on "21 May 2026"
    When Admin successfully disburse the loan on "21 May 2026" with "400" EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.83          | 99.17         | 2.5      | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 3  | 30   | 21 July 2026   |               | 100.83          | 100.0         | 1.67     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 4  | 31   | 21 August 2026 |               | 0.0             | 100.83        | 0.84     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 5.01     | 0.0  | 0.0       | 405.01 | 100.0 | 0.0        | 0.0  | 305.01      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
# ---- goodwill credit with last installment payment allocation strategy trn  --- #
    When Admin sets the business date to "10 June 2026"
    When Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "10 June 2026" with 2.8 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.82          | 99.18         | 2.49     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 3  | 30   | 21 July 2026   |               | 100.8           | 100.02        | 1.65     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 4  | 31   | 21 August 2026 |               | 0.0             | 100.8         | 0.82     | 0.0  | 0.0       | 101.62 | 2.8   | 2.8        | 0.0  | 98.82       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 4.96     | 0.0  | 0.0       | 404.96 | 102.8 | 2.8        | 0.0  | 302.16      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Goodwill Credit  | 2.8    | 2.8       | 0.0      | 0.0  | 0.0       | 297.2        | false    |
    When Admin sets the business date to "25 June 2026"
    When Admin successfully disburse the loan on "25 June 2026" with "200" EUR transaction amount
    Then Loan Repayment schedule has 5 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.82          | 99.18         | 2.49     | 0.0  | 0.0       | 101.67 | 50.0  | 0.0        | 50.0 | 51.67       |
      |    |      | 25 June 2026   |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 0    | 25 June 2026   |               | 350.82          | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 0.0   | 0.0        | 0.0  | 50.0        |
      | 4  | 30   | 21 July 2026   |               | 176.14          | 174.68        | 2.84     | 0.0  | 0.0       | 177.52 | 0.0   | 0.0        | 0.0  | 177.52      |
      | 5  | 31   | 21 August 2026 |               | 0.0             | 176.14        | 1.44     | 0.0  | 0.0       | 177.58 | 2.8   | 2.8        | 0.0  | 174.78      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 6.77     | 0.0  | 0.0       | 606.77 | 152.8 | 2.8        | 50.0 | 453.97      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Goodwill Credit  | 2.8    | 2.8       | 0.0      | 0.0  | 0.0       | 297.2        | false    |
      | 25 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 497.2        | false    |
      | 25 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 447.2        | false    |
#  --- re-age loan --- #
    When Admin sets the business date to "10 July 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026       |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026       | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026      | 10 July 2026  | 250.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 50.0  | 0.0        | 50.0 | 0.0         |
      |    |      | 25 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 0    | 25 June 2026      |               | 400.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 0.0   | 0.0        | 0.0  | 50.0        |
      | 4  | 19   | 10 July 2026      | 10 July 2026  | 397.2           | 2.8           | 0.0      | 0.0  | 0.0       | 2.8    | 2.8   | 2.8        | 0.0  | 0.0         |
      | 5  | 0    | 10 July 2026      |               | 357.48          | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 6  | 31   | 10 August 2026    |               | 317.76          | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 7  | 31   | 10 September 2026 |               | 278.04          | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 8  | 30   | 10 October 2026   |               | 238.32          | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 9  | 31   | 10 November 2026  |               | 198.6           | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 10 | 30   | 10 December 2026  |               | 158.88          | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 11 | 31   | 10 January 2027   |               | 119.16          | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 12 | 31   | 10 February 2027  |               | 79.44           | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 13 | 28   | 10 March 2027     |               | 39.72           | 39.72         | 0.45     | 0.0  | 0.0       | 40.17  | 0.0   | 0.0        | 0.0  | 40.17       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 39.72         | 0.42     | 0.0  | 0.0       | 40.14  | 0.0   | 0.0        | 0.0  | 40.14       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 4.47     | 0.0  | 0.0       | 604.47 | 152.8 | 2.8        | 50.0 | 451.67      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Goodwill Credit  | 2.8    | 2.8       | 0.0      | 0.0  | 0.0       | 297.2        | false    |
      | 25 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 497.2        | false    |
      | 25 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 447.2        | false    |
      | 10 July 2026     | Re-age           | 401.67 | 397.2     | 4.47     | 0.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "10 July 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C102412 @AdvancedPaymentAllocation
  Scenario: Re-aging with equal amortization payable interest behaviour considers the down payment installment while having added repayment transaction previously - UC5
    When Admin sets the business date to "21 May 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 21 May 2026       | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 May 2026" with "600" amount and expected disbursement date on "21 May 2026"
    When Admin successfully disburse the loan on "21 May 2026" with "400" EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.83          | 99.17         | 2.5      | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 3  | 30   | 21 July 2026   |               | 100.83          | 100.0         | 1.67     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 4  | 31   | 21 August 2026 |               | 0.0             | 100.83        | 0.84     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 5.01     | 0.0  | 0.0       | 405.01 | 100.0 | 0.0        | 0.0  | 305.01      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
    When Admin sets the business date to "10 June 2026"
    And Customer makes "AUTOPAY" repayment on "10 June 2026" with 100 EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.53          | 99.47         | 2.2      | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 3  | 30   | 21 July 2026   |               | 100.0           | 100.53        | 0.84     | 0.0  | 0.0       | 101.37 | 0.0   | 0.0        | 0.0  | 101.37      |
      | 4  | 31   | 21 August 2026 | 10 June 2026  | 0.0             | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 3.04     | 0.0  | 0.0       | 403.04 | 200.0 | 100.0      | 0.0  | 203.04      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 200.0        | false    |
    When Admin sets the business date to "25 June 2026"
    When Admin successfully disburse the loan on "25 June 2026" with "200" EUR transaction amount
    Then Loan Repayment schedule has 5 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.53          | 99.47         | 2.2      | 0.0  | 0.0       | 101.67 | 50.0  | 0.0        | 50.0 | 51.67       |
      |    |      | 25 June 2026   |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 0    | 25 June 2026   |               | 350.53          | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 0.0   | 0.0        | 0.0  | 50.0        |
      | 4  | 30   | 21 July 2026   |               | 175.04          | 175.49        | 2.03     | 0.0  | 0.0       | 177.52 | 0.0   | 0.0        | 0.0  | 177.52      |
      | 5  | 31   | 21 August 2026 |               | 0.0             | 175.04        | 0.62     | 0.0  | 0.0       | 175.66 | 100.0 | 100.0      | 0.0  | 75.66       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 4.85     | 0.0  | 0.0       | 604.85 | 250.0 | 100.0      | 50.0 | 354.85      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 200.0        | false    |
      | 25 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 25 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 350.0        | false    |
#  --- re-age loan --- #
    When Admin sets the business date to "10 July 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026       |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026       | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026      | 10 July 2026  | 250.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 50.0  | 0.0        | 50.0 | 0.0         |
      |    |      | 25 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 0    | 25 June 2026      |               | 400.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 0.0   | 0.0        | 0.0  | 50.0        |
      | 4  | 19   | 10 July 2026      | 10 July 2026  | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
      | 5  | 0    | 10 July 2026      |               | 270.0           | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 6  | 31   | 10 August 2026    |               | 240.0           | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 7  | 31   | 10 September 2026 |               | 210.0           | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 8  | 30   | 10 October 2026   |               | 180.0           | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 9  | 31   | 10 November 2026  |               | 150.0           | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 10 | 30   | 10 December 2026  |               | 120.0           | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 11 | 31   | 10 January 2027   |               | 90.0            | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 12 | 31   | 10 February 2027  |               | 60.0            | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 13 | 28   | 10 March 2027     |               | 30.0            | 30.0          | 0.37     | 0.0  | 0.0       | 30.37  | 0.0   | 0.0        | 0.0  | 30.37       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 30.0          | 0.34     | 0.0  | 0.0       | 30.34  | 0.0   | 0.0        | 0.0  | 30.34       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 3.67     | 0.0  | 0.0       | 603.67 | 250.0 | 100.0      | 50.0 | 353.67     |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 200.0        | false    |
      | 25 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 25 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 350.0        | false    |
      | 10 July 2026     | Re-age           | 303.67 | 300.0     | 3.67     | 0.0  | 0.0       | 0.0          | false    |
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Loan Pay-off is made on "10 July 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C102413 @AdvancedPaymentAllocation
  Scenario: Re-aging with equal amortization full interest behaviour considers the down payment installment while having added MIR transaction previously - UC6
    When Admin sets the business date to "21 May 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 21 May 2026       | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 May 2026" with "600" amount and expected disbursement date on "21 May 2026"
    When Admin successfully disburse the loan on "21 May 2026" with "400" EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.83          | 99.17         | 2.5      | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 3  | 30   | 21 July 2026   |               | 100.83          | 100.0         | 1.67     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 4  | 31   | 21 August 2026 |               | 0.0             | 100.83        | 0.84     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 5.01     | 0.0  | 0.0       | 405.01 | 100.0 | 0.0        | 0.0  | 305.01      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
    When Admin sets the business date to "10 June 2026"
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 June 2026" with 58 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.66          | 99.34         | 2.33     | 0.0  | 0.0       | 101.67 | 19.33 | 19.33      | 0.0  | 82.34      |
      | 3  | 30   | 21 July 2026   |               | 100.34          | 100.32        | 1.35     | 0.0  | 0.0       | 101.67 | 19.33 | 19.33      | 0.0  | 82.34       |
      | 4  | 31   | 21 August 2026 |               | 0.0             | 100.34        | 0.67     | 0.0  | 0.0       | 101.01 | 19.34 | 19.34      | 0.0  | 81.67       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 4.35     | 0.0  | 0.0       | 404.35 | 158.0 | 58.0       | 0.0  | 246.35      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement           | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Merchant Issued Refund | 58.0   | 58.0      | 0.0      | 0.0  | 0.0       | 242.0        | false    |
    When Admin sets the business date to "25 June 2026"
    When Admin successfully disburse the loan on "25 June 2026" with "200" EUR transaction amount
    Then Loan Repayment schedule has 5 periods, with the following data for periods:
      | Nr | Days | Date           | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026    |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026    | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026   |               | 200.66          | 99.34         | 2.33     | 0.0  | 0.0       | 101.67 | 69.33 | 19.33      | 50.0 | 32.34      |
      |    |      | 25 June 2026   |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 0    | 25 June 2026   |               | 350.66          | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 0.0   | 0.0        | 0.0  | 50.0        |
      | 4  | 30   | 21 July 2026   |               | 175.66          | 175.0         | 2.52     | 0.0  | 0.0       | 177.52 | 19.33 | 19.33      | 0.0  | 158.19      |
      | 5  | 31   | 21 August 2026 |               | 0.0             | 175.66        | 1.3      | 0.0  | 0.0       | 176.96 | 19.34 | 19.34      | 0.0  | 157.62      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 6.15     | 0.0  | 0.0       | 606.15 | 208.0 | 58.0       | 50.0 | 398.15      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement           | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Merchant Issued Refund | 58.0   | 58.0      | 0.0      | 0.0  | 0.0       | 242.0        | false    |
      | 25 June 2026     | Disbursement           | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 442.0        | false    |
      | 25 June 2026     | Down Payment           | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 392.0        | false    |
#  --- re-age loan --- #
    When Admin sets the business date to "10 July 2026"
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling            |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_FULL_INTEREST |
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 May 2026       |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 May 2026       | 21 May 2026   | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 21 June 2026      | 10 July 2026  | 230.67          | 69.33         | 0.0      | 0.0  | 0.0       | 69.33  | 69.33 | 19.33      | 50.0 | 0.0         |
      |    |      | 25 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 0    | 25 June 2026      |               | 380.67          | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 0.0   | 0.0        | 0.0  | 50.0        |
      | 4  | 19   | 10 July 2026      | 10 July 2026  | 342.0           | 38.67         | 0.0      | 0.0  | 0.0       | 38.67  | 38.67 | 38.67      | 0.0  | 0.0         |
      | 5  | 0    | 10 July 2026      |               | 307.8           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 6  | 31   | 10 August 2026    |               | 273.6           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 7  | 31   | 10 September 2026 |               | 239.4           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 8  | 30   | 10 October 2026   |               | 205.2           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 9  | 31   | 10 November 2026  |               | 171.0           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 10 | 30   | 10 December 2026  |               | 136.8           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 11 | 31   | 10 January 2027   |               | 102.6           | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 12 | 31   | 10 February 2027  |               | 68.4            | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 13 | 28   | 10 March 2027     |               | 34.2            | 34.2          | 0.63     | 0.0  | 0.0       | 34.83  | 0.0   | 0.0        | 0.0  | 34.83       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 34.2          | 0.6      | 0.0  | 0.0       | 34.8   | 0.0   | 0.0        | 0.0  | 34.8        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 6.27     | 0.0  | 0.0       | 606.27 | 208.0 | 58.0       | 50.0 | 398.27      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 May 2026      | Disbursement           | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 May 2026      | Down Payment           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Merchant Issued Refund | 58.0   | 58.0      | 0.0      | 0.0  | 0.0       | 242.0        | false    |
      | 25 June 2026     | Disbursement           | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 442.0        | false    |
      | 25 June 2026     | Down Payment           | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 392.0        | false    |
      | 10 July 2026     | Re-age                 | 348.27 | 342.0     | 6.27     | 0.0  | 0.0       | 0.0          | false    |
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Loan Pay-off is made on "10 July 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C102451 @AdvancedPaymentAllocation
  Scenario: Re-aging considers the down payment installment while add additional disbursement before MIR - UC1
    When Admin sets the business date to "21 April 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "PAYOUT_REFUND" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "GOODWILL_CREDIT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "MERCHANT_ISSUED_REFUND" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 21 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 April 2026" with "600" amount and expected disbursement date on "21 April 2026"
    When Admin successfully disburse the loan on "21 April 2026" with "400" EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date          | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026 |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026 | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026   |               | 200.83          | 99.17         | 2.5      | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 3  | 31   | 21 June 2026  |               | 100.83          | 100.0         | 1.67     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
      | 4  | 30   | 21 July 2026  |               | 0.0             | 100.83        | 0.84     | 0.0  | 0.0       | 101.67 | 0.0   | 0.0        | 0.0  | 101.67      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 5.01     | 0.0  | 0.0       | 405.01 | 100.0 | 0.0        | 0.0  | 305.01      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
    When Admin sets the business date to "10 June 2026"
#  --- re-age loan --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 13 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 30   | 10 July 2026      |               | 270.0           | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 5  | 31   | 10 August 2026    |               | 240.0           | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 6  | 31   | 10 September 2026 |               | 210.0           | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 7  | 30   | 10 October 2026   |               | 180.0           | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 8  | 31   | 10 November 2026  |               | 150.0           | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 9  | 30   | 10 December 2026  |               | 120.0           | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 10 | 31   | 10 January 2027   |               | 90.0            | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 11 | 31   | 10 February 2027  |               | 60.0            | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 12 | 28   | 10 March 2027     |               | 30.0            | 30.0          | 0.41     | 0.0  | 0.0       | 30.41 | 0.0   | 0.0        | 0.0  | 30.41       |
      | 13 | 31   | 10 April 2027     |               | 0.0             | 30.0          | 0.42     | 0.0  | 0.0       | 30.42 | 0.0   | 0.0        | 0.0  | 30.42       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 4.11     | 0.0  | 0.0       | 404.11 | 100.0 | 0.0        | 0.0  | 304.11      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age           | 304.11 | 300.0     | 4.11     | 0.0  | 0.0       | 0.0          | false    |
    When Admin successfully disburse the loan on "10 June 2026" with "200" EUR transaction amount
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      |    |      | 10 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 4  | 0    | 10 June 2026      | 10 June 2026  | 450.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0  | 50.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 30   | 10 July 2026      |               | 405.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 6  | 31   | 10 August 2026    |               | 360.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 7  | 31   | 10 September 2026 |               | 315.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 8  | 30   | 10 October 2026   |               | 270.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 9  | 31   | 10 November 2026  |               | 225.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 10 | 30   | 10 December 2026  |               | 180.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 11 | 31   | 10 January 2027   |               | 135.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 12 | 31   | 10 February 2027  |               | 90.0            | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 13 | 28   | 10 March 2027     |               | 45.0            | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 45.0          | 0.42     | 0.0  | 0.0       | 45.42 | 0.0   | 0.0        | 0.0  | 45.42       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 4.11     | 0.0  | 0.0       | 604.11 | 150.0 | 0.0        | 0.0  | 454.11      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age           | 304.11 | 300.0     | 4.11     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 10 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 450.0        | false    |
#  The MERCHANT_ISSUED_REFUND with LAST_INSTALLMENT allocation used to abort with an infinite allocation loop
#  ("Loop exceeded N iterations"): the last re-aged period carries a remainder-cent EMI adjustment which the
#  recalculated-till-date model view re-derived away, leaving the allocation one cent short forever
    When Customer makes "MERCHANT_ISSUED_REFUND" transaction with "AUTOPAY" payment type on "10 June 2026" with 150 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      |    |      | 10 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 4  | 0    | 10 June 2026      | 10 June 2026  | 450.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0  | 50.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 30   | 10 July 2026      |               | 405.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 6  | 31   | 10 August 2026    |               | 360.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 7  | 31   | 10 September 2026 |               | 315.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 8  | 30   | 10 October 2026   |               | 270.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 9  | 31   | 10 November 2026  |               | 225.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 10 | 30   | 10 December 2026  |               | 180.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 0.0   | 0.0        | 0.0  | 45.41       |
      | 11 | 31   | 10 January 2027   |               | 135.0           | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 13.76 | 13.76      | 0.0  | 31.65       |
      | 12 | 31   | 10 February 2027  | 10 June 2026  | 90.0            | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 45.41 | 45.41      | 0.0  | 0.0         |
      | 13 | 28   | 10 March 2027     | 10 June 2026  | 45.0            | 45.0          | 0.41     | 0.0  | 0.0       | 45.41 | 45.41 | 45.41      | 0.0  | 0.0         |
      | 14 | 31   | 10 April 2027     | 10 June 2026  | 0.0             | 45.0          | 0.42     | 0.0  | 0.0       | 45.42 | 45.42 | 45.42      | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 4.11     | 0.0  | 0.0       | 604.11 | 300.0 | 150.0       | 0.0  | 304.11      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type       | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement           | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment           | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age                 | 304.11 | 300.0     | 4.11     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement           | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 10 June 2026     | Down Payment           | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 450.0        | false    |
      | 10 June 2026     | Merchant Issued Refund | 150.0  | 148.76    | 1.24     | 0.0  | 0.0       | 301.24       | false    |
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "MERCHANT_ISSUED_REFUND" transaction type to "REAMORTIZATION" future installment allocation rule
    When Loan Pay-off is made on "10 June 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C102454 @AdvancedPaymentAllocation
  Scenario: Re-aging considers the down payment installment while add additional disbursement with following goodwill credit trn - UC4
    When Admin sets the business date to "21 April 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "MERCHANT_ISSUED_REFUND" transaction type to "REAMORTIZATION" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "PAYOUT_REFUND" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "GOODWILL_CREDIT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 21 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 April 2026" with "600" amount and expected disbursement date on "21 April 2026"
    When Admin successfully disburse the loan on "21 April 2026" with "400" EUR transaction amount
    When Admin sets the business date to "10 June 2026"
#  --- re-age loan --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling             |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_FULL_INTEREST  |
    Then Loan Repayment schedule has 13 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 30   | 10 July 2026      |               | 270.0           | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 5  | 31   | 10 August 2026    |               | 240.0           | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 6  | 31   | 10 September 2026 |               | 210.0           | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 7  | 30   | 10 October 2026   |               | 180.0           | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 8  | 31   | 10 November 2026  |               | 150.0           | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 9  | 30   | 10 December 2026  |               | 120.0           | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 10 | 31   | 10 January 2027   |               | 90.0            | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 11 | 31   | 10 February 2027  |               | 60.0            | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 12 | 28   | 10 March 2027     |               | 30.0            | 30.0          | 0.55     | 0.0  | 0.0       | 30.55 | 0.0   | 0.0        | 0.0  | 30.55       |
      | 13 | 31   | 10 April 2027     |               | 0.0             | 30.0          | 0.59     | 0.0  | 0.0       | 30.59 | 0.0   | 0.0        | 0.0  | 30.59       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 400.0         | 5.54     | 0.0  | 0.0       | 405.54 | 100.0 | 0.0        | 0.0  | 305.54      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age           | 305.54 | 300.0     | 5.54     | 0.0  | 0.0       | 0.0          | false    |
    When Admin successfully disburse the loan on "10 June 2026" with "200" EUR transaction amount
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      |    |      | 10 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 4  | 0    | 10 June 2026      | 10 June 2026  | 450.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0  | 50.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 30   | 10 July 2026      |               | 405.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 6  | 31   | 10 August 2026    |               | 360.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 7  | 31   | 10 September 2026 |               | 315.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 8  | 30   | 10 October 2026   |               | 270.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 9  | 31   | 10 November 2026  |               | 225.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 10 | 30   | 10 December 2026  |               | 180.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 11 | 31   | 10 January 2027   |               | 135.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 12 | 31   | 10 February 2027  |               | 90.0            | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 13 | 28   | 10 March 2027     |               | 45.0            | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 45.0          | 0.59     | 0.0  | 0.0       | 45.59 | 0.0   | 0.0        | 0.0  | 45.59       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 5.54     | 0.0  | 0.0       | 605.54 | 150.0 | 0.0        | 0.0  | 455.54      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age           | 305.54 | 300.0     | 5.54     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 10 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 450.0        | false    |
    When Customer makes "GOODWILL_CREDIT" transaction with "AUTOPAY" payment type on "10 June 2026" with 150 EUR transaction amount and system-generated Idempotency key
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0 | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      |    |      | 10 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 4  | 0    | 10 June 2026      | 10 June 2026  | 450.0           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0  | 50.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 30   | 10 July 2026      |               | 405.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 6  | 31   | 10 August 2026    |               | 360.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 7  | 31   | 10 September 2026 |               | 315.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 8  | 30   | 10 October 2026   |               | 270.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 9  | 31   | 10 November 2026  |               | 225.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 10 | 30   | 10 December 2026  |               | 180.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 0.0   | 0.0        | 0.0  | 45.55       |
      | 11 | 31   | 10 January 2027   |               | 135.0           | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 13.31 | 13.31      | 0.0  | 32.24       |
      | 12 | 31   | 10 February 2027  | 10 June 2026  | 90.0            | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 45.55 | 45.55      | 0.0  | 0.0         |
      | 13 | 28   | 10 March 2027     | 10 June 2026  | 45.0            | 45.0          | 0.55     | 0.0  | 0.0       | 45.55 | 45.55 | 45.55      | 0.0  | 0.0         |
      | 14 | 31   | 10 April 2027     | 10 June 2026  | 0.0             | 45.0          | 0.59     | 0.0  | 0.0       | 45.59 | 45.59 | 45.59      | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 5.54     | 0.0  | 0.0       | 605.54 | 300.0 | 150.0      | 0.0  | 305.54      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age           | 305.54 | 300.0     | 5.54     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 10 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 450.0        | false    |
      | 10 June 2026     | Goodwill Credit  | 150.0  | 148.31    | 1.69     | 0.0  | 0.0       | 301.69       | false    |
    When Loan Pay-off is made on "10 June 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C102455 @AdvancedPaymentAllocation
  Scenario: Re-aging considers the down payment installment while add additional disbursement with following repayment and chargeback - UC5
    When Admin sets the business date to "21 April 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "MERCHANT_ISSUED_REFUND" transaction type to "REAMORTIZATION" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "PAYOUT_REFUND" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "GOODWILL_CREDIT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                          | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT | 21 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 April 2026" with "600" amount and expected disbursement date on "21 April 2026"
    When Admin successfully disburse the loan on "21 April 2026" with "400" EUR transaction amount
    When Admin sets the business date to "21 May 2026"
    And Customer makes "AUTOPAY" repayment on "21 May 2026" with 150 EUR transaction amount
    When Admin sets the business date to "10 June 2026"
#  --- re-age loan --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling                |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_PAYABLE_INTEREST  |
    When Admin successfully disburse the loan on "10 June 2026" with "200" EUR transaction amount
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 21 May 2026   | 200.83          | 99.17         | 2.5      | 0.0  | 0.0       | 101.67 | 101.67 | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 152.5           | 48.33         | 0.0      | 0.0  | 0.0       | 48.33  | 48.33  | 48.33      | 0.0  | 0.0         |
      |    |      | 10 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 4  | 0    | 10 June 2026      | 10 June 2026  | 302.5           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 50.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 30   | 10 July 2026      |               | 272.25          | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 6  | 31   | 10 August 2026    |               | 242.0           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 7  | 31   | 10 September 2026 |               | 211.75          | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 8  | 30   | 10 October 2026   |               | 181.5           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 9  | 31   | 10 November 2026  |               | 151.25          | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 10 | 30   | 10 December 2026  |               | 121.0           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 11 | 31   | 10 January 2027   |               | 90.75           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 12 | 31   | 10 February 2027  |               | 60.5            | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 13 | 28   | 10 March 2027     |               | 30.25           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 30.25         | 0.1      | 0.0  | 0.0       | 30.35  | 0.0    | 0.0        | 0.0  | 30.35       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 3.32     | 0.0  | 0.0       | 603.32 | 300.0 | 48.33      | 0.0  | 303.32      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 21 May 2026      | Repayment        | 150.0  | 147.5     | 2.5      | 0.0  | 0.0       | 152.5        | false    |
      | 10 June 2026     | Re-age           | 153.32 | 152.5     | 0.82     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 352.5        | false    |
      | 10 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 302.5        | false    |
    When Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 150 EUR transaction amount for Payment nr. 1
    Then Loan Repayment schedule has 14 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 21 April 2026     |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 0    | 21 April 2026     | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026       | 21 May 2026   | 200.83          | 99.17         | 2.5      | 0.0  | 0.0       | 101.67 | 101.67 | 0.0        | 0.0  | 0.0         |
      | 3  | 20   | 10 June 2026      | 10 June 2026  | 152.5           | 48.33         | 0.0      | 0.0  | 0.0       | 48.33  | 48.33  | 48.33      | 0.0  | 0.0         |
      |    |      | 10 June 2026      |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 4  | 0    | 10 June 2026      | 10 June 2026  | 302.5           | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 50.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 30   | 10 July 2026      |               | 272.25          | 180.25        | 0.08     | 0.0  | 0.0       | 180.33 | 0.0    | 0.0        | 0.0  | 180.33      |
      | 6  | 31   | 10 August 2026    |               | 242.0           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 7  | 31   | 10 September 2026 |               | 211.75          | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 8  | 30   | 10 October 2026   |               | 181.5           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 9  | 31   | 10 November 2026  |               | 151.25          | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 10 | 30   | 10 December 2026  |               | 121.0           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 11 | 31   | 10 January 2027   |               | 90.75           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 12 | 31   | 10 February 2027  |               | 60.5            | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 13 | 28   | 10 March 2027     |               | 30.25           | 30.25         | 0.08     | 0.0  | 0.0       | 30.33  | 0.0    | 0.0        | 0.0  | 30.33       |
      | 14 | 31   | 10 April 2027     |               | 0.0             | 30.25         | 0.1      | 0.0  | 0.0       | 30.35  | 0.0    | 0.0        | 0.0  | 30.35       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 750.0         | 3.32     | 0.0  | 0.0       | 753.32 | 300.0 | 48.33      | 0.0  | 453.32      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 21 May 2026      | Repayment        | 150.0  | 147.5     | 2.5      | 0.0  | 0.0       | 152.5        | false    |
      | 10 June 2026     | Re-age           | 153.32 | 152.5     | 0.82     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 352.5        | false    |
      | 10 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 302.5        | false    |
      | 10 June 2026     | Chargeback       | 150.0  | 150.0     | 0.0      | 0.0  | 0.0       | 452.5        | false    |
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Loan Pay-off is made on "10 June 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C102456 @AdvancedPaymentAllocation
  Scenario: Re-aging considers the down payment installment while add additional disbursement with following charge-off - UC6
    When Admin sets the business date to "21 April 2026"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "MERCHANT_ISSUED_REFUND" transaction type to "REAMORTIZATION" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "PAYOUT_REFUND" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INTEREST_RECALCULATION_DAILY_EMI_360_30_MULTIDISBURSE_AUTO_DOWNPAYMENT" loan product "GOODWILL_CREDIT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin set "LP2_ADV_PYMNT_INT_DAILY_EMI_360_30_INT_RECALC_DAILY_MULTIDISB_AUTO_DOWNPAYMENT_ACCELERATE_MATURITY" loan product "DEFAULT" transaction type to "LAST_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                                        | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INT_DAILY_EMI_360_30_INT_RECALC_DAILY_MULTIDISB_AUTO_DOWNPAYMENT_ACCELERATE_MATURITY | 21 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "21 April 2026" with "600" amount and expected disbursement date on "21 April 2026"
    When Admin successfully disburse the loan on "21 April 2026" with "400" EUR transaction amount
    When Admin sets the business date to "10 June 2026"
#  --- re-age loan --- #
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate    | numberOfInstallments | reAgeInterestHandling             |
      | 1               | MONTHS        | 10 July 2026 | 10                   | EQUAL_AMORTIZATION_FULL_INTEREST  |
    When Admin successfully disburse the loan on "10 June 2026" with "200" EUR transaction amount
    And Admin does charge-off the loan on "10 June 2026"
    Then Loan marked as charged-off on "10 June 2026"
#  --- The ACCELERATE_MATURITY charge-off shortens installment 3 so that it ends on 10 June and folds into it the
#  --- principal of the tranche disbursed on that same 10 June, so the tranche is listed before it. ---
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date          | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 21 April 2026 |               | 400.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 0    | 21 April 2026 | 21 April 2026 | 300.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 21 May 2026   | 10 June 2026  | 300.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      |    |      | 10 June 2026  |               | 200.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 3  | 20   | 10 June 2026  |               | 50.0            | 450.0         | 5.54     | 0.0  | 0.0       | 455.54 | 0.0   | 0.0        | 0.0  | 455.54      |
      | 4  | 0    | 10 June 2026  | 10 June 2026  | 0.0             | 50.0          | 0.0      | 0.0  | 0.0       | 50.0   | 50.0  | 0.0        | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 5.54     | 0.0  | 0.0       | 605.54 | 150.0 | 0.0        | 0.0  | 455.54      |
    Then Loan status will be "ACTIVE"
    Then Loan has 455.54 outstanding amount
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 21 April 2026    | Disbursement     | 400.0  | 0.0       | 0.0      | 0.0  | 0.0       | 400.0        | false    |
      | 21 April 2026    | Down Payment     | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 300.0        | false    |
      | 10 June 2026     | Re-age           | 305.54 | 300.0     | 5.54     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Disbursement     | 200.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    |
      | 10 June 2026     | Down Payment     | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 450.0        | false    |
      | 10 June 2026     | Accrual          | 5.54   | 0.0       | 5.54     | 0.0  | 0.0       | 0.0          | false    |
      | 10 June 2026     | Charge-off       | 455.54 | 450.0     | 5.54     | 0.0  | 0.0       | 0.0          | false    |
    When Admin set "LP2_ADV_PYMNT_INT_DAILY_EMI_360_30_INT_RECALC_DAILY_MULTIDISB_AUTO_DOWNPAYMENT_ACCELERATE_MATURITY" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Loan Pay-off is made on "10 June 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C111023 @AdvancedPaymentAllocation
  Scenario: Verify re-aging with a start date on the 30th or 31st keeps the start day of month on zero interest loan with down payment - UC1
    When Admin sets the business date to "01 September 2026"
    When Admin creates a client with random data
    When Admin set "LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 01 September 2026 | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 3                 | MONTHS                | 1              | MONTHS                 | 3                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 September 2026" with "1000" amount and expected disbursement date on "01 September 2026"
    When Admin successfully disburse the loan on "01 September 2026" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 4 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date         | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 September 2026 |                   | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 September 2026 | 01 September 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 01 October 2026   |                   | 500.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 3  | 31   | 01 November 2026  |                   | 250.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
      | 4  | 30   | 01 December 2026  |                   | 0.0             | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 0.0   | 0.0        | 0.0  | 250.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 September 2026 | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 September 2026 | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    |
    When Admin sets the business date to "28 September 2026"
    When Admin creates a Loan re-aging preview with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 30 November 2026 | 10                   | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Re-Aged Repayment schedule preview has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date         | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 September 2026 |                   | 1000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 September 2026 | 01 September 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 27   | 28 September 2026 | 28 September 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 63   | 30 November 2026  |                   | 675.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 4  | 30   | 30 December 2026  |                   | 600.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 5  | 31   | 30 January 2027   |                   | 525.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 6  | 29   | 28 February 2027  |                   | 450.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 7  | 30   | 30 March 2027     |                   | 375.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 8  | 31   | 30 April 2027     |                   | 300.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 9  | 30   | 30 May 2027       |                   | 225.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 10 | 31   | 30 June 2027      |                   | 150.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 11 | 30   | 30 July 2027      |                   | 75.0            | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 12 | 31   | 30 August 2027    |                   | 0.0             | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate       | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 31 October 2026 | 10                   | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date         | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 September 2026 |                   | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 01 September 2026 | 01 September 2026 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 27   | 28 September 2026 | 28 September 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 33   | 31 October 2026   |                   | 675.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 4  | 30   | 30 November 2026  |                   | 600.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 5  | 31   | 31 December 2026  |                   | 525.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 6  | 31   | 31 January 2027   |                   | 450.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 7  | 28   | 28 February 2027  |                   | 375.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 8  | 31   | 31 March 2027     |                   | 300.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 9  | 30   | 30 April 2027     |                   | 225.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 10 | 31   | 31 May 2027       |                   | 150.0           | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 11 | 30   | 30 June 2027      |                   | 75.0            | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
      | 12 | 31   | 31 July 2027      |                   | 0.0             | 75.0          | 0.0      | 0.0  | 0.0       | 75.0  | 0.0   | 0.0        | 0.0  | 75.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 September 2026 | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 01 September 2026 | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    |
      | 28 September 2026 | Re-age           | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "28 September 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C111024 @AdvancedPaymentAllocation
  Scenario: Verify re-aging with a start date on the 31st keeps month-end due dates on interest bearing loan with interest recalculation - UC2
    When Admin sets the business date to "01 January 2024"
    And Admin creates a client with random data
    And Admin set "LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    And Admin creates a fully customized loan with the following data:
      | LoanProduct                                                   | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_CUSTOM_PMT_ALLOC_PROGRESSIVE_LOAN_SCHEDULE_HORIZONTAL | 01 January 2024   | 100            | 7                      | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "01 January 2024" with "100" amount and expected disbursement date on "01 January 2024"
    And Admin successfully disburse the loan on "01 January 2024" with "100" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |           | 100.0           |               |          | 0.0  |           | 0.0   | 0.0  |            |      |             |
      | 1  | 31   | 01 February 2024 |           | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 2  | 29   | 01 March 2024    |           | 67.05           | 16.52         | 0.49     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 3  | 31   | 01 April 2024    |           | 50.43           | 16.62         | 0.39     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 4  | 30   | 01 May 2024      |           | 33.71           | 16.72         | 0.29     | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 5  | 31   | 01 June 2024     |           | 16.9            | 16.81         | 0.2      | 0.0  | 0.0       | 17.01 | 0.0  | 0.0        | 0.0  | 17.01       |
      | 6  | 30   | 01 July 2024     |           | 0.0             | 16.9          | 0.1      | 0.0  | 0.0       | 17.0  | 0.0  | 0.0        | 0.0  | 17.0        |
    When Admin sets the business date to "01 February 2024"
    And Customer makes "AUTOPAY" repayment on "01 February 2024" with 17.01 EUR transaction amount
    When Admin sets the business date to "15 March 2024"
    When Admin creates a Loan re-aging preview with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 16              | DAYS          | 31 March 2024 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Re-Aged Repayment schedule preview has 9 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 16   | 31 March 2024    |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 16   | 16 April 2024    |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 16   | 02 May 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 16   | 18 May 2024      |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 16   | 03 June 2024     |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 16   | 19 June 2024     |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    Then Loan Re-Aged Repayment schedule preview has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate     | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 31 March 2024 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 01 January 2024  |                  | 100.0           |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 31   | 01 February 2024 | 01 February 2024 | 83.57           | 16.43         | 0.58     | 0.0  | 0.0       | 17.01 | 17.01 | 0.0        | 0.0  | 0.0         |
      | 2  | 29   | 01 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 14   | 15 March 2024    | 15 March 2024    | 83.57           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 16   | 31 March 2024    |                  | 69.64           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 5  | 30   | 30 April 2024    |                  | 55.71           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 6  | 31   | 31 May 2024      |                  | 41.78           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 7  | 30   | 30 June 2024     |                  | 27.85           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 8  | 31   | 31 July 2024     |                  | 13.92           | 13.93         | 0.12     | 0.0  | 0.0       | 14.05 | 0.0   | 0.0        | 0.0  | 14.05       |
      | 9  | 31   | 31 August 2024   |                  | 0.0             | 13.92         | 0.11     | 0.0  | 0.0       | 14.03 | 0.0   | 0.0        | 0.0  | 14.03       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 100.0         | 1.29     | 0.0  | 0.0       | 101.29 | 17.01 | 0.0        | 0.0  | 84.28       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 01 January 2024  | Disbursement     | 100.0  | 0.0       | 0.0      | 0.0  | 0.0       | 100.0        | false    |
      | 01 February 2024 | Repayment        | 17.01  | 16.43     | 0.58     | 0.0  | 0.0       | 83.57        | false    |
      | 15 March 2024    | Re-age           | 84.28  | 83.57     | 0.71     | 0.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "15 March 2024"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C111025 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity with a start date on the 31st keeps month-end due dates on interest bearing loan without interest recalculation - UC3
    When Admin sets the business date to "07 September 2025"
    When Admin creates a client with random data
    When Admin set "LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR | 07 September 2025 | 900            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "07 September 2025" with "900" amount and expected disbursement date on "07 September 2025"
    And Admin successfully disburse the loan on "07 September 2025" with "900" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025 |           | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025   |           | 753.39          | 146.61        | 7.39     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 2  | 31   | 07 November 2025  |           | 605.78          | 147.61        | 6.39     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 3  | 30   | 07 December 2025  |           | 456.75          | 149.03        | 4.97     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 4  | 31   | 07 January 2026   |           | 306.63          | 150.12        | 3.88     | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 5  | 31   | 07 February 2026  |           | 155.23          | 151.4         | 2.6      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 6  | 28   | 07 March 2026     |           | 0.0             | 155.23        | 1.19     | 0.0  | 0.0       | 156.42 | 0.0  | 0.0        | 0.0  | 156.42      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 900.0         | 26.42    | 0.0  | 0.0       | 926.42 | 0.0  | 0.0        | 0.0  | 926.42      |
    When Admin sets the business date to "17 April 2026"
    When Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate   | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 31 May 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 07 September 2025 |               | 900.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 07 October 2025   | 17 April 2026 | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 07 November 2025  | 17 April 2026 | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 07 December 2025  | 17 April 2026 | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 07 January 2026   | 17 April 2026 | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 07 February 2026  | 17 April 2026 | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 28   | 07 March 2026     | 17 April 2026 | 900.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 85   | 31 May 2026       |               | 750.4           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 8  | 30   | 30 June 2026      |               | 600.8           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 9  | 31   | 31 July 2026      |               | 451.2           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 10 | 31   | 31 August 2026    |               | 301.6           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 11 | 30   | 30 September 2026 |               | 152.0           | 149.6         | 4.4      | 0.0  | 0.0       | 154.0  | 0.0  | 0.0        | 0.0  | 154.0       |
      | 12 | 31   | 31 October 2026   |               | 0.0             | 152.0         | 4.42     | 0.0  | 0.0       | 156.42 | 0.0  | 0.0        | 0.0  | 156.42      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 900.0         | 26.42    | 0.0  | 0.0       | 926.42 | 0.0  | 0.0        | 0.0  | 926.42      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date  | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 07 September 2025 | Disbursement     | 900.0  | 0.0       | 0.0      | 0.0  | 0.0       | 900.0        | false    |
      | 17 April 2026     | Re-age           | 926.42 | 900.0     | 26.42    | 0.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "17 April 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C111026 @AdvancedPaymentAllocation
  Scenario: Verify re-aging with 30, 16 and 15 days frequency across the end of February on zero interest loan with down payment - UC4
    When Admin sets the business date to "31 October 2025"
    When Admin creates a client with random data
    When Admin set "LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 31 October 2025   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 180               | DAYS                  | 30             | DAYS                   | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "31 October 2025" with "1000" amount and expected disbursement date on "31 October 2025"
    When Admin successfully disburse the loan on "31 October 2025" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 |                 | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 3  | 30   | 30 December 2025 |                 | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 4  | 30   | 29 January 2026  |                 | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 5  | 30   | 28 February 2026 |                 | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 6  | 30   | 30 March 2026    |                 | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 30   | 29 April 2026    |                 | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    When Admin sets the business date to "20 February 2026"
    When Admin creates a Loan re-aging preview with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 16              | DAYS          | 25 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Re-Aged Repayment schedule preview has 11 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                  | 1000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025  | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 30 December 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 30   | 29 January 2026  | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 22   | 20 February 2026 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 5    | 25 February 2026 |                  | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 16   | 13 March 2026    |                  | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 8  | 16   | 29 March 2026    |                  | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 9  | 16   | 14 April 2026    |                  | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 10 | 16   | 30 April 2026    |                  | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 11 | 16   | 16 May 2026      |                  | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    When Admin creates a Loan re-aging preview with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 15              | DAYS          | 25 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Re-Aged Repayment schedule preview has 11 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                  | 1000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025  | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 30 December 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 30   | 29 January 2026  | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 22   | 20 February 2026 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 5    | 25 February 2026 |                  | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 15   | 12 March 2026    |                  | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 8  | 15   | 27 March 2026    |                  | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 9  | 15   | 11 April 2026    |                  | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 10 | 15   | 26 April 2026    |                  | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 11 | 15   | 11 May 2026      |                  | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 30              | DAYS          | 25 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 11 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                  | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025  | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 30 December 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 30   | 29 January 2026  | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 22   | 20 February 2026 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 5    | 25 February 2026 |                  | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 30   | 27 March 2026    |                  | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 8  | 30   | 26 April 2026    |                  | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 9  | 30   | 26 May 2026      |                  | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 10 | 30   | 25 June 2026     |                  | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 11 | 30   | 25 July 2026     |                  | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 31 October 2025  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 31 October 2025  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    |
      | 20 February 2026 | Re-age           | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "20 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C111027 @AdvancedPaymentAllocation
  Scenario: Verify re-aging from an installment date on the last day of February keeps the 28th day of month on zero interest loan with down payment - UC5
    When Admin sets the business date to "31 October 2025"
    When Admin creates a client with random data
    When Admin set "LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION" loan product "DEFAULT" transaction type to "NEXT_INSTALLMENT" future installment allocation rule
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                      | submitted on date | with Principal | ANNUAL interest rate % | interest type | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_DOWNPAYMENT_AUTO_ADVANCED_PAYMENT_ALLOCATION | 31 October 2025   | 1000           | 0                      | FLAT          | SAME_AS_REPAYMENT_PERIOD    | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "31 October 2025" with "1000" amount and expected disbursement date on "31 October 2025"
    When Admin successfully disburse the loan on "31 October 2025" with "1000" EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                 | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025 | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 |                 | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 3  | 31   | 31 December 2025 |                 | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 4  | 31   | 31 January 2026  |                 | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 5  | 28   | 28 February 2026 |                 | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 6  | 31   | 31 March 2026    |                 | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 30   | 30 April 2026    |                 | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    When Admin sets the business date to "20 February 2026"
    When Admin creates a Loan re-aging preview with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 25 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Re-Aged Repayment schedule preview has 11 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                  | 1000.0          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025  | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 31 December 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 31 January 2026  | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 20   | 20 February 2026 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 5    | 25 February 2026 |                  | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 28   | 25 March 2026    |                  | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 8  | 31   | 25 April 2026    |                  | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 9  | 30   | 25 May 2026      |                  | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 10 | 31   | 25 June 2026     |                  | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 11 | 30   | 25 July 2026     |                  | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    When Admin creates a Loan re-aging transaction with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 28 February 2026 | 6                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 11 periods, with the following data for periods:
      | Nr | Days | Date             | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due   | Paid  | In advance | Late | Outstanding |
      |    |      | 31 October 2025  |                  | 1000.0          |               |          | 0.0  |           | 0.0   | 0.0   |            |      |             |
      | 1  | 0    | 31 October 2025  | 31 October 2025  | 750.0           | 250.0         | 0.0      | 0.0  | 0.0       | 250.0 | 250.0 | 0.0        | 0.0  | 0.0         |
      | 2  | 30   | 30 November 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 31   | 31 December 2025 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 31 January 2026  | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 20   | 20 February 2026 | 20 February 2026 | 750.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 8    | 28 February 2026 |                  | 625.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 7  | 28   | 28 March 2026    |                  | 500.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 8  | 31   | 28 April 2026    |                  | 375.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 9  | 30   | 28 May 2026      |                  | 250.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 10 | 31   | 28 June 2026     |                  | 125.0           | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
      | 11 | 30   | 28 July 2026     |                  | 0.0             | 125.0         | 0.0      | 0.0  | 0.0       | 125.0 | 0.0   | 0.0        | 0.0  | 125.0       |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 1000.0        | 0.0      | 0.0  | 0.0       | 1000.0 | 250.0 | 0.0        | 0.0  | 750.0       |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted |
      | 31 October 2025  | Disbursement     | 1000.0 | 0.0       | 0.0      | 0.0  | 0.0       | 1000.0       | false    |
      | 31 October 2025  | Down Payment     | 250.0  | 250.0     | 0.0      | 0.0  | 0.0       | 750.0        | false    |
      | 20 February 2026 | Re-age           | 750.0  | 750.0     | 0.0      | 0.0  | 0.0       | 0.0          | false    |
    When Loan Pay-off is made on "20 February 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119610 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC1: charge due after maturity (N+1 installment)
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 17.61    | 0.0  | 0.0       | 617.61 | 0.0  | 0.0        | 0.0  | 617.61      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 400.3           | 100.43        | 2.5      | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 299.04          | 101.26        | 1.67     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 99.04         | 0.82     | 0.0  | 0.0       | 99.86  | 0.0    | 0.0        | 0.0  | 99.86       |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 8.65     | 0.0  | 0.0       | 608.65 | 200.0 | 200.0      | 0.0  | 408.65      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
#   --- Charge due after maturity (N+1 installment) ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 0.0    | 0.0        | 0.0  | 111.52      |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 6    | 20 October 2026   |               | 0.0             | 0.0           | 0.0      | 10.0 | 0.0       | 10.0   | 0.0    | 0.0        | 0.0  | 10.0        |
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 3.34 | 0.0       | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 20.31    | 10.0 | 0.0       | 630.31 | 200.0 | 200.0      | 0.0  | 430.31      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 22 October 2026  | Re-age           | 430.31 | 400.0     | 20.31    | 10.0 | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119611 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC2: charge due before maturity on last unpaid installment
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 17.61    | 0.0  | 0.0       | 617.61 | 0.0  | 0.0        | 0.0  | 617.61      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 100 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 501.4           | 98.6          | 4.33     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 401.81          | 99.59         | 3.34     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 301.39          | 100.42        | 2.51     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.14          | 101.25        | 1.68     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |               | 100.0           | 100.14        | 0.83     | 0.0  | 0.0       | 100.97 | 0.0   | 0.0        | 0.0  | 100.97      |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 12.69    | 0.0  | 0.0       | 612.69 | 100.0 | 100.0      | 0.0  | 512.69      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
#   --- Charge due before maturity on last unpaid installment ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 September 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 501.4           | 98.6          | 4.33     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 402.63          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 303.86          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 205.09          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |               | 100.0           | 105.09        | 8.32     | 10.0 | 0.0       | 123.41 | 0.0   | 0.0        | 0.0  | 123.41      |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 500.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 333.33          | 166.67        | 8.38     | 3.33 | 0.0       | 178.38 | 0.0   | 0.0        | 0.0  | 178.38      |
      | 8  | 30   | 22 December 2026  |                 | 166.66          | 166.67        | 8.38     | 3.33 | 0.0       | 178.38 | 0.0   | 0.0        | 0.0  | 178.38      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 166.66        | 8.37     | 3.34 | 0.0       | 178.37 | 0.0   | 0.0        | 0.0  | 178.37      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 25.13    | 10.0 | 0.0       | 635.13 | 100.0 | 100.0      | 0.0  | 535.13      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 22 October 2026  | Re-age           | 535.13 | 500.0     | 25.13    | 10.0 | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119612 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC3: charge waived and recreated on same due date before maturity
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 17.61    | 0.0  | 0.0       | 617.61 | 0.0  | 0.0        | 0.0  | 617.61      |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 100 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
#   --- Charge waived and recreated on the same due date ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 September 2026" due date and 10 EUR transaction amount
    And Admin waives due date charge
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 September 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 501.4           | 98.6          | 4.33     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 402.63          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 303.86          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 205.09          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |               | 100.0           | 105.09        | 8.32     | 20.0 | 0.0       | 133.41 | 0.0   | 0.0        | 0.0  | 123.41      |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 10.0 | 0.0       | 10.0   | 0.0   | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 500.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 333.33          | 166.67        | 8.38     | 3.33 | 0.0       | 178.38 | 0.0   | 0.0        | 0.0  | 178.38      |
      | 8  | 30   | 22 December 2026  |                 | 166.66          | 166.67        | 8.38     | 3.33 | 0.0       | 178.38 | 0.0   | 0.0        | 0.0  | 178.38      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 166.66        | 8.37     | 3.34 | 0.0       | 178.37 | 0.0   | 0.0        | 0.0  | 178.37      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 25.13    | 20.0 | 0.0       | 645.13 | 100.0 | 100.0      | 0.0  | 535.13      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 01 September 2026 | Waive loan charges | 10.0  | 0.0       | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 22 October 2026  | Re-age           | 535.13 | 500.0     | 25.13    | 10.0 | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119613 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC4: no charge (control case)
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 17.61    | 0.0  | 0.0       | 617.61 | 0.0  | 0.0        | 0.0  | 617.61      |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
#   --- Re-age ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.67          | 133.33        | 6.77     | 0.0  | 0.0       | 140.1  | 0.0    | 0.0        | 0.0  | 140.1       |
      | 8  | 30   | 22 December 2026  |                 | 133.34          | 133.33        | 6.77     | 0.0  | 0.0       | 140.1  | 0.0    | 0.0        | 0.0  | 140.1       |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.34        | 6.77     | 0.0  | 0.0       | 140.11 | 0.0    | 0.0        | 0.0  | 140.11      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 20.31    | 0.0  | 0.0       | 620.31 | 200.0 | 200.0      | 0.0  | 420.31      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 22 October 2026  | Re-age           | 420.31 | 400.0     | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C119614 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC5: charge due before maturity with default interest handling
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 17.61    | 0.0  | 0.0       | 617.61 | 0.0  | 0.0        | 0.0  | 617.61      |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 100 EUR transaction amount
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
#   --- Charge due before maturity on last unpaid installment ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "01 September 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 501.4           | 98.6          | 4.33     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 402.63          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 303.86          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 205.09          | 98.77         | 4.16     | 0.0  | 0.0       | 102.93 | 0.0   | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |               | 100.0           | 105.09        | 8.32     | 10.0 | 0.0       | 123.41 | 0.0   | 0.0        | 0.0  | 123.41      |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
#   --- Re-age with default interest handling ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments |
      | 1               | MONTHS        | 22 November 2026  | 3                    |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0   |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0   | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 |                 | 600.0           | 0.0           | 0.0      | 10.0 | 0.0       | 10.0   | 0.0   | 0.0        | 0.0  | 10.0        |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 500.0           | 100.0         | 0.0      | 0.0  | 0.0       | 100.0  | 100.0 | 100.0      | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 350.09          | 149.91        | 25.13    | 0.0  | 0.0       | 175.04 | 0.0   | 0.0        | 0.0  | 175.04      |
      | 8  | 30   | 22 December 2026  |                 | 175.05          | 175.04        | 0.0      | 0.0  | 0.0       | 175.04 | 0.0   | 0.0        | 0.0  | 175.04      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 175.05        | 0.0      | 0.0  | 0.0       | 175.05 | 0.0   | 0.0        | 0.0  | 175.05      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 25.13    | 10.0 | 0.0       | 635.13 | 100.0 | 100.0      | 0.0  | 535.13      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 100.0  | 100.0     | 0.0      | 0.0  | 0.0       | 500.0        | false    | false    |
      | 22 October 2026  | Re-age           | 525.13 | 500.0     | 25.13    | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128000 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC6: chargeback on additional installment is partly repaid
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
#   --- Chargeback after maturity goes to the additional (N+1) installment and is repaid in part ---
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    Then Loan has 620 principal paid and 50 principal adjustments amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
#   --- Only the outstanding 30 is re-aged, what was repaid stays repaid ---
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026 | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 32   | 22 November 2026  |                 | 20.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 0.0    | 0.0        | 0.0    | 10.0        |
      | 9  | 30   | 22 December 2026  |                 | 10.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 0.0    | 0.0        | 0.0    | 10.0        |
      | 10 | 31   | 22 January 2027   |                 | 0.0             | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 0.0    | 0.0        | 0.0    | 10.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      | 650.0         | 20.31    | 0.0  | 0.0       | 670.31 | 640.31 | 200.0      | 420.31 | 30.0        |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 620.0          | 50.0                  | 30.0                  | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 30.0              |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 14 October 2026  | Accrual          | 20.31  | 0.0       | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
      | 20 October 2026  | Repayment        | 420.31 | 400.0     | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
      | 21 October 2026  | Chargeback       | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 50.0         | false    | false    |
      | 21 October 2026  | Repayment        | 20.0   | 20.0      | 0.0      | 0.0  | 0.0       | 30.0         | false    | false    |
      | 22 October 2026  | Re-age           | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
#   --- A repayment after the re-age must reach the re-aged installments ---
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 650.0          | 50.0                  | 0.0                   | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 0.0               |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 14 October 2026  | Accrual          | 20.31  | 0.0       | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
      | 20 October 2026  | Repayment        | 420.31 | 400.0     | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
      | 21 October 2026  | Chargeback       | 50.0   | 50.0      | 0.0      | 0.0  | 0.0       | 50.0         | false    | false    |
      | 21 October 2026  | Repayment        | 20.0   | 20.0      | 0.0      | 0.0  | 0.0       | 30.0         | false    | false    |
      | 22 October 2026  | Re-age           | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 22 October 2026  | Repayment        | 30.0   | 30.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "22 October 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 30.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 30.0  |        |

  @TestRailId:C128001 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC7: credit balance refund on additional installment is partly covered by overpayment
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    And Customer makes "AUTOPAY" repayment on "20 October 2026" with 1000 EUR transaction amount
    When Admin makes Credit Balance Refund transaction on "20 October 2026" with 579.69 EUR transaction amount
#   --- The charge is replayed under the refund, so 10 of it becomes principal outstanding on the additional installment ---
    When Admin sets the business date to "22 October 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 October 2026" due date and 10 EUR transaction amount
    Then Loan has 1169.69 principal paid and 579.69 principal adjustments amount
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
#   --- Only the outstanding 10 is re-aged, the refunded part and the fee stay paid on the additional installment ---
    Then Loan has 1169.69 principal paid and 579.69 principal adjustments amount
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 6    | 20 October 2026   | 22 October 2026 | 0.0             | 569.69        | 0.0      | 10.0 | 0.0       | 579.69 | 579.69 | 0.0        | 10.0   | 0.0         |
      | 8  | 33   | 22 November 2026  |                 | 6.67            | 3.33          | 0.0      | 0.0  | 0.0       | 3.33   | 0.0    | 0.0        | 0.0    | 3.33        |
      | 9  | 30   | 22 December 2026  |                 | 3.34            | 3.33          | 0.0      | 0.0  | 0.0       | 3.33   | 0.0    | 0.0        | 0.0    | 3.33        |
      | 10 | 31   | 22 January 2027   |                 | 0.0             | 3.34          | 0.0      | 0.0  | 0.0       | 3.34   | 0.0    | 0.0        | 0.0    | 3.34        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      | 1179.69       | 20.31    | 10.0 | 0.0       | 1210.0 | 1200.0 | 200.0      | 430.31 | 10.0        |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 1169.69        | 579.69                | 10.0                  | 20.31            | 20.31         | 0.0                  | 10.0         | 10.0      | 0.0              | 10.0              |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type      | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement          | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment             | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 14 October 2026  | Accrual               | 20.31  | 0.0       | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
      | 20 October 2026  | Repayment             | 1000.0 | 400.0     | 20.31    | 10.0 | 0.0       | 0.0          | false    | true     |
      | 20 October 2026  | Credit Balance Refund | 579.69 | 10.0      | 0.0      | 0.0  | 0.0       | 10.0         | false    | true     |
      | 22 October 2026  | Re-age                | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
    Then Loan Charges tab has the following data:
      | Name       | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee | false     | Specified due date | 15 October 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 6    | 20 October 2026   | 22 October 2026 | 0.0             | 569.69        | 0.0      | 10.0 | 0.0       | 579.69 | 579.69 | 0.0        | 10.0   | 0.0         |
      | 8  | 33   | 22 November 2026  | 22 October 2026 | 6.67            | 3.33          | 0.0      | 0.0  | 0.0       | 3.33   | 3.33   | 3.33       | 0.0    | 0.0         |
      | 9  | 30   | 22 December 2026  | 22 October 2026 | 3.34            | 3.33          | 0.0      | 0.0  | 0.0       | 3.33   | 3.33   | 3.33       | 0.0    | 0.0         |
      | 10 | 31   | 22 January 2027   | 22 October 2026 | 0.0             | 3.34          | 0.0      | 0.0  | 0.0       | 3.34   | 3.34   | 3.34       | 0.0    | 0.0         |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 1179.69        | 579.69                | 0.0                   | 20.31            | 20.31         | 0.0                  | 10.0         | 10.0      | 0.0              | 0.0               |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type      | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement          | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment             | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 14 October 2026  | Accrual               | 20.31  | 0.0       | 20.31    | 0.0  | 0.0       | 0.0          | false    | false    |
      | 20 October 2026  | Repayment             | 1000.0 | 400.0     | 20.31    | 10.0 | 0.0       | 0.0          | false    | true     |
      | 20 October 2026  | Credit Balance Refund | 579.69 | 10.0      | 0.0      | 0.0  | 0.0       | 10.0         | false    | true     |
      | 22 October 2026  | Re-age                | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 22 October 2026  | Repayment             | 10.0   | 10.0      | 0.0      | 0.0  | 0.0       | 0.0          | false    | false    |
      | 22 October 2026  | Accrual               | 10.0   | 0.0       | 0.0      | 10.0 | 0.0       | 0.0          | false    | false    |
    Then Loan Charges tab has the following data:
      | Name       | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee | false     | Specified due date | 15 October 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "22 October 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | ASSET     | 112601       | Loans Receivable          |       | 10.0   |
      | LIABILITY | 145023       | Suspense/Clearing account | 10.0  |        |

  @TestRailId:C128002 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC8: interest of chargeback is not accrued again with default interest handling
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                               | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALC_EMI_360_30_CHARGEBACK_INTEREST_FEE_PRINCIPAL | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "14 May 2026"
    And Customer makes "AUTOPAY" repayment on "14 May 2026" with 102.93 EUR transaction amount
#   --- The chargeback gives back 45 principal and 5 interest, the 5 interest was accrued with the first installment ---
    When Admin sets the business date to "20 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    Then Loan Transactions tab has a "CHARGEBACK" transaction with date "20 October 2026" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit | Credit |
      | LIABILITY | 145023       | Suspense/Clearing account |       | 50.0   |
      | ASSET     | 112601       | Loans Receivable          | 45.0  |        |
      | ASSET     | 112603       | Interest/Fee Receivable   | 5.0   |        |
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    Then Loan has 25.9 total Accruals
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments |
      | 1               | MONTHS        | 22 November 2026 | 3                    |
    When Admin sets the business date to "23 November 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "23 December 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "23 January 2027"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "24 January 2027"
    And Admin runs inline COB job for Loan
#   --- 45.67 interest on the schedule, 5 of it is the chargeback interest that must not be accrued again ---
    Then Loan has 40.67 total Accruals
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 14 May 2026     | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 384.16          | 162.91        | 31.57    | 0.0  | 0.0       | 194.48 | 0.0    | 0.0        | 0.0  | 194.48      |
      | 8  | 30   | 22 December 2026  |                 | 194.23          | 189.93        | 4.55     | 0.0  | 0.0       | 194.48 | 0.0    | 0.0        | 0.0  | 194.48      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 194.23        | 4.55     | 0.0  | 0.0       | 198.78 | 0.0    | 0.0        | 0.0  | 198.78      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      | 645.0         | 45.67    | 0.0  | 0.0       | 690.67 | 102.93 | 0.0        | 0.0  | 587.74      |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 97.93          | 45.0                  | 547.07                | 45.67            | 5.0           | 40.67                | 0.0          | 0.0       | 0.0              | 587.74            |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 14 May 2026      | Repayment        | 102.93 | 97.93     | 5.0      | 0.0  | 0.0       | 502.07       | false    | false    |
      | 20 October 2026  | Chargeback       | 50.0   | 45.0      | 5.0      | 0.0  | 0.0       | 547.07       | false    | false    |
      | 22 October 2026  | Re-age           | 572.97 | 547.07    | 25.9     | 0.0  | 0.0       | 0.0          | false    | false    |
    When Loan Pay-off is made on "24 January 2027"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 14 May 2026     | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 0.0    | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 502.07          | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 7  | 39   | 22 November 2026  | 24 January 2027 | 384.16          | 162.91        | 31.57    | 0.0  | 0.0       | 194.48 | 194.48 | 0.0        | 194.48 | 0.0         |
      | 8  | 30   | 22 December 2026  | 24 January 2027 | 194.23          | 189.93        | 4.55     | 0.0  | 0.0       | 194.48 | 194.48 | 0.0        | 194.48 | 0.0         |
      | 9  | 31   | 22 January 2027   | 24 January 2027 | 0.0             | 194.23        | 4.55     | 0.0  | 0.0       | 198.78 | 198.78 | 0.0        | 198.78 | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      | 645.0         | 45.67    | 0.0  | 0.0       | 690.67 | 690.67 | 0.0        | 587.74 | 0.0         |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 645.0          | 45.0                  | 0.0                   | 45.67            | 45.67         | 0.0                  | 0.0          | 0.0       | 0.0              | 0.0               |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 14 May 2026      | Repayment        | 102.93 | 97.93     | 5.0      | 0.0  | 0.0       | 502.07       | false    | false    |
      | 20 October 2026  | Chargeback       | 50.0   | 45.0      | 5.0      | 0.0  | 0.0       | 547.07       | false    | false    |
      | 22 October 2026  | Re-age           | 572.97 | 547.07    | 25.9     | 0.0  | 0.0       | 0.0          | false    | false    |
      | 24 January 2027  | Repayment        | 587.74 | 547.07    | 40.67    | 0.0  | 0.0       | 0.0          | false    | false    |
#   --- The pay-off needs no accrual adjustment, the accrued interest was right all along ---
    Then Loan has 40.67 total Accruals
    Then Loan has no "Accrual Adjustment" transaction with transaction date later than "14 April 2026", including reversed transactions
    Then Loan Transactions tab has a "REPAYMENT" transaction with date "24 January 2027" which has the following Journal entries:
      | Type      | Account code | Account name              | Debit  | Credit |
      | ASSET     | 112601       | Loans Receivable          |        | 547.07 |
      | ASSET     | 112603       | Interest/Fee Receivable   |        | 40.67  |
      | LIABILITY | 145023       | Suspense/Clearing account | 587.74 |        |

  @TestRailId:C128003 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC9: repaid part of the additional installment stays paid after a due date reschedule
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
#   --- Moving a re-aged due date must keep the additional installment the 20 was repaid on ---
    When Admin sets the business date to "23 October 2026"
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 22 November 2026   | 23 October 2026 | 30 November 2026 |                  |                 |            |                 |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 620.0          | 50.0                  | 30.0                  | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 30.0              |
    When Loan Pay-off is made on "23 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026 | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 40   | 30 November 2026  | 23 October 2026 | 20.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 9  | 30   | 30 December 2026  | 23 October 2026 | 10.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 10 | 31   | 30 January 2027   | 23 October 2026 | 0.0             | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 650.0          | 50.0                  | 0.0                   | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 0.0               |

  @TestRailId:C128004 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC10: fee paid on the additional installment stays paid after a due date reschedule
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    And Customer makes "AUTOPAY" repayment on "20 October 2026" with 1000 EUR transaction amount
    When Admin makes Credit Balance Refund transaction on "20 October 2026" with 579.69 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "15 October 2026" due date and 10 EUR transaction amount
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan has 1169.69 principal paid and 579.69 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
#   --- Moving a re-aged due date must keep the fee paid on the additional installment ---
    When Admin sets the business date to "23 October 2026"
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 22 November 2026   | 23 October 2026 | 30 November 2026 |                  |                 |            |                 |
    Then Loan has 1169.69 principal paid and 579.69 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 1169.69        | 579.69                | 10.0                  | 20.31            | 20.31         | 0.0                  | 10.0         | 10.0      | 0.0              | 10.0              |
    Then Loan Charges tab has the following data:
      | Name       | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee | false     | Specified due date | 15 October 2026 | Flat             | 10.0 | 10.0 | 0.0    | 0.0         |
    When Loan Pay-off is made on "23 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 6    | 20 October 2026   | 22 October 2026 | 0.0             | 569.69        | 0.0      | 10.0 | 0.0       | 579.69 | 579.69 | 0.0        | 10.0   | 0.0         |
      | 8  | 41   | 30 November 2026  | 23 October 2026 | 6.67            | 3.33          | 0.0      | 0.0  | 0.0       | 3.33   | 3.33   | 3.33       | 0.0    | 0.0         |
      | 9  | 30   | 30 December 2026  | 23 October 2026 | 3.34            | 3.33          | 0.0      | 0.0  | 0.0       | 3.33   | 3.33   | 3.33       | 0.0    | 0.0         |
      | 10 | 31   | 30 January 2027   | 23 October 2026 | 0.0             | 3.34          | 0.0      | 0.0  | 0.0       | 3.34   | 3.34   | 3.34       | 0.0    | 0.0         |
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 1179.69        | 579.69                | 0.0                   | 20.31            | 20.31         | 0.0                  | 10.0         | 10.0      | 0.0              | 0.0               |

  @TestRailId:C128005 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC11: repaid part of the additional installment stays paid after a due date reschedule with default interest handling
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments |
      | 1               | MONTHS        | 22 November 2026 | 3                    |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
#   --- Moving a re-aged due date must keep the additional installment the 20 was repaid on ---
    When Admin sets the business date to "23 October 2026"
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 22 November 2026   | 23 October 2026 | 30 November 2026 |                  |                 |            |                 |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
    When Loan Pay-off is made on "23 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026 | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 40   | 30 November 2026  | 23 October 2026 | 20.33           | 9.67          | 6.67     | 0.0  | 0.0       | 16.34  | 16.34  | 16.34      | 0.0    | 0.0         |
      | 9  | 30   | 30 December 2026  | 23 October 2026 | 10.16           | 10.17         | 0.0      | 0.0  | 0.0       | 10.17  | 10.17  | 10.17      | 0.0    | 0.0         |
      | 10 | 31   | 30 January 2027   | 23 October 2026 | 0.0             | 10.16         | 0.0      | 0.0  | 0.0       | 10.16  | 10.16  | 10.16      | 0.0    | 0.0         |
    Then Loan has 650 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap

  @TestRailId:C128006 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC12: waived charge on the additional installment stays waived
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
#   --- The charge due after maturity goes to the additional (N+1) installment and is waived ---
    When Admin sets the business date to "22 October 2026"
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
    And Admin waives due date charge
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule periods do not overlap
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal outstanding | Interest charged | Interest outstanding | Fees charged | Fees paid | Fees waived | Fees outstanding | Total outstanding |
      | 600.0               | 200.0          | 400.0                 | 20.31            | 20.31                | 10.0         | 0.0       | 10.0        | 0.0              | 420.31            |
    Then Loan Charges tab has the following data:
      | Name       | isPenalty | Payment due at     | Due as of       | Calculation type | Due  | Paid | Waived | Outstanding |
      | Snooze fee | false     | Specified due date | 20 October 2026 | Flat             | 10.0 | 0.0  | 10.0   | 0.0         |
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128007 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC13: chargeback after the re-age reaches the re-aged installments when an additional installment is kept
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
#   --- The kept additional installment is not the N+1 installment: the chargeback goes to the re-aged installments ---
    When Admin sets the business date to "23 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 10 EUR transaction amount for Payment nr. 3
    Then Loan Repayment schedule periods do not overlap
    Then Loan has 620 principal paid and 60 principal adjustments amount
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 620.0          | 60.0                  | 40.0                  | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 40.0              |
    When Loan Pay-off is made on "23 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 10 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026 | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 32   | 22 November 2026  | 23 October 2026 | 20.0            | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 20.0       | 0.0    | 0.0         |
      | 9  | 30   | 22 December 2026  | 23 October 2026 | 10.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 10 | 31   | 22 January 2027   | 23 October 2026 | 0.0             | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
    Then Loan has 660 principal paid and 60 principal adjustments amount

  @TestRailId:C128008 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC14: extending the term after the re-age adds one period when an additional installment is kept
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
#   --- The re-aged installments start after the kept additional installment, not with their repayment periods ---
    When Admin sets the business date to "23 October 2026"
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 22 December 2026   | 23 October 2026 |                 |                  |                 | 1          |                 |
    Then Loan Repayment schedule periods do not overlap
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 620.0          | 50.0                  | 30.0                  | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 30.0              |
    When Loan Pay-off is made on "23 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 11 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026 | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 32   | 22 November 2026  | 23 October 2026 | 20.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 9  | 30   | 22 December 2026  | 23 October 2026 | 13.33           | 6.67          | 0.0      | 0.0  | 0.0       | 6.67   | 6.67   | 6.67       | 0.0    | 0.0         |
      | 10 | 31   | 22 January 2027   | 23 October 2026 | 6.67            | 6.66          | 0.0      | 0.0  | 0.0       | 6.66   | 6.66   | 6.66       | 0.0    | 0.0         |
      | 11 | 31   | 22 February 2027  | 23 October 2026 | 0.0             | 6.67          | 0.0      | 0.0  | 0.0       | 6.67   | 6.67   | 6.67       | 0.0    | 0.0         |
    Then Loan has 650 principal paid and 50 principal adjustments amount

  @TestRailId:C128009 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC15: extending the term after a due date reschedule adds one period when an additional installment is kept
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
    When Admin sets the business date to "23 October 2026"
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate  | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 22 November 2026   | 23 October 2026 | 30 November 2026 |                  |                 |            |                 |
    When Admin sets the business date to "24 October 2026"
    When Admin creates and approves Loan reschedule with the following data:
      | rescheduleFromDate | submittedOnDate | adjustedDueDate | graceOnPrincipal | graceOnInterest | extraTerms | newInterestRate |
      | 30 December 2026   | 24 October 2026 |                 |                  |                 | 1          |                 |
    Then Loan Repayment schedule periods do not overlap
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan summary has the following data:
      | Principal disbursed | Principal paid | Principal adjustments | Principal outstanding | Interest charged | Interest paid | Interest outstanding | Fees charged | Fees paid | Fees outstanding | Total outstanding |
      | 600.0               | 620.0          | 50.0                  | 30.0                  | 20.31            | 20.31         | 0.0                  | 0.0          | 0.0       | 0.0              | 30.0              |
    When Loan Pay-off is made on "24 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 11 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026 | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026 | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026 | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026 | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026 | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 40   | 30 November 2026  | 24 October 2026 | 20.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 9  | 30   | 30 December 2026  | 24 October 2026 | 13.33           | 6.67          | 0.0      | 0.0  | 0.0       | 6.67   | 6.67   | 6.67       | 0.0    | 0.0         |
      | 10 | 31   | 30 January 2027   | 24 October 2026 | 6.67            | 6.66          | 0.0      | 0.0  | 0.0       | 6.66   | 6.66   | 6.66       | 0.0    | 0.0         |
      | 11 | 23   | 22 February 2027  | 24 October 2026 | 0.0             | 6.67          | 0.0      | 0.0  | 0.0       | 6.67   | 6.67   | 6.67       | 0.0    | 0.0         |
    Then Loan has 650 principal paid and 50 principal adjustments amount

  @TestRailId:C128010 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after maturity - UC16: second re-age after the first re-aged installment is due when an additional installment is kept
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                              | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    When Admin sets the business date to "20 April 2026"
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    When Admin sets the business date to "20 October 2026"
    When Loan Pay-off is made on "20 October 2026"
    When Admin sets the business date to "21 October 2026"
    And Admin makes "REPAYMENT_ADJUSTMENT_CHARGEBACK" chargeback with 50 EUR transaction amount for Payment nr. 1
    And Customer makes "AUTOPAY" repayment on "21 October 2026" with 20 EUR transaction amount
    When Admin sets the business date to "22 October 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan has 620 principal paid and 50 principal adjustments amount
    Then Loan Repayment schedule periods do not overlap
    When Admin sets the business date to "25 November 2026"
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate        | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 25 December 2026 | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule periods do not overlap
    Then Loan has 620 principal paid and 50 principal adjustments amount
    When Loan Pay-off is made on "25 November 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
    Then Loan Repayment schedule has 12 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date        | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late   | Outstanding |
      |    |      | 14 April 2026     |                  | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |        |             |
      | 1  | 30   | 14 May 2026       | 20 October 2026  | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 2  | 31   | 14 June 2026      | 20 October 2026  | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 3  | 30   | 14 July 2026      | 20 October 2026  | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 102.93 | 0.0        | 102.93 | 0.0         |
      | 4  | 31   | 14 August 2026    | 20 October 2026  | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 111.52 | 0.0        | 111.52 | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026    | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0    | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026    | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0    | 0.0         |
      | 7  | 7    | 21 October 2026   | 22 October 2026  | 0.0             | 20.0          | 0.0      | 0.0  | 0.0       | 20.0   | 20.0   | 0.0        | 0.0    | 0.0         |
      | 8  | 32   | 22 November 2026  | 25 November 2026 | 30.0            | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 9  | 3    | 25 November 2026  | 25 November 2026 | 30.0            | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0    | 0.0         |
      | 10 | 30   | 25 December 2026  | 25 November 2026 | 20.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 11 | 31   | 25 January 2027   | 25 November 2026 | 10.0            | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
      | 12 | 31   | 25 February 2027  | 25 November 2026 | 0.0             | 10.0          | 0.0      | 0.0  | 0.0       | 10.0   | 10.0   | 10.0       | 0.0    | 0.0         |
    Then Loan has 650 principal paid and 50 principal adjustments amount

  @TestRailId:C128011 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC17: early repayment reversed after the re-age took over the charge due after maturity (N+1 installment)
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 17.61    | 0.0  | 0.0       | 617.61 | 0.0  | 0.0        | 0.0  | 617.61      |
    Then Loan Transactions tab has the following data:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 400.3           | 100.43        | 2.5      | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 299.04          | 101.26        | 1.67     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 99.04         | 0.82     | 0.0  | 0.0       | 99.86  | 0.0    | 0.0        | 0.0  | 99.86       |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 8.65     | 0.0  | 0.0       | 608.65 | 200.0 | 200.0      | 0.0  | 408.65      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
#   --- Charge due after maturity (N+1 installment) ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 0.0    | 0.0        | 0.0  | 111.52      |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 6    | 20 October 2026   |               | 0.0             | 0.0           | 0.0      | 10.0 | 0.0       | 10.0   | 0.0    | 0.0        | 0.0  | 10.0        |
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 3.34 | 0.0       | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 20.31    | 10.0 | 0.0       | 630.31 | 200.0 | 200.0      | 0.0  | 430.31      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 22 October 2026  | Re-age           | 430.31 | 400.0     | 20.31    | 10.0 | 0.0       | 0.0          | false    | false    |
#   --- Reversal of the early repayment rebuilds the schedule ---
    When Customer undo "1"th "Repayment" transaction made on "20 April 2026"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 400.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 8  | 30   | 22 December 2026  |                 | 200.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 200.0         | 9.99     | 3.34 | 0.0       | 213.33 | 0.0  | 0.0        | 0.0  | 213.33      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 29.97    | 10.0 | 0.0       | 639.97 | 0.0  | 0.0        | 0.0  | 639.97      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | true     | false    |
      | 22 October 2026  | Re-age           | 639.97 | 600.0     | 29.97    | 10.0 | 0.0       | 0.0          | false    | true     |
    When Admin runs inline COB job for Loan
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128012 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and penalty charge - UC18: early repayment reversed after the re-age took over the penalty due after maturity (N+1 installment)
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |           | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       |           | 502.07          | 97.93         | 5.0      | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |           | 403.32          | 98.75         | 4.18     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |           | 303.75          | 99.57         | 3.36     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |           | 203.35          | 100.4         | 2.53     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 5  | 31   | 14 September 2026 |           | 102.11          | 101.24        | 1.69     | 0.0  | 0.0       | 102.93 | 0.0  | 0.0        | 0.0  | 102.93      |
      | 6  | 30   | 14 October 2026   |           | 0.0             | 102.11        | 0.85     | 0.0  | 0.0       | 102.96 | 0.0  | 0.0        | 0.0  | 102.96      |
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
    Then Loan Repayment schedule has 6 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 400.3           | 100.43        | 2.5      | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 299.04          | 101.26        | 1.67     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 99.04         | 0.82     | 0.0  | 0.0       | 99.86  | 0.0    | 0.0        | 0.0  | 99.86       |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
#   --- Penalty due after maturity (N+1 installment) ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_NSF_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 0.0    | 0.0        | 0.0  | 111.52      |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 6    | 20 October 2026   |               | 0.0             | 0.0           | 0.0      | 0.0  | 10.0      | 10.0   | 0.0    | 0.0        | 0.0  | 10.0        |
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 0.0  | 3.33      | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 0.0  | 3.33      | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 0.0  | 3.34      | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 20.31    | 0.0  | 10.0      | 630.31 | 200.0 | 200.0      | 0.0  | 430.31      |
#   --- Reversal of the early repayment rebuilds the schedule ---
    When Customer undo "1"th "Repayment" transaction made on "20 April 2026"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 400.0           | 200.0         | 9.99     | 0.0  | 3.33      | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 8  | 30   | 22 December 2026  |                 | 200.0           | 200.0         | 9.99     | 0.0  | 3.33      | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 200.0         | 9.99     | 0.0  | 3.34      | 213.33 | 0.0  | 0.0        | 0.0  | 213.33      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 29.97    | 0.0  | 10.0      | 639.97 | 0.0  | 0.0        | 0.0  | 639.97      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | true     | false    |
      | 22 October 2026  | Re-age           | 639.97 | 600.0     | 29.97    | 0.0  | 10.0      | 0.0          | false    | true     |
#   --- Closing the loan ---
    When Admin runs inline COB job for Loan
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128013 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC19: two consecutive repayment reversals keep the re-aged schedule intact
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
#   --- Charge due after maturity (N+1 installment) ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 3.34 | 0.0       | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
#   --- First reversal of the early repayment ---
    When Customer undo "1"th "Repayment" transaction made on "20 April 2026"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 400.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 8  | 30   | 22 December 2026  |                 | 200.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 200.0         | 9.99     | 3.34 | 0.0       | 213.33 | 0.0  | 0.0        | 0.0  | 213.33      |
#   --- Second repayment and second reversal ---
    And Customer makes "AUTOPAY" repayment on "22 October 2026" with 200 EUR transaction amount
    When Customer undo "1"th "Repayment" transaction made on "22 October 2026"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 400.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 8  | 30   | 22 December 2026  |                 | 200.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 200.0         | 9.99     | 3.34 | 0.0       | 213.33 | 0.0  | 0.0        | 0.0  | 213.33      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 29.97    | 10.0 | 0.0       | 639.97 | 0.0  | 0.0        | 0.0  | 639.97      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | true     | false    |
      | 22 October 2026  | Re-age           | 639.97 | 600.0     | 29.97    | 10.0 | 0.0       | 0.0          | false    | true     |
      | 22 October 2026  | Repayment        | 200.0  | 196.66    | 0.0      | 3.34 | 0.0       | 403.34       | true     | false    |
#   --- Closing the loan ---
    When Admin runs inline COB job for Loan
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128014 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC20: loan reprocess then repayment reversal keeps the re-aged schedule intact
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
#   --- Charge due after maturity (N+1 installment) ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 3.34 | 0.0       | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
#   --- Reprocess ---
    When Admin runs loan reprocess for Loan
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 3.34 | 0.0       | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
#   --- Reversal of the early repayment after reprocess ---
    When Customer undo "1"th "Repayment" transaction made on "20 April 2026"
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0  |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0  | 0.0        | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 400.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 8  | 30   | 22 December 2026  |                 | 200.0           | 200.0         | 9.99     | 3.33 | 0.0       | 213.32 | 0.0  | 0.0        | 0.0  | 213.32      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 200.0         | 9.99     | 3.34 | 0.0       | 213.33 | 0.0  | 0.0        | 0.0  | 213.33      |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid | In advance | Late | Outstanding |
      | 600.0         | 29.97    | 10.0 | 0.0       | 639.97 | 0.0  | 0.0        | 0.0  | 639.97      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | true     | false    |
      | 22 October 2026  | Re-age           | 639.97 | 600.0     | 29.97    | 10.0 | 0.0       | 0.0          | false    | true     |
#   --- Closing the loan ---
    When Admin runs inline COB job for Loan
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met

  @TestRailId:C128015 @AdvancedPaymentAllocation
  Scenario: Verify re-aging after early last installment payment and loan charge - UC21: undo re-age restores the schedule with the N+1 charge installment
    When Admin sets the business date to "14 April 2026"
    When Admin creates a client with random data
    When Admin creates a fully customized loan with the following data:
      | LoanProduct                                                                            | submitted on date | with Principal | ANNUAL interest rate % | interest type     | interest calculation period | amortization type  | loanTermFrequency | loanTermFrequencyType | repaymentEvery | repaymentFrequencyType | numberOfRepayments | graceOnPrincipalPayment | graceOnInterestPayment | interest free period | Payment strategy            |
      | LP2_ADV_PYMNT_INTEREST_DAILY_EMI_360_30_IR_DAILY_TILL_PRECLOSE_LAST_INSTALLMENT_STRATEGY | 14 April 2026     | 600            | 9.99                   | DECLINING_BALANCE | DAILY                       | EQUAL_INSTALLMENTS | 6                 | MONTHS                | 1              | MONTHS                 | 6                  | 0                       | 0                      | 0                    | ADVANCED_PAYMENT_ALLOCATION |
    And Admin successfully approves the loan on "14 April 2026" with "600" amount and expected disbursement date on "14 April 2026"
    When Admin successfully disburse the loan on "14 April 2026" with "600" EUR transaction amount
#   --- Early repayment allocated to last installment ---
    When Admin sets the business date to "20 April 2026"
    And Admin runs inline COB job for Loan
    And Customer makes "AUTOPAY" repayment on "20 April 2026" with 200 EUR transaction amount
#   --- Charge due after maturity (N+1 installment) ---
    When Admin sets the business date to "20 May 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 June 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 July 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 August 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 September 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "20 October 2026"
    And Admin runs inline COB job for Loan
    When Admin sets the business date to "22 October 2026"
    And Admin runs inline COB job for Loan
    And Admin adds "LOAN_SNOOZE_FEE" due date charge with "20 October 2026" due date and 10 EUR transaction amount
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 0.0    | 0.0        | 0.0  | 111.52      |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 6    | 20 October 2026   |               | 0.0             | 0.0           | 0.0      | 10.0 | 0.0       | 10.0   | 0.0    | 0.0        | 0.0  | 10.0        |
#   --- Re-age ---
    When Admin creates a Loan re-aging transaction by Loan external ID with the following data:
      | frequencyNumber | frequencyType | startDate         | numberOfInstallments | reAgeInterestHandling               |
      | 1               | MONTHS        | 22 November 2026  | 3                    | EQUAL_AMORTIZATION_PAYABLE_INTEREST |
    Then Loan Repayment schedule has 9 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date       | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |                 | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 2  | 31   | 14 June 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 3  | 30   | 14 July 2026      | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 4  | 31   | 14 August 2026    | 22 October 2026 | 600.0           | 0.0           | 0.0      | 0.0  | 0.0       | 0.0    | 0.0    | 0.0        | 0.0  | 0.0         |
      | 5  | 31   | 14 September 2026 | 20 April 2026   | 502.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026   | 400.0           | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 39   | 22 November 2026  |                 | 266.66          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 8  | 30   | 22 December 2026  |                 | 133.32          | 133.34        | 6.77     | 3.33 | 0.0       | 143.44 | 0.0    | 0.0        | 0.0  | 143.44      |
      | 9  | 31   | 22 January 2027   |                 | 0.0             | 133.32        | 6.77     | 3.34 | 0.0       | 143.43 | 0.0    | 0.0        | 0.0  | 143.43      |
#   --- Undo re-age restores the pre-re-age schedule ---
    And Admin successfully undo Loan re-aging transaction
    Then Loan Repayment schedule has 7 periods, with the following data for periods:
      | Nr | Days | Date              | Paid date     | Balance of loan | Principal due | Interest | Fees | Penalties | Due    | Paid   | In advance | Late | Outstanding |
      |    |      | 14 April 2026     |               | 600.0           |               |          | 0.0  |           | 0.0    | 0.0    |            |      |             |
      | 1  | 30   | 14 May 2026       |               | 500.73          | 99.27         | 3.66     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 2  | 31   | 14 June 2026      |               | 401.13          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 3  | 30   | 14 July 2026      |               | 301.53          | 99.6          | 3.33     | 0.0  | 0.0       | 102.93 | 0.0    | 0.0        | 0.0  | 102.93      |
      | 4  | 31   | 14 August 2026    |               | 200.0           | 101.53        | 9.99     | 0.0  | 0.0       | 111.52 | 0.0    | 0.0        | 0.0  | 111.52      |
      | 5  | 31   | 14 September 2026 | 20 April 2026 | 102.93          | 97.07         | 0.0      | 0.0  | 0.0       | 97.07  | 97.07  | 97.07      | 0.0  | 0.0         |
      | 6  | 30   | 14 October 2026   | 20 April 2026 | 0.0             | 102.93        | 0.0      | 0.0  | 0.0       | 102.93 | 102.93 | 102.93     | 0.0  | 0.0         |
      | 7  | 6    | 20 October 2026   |               | 0.0             | 0.0           | 0.0      | 10.0 | 0.0       | 10.0   | 0.0    | 0.0        | 0.0  | 10.0        |
    Then Loan Repayment schedule has the following data in Total row:
      | Principal due | Interest | Fees | Penalties | Due    | Paid  | In advance | Late | Outstanding |
      | 600.0         | 20.31    | 10.0 | 0.0       | 630.31 | 200.0 | 200.0      | 0.0  | 430.31      |
    Then Loan Transactions tab has the following data without accruals:
      | Transaction date | Transaction Type | Amount | Principal | Interest | Fees | Penalties | Loan Balance | Reverted | Replayed |
      | 14 April 2026    | Disbursement     | 600.0  | 0.0       | 0.0      | 0.0  | 0.0       | 600.0        | false    | false    |
      | 20 April 2026    | Repayment        | 200.0  | 200.0     | 0.0      | 0.0  | 0.0       | 400.0        | false    | false    |
      | 22 October 2026  | Re-age           | 430.31 | 400.0     | 20.31    | 10.0 | 0.0       | 0.0          | true     | false    |
#   --- Closing the loan ---
    When Admin runs inline COB job for Loan
    When Loan Pay-off is made on "22 October 2026"
    Then Loan is closed with zero outstanding balance and it's all installments have obligations met
