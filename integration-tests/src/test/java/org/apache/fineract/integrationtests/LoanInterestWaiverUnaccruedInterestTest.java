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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * An interest waiver on a periodic-accrual loan only reverses interest that was accrued and not yet received. The part
 * of the waiver that was never accrued is unrecognized income: it must not be credited to Interest Receivable, which
 * would otherwise go negative.
 */
public class LoanInterestWaiverUnaccruedInterestTest extends FeignLoanTestBase {

    private static final double PRINCIPAL = 1000.0;
    private static final double WAIVED = 5.0;

    /**
     * Nothing is accrued yet in the middle of the first period, so the whole waiver is unrecognized income. The accrual
     * at the end of the period then accrues only the interest left after the waiver, and the repayment of the
     * instalment receives exactly that, so Interest Receivable ends at zero.
     */
    @Test
    public void testWaiverOfInterestNotYetAccruedLeavesInterestReceivableAtZero() {
        final Long clientId = createClient();
        final Long[] loanId = new Long[1];
        runAt("01 January 2036", () -> {
            final Long productId = createLoanProduct(fourInstallmentsCumulative());
            loanId[0] = applyAndApproveCumulativeLoan(clientId, productId, "01 January 2036", PRINCIPAL, 12.0, 4, null);
            disburseLoan(loanId[0], BigDecimal.valueOf(PRINCIPAL), "01 January 2036");
        });
        runAt("15 January 2036", () -> {
            transactionHelper.addInterestWaiver(loanId[0], waiveInterest(WAIVED, "15 January 2036"));

            assertEquals(0.0, interestReceivable(loanId[0], LocalDate.of(2036, 1, 15)),
                    "Nothing was accrued, so the waiver must not touch Interest Receivable");
        });
        runAt("01 February 2036", () -> {
            runPeriodicAccrualAccounting("01 February 2036");
            addRepaymentForLoan(loanId[0], Utils.getDoubleValue(firstInstalment(loanId[0]).getTotalOutstandingForPeriod()),
                    "01 February 2036");

            assertEquals(0.0, interestReceivable(loanId[0], LocalDate.of(2036, 2, 1)),
                    "The interest accrued after the waiver is the interest received for the first instalment");
        });
    }

    /**
     * The first instalment is repaid on its due date before the accrual job posts its interest. That accrual is then
     * already received, so nothing is receivable and a waiver of later interest is entirely unrecognized income.
     */
    @Test
    public void testWaiverAfterInterestReceivedBeforeItsAccrualLeavesInterestReceivableAtZero() {
        final Long clientId = createClient();
        final Long[] loanId = new Long[1];
        runAt("01 January 2036", () -> {
            final Long productId = createLoanProduct(fourInstallmentsCumulative());
            loanId[0] = applyAndApproveCumulativeLoan(clientId, productId, "01 January 2036", PRINCIPAL, 12.0, 4, null);
            disburseLoan(loanId[0], BigDecimal.valueOf(PRINCIPAL), "01 January 2036");
        });
        runAt("01 February 2036", () -> {
            addRepaymentForLoan(loanId[0], Utils.getDoubleValue(firstInstalment(loanId[0]).getTotalDueForPeriod()), "01 February 2036");
            runPeriodicAccrualAccounting("01 February 2036");
            assertEquals(0.0, interestReceivable(loanId[0], LocalDate.of(2036, 2, 1)),
                    "The accrued interest of the first instalment was already received");

            transactionHelper.addInterestWaiver(loanId[0], waiveInterest(WAIVED, "01 February 2036"));

            assertEquals(0.0, interestReceivable(loanId[0], LocalDate.of(2036, 2, 1)),
                    "Nothing was receivable, so the waiver must not touch Interest Receivable");
        });
    }

    /**
     * Adjusting a waiver builds its replacement while the original waiver is still active. The replacement must see the
     * receivable without the original, or the original's interest is netted twice and the replacement reverses less
     * accrued interest than it should.
     */
    @Test
    public void testAdjustedWaiverReversesTheAccruedInterestItWaives() {
        final Long clientId = createClient();
        final Long[] loanId = new Long[1];
        runAt("01 January 2036", () -> {
            final Long productId = createLoanProduct(fourInstallmentsCumulative());
            loanId[0] = applyAndApproveCumulativeLoan(clientId, productId, "01 January 2036", PRINCIPAL, 12.0, 4, null);
            disburseLoan(loanId[0], BigDecimal.valueOf(PRINCIPAL), "01 January 2036");
        });
        runAt("01 February 2036", () -> {
            runPeriodicAccrualAccounting("01 February 2036");
            final LocalDate cutoff = LocalDate.of(2036, 2, 1);
            final double accrued = interestReceivable(loanId[0], cutoff);

            final Long waiverId = transactionHelper.addInterestWaiver(loanId[0], waiveInterest(4.0, "01 February 2036")).getResourceId();
            assertEquals(accrued - 4.0, interestReceivable(loanId[0], cutoff), 0.001, "The waiver reverses accrued interest");

            transactionHelper.adjustLoanTransaction(loanId[0], waiverId, "01 February 2036", 7.0);

            assertEquals(accrued - 7.0, interestReceivable(loanId[0], cutoff), 0.001,
                    "The replacement waiver reverses all 7.00 of accrued interest, not just what the original left receivable");
        });
    }

    /**
     * Nothing is accrued before the waiver, so the waived interest never becomes income. The accrual at the payoff of a
     * progressive loan leaves it out, and Interest Receivable ends at zero.
     */
    @Test
    public void testProgressivePayoffDoesNotAccrueWaivedInterestThatWasNeverAccrued() {
        final Long loanId = disburseProgressiveLoan();
        runAt("03 February 2036", () -> transactionHelper.addInterestWaiver(loanId, waiveInterest(WAIVED, "03 February 2036")));

        payOffAndVerifyInterest(loanId, WAIVED);
    }

    /**
     * The waived interest is already accrued, so the waiver reverses it from Interest Receivable. The accrual at the
     * payoff must not add it a second time.
     */
    @Test
    public void testProgressivePayoffDoesNotAccrueWaivedInterestTwice() {
        final Long loanId = disburseProgressiveLoan();
        runAt("03 February 2036", () -> {
            runPeriodicAccrualAccounting("02 February 2036");
            transactionHelper.addInterestWaiver(loanId, waiveInterest(WAIVED, "03 February 2036"));
        });

        payOffAndVerifyInterest(loanId, 0.0);
    }

    /**
     * The waiver covers all 20.00 of the first installment, which is accrued, and 10.00 of the second one, of which
     * only a part is accrued. The periodic accruals after the waiver and the one at the payoff leave out only the rest.
     */
    @Test
    public void testProgressiveWaiverOverTwoInstallmentsLeavesOutOnlyTheUnaccruedPart() {
        final Long loanId = disburseProgressiveLoan();
        final double[] accruedBeforeWaiver = new double[1];
        runAt("03 February 2036", () -> {
            runPeriodicAccrualAccounting("02 February 2036");
            accruedBeforeWaiver[0] = interestReceivable(loanId, LocalDate.of(2036, 2, 3));
            transactionHelper.addInterestWaiver(loanId, waiveInterest(30.0, "03 February 2036"));
            runPeriodicAccrualAccounting("03 February 2036");

            assertEquals(0.0, interestReceivable(loanId, LocalDate.of(2036, 2, 3)), "All of the accrued interest was waived");
        });

        payOffAndVerifyInterest(loanId, 30.0 - accruedBeforeWaiver[0]);
    }

    /**
     * Undoing the waiver makes the client owe the interest again, so the next accrual has to add it back.
     */
    @Test
    public void testProgressiveAccrualAddsWaivedInterestBackAfterTheWaiverIsUndone() {
        final Long loanId = disburseProgressiveLoan();
        runAt("03 February 2036", () -> {
            final Long waiverId = transactionHelper.addInterestWaiver(loanId, waiveInterest(WAIVED, "03 February 2036")).getResourceId();
            runPeriodicAccrualAccounting("03 February 2036");
            reverseLoanTransaction(loanId, waiverId, "03 February 2036");
        });

        payOffAndVerifyInterest(loanId, 0.0);
    }

    /**
     * The first waiver is dated before interest that is already accrued, so nothing was receivable on its date and the
     * accrual that came later has to be taken back. The second one waives interest that is accrued.
     */
    @Test
    public void testProgressivePayoffWithBackdatedWaiverAndSecondWaiver() {
        final Long loanId = disburseProgressiveLoan();
        runAt("05 February 2036", () -> {
            runPeriodicAccrualAccounting("02 February 2036");
            transactionHelper.addInterestWaiver(loanId, waiveInterest(WAIVED, "15 January 2036"));
            runPeriodicAccrualAccounting("05 February 2036");
            transactionHelper.addInterestWaiver(loanId, waiveInterest(4.0, "05 February 2036"));
        });

        payOffAndVerifyInterest(loanId, WAIVED);
    }

    /**
     * The accrual never goes past the last due date, but it still has to leave out interest waived after that date.
     */
    @Test
    public void testProgressivePayoffDoesNotAccrueInterestWaivedAfterMaturity() {
        final Long loanId = disburseProgressiveLoan();
        runAt("10 May 2036", () -> transactionHelper.addInterestWaiver(loanId, waiveInterest(WAIVED, "10 May 2036")));

        payOffAndVerifyInterest(loanId, WAIVED, LocalDate.of(2036, 5, 15));
    }

    private Long disburseProgressiveLoan() {
        final Long clientId = createClient();
        final Long[] loanId = new Long[1];
        runAt("01 January 2036", () -> {
            // interest of all installments first, so that a waiver is not used for principal
            final Long productId = createLoanProduct(fourInstallmentsProgressive().loanScheduleProcessingType("VERTICAL")
                    .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.ADVANCED_PAYMENT_ALLOCATION_STRATEGY)
                    .paymentAllocation(List.of(LoanRequestBuilders.paymentAllocation("DEFAULT", "NEXT_INSTALLMENT", "PAST_DUE_INTEREST",
                            "DUE_INTEREST", "IN_ADVANCE_INTEREST", "PAST_DUE_PENALTY", "DUE_PENALTY", "IN_ADVANCE_PENALTY", "PAST_DUE_FEE",
                            "DUE_FEE", "IN_ADVANCE_FEE", "PAST_DUE_PRINCIPAL", "DUE_PRINCIPAL", "IN_ADVANCE_PRINCIPAL"))));
            loanId[0] = applyAndApproveProgressiveLoan(clientId, productId, "01 January 2036", PRINCIPAL, 24.0, 4, null);
            disburseLoan(loanId[0], BigDecimal.valueOf(PRINCIPAL), "01 January 2036");
        });
        return loanId[0];
    }

    private void payOffAndVerifyInterest(final Long loanId, final double neverAccrued) {
        payOffAndVerifyInterest(loanId, neverAccrued, LocalDate.of(2036, 2, 15));
    }

    private void payOffAndVerifyInterest(final Long loanId, final double neverAccrued, final LocalDate payOffDate) {
        final String date = Utils.dateFormatter.format(payOffDate);
        runAt(date, () -> {
            addRepaymentForLoan(loanId, Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getTotalOutstanding()), date);

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            assertTrue(loan.getStatus().getClosedObligationsMet());
            assertEquals(Utils.getDoubleValue(loan.getSummary().getInterestCharged()) - neverAccrued,
                    interimJournalBalance(loanId, getIncomeAccountId("interestIncome"), payOffDate, false), 0.001,
                    "Interest income is the interest charged without the waived interest that was never accrued");
            assertEquals(0.0, interestReceivable(loanId, payOffDate), "Nothing is receivable on a closed loan");
        });
    }

    private GetLoansLoanIdRepaymentPeriod firstInstalment(final Long loanId) {
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream()
                .filter(period -> Integer.valueOf(1).equals(period.getPeriod())).findFirst().orElseThrow();
    }

    private double interestReceivable(final Long loanId, final LocalDate cutoff) {
        return interimJournalBalance(loanId, getAssetAccountId("interestReceivable"), cutoff, true);
    }
}
