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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3439: a foreclosure under periodic accrual accounting accrues the interest due once. The interest accrued
 * matches the interest charged, the interest income matches it too, and nothing is left in interest receivable.
 */
public class FeignLoanForeclosureAccrualTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "01 January 2026";
    private static final String ACCRUAL_JOB_DATE = "10 February 2026";
    private static final String FORECLOSURE_DATE = "15 March 2026";
    private static final LocalDate FORECLOSURE_LOCAL_DATE = LocalDate.of(2026, 3, 15);
    private static final double PRINCIPAL = 1000.0;
    private static final double YEARLY_INTEREST_RATE = 24.0;
    private static final String ACCRUAL_JOB = "Add Accrual Transactions";

    @Test
    void testCumulativeLoanForeclosedWithoutAnEarlierAccrualAccruesTheInterestOnce() {
        final Long loanId = createDisbursedLoan(fourInstallmentsCumulative(), false);

        foreclose(loanId);

        verifyInterestAccruedOnce(loanId);
    }

    @Test
    void testCumulativeLoanForeclosedAfterAnAccrualJobAccruesTheInterestOnce() {
        final Long loanId = createDisbursedLoan(fourInstallmentsCumulative(), false);
        runAt(ACCRUAL_JOB_DATE, () -> schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB));

        foreclose(loanId);

        verifyInterestAccruedOnce(loanId);
    }

    @Test
    void testProgressiveLoanForeclosedWithoutAnEarlierAccrualAccruesTheInterestOnce() {
        final Long loanId = createDisbursedLoan(fourInstallmentsProgressiveWithAdvancedAllocation(), true);

        foreclose(loanId);

        verifyInterestAccruedOnce(loanId);
    }

    private Long createDisbursedLoan(final PostLoanProductsRequest product, final boolean progressive) {
        final Long[] loanIdHolder = new Long[1];
        runAt(DISBURSEMENT_DATE, () -> {
            final Long clientId = createClient(DISBURSEMENT_DATE);
            final Long productId = createLoanProduct(product);
            final PostLoansRequest application = progressive
                    ? LoanRequestBuilders.applyProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, PRINCIPAL, 4, YEARLY_INTEREST_RATE)
                    : LoanRequestBuilders.applyCumulativeLoan(clientId, productId, DISBURSEMENT_DATE, PRINCIPAL, 4, YEARLY_INTEREST_RATE);
            final Long loanId = applyForLoan(application);
            approveLoan(loanId, LoanRequestBuilders.approveLoan(PRINCIPAL, DISBURSEMENT_DATE));
            disburseLoan(loanId, LoanRequestBuilders.disburseLoan(PRINCIPAL, DISBURSEMENT_DATE));
            loanIdHolder[0] = loanId;
        });
        return loanIdHolder[0];
    }

    private void foreclose(final Long loanId) {
        runAt(FORECLOSURE_DATE, () -> forecloseLoan(loanId, new PostLoansLoanIdTransactionsRequest().transactionDate(FORECLOSURE_DATE)
                .dateFormat(LoanTestData.DATETIME_PATTERN).locale(LoanTestData.LOCALE)));
    }

    private void verifyInterestAccruedOnce(final Long loanId) {
        final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        assertNotNull(loan.getStatus());
        assertTrue(Boolean.TRUE.equals(loan.getStatus().getClosedObligationsMet()), "the foreclosure closes the loan");

        final BigDecimal interestCharged = loan.getSummary().getInterestCharged();
        assertTrue(interestCharged.signum() > 0, "the foreclosed loan charges interest");
        final BigDecimal accrued = sumInterestPortion(loan, "loanTransactionType.accrual")
                .subtract(sumInterestPortion(loan, "loanTransactionType.accrualAdjustment"));
        assertEquals(0, interestCharged.compareTo(accrued), () -> "interest accrued " + accrued + ", interest charged " + interestCharged);

        assertEquals(interestCharged.doubleValue(),
                interimJournalBalance(loanId, getIncomeAccountId("interestIncome"), FORECLOSURE_LOCAL_DATE, false), 0.001,
                "interest income");
        assertEquals(0.0, interimJournalBalance(loanId, getAssetAccountId("interestReceivable"), FORECLOSURE_LOCAL_DATE, true), 0.001,
                "interest receivable");
    }

    private static BigDecimal sumInterestPortion(final GetLoansLoanIdResponse loan, final String transactionTypeCode) {
        return loan.getTransactions().stream()
                .filter(tx -> transactionTypeCode.equals(tx.getType().getCode()) && !Boolean.TRUE.equals(tx.getManuallyReversed()))
                .map(tx -> Objects.requireNonNullElse(tx.getInterestPortion(), BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
