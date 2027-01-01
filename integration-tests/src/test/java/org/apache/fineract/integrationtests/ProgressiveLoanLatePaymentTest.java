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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.SupportedInterestRefundTypesItem;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Late payments on progressive loans after a merchant issued refund or a goodwill credit prepaid the last installments.
 * <p>
 * The loan must bill the late interest one time, and as interest. Thus the schedule principal stays equal to the
 * disbursed amount, the principal outstanding is not negative, and a fully paid loan is not overpaid.
 */
public class ProgressiveLoanLatePaymentTest extends FeignLoanTestBase {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);
    private static final String LOAN_COB = "LOAN_CLOSE_OF_BUSINESS";

    private static FeignBusinessStepHelper businessStepHelper;
    private static String[] originalSteps;

    /**
     * The schedule before the last payment, for the failure messages.
     */
    private String scheduleBeforeLastPayment = "none";

    /**
     * Other test classes change the steps of the close of business, and these tests need the interest recalculation.
     */
    @BeforeAll
    static void configureCobSteps() {
        businessStepHelper = new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient());
        originalSteps = businessStepHelper.getConfiguredBusinessStepsByJobName(LOAN_COB).getBusinessSteps().stream()
                .map(BusinessStep::getStepName).toArray(String[]::new);
        businessStepHelper.updateSteps(LOAN_COB, "ADD_PERIODIC_ACCRUAL_ENTRIES", "LOAN_INTEREST_RECALCULATION");
    }

    @AfterAll
    static void restoreCobSteps() {
        businessStepHelper.updateSteps(LOAN_COB, originalSteps);
    }

    /**
     * A repayment and two goodwill credits, all backdated to the first days of the loan while the business date is
     * after maturity. Each installment is then overdue, so the overdue amount is equal to the total outstanding amount.
     */
    @Test
    public void goodwillCreditsOnOverdueLoanKeepInterestOfRemainingPrincipal() {
        final Double principal = 400.0;

        runAt("10 December 2026", () -> {
            final Long loanId = createLoan("10 February 2026", principal, 20.0, 6);
            makeLoanRepayment(loanId, "repayment", "10 February 2026", 100.0);
            makeGoodwillCredit(loanId, "12 February 2026", 150.0);
            makeGoodwillCredit(loanId, "13 February 2026", 15.0);

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            assertScheduleMatchesDisbursed(loanId, principal);
            assertEquals(0, loan.getSummary().getTotalOutstanding().compareTo(loan.getDelinquent().getDelinquentAmount()),
                    "The overdue amount " + loan.getDelinquent().getDelinquentAmount() + " must equal the total outstanding "
                            + loan.getSummary().getTotalOutstanding() + "; schedule:" + describeSchedule(loan));
        });
    }

    private void makeGoodwillCredit(final long loanId, final String date, final double amount) {
        transactionHelper.makeGoodwillCredit(loanId, new PostLoansLoanIdTransactionsRequest().dateFormat("dd MMMM yyyy")
                .transactionDate(date).locale("en").transactionAmount(amount));
    }

    /**
     * A merchant refund prepays the last installments. The repayment of installment 3 is reversed on the next day, and
     * installment 3 is then paid 16 days late.
     */
    @Test
    public void latePaymentOfLastUnpaidInstallmentAfterMerchantRefundKeepsSchedulePrincipal() {
        final AtomicLong loanId = new AtomicLong();
        final AtomicLong reversedRepaymentId = new AtomicLong();
        final Double principal = 600.0;
        createPrepaidLoanWithTwoLatePayments(loanId, principal);

        runAt("03 September 2026", () -> {
            executeInlineCOB(loanId.get());
            reversedRepaymentId.set(payOutstandingReturningId(loanId.get(), "03 September 2026"));
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runAt("04 September 2026", () -> {
            executeInlineCOB(loanId.get());
            undoRepayment(loanId.get(), reversedRepaymentId.get(), "04 September 2026");
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runDailyCob(loanId, LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 18), principal);
        payOutstandingDueAt(loanId, "19 September 2026", principal);
        // the late payment can leave one cent of interest, which the next payment must settle
        payOutstandingDueAt(loanId, "03 October 2026", principal);

        runAt("03 October 2026", () -> {
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            final BigDecimal outstanding = period(loan, 3).getTotalOutstandingForPeriod();
            assertEquals(0, BigDecimal.ZERO.compareTo(outstanding),
                    "Installment 3 must be fully paid, but " + outstanding + " is outstanding; schedule:" + describeSchedule(loan));
        });
    }

    /**
     * The late payment is reversed and posted again, so the loan processes all of its transactions again.
     */
    @Test
    public void reprocessingAfterLatePaymentKeepsSchedulePrincipal() {
        final AtomicLong loanId = new AtomicLong();
        final Double principal = 600.0;
        createPrepaidLoanWithTwoLatePayments(loanId, principal);

        runAt("19 September 2026", () -> {
            executeInlineCOB(loanId.get());
            final Long latePaymentId = payOutstandingReturningId(loanId.get(), "19 September 2026");
            assertScheduleMatchesDisbursed(loanId.get(), principal);

            undoRepayment(loanId.get(), latePaymentId, "19 September 2026");
            payOutstanding(loanId.get(), "19 September 2026");
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runDailyCob(loanId, LocalDate.of(2026, 9, 20), LocalDate.of(2026, 9, 20), principal);
    }

    /**
     * A loan with 12 installments. A merchant refund prepays installments 4 to 12 and a part of installment 3, and
     * installments 1 and 2 are paid late.
     */
    private void createPrepaidLoanWithTwoLatePayments(final AtomicLong loanId, final Double principal) {
        runAt("03 June 2026", () -> loanId.set(createLoan("03 June 2026", principal, 15.0, 12)));
        runAt("08 June 2026", () -> {
            makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "08 June 2026", 470.0);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        payOutstandingDueAt(loanId, "08 July 2026", principal);
        payOutstandingDueAt(loanId, "14 August 2026", principal);
    }

    /**
     * The repayments of installments 3 and 4 are reversed some days after the due date. Each reversal processes all
     * transactions of the loan again. The loan must close correctly after the borrower pays these installments again.
     */
    @Test
    public void reversedPaymentsOfLateInstallmentsKeepSchedulePrincipal() {
        final AtomicLong loanId = new AtomicLong();
        final AtomicLong thirdInstallmentPaymentId = new AtomicLong();
        final AtomicLong fourthInstallmentPaymentId = new AtomicLong();
        final Double principal = 300.0;

        runAt("20 January 2026", () -> loanId.set(createLoan("20 January 2026", principal, 35.99, 6)));
        payOutstandingDueAt(loanId, "20 February 2026", principal);
        runAt("05 March 2026", () -> {
            makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "05 March 2026", 150.0);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        payOutstandingDueAt(loanId, "20 March 2026", principal);

        // installment 3: a repayment on the due date, reversed 8 days later
        runAt("20 April 2026", () -> {
            executeInlineCOB(loanId.get());
            thirdInstallmentPaymentId.set(payOutstandingReturningId(loanId.get(), "20 April 2026"));
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runDailyCob(loanId, LocalDate.of(2026, 4, 21), LocalDate.of(2026, 4, 28), principal);
        runAt("28 April 2026", () -> {
            undoRepayment(loanId.get(), thirdInstallmentPaymentId.get(), "20 April 2026");
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });

        // installment 4: two repayments on the due date, the first one reversed 9 days later
        runAt("20 May 2026", () -> {
            executeInlineCOB(loanId.get());
            final BigDecimal due = outstandingDueUpTo(loanId.get(), "20 May 2026");
            fourthInstallmentPaymentId
                    .set(makeLoanRepayment(loanId.get(), "repayment", "20 May 2026", due.doubleValue() - 1.5).getResourceId());
            makeLoanRepayment(loanId.get(), "repayment", "20 May 2026", 1.5);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runDailyCob(loanId, LocalDate.of(2026, 5, 21), LocalDate.of(2026, 5, 29), principal);
        runAt("29 May 2026", () -> {
            undoRepayment(loanId.get(), fourthInstallmentPaymentId.get(), "20 May 2026");
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runDailyCob(loanId, LocalDate.of(2026, 5, 30), LocalDate.of(2026, 6, 19), principal);

        // installment 5: two repayments pay all overdue installments on the due date
        runAt("20 June 2026", () -> {
            executeInlineCOB(loanId.get());
            final BigDecimal due = outstandingDueUpTo(loanId.get(), "20 June 2026");
            makeLoanRepayment(loanId.get(), "repayment", "20 June 2026", due.doubleValue() - 3.0);
            makeLoanRepayment(loanId.get(), "repayment", "20 June 2026", 3.0);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runAt("20 July 2026", () -> {
            final long id = loanId.get();
            executeInlineCOB(id);
            payOutstanding(id, "20 July 2026");

            final GetLoansLoanIdResponse loan = getLoanDetails(id);
            assertScheduleMatchesDisbursed(id, principal);
            assertEquals(0, BigDecimal.ZERO.compareTo(loan.getSummary().getTotalOutstanding()),
                    "The loan should be fully paid, but the outstanding is " + loan.getSummary().getTotalOutstanding());
        });
    }

    /**
     * Installment 3 is paid 33 days late, without the late interest. Installment 4 must then show this late interest as
     * interest, and the loan must close without an overpaid amount.
     */
    @Test
    public void lateInterestOnPartlyPrepaidInstallmentStaysInterest() {
        final AtomicLong loanId = new AtomicLong();
        final AtomicLong controlId = new AtomicLong();
        final Double principal = 700.0;
        payInstallment3LateWithoutLateInterest(loanId, principal);

        // the same loan with each installment paid on its due date
        runAt("25 January 2026", () -> controlId.set(createLoan("25 January 2026", principal, 35.99, 6)));
        runAt("09 February 2026", () -> makeLoanRepayment(controlId.get(), "MerchantIssuedRefund", "09 February 2026", 337.0));
        for (String date : List.of("25 February 2026", "25 March 2026", "25 April 2026", "25 May 2026")) {
            payOutstandingDueAt(controlId, date, principal);
        }

        runAt("25 June 2026", () -> {
            executeInlineCOB(loanId.get());
            executeInlineCOB(controlId.get());
            assertScheduleMatchesDisbursed(loanId.get(), principal);
            assertLateInterestBilled(loanId.get(), controlId.get());
            payEverything(loanId.get(), "25 June 2026");
            assertClosedWithNothingOverpaid(loanId.get(), principal);
        });
    }

    /**
     * The same loan with a charge-off. The charge-off must contain the late interest as interest, not as principal.
     */
    @Test
    public void chargeOffAfterLatePaymentTakesLateInterestAsInterest() {
        final AtomicLong loanId = new AtomicLong();
        final Double principal = 700.0;
        payInstallment3LateWithoutLateInterest(loanId, principal);

        runAt("25 June 2026", () -> {
            executeInlineCOB(loanId.get());
            chargeOffLoan(loanId.get(), "25 June 2026");

            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            final GetLoansLoanIdTransactions chargeOff = loan.getTransactions().stream()
                    .filter(transaction -> Boolean.TRUE.equals(transaction.getType().getChargeoff())
                            && !Boolean.TRUE.equals(transaction.getManuallyReversed()))
                    .findFirst().orElseThrow();
            final BigDecimal principalPaid = loan.getTransactions().stream()
                    .filter(transaction -> !Boolean.TRUE.equals(transaction.getManuallyReversed())
                            && !Boolean.TRUE.equals(transaction.getType().getChargeoff())
                            && !Boolean.TRUE.equals(transaction.getType().getDisbursement()))
                    .map(GetLoansLoanIdTransactions::getPrincipalPortion).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            final BigDecimal chargedOffPrincipal = Objects.requireNonNullElse(chargeOff.getPrincipalPortion(), BigDecimal.ZERO);
            final BigDecimal chargedOffInterest = Objects.requireNonNullElse(chargeOff.getInterestPortion(), BigDecimal.ZERO);

            assertEquals(0, BigDecimal.valueOf(principal).compareTo(principalPaid.add(chargedOffPrincipal)),
                    "Principal paid " + principalPaid + " plus principal charged off " + chargedOffPrincipal
                            + " must equal the disbursed amount " + principal + "; schedule:" + describeSchedule(loan));
            assertTrue(chargedOffInterest.signum() > 0,
                    "The late interest must be charged off as interest, but the interest charged off is " + chargedOffInterest
                            + "; schedule:" + describeSchedule(loan));
        });
    }

    /**
     * A merchant refund prepays installments 5 and 6 and most of installment 4. One repayment, 33 days after the due
     * date of installment 3, pays installment 3 and the principal of installment 4, but not the late interest.
     */
    private void payInstallment3LateWithoutLateInterest(final AtomicLong loanId, final Double principal) {
        runAt("25 January 2026", () -> loanId.set(createLoan("25 January 2026", principal, 35.99, 6)));
        runAt("09 February 2026", () -> {
            makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "09 February 2026", 337.0);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        payOutstandingDueAt(loanId, "25 February 2026", principal);
        payOutstandingDueAt(loanId, "25 March 2026", principal);

        // installment 3 is due on 25 April and stays unpaid
        runDailyCob(loanId, LocalDate.of(2026, 4, 25), LocalDate.of(2026, 5, 27), principal);

        runAt("28 May 2026", () -> {
            executeInlineCOB(loanId.get());
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            final GetLoansLoanIdRepaymentPeriod installment4 = period(loan, 4);
            final BigDecimal amount = period(loan, 3).getTotalOutstandingForPeriod()
                    .add(installment4.getPrincipalDue().subtract(installment4.getPrincipalPaid()));
            scheduleBeforeLastPayment = "payment " + amount + " on 28 May 2026:" + describeSchedule(loan);
            makeLoanRepayment(loanId.get(), "repayment", "28 May 2026", amount.doubleValue());
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        runDailyCob(loanId, LocalDate.of(2026, 5, 29), LocalDate.of(2026, 6, 24), principal);
    }

    /**
     * The refund prepays installment 6 and a part of installment 5. Installments 3 and 4 are paid late, so installment
     * 5 contains their late interest. Installment 5 is also paid late, and the loan must close without an overpaid
     * amount.
     */
    @Test
    public void lateInterestBilledOnNextPartlyPrepaidInstallmentIsNotCountedTwice() {
        final AtomicLong loanId = new AtomicLong();
        final Double principal = 250.0;

        runAt("25 May 2026", () -> loanId.set(createLoan("25 May 2026", principal, 12.0, 6)));
        runAt("08 June 2026", () -> {
            executeInlineCOB(loanId.get());
            makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "08 June 2026", 60.0);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
        });
        payOutstandingDueAt(loanId, "25 June 2026", principal);
        payOutstandingDueAt(loanId, "29 July 2026", principal);

        // installments 3 (due 25 August) and 4 (due 25 September) stay unpaid until 04 October
        runDailyCob(loanId, LocalDate.of(2026, 8, 25), LocalDate.of(2026, 10, 3), principal);
        payOutstandingDueAt(loanId, "04 October 2026", principal);

        // installment 5 (due 25 October) is paid 10 days late
        runDailyCob(loanId, LocalDate.of(2026, 10, 5), LocalDate.of(2026, 11, 3), principal);
        payOutstandingDueAt(loanId, "04 November 2026", principal);
        runDailyCob(loanId, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 24), principal);

        runAt("25 November 2026", () -> {
            executeInlineCOB(loanId.get());
            payEverything(loanId.get(), "25 November 2026");
            assertClosedWithNothingOverpaid(loanId.get(), principal);
        });
    }

    /**
     * Each repayment on a due date is reversed on the same day, and the borrower pays some days later. The
     * recalculation can decrease the due amount of an installment to the amount that is already paid. Such an
     * installment must be complete, also after the loan processes all of its transactions again.
     */
    @Test
    public void installmentWithNothingOutstandingIsMarkedCompleteAfterReprocessing() {
        final AtomicLong loanId = new AtomicLong();
        final AtomicLong lastRepaymentId = new AtomicLong();
        final Double principal = 150.0;
        final LocalDate disbursementDate = LocalDate.of(2026, 5, 27);
        final int[] daysLate = { 2, 7, 22, 0, 17 };

        runAt("27 May 2026", () -> loanId.set(createLoan("27 May 2026", principal, 18.0, 6)));
        for (int i = 0; i < daysLate.length; i++) {
            final LocalDate dueDate = disbursementDate.plusMonths(i + 1);
            final LocalDate paymentDate = dueDate.plusDays(daysLate[i]);
            runAt(dueDate.format(DATE_FORMAT), () -> {
                executeInlineCOB(loanId.get());
                final String date = dueDate.format(DATE_FORMAT);
                undoRepayment(loanId.get(), payOutstandingReturningId(loanId.get(), date), date);
            });
            runDailyCob(loanId, dueDate.plusDays(1), paymentDate, principal);
            runAt(paymentDate.format(DATE_FORMAT), () -> lastRepaymentId
                    .set(makeLoanRepayment(loanId.get(), "repayment", paymentDate.format(DATE_FORMAT), 26.33).getResourceId()));
        }

        runAt("10 December 2026", () -> {
            executeInlineCOB(loanId.get());
            undoRepayment(loanId.get(), lastRepaymentId.get(), "10 December 2026");
            makeLoanRepayment(loanId.get(), "repayment", "13 November 2026", 26.33);
            payEverything(loanId.get(), "10 December 2026");

            assertScheduleMatchesDisbursed(loanId.get(), principal);
            assertNoSettledInstallmentMarkedIncomplete(loanId.get());
        });
    }

    /**
     * A refund prepays installments 4 and 5 and a part of installment 3. One late payment pays the rest, and a
     * chargeback opens installment 4 on the next day. The late interest is already paid, so the chargeback must add
     * only its own interest. A loan that is paid on time shows this interest.
     */
    @Test
    public void chargebackAfterLatePaymentDoesNotBillLateInterestAgain() {
        final AtomicLong lateId = new AtomicLong();
        final AtomicLong onTimeId = new AtomicLong();
        final AtomicLong lateRepaymentId = new AtomicLong();
        final AtomicLong onTimeRepaymentId = new AtomicLong();
        final Double principal = 950.0;

        runAt("10 January 2026", () -> {
            lateId.set(createLoan("10 January 2026", principal, 9.99, 5));
            onTimeId.set(createLoan("10 January 2026", principal, 9.99, 5));
        });
        runAt("08 February 2026", () -> {
            makeLoanRepayment(lateId.get(), "MerchantIssuedRefund", "08 February 2026", 490.37);
            makeLoanRepayment(onTimeId.get(), "MerchantIssuedRefund", "08 February 2026", 490.37);
        });
        payOutstandingDueAt(onTimeId, "10 February 2026", principal);
        runAt("10 March 2026", () -> {
            executeInlineCOB(onTimeId.get());
            onTimeRepaymentId.set(payOutstandingReturningId(onTimeId.get(), "10 March 2026"));
        });
        payOutstandingDueAt(onTimeId, "10 April 2026", principal);
        runAt("27 April 2026", () -> {
            executeInlineCOB(lateId.get());
            lateRepaymentId.set(payOutstandingReturningId(lateId.get(), "27 April 2026"));
            assertScheduleMatchesDisbursed(lateId.get(), principal);
        });

        final BigDecimal lateInterest = totalInterestDue(getLoanDetails(lateId.get()));
        final BigDecimal onTimeInterest = totalInterestDue(getLoanDetails(onTimeId.get()));
        assertTrue(lateInterest.subtract(onTimeInterest).compareTo(BigDecimal.ONE) >= 0,
                "The late loan must have late interest, but its interest is " + lateInterest + " against " + onTimeInterest);

        runAt("28 April 2026", () -> {
            applyChargebackTransaction(lateId.get(), lateRepaymentId.get(), "150.00", 0);
            applyChargebackTransaction(onTimeId.get(), onTimeRepaymentId.get(), "150.00", 0);
        });
        runAt("10 June 2026", () -> {
            executeInlineCOB(lateId.get());
            executeInlineCOB(onTimeId.get());
            final GetLoansLoanIdResponse late = getLoanDetails(lateId.get());
            final BigDecimal chargebackInterest = totalInterestDue(getLoanDetails(onTimeId.get())).subtract(onTimeInterest);
            final BigDecimal expected = lateInterest.add(chargebackInterest);
            assertEquals(expected.doubleValue(), totalInterestDue(late).doubleValue(), 0.02,
                    "The chargeback must add only its own interest " + chargebackInterest + " to " + lateInterest + "; schedule:"
                            + describeSchedule(late));

            payEverything(lateId.get(), "10 June 2026");
            assertEquals(0, BigDecimal.ZERO.compareTo(getLoanDetails(lateId.get()).getSummary().getTotalOutstanding()));
        });
    }

    /**
     * A refund prepays installments 4 and 5 and a part of installment 3. A re-amortization in the middle of installment
     * 5 moves the overdue amounts to installment 5. The overdue principal of 336.00 must have interest until maturity,
     * and the late interest must be billed one time.
     * <p>
     * The interest at maturity: 26 days on 1000.00, 69 days on 411.00 and 56 days on 336.00 give 20.03.
     */
    @Test
    public void reAmortizationWithPrepaidCurrentInstallmentKeepsInterestOfOverduePrincipal() {
        final AtomicLong loanId = new AtomicLong();
        final Double principal = 1000.0;

        runAt("10 January 2026", () -> loanId.set(createLoan("10 January 2026", principal, 9.99, 5, create4IProgressive()
                .daysInYearType(LoanTestData.DaysInYearType.DAYS_365).daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL))));
        runAt("05 February 2026", () -> makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "05 February 2026", 589.0));
        runAt("15 April 2026", () -> {
            executeInlineCOB(loanId.get());
            makeLoanRepayment(loanId.get(), "repayment", "15 April 2026", 75.0);
        });
        runDailyCob(loanId, LocalDate.of(2026, 5, 9), LocalDate.of(2026, 5, 10), principal);
        runAt("11 May 2026", () -> {
            executeInlineCOB(loanId.get());
            reAmortizeLoan(loanId.get(), "DEFAULT");
            assertScheduleMatchesDisbursed(loanId.get(), principal);
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            assertEquals(20.03, totalInterestDue(loan).doubleValue(), 0.001, "schedule:" + describeSchedule(loan));
        });
        runAt("10 June 2026", () -> {
            executeInlineCOB(loanId.get());
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            assertEquals(20.03, totalInterestDue(loan).doubleValue(), 0.001, "schedule:" + describeSchedule(loan));
            payEverything(loanId.get(), "10 June 2026");
            assertClosedWithNothingOverpaid(loanId.get(), principal);
        });
    }

    /**
     * A refund prepays installments 3, 4 and 5 and a part of installment 2. No installment is unpaid after a
     * re-amortization moves the overdue amounts, so the last installment must get the principal of 350.00 and the
     * interest.
     */
    @Test
    public void reAmortizationWithAllLaterInstallmentsPrepaidKeepsOverduePrincipal() {
        final AtomicLong loanId = new AtomicLong();
        final Double principal = 1000.0;

        runAt("10 January 2026", () -> loanId.set(createLoan("10 January 2026", principal, 9.99, 5, create4IProgressive()
                .daysInYearType(LoanTestData.DaysInYearType.DAYS_365).daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL))));
        runAt("05 February 2026", () -> makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "05 February 2026", 650.0));
        runAt("16 March 2026", () -> {
            executeInlineCOB(loanId.get());
            reAmortizeLoan(loanId.get(), "DEFAULT");
            assertScheduleMatchesDisbursed(loanId.get(), principal);
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            // 26 days on 1000.00 and 125 days on 350.00
            assertEquals(19.09, totalInterestDue(loan).doubleValue(), 0.001, "schedule:" + describeSchedule(loan));
            assertEquals(350.0, loan.getSummary().getPrincipalOutstanding().doubleValue(), 0.001);
        });
        runAt("10 April 2026", () -> {
            executeInlineCOB(loanId.get());
            makeLoanRepayment(loanId.get(), "repayment", "10 April 2026", 100.0);
            assertScheduleMatchesDisbursed(loanId.get(), principal);
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            assertTrue(loan.getStatus().getActive(), "schedule:" + describeSchedule(loan));
            assertEquals(250.0, loan.getSummary().getPrincipalOutstanding().doubleValue(), 0.001, "schedule:" + describeSchedule(loan));
        });
        runAt("10 June 2026", () -> {
            executeInlineCOB(loanId.get());
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            // 26 days on 1000.00, 64 days on 350.00 and 61 days on 250.00
            assertEquals(17.42, totalInterestDue(loan).doubleValue(), 0.001, "schedule:" + describeSchedule(loan));
            payEverything(loanId.get(), "10 June 2026");
            assertClosedWithNothingOverpaid(loanId.get(), principal);
        });
    }

    /**
     * Early repayments pay the interest of installment 2 on installment 3, because installment 2 is already complete. A
     * chargeback then opens installment 2 again. The interest must be billed one time.
     * <p>
     * The interest at maturity: 6.91 until the chargeback, and 123 days on 199.90 after it, give 13.64.
     */
    @Test
    public void chargebackAfterEarlyPaymentDoesNotBillInterestAgain() {
        final AtomicLong loanId = new AtomicLong();
        chargeBackAnEarlyPayment(loanId, create4IProgressive());
        runAt("10 July 2026", () -> {
            executeInlineCOB(loanId.get());
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            assertEquals(13.64, totalInterestDue(loan).doubleValue(), 0.01, "schedule:" + describeSchedule(loan));
            payEverything(loanId.get(), "10 July 2026");
            assertEquals(0, BigDecimal.ZERO.compareTo(getLoanDetails(loanId.get()).getSummary().getTotalOutstanding()));
        });
    }

    /**
     * The charge-off on the day of the chargeback stops the interest. The loan then contains the interest up to this
     * day one time, and the accrual is equal to it.
     */
    @Test
    public void zeroInterestChargeOffAfterChargebackKeepsTheInterestUpToTheChargeOff() {
        final AtomicLong loanId = new AtomicLong();
        chargeBackAnEarlyPayment(loanId, create4IProgressive().chargeOffBehaviour("ZERO_INTEREST"));
        runAt("09 March 2026", () -> {
            chargeOffLoan(loanId.get(), "09 March 2026");
            final GetLoansLoanIdResponse loan = getLoanDetails(loanId.get());
            assertEquals(6.91, totalInterestDue(loan).doubleValue(), 0.01, "schedule:" + describeSchedule(loan));
            assertEquals(0, totalInterestDue(loan).compareTo(accruedInterest(loan)),
                    "The accrued interest is " + accruedInterest(loan) + "; schedule:" + describeSchedule(loan));
        });
    }

    /**
     * Two early payments and a refund pay a part of the later installments. The last payment is charged back on the
     * next day.
     */
    private void chargeBackAnEarlyPayment(final AtomicLong loanId, final PostLoanProductsRequest product) {
        final AtomicLong repaymentId = new AtomicLong();
        final Double principal = 1000.0;

        runAt("10 January 2026", () -> loanId.set(createLoan("10 January 2026", principal, 9.99, 6,
                product.daysInYearType(LoanTestData.DaysInYearType.DAYS_365).daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL))));
        runAt("23 January 2026", () -> makeLoanRepayment(loanId.get(), "MerchantIssuedRefund", "23 January 2026", 357.0));
        runAt("24 January 2026", () -> makeLoanRepayment(loanId.get(), "repayment", "24 January 2026", 182.0));
        runAt("25 January 2026", () -> makeLoanRepayment(loanId.get(), "repayment", "25 January 2026", 200.0));
        runAt("08 March 2026", () -> {
            executeInlineCOB(loanId.get());
            repaymentId.set(makeLoanRepayment(loanId.get(), "repayment", "08 March 2026", 254.0).getResourceId());
        });
        runAt("09 March 2026", () -> {
            executeInlineCOB(loanId.get());
            applyChargebackTransaction(loanId.get(), repaymentId.get(), "186.00", 0);
        });
    }

    private static BigDecimal accruedInterest(final GetLoansLoanIdResponse loan) {
        BigDecimal accrued = BigDecimal.ZERO;
        for (final GetLoansLoanIdTransactions transaction : loan.getTransactions()) {
            final BigDecimal interest = Objects.requireNonNullElse(transaction.getInterestPortion(), BigDecimal.ZERO);
            if (Boolean.TRUE.equals(transaction.getManuallyReversed())) {
                continue;
            }
            if ("loanTransactionType.accrual".equals(transaction.getType().getCode())) {
                accrued = accrued.add(interest);
            } else if ("loanTransactionType.accrualAdjustment".equals(transaction.getType().getCode())) {
                accrued = accrued.subtract(interest);
            }
        }
        return accrued;
    }

    /**
     * An installment without an outstanding amount must be complete.
     */
    private void assertNoSettledInstallmentMarkedIncomplete(final long loanId) {
        final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        loan.getRepaymentSchedule().getPeriods().stream().filter(period -> period.getPeriod() != null).forEach(period -> {
            if (period.getTotalOutstandingForPeriod().signum() == 0) {
                assertTrue(Boolean.TRUE.equals(period.getComplete()), "Installment " + period.getPeriod()
                        + " has nothing outstanding but is not marked complete; schedule:" + describeSchedule(loan));
            }
        });
    }

    private static GetLoansLoanIdRepaymentPeriod period(final GetLoansLoanIdResponse loan, final int number) {
        return loan.getRepaymentSchedule().getPeriods().stream().filter(period -> Integer.valueOf(number).equals(period.getPeriod()))
                .findFirst().orElseThrow();
    }

    /**
     * Pays the total outstanding amount of the loan.
     */
    private void payEverything(final long loanId, final String date) {
        final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        final BigDecimal outstanding = loan.getSummary().getTotalOutstanding();
        if (outstanding.signum() > 0) {
            scheduleBeforeLastPayment = "payment " + outstanding + " on " + date + ":" + describeSchedule(loan);
            makeLoanRepayment(loanId, "repayment", date, outstanding.doubleValue());
        }
    }

    /**
     * The loan that is paid late must have at least 1.00 more interest than the loan that is paid on time. The expected
     * difference is much larger than 1.00, so rounding has no effect on this check.
     */
    private void assertLateInterestBilled(final long lateLoanId, final long onTimeLoanId) {
        final GetLoansLoanIdResponse late = getLoanDetails(lateLoanId);
        final GetLoansLoanIdResponse onTime = getLoanDetails(onTimeLoanId);
        final BigDecimal lateInterest = totalInterestDue(late);
        final BigDecimal onTimeInterest = totalInterestDue(onTime);
        assertTrue(lateInterest.subtract(onTimeInterest).compareTo(BigDecimal.ONE) >= 0,
                "The late loan must bill its late interest as interest: total interest " + lateInterest + " against " + onTimeInterest
                        + " for the same loan paid on time; late schedule:" + describeSchedule(late) + "; on-time schedule:"
                        + describeSchedule(onTime));
    }

    private static BigDecimal totalInterestDue(final GetLoansLoanIdResponse loan) {
        return loan.getRepaymentSchedule().getPeriods().stream().filter(period -> period.getPeriod() != null)
                .map(GetLoansLoanIdRepaymentPeriod::getInterestDue).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * The loan has no outstanding amount and no overpaid amount.
     */
    private void assertClosedWithNothingOverpaid(final long loanId, final Double disbursed) {
        assertScheduleMatchesDisbursed(loanId, disbursed);
        final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        final BigDecimal overpaid = Objects.requireNonNullElse(loan.getTotalOverpaid(), BigDecimal.ZERO);
        assertEquals(0, BigDecimal.ZERO.compareTo(loan.getSummary().getTotalOutstanding()),
                "Nothing must be outstanding, but " + loan.getSummary().getTotalOutstanding() + " is; schedule:" + describeSchedule(loan));
        assertEquals(0, BigDecimal.ZERO.compareTo(loan.getSummary().getPrincipalOutstanding()),
                "The principal outstanding must be zero, but is " + loan.getSummary().getPrincipalOutstanding() + "; schedule:"
                        + describeSchedule(loan));
        assertEquals(0, BigDecimal.ZERO.compareTo(overpaid), "Nothing must be overpaid, but " + overpaid + " is; schedule:"
                + describeSchedule(loan) + "; before the last " + scheduleBeforeLastPayment);
    }

    /**
     * Runs the close of business for each day from the first to the last day, and examines the schedule after each run.
     */
    private void runDailyCob(final AtomicLong loanId, final LocalDate first, final LocalDate last, final Double disbursed) {
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            runAt(day.format(DATE_FORMAT), () -> {
                executeInlineCOB(loanId.get());
                assertScheduleMatchesDisbursed(loanId.get(), disbursed);
            });
        }
    }

    private void payOutstandingDueAt(final AtomicLong loanId, final String date, final Double disbursed) {
        runAt(date, () -> {
            executeInlineCOB(loanId.get());
            payOutstanding(loanId.get(), date);
            assertScheduleMatchesDisbursed(loanId.get(), disbursed);
        });
    }

    private Long createLoan(final String date, final Double principal, final Double interestRate, final int numberOfRepayments) {
        return createLoan(date, principal, interestRate, numberOfRepayments,
                create4IProgressive().addSupportedInterestRefundTypesItem(SupportedInterestRefundTypesItem.MERCHANT_ISSUED_REFUND));
    }

    private Long createLoan(final String date, final Double principal, final Double interestRate, final int numberOfRepayments,
            final PostLoanProductsRequest baseProduct) {
        final Long clientId = createClient();

        final PostLoanProductsRequest product = baseProduct //
                .paymentAllocation(List.of(LoanRequestBuilders.defaultPaymentAllocation(),
                        LoanRequestBuilders.paymentAllocation("MERCHANT_ISSUED_REFUND", "LAST_INSTALLMENT"),
                        LoanRequestBuilders.paymentAllocation("GOODWILL_CREDIT", "LAST_INSTALLMENT")));

        final Long loanProductId = createLoanProduct(product);
        final Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductId, date, principal, interestRate, numberOfRepayments,
                null);
        assertNotNull(loanId);

        disburseLoan(loanId, BigDecimal.valueOf(principal), date);
        return loanId;
    }

    /**
     * Pays the outstanding amount of the installments that are due on or before the date.
     */
    private void payOutstanding(final long loanId, final String date) {
        payOutstandingReturningId(loanId, date);
    }

    /**
     * Pays the outstanding amount of the installments that are due on or before the date.
     *
     * @return the id of the repayment, or null if no amount was due
     */
    private Long payOutstandingReturningId(final long loanId, final String date) {
        final BigDecimal due = outstandingDueUpTo(loanId, date);
        if (due.signum() > 0) {
            scheduleBeforeLastPayment = "payment " + due + " on " + date + ":" + describeSchedule(getLoanDetails(loanId));
            return makeLoanRepayment(loanId, "repayment", date, due.doubleValue()).getResourceId();
        }
        return null;
    }

    private BigDecimal outstandingDueUpTo(final long loanId, final String date) {
        final LocalDate businessDate = LocalDate.parse(date, DATE_FORMAT);
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream() //
                .filter(period -> period.getPeriod() != null && period.getDueDate() != null && !period.getDueDate().isAfter(businessDate)) //
                .map(GetLoansLoanIdRepaymentPeriod::getTotalOutstandingForPeriod) //
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * The schedule principal is equal to the disbursed amount, and the principal outstanding is not negative.
     */
    private void assertScheduleMatchesDisbursed(final long loanId, final Double disbursed) {
        final GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        final BigDecimal principalDue = loan.getRepaymentSchedule().getPeriods().stream() //
                .filter(period -> period.getPeriod() != null) //
                .map(GetLoansLoanIdRepaymentPeriod::getPrincipalDue) //
                .filter(Objects::nonNull) //
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, BigDecimal.valueOf(disbursed).compareTo(principalDue),
                "The schedule principal must equal the disbursed amount " + disbursed + " but is " + principalDue);
        assertTrue(loan.getSummary().getPrincipalOutstanding().signum() >= 0,
                "The principal outstanding must not be negative, but is " + loan.getSummary().getPrincipalOutstanding() + "; schedule:"
                        + describeSchedule(loan) + "; before the last " + scheduleBeforeLastPayment);
    }

    /**
     * The paid and due principal and interest of each installment, for the failure messages.
     */
    private String describeSchedule(final GetLoansLoanIdResponse loan) {
        final StringBuilder description = new StringBuilder();
        loan.getRepaymentSchedule().getPeriods().stream() //
                .filter(period -> period.getPeriod() != null) //
                .forEach(period -> description.append(" [P").append(period.getPeriod()).append(' ').append(period.getDueDate())
                        .append(" principal ").append(period.getPrincipalPaid()).append('/').append(period.getPrincipalDue())
                        .append(" interest ").append(period.getInterestPaid()).append('/').append(period.getInterestDue()).append(']'));
        return description.toString();
    }
}
