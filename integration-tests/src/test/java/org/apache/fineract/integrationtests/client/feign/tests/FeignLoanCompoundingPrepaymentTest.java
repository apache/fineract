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
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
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
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE, false);
            runAt("06 January 2026", () -> {
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                assertEquals(expectedAmount, quote.getAmount());
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
            });
        });
    }

    // Paid on 06 Jan; interest runs to the next rest date: Monday 12 Jan (7 days), the 15th (10 days),
    // or the 19 Jan due date (14 days), at 10% per month with daily compounding of interest rounded to cents each day.
    @ParameterizedTest
    @CsvSource({ "WEEKLY,10235.68,235.68", "MONTHLY,10338.38,338.38", "SAME_AS_REPAYMENT_PERIOD,10476.92,476.92" })
    void restDateAfterTransactionDateIsPreserved(RecalculationFrequencyType restFrequency, double expectedAmount, double expectedInterest) {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(10, false, restFrequency.getValue(),
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE, false);
            runAt("06 January 2026", () -> {
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                assertEquals(expectedAmount, quote.getAmount());
                assertEquals(expectedInterest, quote.getInterestPortion());
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
            });
        });
    }

    @Test
    void partialRepaymentKeepsRemainingPrincipalAndFutureSchedule() {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(10, false, LoanTestData.RecalculationRestFrequencyType.DAILY,
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE, false);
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
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE, false);
            runAt("06 January 2026", () -> {
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                assertEquals(10033.33, quote.getAmount());
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
            });
        });
    }

    @ParameterizedTest
    @EnumSource(value = RecalculationFrequencyType.class, names = { "DAILY", "WEEKLY" })
    void accrualsMatchQuotedInterestAfterFullPrepayment(RecalculationFrequencyType restFrequency) {
        runAt("05 January 2026", () -> {
            Long loanId = createLoan(10, false, restFrequency.getValue(),
                    LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE, true);
            runAt("06 January 2026", () -> {
                executeInlineCOB(loanId);
                GetLoansLoanIdTransactionsTemplateResponse quote = getPrepaymentAmount(loanId, "06 January 2026", DATETIME_PATTERN);
                addRepaymentForLoan(loanId, quote.getAmount(), "06 January 2026");
                assertSettled(loanId, quote.getInterestPortion());
                for (String day : List.of("07 January 2026", "12 January 2026", "13 January 2026", "20 January 2026")) {
                    runAt(day, () -> executeInlineCOB(loanId));
                }
                assertAccrualsMatchQuote(loanId, quote.getInterestPortion(), LocalDate.of(2026, 1, 6));
            });
        });
    }

    private void assertAccrualsMatchQuote(Long loanId, Double quotedInterest, LocalDate closureDate) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        BigDecimal accrued = sumInterest(activeTransactions(loan, "loanTransactionType.accrual"));
        BigDecimal adjusted = sumInterest(activeTransactions(loan, "loanTransactionType.accrualAdjustment"));
        BigDecimal netAccrual = accrued.subtract(adjusted);
        assertEquals(0, BigDecimal.valueOf(quotedInterest).compareTo(netAccrual), () -> "net accrual " + netAccrual + " (accrued " + accrued
                + ", adjusted " + adjusted + ") should equal quoted interest " + quotedInterest);
        List<GetLoansLoanIdTransactions> afterClosure = Stream
                .concat(activeTransactions(loan, "loanTransactionType.accrual"),
                        activeTransactions(loan, "loanTransactionType.accrualAdjustment"))
                .filter(tx -> tx.getDate().isAfter(closureDate)).toList();
        assertTrue(afterClosure.isEmpty(), () -> "no accrual or accrual adjustment expected after closure, found " + afterClosure);
    }

    private Stream<GetLoansLoanIdTransactions> activeTransactions(GetLoansLoanIdResponse loan, String typeCode) {
        return loan.getTransactions().stream().filter(tx -> typeCode.equals(tx.getType().getCode()))
                .filter(tx -> !Boolean.TRUE.equals(tx.getManuallyReversed()));
    }

    private BigDecimal sumInterest(Stream<GetLoansLoanIdTransactions> transactions) {
        return transactions.map(GetLoansLoanIdTransactions::getInterestPortion).filter(Objects::nonNull).reduce(BigDecimal.ZERO,
                BigDecimal::add);
    }

    private void assertSettled(Long loanId, Double quotedInterest) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        assertTrue(loan.getStatus().getClosedObligationsMet());
        assertEquals(0, loan.getSummary().getPrincipalOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, loan.getSummary().getInterestOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, loan.getSummary().getTotalOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, BigDecimal.valueOf(quotedInterest).compareTo(loan.getSummary().getInterestCharged()));
    }

    private Long createLoan(double rate, boolean compoundingOnEod, int restFrequency, int preClosurePolicy, boolean accrualAccounting) {
        PostLoanProductsRequest product = fourInstallmentsCumulative().currencyCode("USD").principal(10000.0).numberOfRepayments(1)
                .repaymentEvery(1).repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS_L).interestRatePerPeriod(rate)
                .interestRateFrequencyType(LoanTestData.InterestRateFrequencyType.MONTHS)
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)
                .transactionProcessingStrategyCode(STRATEGY_CODE).isInterestRecalculationEnabled(true)
                .interestRecalculationCompoundingMethod(LoanTestData.InterestRecalculationCompoundingMethod.INTEREST)
                .rescheduleStrategyMethod(LoanTestData.RescheduleStrategyMethod.REDUCE_EMI_AMOUNT)
                .recalculationRestFrequencyType(restFrequency)
                .recalculationRestFrequencyInterval(
                        restFrequency == LoanTestData.RecalculationRestFrequencyType.SAME_AS_REPAYMENT_PERIOD ? 0 : 1)
                .recalculationCompoundingFrequencyType(LoanTestData.RecalculationCompoundingFrequencyType.DAILY)
                .recalculationCompoundingFrequencyInterval(1).preClosureInterestCalculationStrategy(preClosurePolicy)
                .allowCompoundingOnEod(compoundingOnEod).isCompoundingToBePostedAsTransaction(false);
        if (accrualAccounting) {
            // keep the template's periodic accrual accounting (rule 3) and post accrual activity on repayment
            product.enableAccrualActivityPosting(true);
        } else {
            product.accountingRule(1).enableAccrualActivityPosting(null);
        }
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
