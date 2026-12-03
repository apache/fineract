/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.integrationtests.client.feign.tests;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;

public class FeignLoanRepaymentOnDisbursementDateTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "28 November 2024";
    private static final String FIRST_REPAYMENT_DATE = "28 December 2024";

    @Test
    void sameDayRepaymentUsesInterestFirstAllocationForScheduleRecalculation() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct();

            assertSameDayRepayment(clientId, productId, 50.0, "50.00", "0.00");
            assertSameDayRepayment(clientId, productId, 245.0, "91.48", "153.52");
        });
    }

    @Test
    void sameDayRepaymentRetainsPrincipalInAdvanceAllocationForOtherStrategy() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct();
            Long loanId = applyForLoan(LoanRequestBuilders.applyCumulativeLoan(clientId, productId, DISBURSEMENT_DATE, 7000.0, 36, 15.9)
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)
                    .fixedEmiAmount(new BigDecimal("245.00")).repaymentsStartingFromDate(FIRST_REPAYMENT_DATE));
            approveLoan(loanId, LoanRequestBuilders.approveLoan(7000.0, DISBURSEMENT_DATE));
            disburseLoan(loanId, LoanRequestBuilders.disburseLoan(7000.0, DISBURSEMENT_DATE));

            Long repaymentId = addRepayment(loanId, LoanRequestBuilders.repayLoan(50.0, DISBURSEMENT_DATE));
            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            var repayment = loan.getTransactions().stream().filter(transaction -> Objects.equals(transaction.getId(), repaymentId))
                    .findFirst().orElseThrow();

            assertThat(repayment.getPrincipalPortion()).isEqualByComparingTo("50.00");
            assertThat(repayment.getInterestPortion()).isEqualByComparingTo("0.00");
            assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getInterestDue()).isEqualByComparingTo("90.83");
        });
    }

    private Long createRecalculatingProduct() {
        PostLoanProductsRequest product = fourInstallmentsCumulativeWithInterestRecalculation().principal(7000.0).numberOfRepayments(36)
                .interestRatePerPeriod(15.9).interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)
                .daysInYearType(LoanTestData.DaysInYearType.DAYS_365).daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL)
                .rescheduleStrategyMethod(LoanTestData.RescheduleStrategyMethod.REDUCE_NUMBER_OF_INSTALLMENTS)
                .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY).accountingRule(1)
                .enableAccrualActivityPosting(false);
        return createLoanProduct(product);
    }

    private void assertSameDayRepayment(Long clientId, Long productId, double amount, String expectedInterest, String expectedPrincipal) {
        Long loanId = applyForLoan(LoanRequestBuilders.applyCumulativeLoan(clientId, productId, DISBURSEMENT_DATE, 7000.0, 36, 15.9)
                .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY)
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY).fixedEmiAmount(new BigDecimal("245.00"))
                .repaymentsStartingFromDate(FIRST_REPAYMENT_DATE));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(7000.0, DISBURSEMENT_DATE));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(7000.0, DISBURSEMENT_DATE));

        BigDecimal interestBefore = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().get(1).getInterestDue();
        assertThat(interestBefore).isEqualByComparingTo("91.48");

        Long repaymentId = addRepayment(loanId, LoanRequestBuilders.repayLoan(amount, DISBURSEMENT_DATE));
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        var repayment = loan.getTransactions().stream().filter(transaction -> Objects.equals(transaction.getId(), repaymentId)).findFirst()
                .orElseThrow();

        assertThat(repayment.getInterestPortion()).isEqualByComparingTo(expectedInterest);
        assertThat(repayment.getPrincipalPortion()).isEqualByComparingTo(expectedPrincipal);
        assertThat(loan.getSummary().getPrincipalOutstanding())
                .isEqualByComparingTo(new BigDecimal("7000.00").subtract(new BigDecimal(expectedPrincipal)));
        assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getInterestDue()).isEqualByComparingTo(interestBefore);
        assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getDueDate()).isEqualTo(LocalDate.of(2024, 12, 28));
    }
}
