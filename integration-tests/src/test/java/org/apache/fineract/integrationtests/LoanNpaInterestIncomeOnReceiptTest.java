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

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Interest received on a non-performing loan is recognised as income on receipt: after a repayment or the closing
 * repayment of an NPA loan, Interest Receivable nets to zero and Interest Income equals the interest paid.
 */
public class LoanNpaInterestIncomeOnReceiptTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "01 January 2024";
    private static final String NPA_REPAYMENT_DATE = "10 January 2024";
    private static final LocalDate JOURNAL_CUTOFF = LocalDate.of(2099, 12, 31);
    private static final double DELTA = 0.001;

    @BeforeAll
    public static void setupCobSteps() {
        new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient()).updateSteps("LOAN_CLOSE_OF_BUSINESS",
                "APPLY_CHARGE_TO_OVERDUE_LOANS", "LOAN_DELINQUENCY_CLASSIFICATION", "CHECK_LOAN_REPAYMENT_DUE",
                "CHECK_LOAN_REPAYMENT_OVERDUE", "UPDATE_LOAN_ARREARS_AGING", "ADD_PERIODIC_ACCRUAL_ENTRIES",
                "EXTERNAL_ASSET_OWNER_TRANSFER", "ACCRUAL_ACTIVITY_POSTING");
    }

    @Test
    public void repaymentAndClosureOfAnNpaLoanRecogniseTheInterestPaidAsIncome() {
        final Long loanId = createOverdueLoanThatBecomesNpa();

        runAt(NPA_REPAYMENT_DATE, () -> {
            repayEverythingDueBy(loanId, LocalDate.of(2024, 1, 10));

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            assertTrue(Boolean.TRUE.equals(loan.getIsNPA()), "The loan is still NPA after the partial repayment");
            assertBalancesMatchInterestPaid(loanId, "after the NPA repayment");
        });

        runAt("12 January 2024", () -> {
            final double totalOutstanding = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getTotalOutstanding());
            addRepayment(loanId, repayment(totalOutstanding, "12 January 2024"));

            verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getClosedObligationsMet);
            assertBalancesMatchInterestPaid(loanId, "after the closing repayment");
        });
    }

    @Test
    public void undoingTheNpaRepaymentReversesTheIncomeRecognisedOnReceipt() {
        final Long loanId = createOverdueLoanThatBecomesNpa();
        final double incomeBeforeRepayment = interestIncome(loanId);
        final double receivableBeforeRepayment = interestReceivable(loanId);

        final AtomicReference<Long> repaymentId = new AtomicReference<>();
        runAt(NPA_REPAYMENT_DATE, () -> repaymentId.set(repayEverythingDueBy(loanId, LocalDate.of(2024, 1, 10))));

        runAt("11 January 2024", () -> {
            undoRepayment(loanId, repaymentId.get(), "11 January 2024");

            assertEquals(incomeBeforeRepayment, interestIncome(loanId), DELTA, "Interest Income after the repayment is undone");
            assertEquals(receivableBeforeRepayment, interestReceivable(loanId), DELTA, "Interest Receivable after the repayment is undone");
        });
    }

    /**
     * Once the repayment brings the loan up to date, the NPA job clears the flag and normal accrual resumes. A later
     * backdated repayment reprocesses the accruals: the income recognised on receipt must stay with the installments it
     * was paid for, so nothing is reversed and nothing is accrued twice.
     */
    @Test
    public void incomeRecognisedOnReceiptStaysWithItsInstallmentsAfterTheLoanLeavesNpa() {
        final Long loanId = createOverdueLoanThatBecomesNpa();
        runAt(NPA_REPAYMENT_DATE, () -> repayEverythingDueBy(loanId, LocalDate.of(2024, 1, 10)));

        for (LocalDate date = LocalDate.of(2024, 1, 11); !date.isAfter(LocalDate.of(2024, 1, 13)); date = date.plusDays(1)) {
            runAt(date.format(dateTimeFormatter), () -> {
                schedulerHelper.executeAndAwaitJob("Update Non Performing Assets");
                executeInlineCOB(loanId);
            });
        }
        assertTrue(!Boolean.TRUE.equals(getLoanDetails(loanId).getIsNPA()), "The loan is no longer NPA once it is up to date");
        assertInterestReceivableIsAccruedNotPaid(loanId, "after accrual resumed");

        runAt("13 January 2024", () -> {
            addRepayment(loanId, repayment(10.0, "11 January 2024"));
            assertInterestReceivableIsAccruedNotPaid(loanId, "after a backdated repayment reprocessed the accruals");

            final double totalOutstanding = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getTotalOutstanding());
            addRepayment(loanId, repayment(totalOutstanding, "13 January 2024"));
            verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getClosedObligationsMet);
            assertBalancesMatchInterestPaid(loanId, "after the closing repayment");
        });
    }

    /**
     * A fee paid while the loan is NPA was never accrued; it is recognised on receipt like interest, so Fee Receivable
     * does not go negative.
     */
    @Test
    public void feePaidWhileNpaIsRecognisedAsIncome() {
        final Long loanId = createOverdueLoanThatBecomesNpa();
        final Long feeId = createCharge(10.0, "EUR").getResourceId();

        runAt(NPA_REPAYMENT_DATE, () -> {
            addLoanCharge(loanId, feeId, NPA_REPAYMENT_DATE, 10.0);
            repayEverythingDueBy(loanId, LocalDate.of(2024, 1, 10));

            final double feePaid = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getFeeChargesPaid());
            assertEquals(10.0, feePaid, DELTA, "The fee was paid");
            assertEquals(0.0, balance(loanId, getAssetAccountId("feeReceivable"), true), DELTA, "Fee Receivable after the NPA repayment");
            assertEquals(feePaid, balance(loanId, getIncomeAccountId("feeIncome"), false), DELTA, "Fee Income after the NPA repayment");
            assertBalancesMatchInterestPaid(loanId, "after the NPA repayment");
        });
    }

    /**
     * Income recognised on a backdated repayment is dated with the repayment, so the receivable never goes negative in
     * between.
     */
    @Test
    public void incomeRecognisedOnABackdatedRepaymentIsDatedWithIt() {
        final Long loanId = createOverdueLoanThatBecomesNpa();

        runAt("12 January 2024", () -> {
            repayEverythingDueBy(loanId, LocalDate.of(2024, 1, 10));

            final LocalDate repaymentDate = LocalDate.of(2024, 1, 10);
            final double interestPaid = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getInterestPaid());
            assertEquals(0.0, interimJournalBalance(loanId, getAssetAccountId("interestReceivable"), repaymentDate, true), DELTA,
                    "Interest Receivable on the repayment date");
            assertEquals(interestPaid, interimJournalBalance(loanId, getIncomeAccountId("interestIncome"), repaymentDate, false), DELTA,
                    "Interest Income on the repayment date");
        });
    }

    /**
     * A backdated NPA repayment before an existing one replays the later repayment. The income the backdated repayment
     * received is dated with it, not on the later repayment, so Interest Receivable is never negative in between.
     */
    @Test
    public void aBackdatedNpaRepaymentBeforeAnotherKeepsItsIncomeOnItsDate() {
        final Long loanId = createOverdueLoanThatBecomesNpa();
        final LocalDate earlierDate = LocalDate.of(2024, 1, 11);
        final LocalDate laterDate = LocalDate.of(2024, 1, 12);

        runAt("13 January 2024", () -> {
            final double backdatedAmount = amountDueBy(loanId, LocalDate.of(2024, 1, 10));
            addRepayment(loanId, repayment(amountDueBy(loanId, LocalDate.of(2024, 1, 3)), laterDate.format(dateTimeFormatter)));
            addRepayment(loanId, repayment(backdatedAmount, earlierDate.format(dateTimeFormatter)));

            assertTrue(Boolean.TRUE.equals(getLoanDetails(loanId).getIsNPA()), "The loan is still NPA after both repayments");
            final double receivableOnEarlierDate = interimJournalBalance(loanId, getAssetAccountId("interestReceivable"), earlierDate,
                    true);
            assertTrue(receivableOnEarlierDate >= -DELTA,
                    "Interest Receivable is not negative on the backdated repayment's date: " + receivableOnEarlierDate);
            assertBalancesMatchInterestPaid(loanId, "after both repayments");
        });
    }

    /**
     * An NPA repayment made after maturity is dated after the last due date. Later accrual runs (a second repayment,
     * then the closing repayment) must keep the income it recognised instead of reversing it and never posting it
     * again. The first repayment pays every installment due by the NPA date, so all the interest accrued before the
     * loan turned NPA is paid and the receivable nets to zero after each repayment.
     */
    @Test
    public void incomeRecognisedOnRepaymentsAfterMaturityIsKept() {
        assertIncomeRecognisedOnRepaymentsAfterMaturityIsKept(false);
    }

    /**
     * The same on a progressive schedule, whose on-receipt income is netted into one accrual per run: the second and
     * the closing repayment must not adjust away the income the first one recognised.
     */
    @Test
    public void incomeRecognisedOnRepaymentsAfterMaturityIsKeptOnAProgressiveLoan() {
        assertIncomeRecognisedOnRepaymentsAfterMaturityIsKept(true);
    }

    /**
     * Only a receipt recognises income on an NPA loan. A charge added while NPA changes the balance without receiving
     * anything, so the interest recognised before NPA stays as it was.
     */
    @Test
    public void aBalanceChangeWithoutAReceiptPostsNoAccrual() {
        final Long loanId = createOverdueLoanThatBecomesNpa(true);
        final double incomeBefore = interestIncome(loanId);
        final double receivableBefore = interestReceivable(loanId);
        final Long feeId = createCharge(10.0, "EUR").getResourceId();

        runAt("11 January 2024", () -> {
            addLoanCharge(loanId, feeId, "11 January 2024", 10.0);

            assertEquals(incomeBefore, interestIncome(loanId), DELTA, "Interest Income after a charge without a receipt");
            assertEquals(receivableBefore, interestReceivable(loanId), DELTA, "Interest Receivable after a charge without a receipt");
        });
    }

    private void assertIncomeRecognisedOnRepaymentsAfterMaturityIsKept(final boolean progressive) {
        final Long loanId = createOverdueLoanThatBecomesNpa(progressive);
        for (LocalDate date = LocalDate.of(2024, 1, 11); !date.isAfter(LocalDate.of(2024, 1, 16)); date = date.plusDays(1)) {
            runAt(date.format(dateTimeFormatter), () -> {
                executeInlineCOB(loanId);
                schedulerHelper.executeAndAwaitJob("Update Non Performing Assets");
            });
        }

        runAt("16 January 2024", () -> {
            assertTrue(Boolean.TRUE.equals(getLoanDetails(loanId).getIsNPA()), "The loan is NPA after maturity");
            addRepayment(loanId, repayment(amountDueBy(loanId, LocalDate.of(2024, 1, 10)), "16 January 2024"));
            assertBalancesMatchInterestPaid(loanId, "after the first repayment after maturity");
        });

        runAt("17 January 2024", () -> {
            addRepayment(loanId, repayment(100.0, "17 January 2024"));
            assertBalancesMatchInterestPaid(loanId, "after the second repayment after maturity");
            assertNoAccrualAdjustmentOn(loanId, LocalDate.of(2024, 1, 16));
        });

        runAt("18 January 2024", () -> {
            final double totalOutstanding = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getTotalOutstanding());
            addRepayment(loanId, repayment(totalOutstanding, "18 January 2024"));
            verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getClosedObligationsMet);
            assertBalancesMatchInterestPaid(loanId, "after the closing repayment");
        });
    }

    /**
     * On a progressive schedule, undoing the NPA repayment takes back the income recognised on its receipt.
     */
    @Test
    public void undoingTheNpaRepaymentOnAProgressiveLoanReversesTheIncomeRecognisedOnReceipt() {
        final Long loanId = createOverdueLoanThatBecomesNpa(true);
        final double incomeBeforeRepayment = interestIncome(loanId);
        final double receivableBeforeRepayment = interestReceivable(loanId);

        final AtomicReference<Long> repaymentId = new AtomicReference<>();
        runAt(NPA_REPAYMENT_DATE, () -> {
            repaymentId.set(repayEverythingDueBy(loanId, LocalDate.of(2024, 1, 10)));
            assertBalancesMatchInterestPaid(loanId, "after the NPA repayment");
        });

        runAt("11 January 2024", () -> {
            undoRepayment(loanId, repaymentId.get(), "11 January 2024");

            assertEquals(incomeBeforeRepayment, interestIncome(loanId), DELTA, "Interest Income after the repayment is undone");
            assertEquals(receivableBeforeRepayment, interestReceivable(loanId), DELTA, "Interest Receivable after the repayment is undone");
        });
    }

    private Long createOverdueLoanThatBecomesNpa() {
        return createOverdueLoanThatBecomesNpa(false);
    }

    /**
     * Disburses 1000 over 12 daily installments on a periodic-accrual product (cumulative, or progressive) that turns
     * NPA after 5 overdue days, then runs the close of business and the NPA job daily without any repayment until the
     * loan is NPA.
     */
    private Long createOverdueLoanThatBecomesNpa(final boolean progressive) {
        final Long clientId = createClient();
        final PostLoanProductsRequest product = progressive ? fourInstallmentsProgressiveWithAdvancedAllocation()
                : fourInstallmentsCumulative();
        final Long productId = createLoanProduct(product//
                .numberOfRepayments(12)//
                .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS_L)//
                .interestRatePerPeriod(120.0)//
                .overdueDaysForNPA(5));

        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        runAt(DISBURSEMENT_DATE, () -> {
            final PostLoansRequest application = (progressive
                    ? LoanRequestBuilders.applyProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, 1000.0, 12, 120.0)
                    : LoanRequestBuilders.applyCumulativeLoan(clientId, productId, DISBURSEMENT_DATE, 1000.0, 12, 120.0))//
                    .loanTermFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS)//
                    .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS);
            final Long id = applyForLoan(application);
            approveLoan(id, approveLoanRequest(1000.0, DISBURSEMENT_DATE));
            disburseLoan(id, LoanRequestBuilders.disburseLoan(1000.0, DISBURSEMENT_DATE));
            loanIdRef.set(id);
        });
        final Long loanId = loanIdRef.get();

        for (LocalDate date = LocalDate.of(2024, 1, 2); !date.isAfter(LocalDate.of(2024, 1, 10)); date = date.plusDays(1)) {
            runAt(date.format(dateTimeFormatter), () -> {
                executeInlineCOB(loanId);
                schedulerHelper.executeAndAwaitJob("Update Non Performing Assets");
            });
        }

        assertTrue(Boolean.TRUE.equals(getLoanDetails(loanId).getIsNPA()), "The loan is NPA after 5 overdue days");
        assertTrue(interestReceivable(loanId) > 0, "Interest was accrued before the loan turned NPA");
        return loanId;
    }

    /** Income recognised on a receipt stays: nothing adjusts it away on the receipt's date. */
    private void assertNoAccrualAdjustmentOn(Long loanId, LocalDate date) {
        assertTrue(getLoanDetails(loanId).getTransactions().stream()
                .filter(tr -> !Boolean.TRUE.equals(tr.getManuallyReversed()) && "Accrual Adjustment".equals(tr.getType().getValue()))
                .noneMatch(tr -> date.equals(tr.getDate())), "Accrual adjustment dated " + date);
    }

    private Long repayEverythingDueBy(Long loanId, LocalDate dueBy) {
        return addRepayment(loanId, repayment(amountDueBy(loanId, dueBy), dueBy.format(dateTimeFormatter)));
    }

    private double amountDueBy(Long loanId, LocalDate dueBy) {
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream()
                .filter(period -> period.getPeriod() != null && !period.getDueDate().isAfter(dueBy))
                .mapToDouble(period -> Utils.getDoubleValue(period.getTotalOutstandingForPeriod())).sum();
    }

    private void assertBalancesMatchInterestPaid(Long loanId, String when) {
        final double interestPaid = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getInterestPaid());
        assertTrue(interestPaid > 0, "Interest was paid " + when);
        assertEquals(0.0, interestReceivable(loanId), DELTA, "Interest Receivable " + when);
        assertEquals(interestPaid, interestIncome(loanId), DELTA, "Interest Income " + when);
    }

    /**
     * Interest Receivable holds exactly the interest accrued and not yet paid: Interest Income less the interest paid.
     */
    private void assertInterestReceivableIsAccruedNotPaid(Long loanId, String when) {
        final double interestPaid = Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getInterestPaid());
        final double receivable = interestReceivable(loanId);
        assertTrue(receivable >= -DELTA, "Interest Receivable is not negative " + when + ": " + receivable);
        assertEquals(interestIncome(loanId) - interestPaid, receivable, DELTA, "Interest Receivable " + when);
    }

    private double balance(Long loanId, Long glAccountId, boolean debitNormal) {
        return interimJournalBalance(loanId, glAccountId, JOURNAL_CUTOFF, debitNormal);
    }

    private double interestReceivable(Long loanId) {
        return interimJournalBalance(loanId, getAssetAccountId("interestReceivable"), JOURNAL_CUTOFF, true);
    }

    private double interestIncome(Long loanId) {
        return interimJournalBalance(loanId, getIncomeAccountId("interestIncome"), JOURNAL_CUTOFF, false);
    }
}
