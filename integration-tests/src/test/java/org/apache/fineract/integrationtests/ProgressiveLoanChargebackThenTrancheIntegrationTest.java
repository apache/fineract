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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.client.models.CreditAllocationData;
import org.apache.fineract.client.models.CreditAllocationOrder;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsResponse;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsTransactionIdRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;

public class ProgressiveLoanChargebackThenTrancheIntegrationTest extends FeignLoanTestBase {

    @Test
    public void chargebackRemainsInProgressiveScheduleAfterSecondDisbursement() {
        runAt("01 March 2026", () -> {
            final Long clientId = createClient();

            final PostLoanProductsRequest productRequest = create4IProgressive()//
                    .interestRatePerPeriod(0D)//
                    .minInterestRatePerPeriod(0D)//
                    .isInterestRecalculationEnabled(false)//
                    .multiDisburseLoan(true)//
                    .maxTrancheCount(2);
            final Long loanProductId = createLoanProduct(productRequest);

            final PostLoansRequest application = LoanRequestBuilders.applyLoan(clientId, loanProductId, "01 March 2026", 700.0, 4)//
                    .interestRatePerPeriod(BigDecimal.ZERO)//
                    .transactionProcessingStrategyCode("advanced-payment-allocation-strategy");
            final Long loanId = applyForLoan(application);
            approveLoan(loanId, approveLoanRequest(700.0, "01 March 2026"));
            disburseLoanWithAmount(loanId, "01 March 2026", 600.0);

            updateBusinessDate("01 April 2026");
            final PostLoansLoanIdTransactionsResponse repayment = makeLoanRepayment(loanId, "repayment", "01 April 2026", 155.0);
            assertNotNull(repayment.getResourceId());

            updateBusinessDate("05 April 2026");
            chargebackLoanTransaction(loanId, repayment.getResourceId(),
                    new PostLoansLoanIdTransactionsTransactionIdRequest().locale("en").transactionAmount(155.0).paymentTypeId(1L));

            updateBusinessDate("10 April 2026");
            disburseLoanWithAmount(loanId, "10 April 2026", 100.0);

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            final BigDecimal summaryOutstanding = loan.getSummary().getPrincipalOutstanding();
            final BigDecimal scheduleOutstanding = loan.getRepaymentSchedule().getPeriods().stream()//
                    .filter(period -> period.getPeriod() != null)//
                    .map(period -> period.getPrincipalOutstanding() == null ? BigDecimal.ZERO : period.getPrincipalOutstanding())//
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(0, summaryOutstanding.compareTo(scheduleOutstanding),
                    "Installment principal outstanding (" + scheduleOutstanding + ") must match summary (" + summaryOutstanding + ")");
        });
    }

    @Test
    public void chargebackCoveredByOverpaymentKeepsScheduleInSyncAfterSecondDisbursement() {
        runAt("01 March 2026", () -> {
            final Long clientId = createClient();

            final PostLoanProductsRequest productRequest = create4IProgressive()//
                    .interestRatePerPeriod(0D)//
                    .minInterestRatePerPeriod(0D)//
                    .isInterestRecalculationEnabled(false)//
                    .multiDisburseLoan(true)//
                    .maxTrancheCount(2);
            final Long loanProductId = createLoanProduct(productRequest);

            final PostLoansRequest application = LoanRequestBuilders.applyLoan(clientId, loanProductId, "01 March 2026", 700.0, 4)//
                    .interestRatePerPeriod(BigDecimal.ZERO)//
                    .transactionProcessingStrategyCode("advanced-payment-allocation-strategy");
            final Long loanId = applyForLoan(application);
            approveLoan(loanId, approveLoanRequest(700.0, "01 March 2026"));
            disburseLoanWithAmount(loanId, "01 March 2026", 600.0);

            updateBusinessDate("01 April 2026");
            final PostLoansLoanIdTransactionsResponse repayment = makeLoanRepayment(loanId, "repayment", "01 April 2026", 755.0);
            assertNotNull(repayment.getResourceId());

            updateBusinessDate("05 April 2026");
            chargebackLoanTransaction(loanId, repayment.getResourceId(),
                    new PostLoansLoanIdTransactionsTransactionIdRequest().locale("en").transactionAmount(155.0).paymentTypeId(1L));

            updateBusinessDate("10 April 2026");
            disburseLoanWithAmount(loanId, "10 April 2026", 100.0);

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            final BigDecimal summaryOutstanding = loan.getSummary().getPrincipalOutstanding();
            final BigDecimal scheduleOutstanding = loan.getRepaymentSchedule().getPeriods().stream()//
                    .filter(period -> period.getPeriod() != null)//
                    .map(period -> period.getPrincipalOutstanding() == null ? BigDecimal.ZERO : period.getPrincipalOutstanding())//
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(0, summaryOutstanding.compareTo(scheduleOutstanding),
                    "Installment principal outstanding (" + scheduleOutstanding + ") must match summary (" + summaryOutstanding + ")");
        });
    }

    @Test
    public void chargebackRemainsInScheduleWhenSecondDisbursementIsAfterInstallmentDueDateWithInterest() {
        runAt("01 March 2026", () -> {
            final Long clientId = createClient();

            final PostLoanProductsRequest productRequest = create4IProgressive()//
                    .interestRatePerPeriod(2D)//
                    .minInterestRatePerPeriod(0D)//
                    .interestRateFrequencyType(LoanTestData.InterestRateFrequencyType.MONTHS)//
                    .isInterestRecalculationEnabled(false)//
                    .multiDisburseLoan(true)//
                    .maxTrancheCount(2);
            final Long loanProductId = createLoanProduct(productRequest);

            final PostLoansRequest application = LoanRequestBuilders.applyLoan(clientId, loanProductId, "01 March 2026", 700.0, 4)//
                    .interestRatePerPeriod(BigDecimal.valueOf(2))//
                    .transactionProcessingStrategyCode("advanced-payment-allocation-strategy");
            final Long loanId = applyForLoan(application);
            approveLoan(loanId, approveLoanRequest(700.0, "01 March 2026"));
            disburseLoanWithAmount(loanId, "01 March 2026", 600.0);

            updateBusinessDate("01 April 2026");
            final PostLoansLoanIdTransactionsResponse repayment = makeLoanRepayment(loanId, "repayment", "01 April 2026", 155.0);
            assertNotNull(repayment.getResourceId());

            updateBusinessDate("05 April 2026");
            chargebackLoanTransaction(loanId, repayment.getResourceId(),
                    new PostLoansLoanIdTransactionsTransactionIdRequest().locale("en").transactionAmount(155.0).paymentTypeId(1L));

            updateBusinessDate("02 May 2026");
            disburseLoanWithAmount(loanId, "02 May 2026", 100.0);

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            final BigDecimal summaryOutstanding = loan.getSummary().getPrincipalOutstanding();
            final BigDecimal scheduleOutstanding = loan.getRepaymentSchedule().getPeriods().stream()//
                    .filter(period -> period.getPeriod() != null)//
                    .map(period -> period.getPrincipalOutstanding() == null ? BigDecimal.ZERO : period.getPrincipalOutstanding())//
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(0, summaryOutstanding.compareTo(scheduleOutstanding),
                    "Installment principal outstanding (" + scheduleOutstanding + ") must match summary (" + summaryOutstanding + ")");
        });
    }

    @Test
    public void ruleBasedChargebackRemainsInScheduleAfterSecondDisbursement() {
        runAt("01 March 2026", () -> {
            final List<CreditAllocationOrder> orders = new ArrayList<>();
            int order = 1;
            for (final String rule : List.of("PRINCIPAL", "INTEREST", "FEE", "PENALTY")) {
                orders.add(new CreditAllocationOrder().creditAllocationRule(rule).order(order++));
            }
            final CreditAllocationData ruleBased = new CreditAllocationData().transactionType("CHARGEBACK").creditAllocationOrder(orders);
            final Long loanProductId = createChargebackProduct(0D, List.of(ruleBased));
            final Long loanId = createLoanWithRepaymentChargeback(loanProductId, 0D);

            updateBusinessDate("02 May 2026");
            disburseLoanWithAmount(loanId, "02 May 2026", 100.0);

            assertScheduleMatchesSummary(getLoanDetails(loanId));
        });
    }

    @Test
    public void paidInstallmentKeepsNonNegativePrincipalOutstandingAfterDisbursementWithInterest() {
        runAt("01 March 2026", () -> {
            final Long loanProductId = createChargebackProduct(2D, List.of());
            final Long loanId = createLoanWithRepaymentChargeback(loanProductId, 2D);

            updateBusinessDate("01 May 2026");
            makeLoanRepayment(loanId, "repayment", "01 May 2026", 320.0);

            updateBusinessDate("02 May 2026");
            disburseLoanWithAmount(loanId, "02 May 2026", 100.0);

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            loan.getRepaymentSchedule().getPeriods().stream().filter(period -> period.getPeriod() != null).forEach(period -> {
                final BigDecimal outstanding = period.getPrincipalOutstanding() == null ? BigDecimal.ZERO
                        : period.getPrincipalOutstanding();
                assertTrue(outstanding.signum() >= 0,
                        "Installment " + period.getPeriod() + " has negative principal outstanding " + outstanding);
            });
            assertScheduleMatchesSummary(loan);
        });
    }

    private Long createChargebackProduct(final double interestRate, final List<CreditAllocationData> creditAllocation) {
        final PostLoanProductsRequest productRequest = create4IProgressive()//
                .interestRatePerPeriod(interestRate)//
                .minInterestRatePerPeriod(0D)//
                .interestRateFrequencyType(LoanTestData.InterestRateFrequencyType.MONTHS)//
                .isInterestRecalculationEnabled(false)//
                .multiDisburseLoan(true)//
                .maxTrancheCount(2)//
                .creditAllocation(creditAllocation);
        return createLoanProduct(productRequest);
    }

    private Long createLoanWithRepaymentChargeback(final Long loanProductId, final double interestRate) {
        final Long clientId = createClient();
        final PostLoansRequest application = LoanRequestBuilders.applyLoan(clientId, loanProductId, "01 March 2026", 700.0, 4)//
                .externalId(java.util.UUID.randomUUID().toString())//
                .interestRatePerPeriod(BigDecimal.valueOf(interestRate))//
                .transactionProcessingStrategyCode("advanced-payment-allocation-strategy");
        final Long loanId = applyForLoan(application);
        approveLoan(loanId, approveLoanRequest(700.0, "01 March 2026"));
        disburseLoanWithAmount(loanId, "01 March 2026", 600.0);

        updateBusinessDate("01 April 2026");
        final PostLoansLoanIdTransactionsResponse repayment = makeLoanRepayment(loanId, "repayment", "01 April 2026", 155.0);
        assertNotNull(repayment.getResourceId());

        updateBusinessDate("05 April 2026");
        chargebackLoanTransaction(loanId, repayment.getResourceId(),
                new PostLoansLoanIdTransactionsTransactionIdRequest().locale("en").transactionAmount(155.0).paymentTypeId(1L));
        return loanId;
    }

    private void assertScheduleMatchesSummary(final GetLoansLoanIdResponse loan) {
        final BigDecimal summaryOutstanding = loan.getSummary().getPrincipalOutstanding();
        final BigDecimal scheduleOutstanding = loan.getRepaymentSchedule().getPeriods().stream()//
                .filter(period -> period.getPeriod() != null)//
                .map(period -> period.getPrincipalOutstanding() == null ? BigDecimal.ZERO : period.getPrincipalOutstanding())//
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, summaryOutstanding.compareTo(scheduleOutstanding),
                "Installment principal outstanding (" + scheduleOutstanding + ") must match summary (" + summaryOutstanding + ")");
    }

    @Test
    public void chargebackRepaymentCreditBalanceRefundAndAdjustmentKeepsPrincipalOutstandingInSync() {
        runAt("01 March 2026", () -> {
            final Long loanProductId = createChargebackProduct(2D, List.of());
            final Long loanId = createLoanWithRepaymentChargeback(loanProductId, 2D);
            final String loanExternalId = getLoanDetails(loanId).getExternalId();
            assertNotNull(loanExternalId);

            updateBusinessDate("10 April 2026");
            final PostLoansLoanIdTransactionsResponse bigRepayment = makeLoanRepayment(loanId, "repayment", "10 April 2026", 700.0);
            assertNotNull(bigRepayment.getResourceId());
            assertEquals(0, new BigDecimal("69.70").compareTo(getLoanDetails(loanId).getTotalOverpaid()),
                    "The 700 repayment should overpay the loan by 69.70");

            updateBusinessDate("11 April 2026");
            makeCreditBalanceRefund(loanId, new PostLoansLoanIdTransactionsRequest().transactionDate("11 April 2026")
                    .dateFormat("dd MMMM yyyy").locale("en").transactionAmount(69.70));

            updateBusinessDate("15 April 2026");
            adjustLoanTransaction(loanExternalId, bigRepayment.getResourceId(), new PostLoansLoanIdTransactionsTransactionIdRequest()
                    .transactionDate("10 April 2026").dateFormat("dd MMMM yyyy").locale("en").transactionAmount(100.0));

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            assertScheduleMatchesSummary(loan);
            assertEquals(0, new BigDecimal("581.70").compareTo(loan.getSummary().getPrincipalOutstanding()),
                    "Principal outstanding should be 581.70 but was " + loan.getSummary().getPrincipalOutstanding());
        });
    }

    @Test
    public void ruleBasedChargebackRemainsInScheduleWhenSecondDisbursementIsBeforeInstallmentDueDate() {
        runAt("01 March 2026", () -> {
            final List<CreditAllocationOrder> orders = new ArrayList<>();
            int order = 1;
            for (final String rule : List.of("PRINCIPAL", "INTEREST", "FEE", "PENALTY")) {
                orders.add(new CreditAllocationOrder().creditAllocationRule(rule).order(order++));
            }
            final CreditAllocationData ruleBased = new CreditAllocationData().transactionType("CHARGEBACK").creditAllocationOrder(orders);
            final Long loanProductId = createChargebackProduct(0D, List.of(ruleBased));
            final Long loanId = createLoanWithRepaymentChargeback(loanProductId, 0D);

            updateBusinessDate("10 April 2026");
            disburseLoanWithAmount(loanId, "10 April 2026", 100.0);

            assertScheduleMatchesSummary(getLoanDetails(loanId));
        });
    }
}
