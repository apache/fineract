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

import static org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.PrincipalInterestPenaltyFeesOrderLoanRepaymentScheduleTransactionProcessor.STRATEGY_CODE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactionsTemplateResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class FeignLoanCompoundingPrepaymentTest extends FeignLoanTestBase {

    @ParameterizedTest
    @CsvSource({ "10,false,10033.33", "30,false,10100.00", "30,true,10100.00" })
    void principalFirstDailyCompoundingLoanClosesAfterQuotedPrepayment(double rate, boolean compoundingOnEod, double expectedAmount) {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(rate, compoundingOnEod, LoanTestData.RecalculationRestFrequencyType.DAILY,
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
            runAt("06 January 2026", () -> {
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                assertEquals(expectedAmount, quote.getAmount());
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
            });
        });
    }

    @ParameterizedTest
    @EnumSource(value = RecalculationFrequencyType.class, names = { "WEEKLY", "MONTHLY", "SAME_AS_REPAYMENT_PERIOD" })
    void restDateAfterTransactionDateIsPreserved(RecalculationFrequencyType restFrequency) {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(10, false, restFrequency.getValue(),
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
            runAt("06 January 2026", () -> {
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                assertTrue(quote.getAmount() > 10033.33);
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
            });
        });
    }

    @Test
    void partialRepaymentKeepsRemainingPrincipalAndFutureSchedule() {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(10, false, LoanTestData.RecalculationRestFrequencyType.DAILY,
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
            runAt("06 January 2026", () -> {
                addRepaymentForLoan(loanId, 5000.0, "06 January 2026");
                GetLoansLoanIdResponse loan = getLoanDetails(loanId);
                assertTrue(loan.getStatus().getActive());
                assertEquals(0, new BigDecimal("5000").compareTo(loan.getSummary().getPrincipalOutstanding()));
                assertEquals(LocalDate.of(2026, 1, 19), loan.getRepaymentSchedule().getPeriods().get(1).getDueDate());
            });
        });
    }

    @Test
    void preClosureDatePolicyStillClosesAfterQuotedPrepayment() {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(10, false, LoanTestData.RecalculationRestFrequencyType.DAILY,
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE);
            runAt("06 January 2026", () -> {
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                assertEquals(10033.33, quote.getAmount());
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
            });
        });
    }

    private void assertSettled(Long loanId, Double quotedInterest) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        assertTrue(loan.getStatus().getClosedObligationsMet());
        assertEquals(0, loan.getSummary().getPrincipalOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, loan.getSummary().getInterestOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, loan.getSummary().getTotalOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, BigDecimal.valueOf(quotedInterest).compareTo(loan.getSummary().getInterestCharged()));
    }

    private Long createLoan(double rate, boolean compoundingOnEod, int restFrequency, int preClosurePolicy) {
        PostLoanProductsRequest product = fourInstallmentsCumulative().currencyCode("USD").principal(10000.0).numberOfRepayments(1)
                .repaymentEvery(1).repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS_L).interestRatePerPeriod(rate)
                .interestRateFrequencyType(LoanTestData.InterestRateFrequencyType.MONTHS)
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)
                .transactionProcessingStrategyCode(STRATEGY_CODE).accountingRule(1).enableAccrualActivityPosting(null)
                .isInterestRecalculationEnabled(true)
                .interestRecalculationCompoundingMethod(LoanTestData.InterestRecalculationCompoundingMethod.INTEREST)
                .rescheduleStrategyMethod(LoanTestData.RescheduleStrategyMethod.REDUCE_EMI_AMOUNT)
                .recalculationRestFrequencyType(restFrequency)
                .recalculationRestFrequencyInterval(
                        restFrequency == LoanTestData.RecalculationRestFrequencyType.SAME_AS_REPAYMENT_PERIOD ? 0 : 1)
                .recalculationCompoundingFrequencyType(LoanTestData.RecalculationCompoundingFrequencyType.DAILY)
                .recalculationCompoundingFrequencyInterval(1).preClosureInterestCalculationStrategy(preClosurePolicy)
                .allowCompoundingOnEod(compoundingOnEod).isCompoundingToBePostedAsTransaction(false);
        if (restFrequency == LoanTestData.RecalculationRestFrequencyType.WEEKLY) {
            product.recalculationRestFrequencyDayOfWeekType(1);
        } else if (restFrequency == LoanTestData.RecalculationRestFrequencyType.MONTHLY) {
            product.recalculationRestFrequencyOnDayType(15);
        }
        Long productId = createLoanProduct(product);
        Long clientId = createClient("05 January 2026");
        Long loanId = applyForLoan(LoanRequestBuilders.applyCumulativeLoan(clientId, productId, "05 January 2026", 10000.0, 1, rate)
                .loanTermFrequency(14).loanTermFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS).repaymentEvery(14)
                .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS).transactionProcessingStrategyCode(STRATEGY_CODE));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(10000.0, "05 January 2026"));
        disburseLoan(loanId, BigDecimal.valueOf(10000), "05 January 2026");
        return loanId;
    }
}
