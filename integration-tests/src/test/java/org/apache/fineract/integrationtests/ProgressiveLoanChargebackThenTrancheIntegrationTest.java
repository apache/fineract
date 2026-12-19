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

import java.math.BigDecimal;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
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
}
