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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3595: writing off or closing a cumulative loan must keep the repayments made before it, also when the loan
 * can still take more tranches.
 */
public class FeignLoanWriteOffMultiDisbursementTest extends FeignLoanTestBase {

    private static final LocalDate WRITE_OFF_DATE = LocalDate.of(2026, 6, 9);

    @Test
    void writeOffMultiDisbursementLoanKeepsEarlierRepayment() {
        Long loanId = disburseAndRepay(true, false, null);
        runAt("2026-06-09", () -> {
            transactionHelper.writeOff(loanId, LoanRequestBuilders.writeOff("09 June 2026"));
            verifyWrittenOff(loanId, 475.30, 457.00, 18.30);
        });
    }

    @Test
    void writeOffSingleDisbursementLoanKeepsEarlierRepayment() {
        Long loanId = disburseAndRepay(false, false, null);
        runAt("2026-06-09", () -> {
            transactionHelper.writeOff(loanId, LoanRequestBuilders.writeOff("09 June 2026"));
            verifyWrittenOff(loanId, 475.30, 457.00, 18.30);
        });
    }

    @Test
    void undoWriteOffOfMultiDisbursementLoanKeepsEarlierRepayment() {
        Long loanId = disburseAndRepay(true, false, null);
        runAt("2026-06-09", () -> {
            transactionHelper.writeOff(loanId, LoanRequestBuilders.writeOff("09 June 2026"));
            transactionHelper.makeUndoWriteoff(loanId, LoanRequestBuilders.writeOff("09 June 2026"));

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            verifyLoanStatus(loan, GetLoansLoanIdStatus::getActive);
            verifyRepayment(loan);
            assertEquals(457.00, Utils.getDoubleValue(loan.getSummary().getPrincipalOutstanding()));
            assertNull(loan.getTotalOverpaid());
            assertEquals(457.00, portfolioBalance(loanId));
        });
    }

    @Test
    void writeOffMultiDisbursementLoanWithInterestRecalculationKeepsEarlierRepayment() {
        Long loanId = disburseAndRepay(true, true, null);
        runAt("2026-06-09", () -> {
            transactionHelper.writeOff(loanId, LoanRequestBuilders.writeOff("09 June 2026"));

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            verifyLoanStatus(loan, GetLoansLoanIdStatus::getClosedWrittenOff);
            assertEquals(457.00, Utils.getDoubleValue(writeOffTransaction(loan).getPrincipalPortion()));
            assertNull(loan.getTotalOverpaid());
            assertEquals(0.0, portfolioBalance(loanId));
        });
    }

    @Test
    void closeMultiDisbursementLoanKeepsEarlierRepayment() {
        Long loanId = disburseAndRepay(true, false, request -> request.inArrearsTolerance(new BigDecimal("1000")));
        runAt("2026-06-09", () -> {
            closeLoan(loanId, LoanRequestBuilders.closeLoan("09 June 2026"));

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            verifyLoanStatus(loan, GetLoansLoanIdStatus::getClosedObligationsMet);
            verifyRepayment(loan);
            GetLoansLoanIdTransactions writeOff = writeOffTransaction(loan);
            assertEquals(475.30, Utils.getDoubleValue(writeOff.getAmount()));
            assertEquals(457.00, Utils.getDoubleValue(writeOff.getPrincipalPortion()));
            assertNull(loan.getTotalOverpaid());
            assertEquals(0.0, portfolioBalance(loanId));
        });
    }

    private Long disburseAndRepay(boolean multiDisburse, boolean interestRecalculation, Consumer<PostLoansRequest> loanCustomizer) {
        final Long[] loanId = new Long[1];
        runAt("2026-03-01", () -> {
            Long clientId = createClient("01 March 2026");
            PostLoanProductsRequest product = (interestRecalculation ? fourInstallmentsCumulativeWithInterestRecalculation()
                    : fourInstallmentsCumulative())//
                    .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY)//
                    .interestRatePerPeriod(2.0)//
                    .interestRateFrequencyType(LoanTestData.InterestRateFrequencyType.MONTHS)//
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)//
                    .multiDisburseLoan(multiDisburse);
            if (multiDisburse) {
                product.maxTrancheCount(10).outstandingLoanBalance(10000.0).disallowExpectedDisbursements(true);
            }
            Long productId = createLoanProduct(product);
            PostLoansRequest request = LoanRequestBuilders.applyCumulativeLoan(clientId, productId, "01 March 2026", 1000.0, 4, 2.0)
                    .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);
            if (loanCustomizer != null) {
                loanCustomizer.accept(request);
            }
            loanId[0] = applyForLoan(request);
            approveLoan(loanId[0], approveLoanRequest(1000.0, "01 March 2026"));
            disburseLoan(loanId[0], LoanRequestBuilders.disburseLoan(600.0, "01 March 2026"));
        });
        runAt("2026-04-01", () -> addRepayment(loanId[0], repayment(155.0, "01 April 2026")));
        return loanId[0];
    }

    private void verifyWrittenOff(Long loanId, double amount, double principal, double interest) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        verifyLoanStatus(loan, GetLoansLoanIdStatus::getClosedWrittenOff);
        verifyRepayment(loan);
        GetLoansLoanIdTransactions writeOff = writeOffTransaction(loan);
        assertEquals(amount, Utils.getDoubleValue(writeOff.getAmount()));
        assertEquals(principal, Utils.getDoubleValue(writeOff.getPrincipalPortion()));
        assertEquals(interest, Utils.getDoubleValue(writeOff.getInterestPortion()));
        assertNull(loan.getTotalOverpaid());
        assertEquals(0.0, portfolioBalance(loanId));
        assertNoAccrualAfter(loanId, WRITE_OFF_DATE);
    }

    // the 155.00 repayment stays as it was: one active repayment, 12.00 interest and 143.00 principal
    private void verifyRepayment(GetLoansLoanIdResponse loan) {
        List<GetLoansLoanIdTransactions> repayments = loan.getTransactions().stream()
                .filter(t -> "loanTransactionType.repayment".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getManuallyReversed())).toList();
        assertEquals(1, repayments.size());
        assertEquals(155.00, Utils.getDoubleValue(repayments.get(0).getAmount()));
        assertEquals(143.00, Utils.getDoubleValue(repayments.get(0).getPrincipalPortion()));
        assertEquals(12.00, Utils.getDoubleValue(repayments.get(0).getInterestPortion()));
    }

    private GetLoansLoanIdTransactions writeOffTransaction(GetLoansLoanIdResponse loan) {
        return loan.getTransactions().stream().filter(t -> "loanTransactionType.writeOff".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getManuallyReversed())).findFirst().orElseThrow();
    }

    private double portfolioBalance(Long loanId) {
        return interimJournalBalance(loanId, getAssetAccountId("loansReceivable"), WRITE_OFF_DATE, true);
    }
}
