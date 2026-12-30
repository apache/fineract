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
import java.util.List;
import java.util.Objects;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.GetLoansLoanIdTransactionsTemplateResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.Test;

public class FeignLoanRepaymentOnDisbursementDateTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "28 November 2024";
    private static final String FIRST_REPAYMENT_DATE = "28 December 2024";
    private static final LocalDate FIRST_DUE_DATE = LocalDate.of(2024, 12, 28);
    private static final String FIRST_PERIOD_INTEREST = "91.48";

    @Test
    void sameDayRepaymentUsesInterestFirstAllocationForScheduleRecalculation() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct(LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE, false);

            assertSameDayRepayment(clientId, productId, 50.0, "50.00", "0.00");
            assertSameDayRepayment(clientId, productId, 245.0, FIRST_PERIOD_INTEREST, "153.52");
        });
    }

    @Test
    void sameDayRepaymentLargerThanFirstInstallmentKeepsScheduleAndTransactionInAgreement() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct(LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE, false);
            Long loanId = createDisbursedLoan(clientId, productId, LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);

            Long repaymentId = addRepayment(loanId, LoanRequestBuilders.repayLoan(500.0, DISBURSEMENT_DATE));
            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            GetLoansLoanIdTransactions repayment = transaction(loan, repaymentId);

            GetLoansLoanIdRepaymentPeriod firstInstallment = loan.getRepaymentSchedule().getPeriods().get(1);
            assertThat(firstInstallment.getInterestDue()).isEqualByComparingTo(FIRST_PERIOD_INTEREST);
            assertThat(firstInstallment.getTotalOutstandingForPeriod()).isEqualByComparingTo("0.00");
            assertThat(repayment.getInterestPortion().add(repayment.getPrincipalPortion())).isEqualByComparingTo("500.00");
            assertScheduleMatchesTransactions(loan);
        });
    }

    @Test
    void sameDayRepaymentRetainsPrincipalInAdvanceAllocationForOtherStrategy() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct(LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE, false);
            Long loanId = createDisbursedLoan(clientId, productId,
                    LoanTestData.TransactionProcessingStrategyCode.DUE_PENALTY_FEE_INTEREST_PRINCIPAL_IN_ADVANCE_PRINCIPAL_PENALTY_FEE_INTEREST_STRATEGY);

            Long repaymentId = addRepayment(loanId, LoanRequestBuilders.repayLoan(50.0, DISBURSEMENT_DATE));
            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            GetLoansLoanIdTransactions repayment = transaction(loan, repaymentId);

            assertThat(repayment.getPrincipalPortion()).isEqualByComparingTo("50.00");
            assertThat(repayment.getInterestPortion()).isEqualByComparingTo("0.00");
            assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getInterestDue()).isEqualByComparingTo("90.83");
        });
    }

    @Test
    void sameDayPayoffClosesLoanAtQuotedAmountWithPreClosureDateStrategy() {
        assertSameDayPayoffClosesLoan(LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE);
    }

    @Test
    void sameDayPayoffClosesLoanAtQuotedAmountWithRestFrequencyDateStrategy() {
        assertSameDayPayoffClosesLoan(LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE);
    }

    @Test
    void laterRepaymentKeepsSameDayRepaymentAllocation() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct(LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE, false);
            Long loanId = createDisbursedLoan(clientId, productId, LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);
            Long sameDayRepaymentId = addRepayment(loanId, LoanRequestBuilders.repayLoan(50.0, DISBURSEMENT_DATE));

            runAt(FIRST_REPAYMENT_DATE, () -> {
                addRepayment(loanId, LoanRequestBuilders.repayLoan(245.0, FIRST_REPAYMENT_DATE));
                GetLoansLoanIdResponse loan = getLoanDetails(loanId);
                GetLoansLoanIdTransactions sameDayRepayment = transaction(loan, sameDayRepaymentId);

                assertThat(sameDayRepayment.getInterestPortion()).isEqualByComparingTo("50.00");
                assertThat(sameDayRepayment.getPrincipalPortion()).isEqualByComparingTo("0.00");
                GetLoansLoanIdRepaymentPeriod firstInstallment = loan.getRepaymentSchedule().getPeriods().get(1);
                assertThat(firstInstallment.getInterestDue()).isEqualByComparingTo(FIRST_PERIOD_INTEREST);
                assertThat(firstInstallment.getTotalOutstandingForPeriod()).isEqualByComparingTo("0.00");
                assertScheduleMatchesTransactions(loan);
            });
        });
    }

    @Test
    void sameDayRepaymentAccruesFirstPeriodInterestWithPeriodicAccrualAccounting() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct(LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE, true);
            Long loanId = createDisbursedLoan(clientId, productId, LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);
            addRepayment(loanId, LoanRequestBuilders.repayLoan(50.0, DISBURSEMENT_DATE));

            runAt("29 December 2024", () -> {
                executeInlineCOB(loanId);
                GetLoansLoanIdResponse loan = getLoanDetails(loanId);
                BigDecimal accrued = sumInterest(loan, "loanTransactionType.accrual");
                BigDecimal adjusted = sumInterest(loan, "loanTransactionType.accrualAdjustment");

                assertThat(accrued.subtract(adjusted)).isEqualByComparingTo(FIRST_PERIOD_INTEREST);
                assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getInterestDue()).isEqualByComparingTo(FIRST_PERIOD_INTEREST);
            });
        });
    }

    private void assertSameDayPayoffClosesLoan(Integer preClosureStrategy) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long clientId = createClient(DISBURSEMENT_DATE);
            Long productId = createRecalculatingProduct(preClosureStrategy, false);
            Long loanId = createDisbursedLoan(clientId, productId, LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);

            GetLoansLoanIdTransactionsTemplateResponse quote = getPrepayAmount(loanId, DISBURSEMENT_DATE);
            assertThat(BigDecimal.valueOf(quote.getAmount())).isEqualByComparingTo("7000.00");

            verifyPrepayAmountByRepayment(loanId, DISBURSEMENT_DATE);
            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            verifyLoanStatus(loan, LoanStatus.CLOSED_OBLIGATIONS_MET);
            assertThat(loan.getSummary().getTotalOutstanding()).isEqualByComparingTo("0.00");
            assertThat(loan.getSummary().getInterestCharged()).isEqualByComparingTo("0.00");
        });
    }

    private Long createRecalculatingProduct(Integer preClosureStrategy, boolean accrualAccounting) {
        PostLoanProductsRequest product = fourInstallmentsCumulativeWithInterestRecalculation().principal(7000.0).numberOfRepayments(36)
                .interestRatePerPeriod(15.9).interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)
                .daysInYearType(LoanTestData.DaysInYearType.DAYS_365).daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL)
                .rescheduleStrategyMethod(LoanTestData.RescheduleStrategyMethod.REDUCE_NUMBER_OF_INSTALLMENTS)
                .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY)
                .preClosureInterestCalculationStrategy(preClosureStrategy);
        if (accrualAccounting) {
            // keep the template's periodic accrual accounting and post accrual activity on repayment
            product.enableAccrualActivityPosting(true);
        } else {
            product.accountingRule(1).enableAccrualActivityPosting(false);
        }
        return createLoanProduct(product);
    }

    private Long createDisbursedLoan(Long clientId, Long productId, String strategyCode) {
        Long loanId = applyForLoan(LoanRequestBuilders.applyCumulativeLoan(clientId, productId, DISBURSEMENT_DATE, 7000.0, 36, 15.9)
                .transactionProcessingStrategyCode(strategyCode)
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY).fixedEmiAmount(new BigDecimal("245.00"))
                .repaymentsStartingFromDate(FIRST_REPAYMENT_DATE));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(7000.0, DISBURSEMENT_DATE));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(7000.0, DISBURSEMENT_DATE));
        return loanId;
    }

    private void assertSameDayRepayment(Long clientId, Long productId, double amount, String expectedInterest, String expectedPrincipal) {
        Long loanId = createDisbursedLoan(clientId, productId, LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);

        BigDecimal interestBefore = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().get(1).getInterestDue();
        assertThat(interestBefore).isEqualByComparingTo(FIRST_PERIOD_INTEREST);

        Long repaymentId = addRepayment(loanId, LoanRequestBuilders.repayLoan(amount, DISBURSEMENT_DATE));
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        GetLoansLoanIdTransactions repayment = transaction(loan, repaymentId);

        assertThat(repayment.getInterestPortion()).isEqualByComparingTo(expectedInterest);
        assertThat(repayment.getPrincipalPortion()).isEqualByComparingTo(expectedPrincipal);
        assertThat(loan.getSummary().getPrincipalOutstanding())
                .isEqualByComparingTo(new BigDecimal("7000.00").subtract(new BigDecimal(expectedPrincipal)));
        assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getInterestDue()).isEqualByComparingTo(interestBefore);
        assertThat(loan.getRepaymentSchedule().getPeriods().get(1).getDueDate()).isEqualTo(FIRST_DUE_DATE);
    }

    /**
     * The bug made the transaction and the recalculated schedule disagree about how much interest was paid. Interest
     * and principal paid on the installments must add up to what the repayment transactions recorded.
     */
    private void assertScheduleMatchesTransactions(GetLoansLoanIdResponse loan) {
        List<GetLoansLoanIdRepaymentPeriod> installments = loan.getRepaymentSchedule().getPeriods().stream()
                .filter(period -> period.getPeriod() != null).toList();
        List<GetLoansLoanIdTransactions> repayments = activeTransactions(loan, "loanTransactionType.repayment");
        assertThat(sum(installments.stream().map(GetLoansLoanIdRepaymentPeriod::getInterestPaid).toList()))
                .isEqualByComparingTo(sum(repayments.stream().map(GetLoansLoanIdTransactions::getInterestPortion).toList()));
        assertThat(sum(installments.stream().map(GetLoansLoanIdRepaymentPeriod::getPrincipalPaid).toList()))
                .isEqualByComparingTo(sum(repayments.stream().map(GetLoansLoanIdTransactions::getPrincipalPortion).toList()));
    }

    private GetLoansLoanIdTransactions transaction(GetLoansLoanIdResponse loan, Long transactionId) {
        return loan.getTransactions().stream().filter(transaction -> Objects.equals(transaction.getId(), transactionId)).findFirst()
                .orElseThrow();
    }

    private List<GetLoansLoanIdTransactions> activeTransactions(GetLoansLoanIdResponse loan, String typeCode) {
        return loan.getTransactions().stream().filter(tx -> typeCode.equals(tx.getType().getCode()))
                .filter(tx -> !Boolean.TRUE.equals(tx.getManuallyReversed())).toList();
    }

    private BigDecimal sumInterest(GetLoansLoanIdResponse loan, String typeCode) {
        return sum(activeTransactions(loan, typeCode).stream().map(GetLoansLoanIdTransactions::getInterestPortion).toList());
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
