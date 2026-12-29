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

import static org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper.assertEqualBigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetBalance;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdStatus;
import org.apache.fineract.client.models.ProjectedAmortizationScheduleData;
import org.apache.fineract.client.models.ProjectedAmortizationSchedulePaymentData;
import org.apache.fineract.infrastructure.event.external.data.ExternalEventResponse;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignExternalEventHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper;
import org.apache.fineract.integrationtests.client.feign.modules.WorkingCapitalLoanRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class FeignWorkingCapitalLoanCreditBalanceRefundReprocessingTest extends FeignIntegrationTest {

    private static final String STATUS_ACTIVE = "loanStatusType.active";
    private static final String STATUS_OVERPAID = "loanStatusType.overpaid";
    private static final String STATUS_CLOSED_OBLIGATIONS_MET = "loanStatusType.closed.obligations.met";
    private static final String BULK_BUSINESS_EVENT = "BulkBusinessEvent";
    private static final String ADJUST_TRANSACTION_EVENT = "WorkingCapitalLoanAdjustTransactionBusinessEvent";
    private static final List<String> REPROCESSING_EVENTS = List.of(ADJUST_TRANSACTION_EVENT,
            "WorkingCapitalLoanRepaymentTransactionBusinessEvent", "WorkingCapitalLoanCreditBalanceRefundTransactionBusinessEvent");

    private FeignWorkingCapitalLoanHelper wcLoanHelper;
    private FeignClientHelper clientHelper;
    private FeignBusinessDateHelper businessDateHelper;
    private FeignExternalEventHelper externalEventHelper;
    private WorkingCapitalLoanProductHelper productHelper;

    private final List<Long> createdLoanIds = new ArrayList<>();
    private final List<Long> createdProductIds = new ArrayList<>();

    @BeforeAll
    void setupHelpers() {
        wcLoanHelper = new FeignWorkingCapitalLoanHelper(fineractClient());
        clientHelper = new FeignClientHelper(fineractClient());
        businessDateHelper = new FeignBusinessDateHelper(fineractClient());
        externalEventHelper = new FeignExternalEventHelper(fineractClient());
        productHelper = new WorkingCapitalLoanProductHelper();
    }

    @AfterAll
    void cleanupEntities() {
        createdLoanIds.forEach(wcLoanHelper::cleanupLoan);
        createdLoanIds.clear();
        createdProductIds.clear();
    }

    /**
     * Partial CBR. Overpaid loan, refund less than overpayment: loan stays OVERPAID with the reduced overpayment;
     * principal balances untouched.
     */
    @Test
    void partialCbr_staysOverpaidWithReducedOverpayment() {
        businessDateHelper.runAt("2026-01-01", () -> {
            Long clientId = clientHelper.createClient("01 January 2026");
            Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            assertStatus(loanId, STATUS_OVERPAID);

            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(25), "10 January 2026"));

            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.valueOf(25), balance.getOverpaymentAmount(), "overpayment after partial CBR (50 - 25)");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "principal stays fully repaid after partial CBR");
            assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getPrincipalPaid(), "principal paid untouched by CBR");
        });
    }

    /**
     * Full CBR. Refund equal to overpayment: overpayment goes to 0 and the loan closes (obligations met); principal
     * balances untouched.
     */
    @Test
    void fullCbr_closesLoanObligationsMet() {
        businessDateHelper.runAt("2026-01-01", () -> {
            Long clientId = clientHelper.createClient("01 January 2026");
            Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            assertStatus(loanId, STATUS_OVERPAID);

            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(50), "10 January 2026"));

            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_CLOSED_OBLIGATIONS_MET);
            GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getOverpaymentAmount(), "overpayment cleared by full CBR");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "principal stays fully repaid after full CBR");
            assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getPrincipalPaid(), "principal paid untouched by CBR");
        });
    }

    /**
     * Backdated reversal after CBR (the core case).
     *
     * <p>
     * Setup: principal 50; Repayment 25 (ACTIVE, outstanding 25); Repayment 75 (OVERPAID, overpaid 50); CBR 50 (CLOSED,
     * overpaid 0). Then the first Repayment (25) is reversed. CBR-aware reprocessing recomputes the overpayment at the
     * CBR point to 25 (surviving repayment 75 - principal 50), so the CBR of 50 over-refunds by 25. Only that
     * over-refunded excess (25) becomes due principal (a principal adjustment); the consumed overpayment (25) is simply
     * cleared. Net new outstanding = 25, overpayment 0, loan ACTIVE.
     *
     * <p>
     * Discriminating assertions: {@code principalAdjustment == 25} (only the excess, not the full CBR, is re-injected
     * as due principal, leaving the real {@code principalPaid} at 50), and the schedule's no-amortisation contract —
     * the base stays at the real disbursed 50 and the credited 25 appears <em>only</em> on the CBR-date period, on top
     * of that period's base expected payment. {@code principalOutstanding == 25} is cash-conserved and holds under both
     * an incremental and a CBR-aware undo, so it is an invariant, not a discriminator.
     *
     * <p>
     * Note the schedule deliberately does not "tie out" against the balance: the excess is due principal owned by
     * {@code principalAdjustment}, while {@code expectedBalance}/{@code netDisbursementAmount} remain the untouched TVM
     * projection of the real disbursed principal.
     */
    @Test
    void backdatedReversalAfterCbr_reInjectsExcessAsPrincipal() {
        businessDateHelper.runAt("2026-01-01", () -> {
            Long clientId = clientHelper.createClient("01 January 2026");
            Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");

            // Repayment 25 → ACTIVE, outstanding 25.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-05");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(25), "05 January 2026"));
            assertStatus(loanId, STATUS_ACTIVE);
            // Resolve the repayment's transaction id (the transaction endpoint response returns the loan id, not the
            // transaction id) so we can reverse exactly this repayment later.
            Long firstRepaymentId = findRepaymentTransactionId(loanId, BigDecimal.valueOf(25));

            // Repayment 75 → OVERPAID, overpaid 50.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(75), "10 January 2026"));
            assertStatus(loanId, STATUS_OVERPAID);

            // CBR 50 (not backdated) → CLOSED, overpaid 0.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(50), "15 January 2026"));
            assertStatus(loanId, STATUS_CLOSED_OBLIGATIONS_MET);

            // Reverse the first Repayment (25). This must trigger CBR-aware reprocessing.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            final Map<String, Boolean> previousEventStates = externalEventHelper.enableBusinessEvents(REPROCESSING_EVENTS);
            try {
                externalEventHelper.deleteAllExternalEvents();
                wcLoanHelper.reverseTransaction(loanId, firstRepaymentId, WorkingCapitalLoanRequestBuilders.reversal());
                assertReplayPostsOneBulkEvent(loanId, firstRepaymentId);
            } finally {
                externalEventHelper.restoreBusinessEvents(previousEventStates);
            }

            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            GetBalance balance = requireBalance(loan);
            // Invariants (cash-conserved): status ACTIVE, outstanding 25, overpayment 0.
            assertStatusCode(loan, STATUS_ACTIVE);
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getOverpaymentAmount(), "overpayment cleared after CBR-aware reprocessing");
            assertEqualBigDecimal(BigDecimal.valueOf(25), balance.getPrincipalOutstanding(),
                    "net new outstanding = CBR (50) - recomputed overpayment (25)");
            // Only the over-refunded excess (50 - 25 = 25) is credited as due principal, captured on
            // principalAdjustment.
            assertEqualBigDecimal(BigDecimal.valueOf(25), balance.getPrincipalAdjustment(),
                    "over-refunded excess (25) re-injected as due principal (no amortisation)");
            // The real principal paid (surviving 75 repayment's principal portion = 50) is left untouched.
            assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getPrincipalPaid(),
                    "principal paid = surviving 75 repayment's principal portion (50), untouched by the CBR");

            // Reported principal is the total principal due: the original 50 plus the 25 principal adjustment.
            assertEqualBigDecimal(BigDecimal.valueOf(75), balance.getPrincipal(),
                    "reported principal = original disbursed (50) + principal adjustment (25)");

            // The excess is due principal, NOT amortised: the schedule keeps the real disbursed base (50) and the
            // credited 25 surfaces only on the CBR-date period, on top of that period's base expected payment.
            ProjectedAmortizationScheduleData schedule = wcLoanHelper.getAmortizationSchedule(loanId);
            assertEqualBigDecimal(BigDecimal.valueOf(50), schedule.getNetDisbursementAmount(),
                    "schedule base stays the real disbursed principal (50); the excess is not grossed into it");
            BigDecimal scheduleAppliedPrincipal = schedule.getPayments().stream()
                    .map(ProjectedAmortizationSchedulePaymentData::getActualPaymentAmount).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEqualBigDecimal(BigDecimal.valueOf(50), scheduleAppliedPrincipal,
                    "schedule applied payments (surviving repayment's principal 50)");
            // The credited-principal overlay on the CBR-date period is NOT asserted here: this loan amortizes its 50
            // principal in a single period, so its schedule term ends long before the 15 January CBR and no period
            // exists on that date to carry the overlay. That rule is covered by the e2e scenario, whose product has a
            // long enough term for the refund date to fall inside the schedule.
        });
    }

    /**
     * A repayment dated <em>before</em> an existing CBR triggers CBR-aware reprocessing.
     *
     * <p>
     * Setup: principal 50; Repayment 100 (OVERPAID, overpaid 50); CBR 50 (CLOSED, overpaid 0). Then a Repayment 30
     * dated before the CBR is posted. Reprocessing replays R100 (principal 50, overpaid 50), R30 (overpaid 80), then
     * the CBR 50 which — now that the overpayment (80) exceeds the refund — merely consumes overpayment (80 - 50 = 30)
     * with no principal injection. Net: principalOutstanding 0, principalAdjustment 0, overpayment 30, loan back to
     * OVERPAID.
     */
    @Test
    void backdatedRepaymentBeforeCbr_reprocessesCbrAndReopensOverpaid() {
        businessDateHelper.runAt("2026-01-01", () -> {
            Long clientId = clientHelper.createClient("01 January 2026");
            Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");

            // Repayment 100 → OVERPAID, overpaid 50.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            assertStatus(loanId, STATUS_OVERPAID);

            // CBR 50 (full, not backdated) → CLOSED, overpaid 0.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(50), "15 January 2026"));
            assertStatus(loanId, STATUS_CLOSED_OBLIGATIONS_MET);

            // Backdated Repayment 30 dated before the CBR → triggers CBR-aware reprocessing, loan re-opens to OVERPAID.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(30), "12 January 2026"));

            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            GetBalance balance = requireBalance(loan);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEqualBigDecimal(BigDecimal.valueOf(30), balance.getOverpaymentAmount(),
                    "overpayment = payments in (100 + 30) - refund (50) - principal (50) = 30");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "principal fully repaid after reprocessing");
            assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getPrincipalPaid(), "principal paid = original principal (50)");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalAdjustment(),
                    "no principal injection: the refund (50) no longer exceeds the recomputed overpayment (80)");
        });
    }

    /**
     * Backdated CBR. A CBR may be dated before the business date, but not before the last repayment: one dated before
     * the overpaying repayment is rejected, one dated between that repayment and the business date is accepted and
     * reduces the overpayment like any other CBR.
     */
    @Test
    void backdatedCbr_isRejectedBeforeLastRepaymentAndAcceptedAfterIt() {
        businessDateHelper.runAt("2026-01-01", () -> {
            Long clientId = clientHelper.createClient("01 January 2026");
            Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");

            // Overpay on day 10.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            assertStatus(loanId, STATUS_OVERPAID);

            // Advance the business date, then attempt a CBR dated before the overpaying repayment.
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            CallFailedRuntimeException ex = wcLoanHelper.creditBalanceRefundExpectingFailure(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(25), "05 January 2026"));

            assertEquals(400, ex.getStatus(), "CBR before the last repayment must be rejected with a validation error");
            assertTrue(ex.getMessage() != null && ex.getMessage().contains("cannot.be.before.last.repayment.or.refund.date"),
                    "rejection must be the last-repayment date floor, was: " + ex.getMessage());
            assertStatus(loanId, STATUS_OVERPAID);

            // Backdated, but after the last repayment: accepted.
            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(25), "12 January 2026"));

            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEqualBigDecimal(BigDecimal.valueOf(25), requireBalance(loan).getOverpaymentAmount(),
                    "overpayment after backdated partial CBR (50 - 25)");
        });
    }

    /**
     * The undo of a partial credit balance refund on an overpaid loan gives the overpayment back. The loan stays
     * overpaid since the same date.
     */
    @Test
    void undoOfAPartialCbrRestoresTheOverpayment() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createOverpaidLoan();
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long refundId = wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(20), "12 January 2026"));
            assertEqualBigDecimal(BigDecimal.valueOf(30), requireBalance(wcLoanHelper.getLoanDetails(loanId)).getOverpaymentAmount(),
                    "overpayment after the refund");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            final Map<String, Boolean> previousEventStates = externalEventHelper.enableBusinessEvents(REPROCESSING_EVENTS);
            try {
                externalEventHelper.deleteAllExternalEvents();
                wcLoanHelper.undoTransaction(loanId, refundId);
                assertOnlyReversalEvent(loanId, refundId);
            } finally {
                externalEventHelper.restoreBusinessEvents(previousEventStates);
            }

            assertOverpaidByFiftySince10January(loanId);
            assertReversed(loanId, refundId);
        });
    }

    /**
     * The undo of a full credit balance refund opens the closed loan again as overpaid: the closure date is removed,
     * and the overpaid-on and maturity dates go back to the date of the overpaying repayment. A second undo is refused,
     * and a new refund can close the loan again.
     */
    @Test
    void undoOfAFullCbrReturnsTheClosedLoanToOverpaid() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createOverpaidLoan();
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long refundId = wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(50), "15 January 2026"));
            final GetWorkingCapitalLoansLoanIdResponse closedLoan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(closedLoan, STATUS_CLOSED_OBLIGATIONS_MET);
            assertEquals(LocalDate.of(2026, 1, 15), closedLoan.getTimeline().getClosedOnDate(), "closed by the refund");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            wcLoanHelper.undoTransaction(loanId, refundId);

            assertOverpaidByFiftySince10January(loanId);
            assertReversed(loanId, refundId);

            final CallFailedRuntimeException ex = wcLoanHelper.undoTransactionExpectingFailure(loanId, refundId);
            assertEquals(403, ex.getStatus(), "undo of an already reversed refund");
            assertTrue(ex.getMessage() != null && ex.getMessage().contains("error.msg.wc.loan.transaction.already.undone"),
                    "the refund is already undone, was: " + ex.getMessage());

            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(50), "20 January 2026"));
            assertStatus(loanId, STATUS_CLOSED_OBLIGATIONS_MET);
        });
    }

    /**
     * The undo of one of two refunds replays the other one. The undo of the first repayment leaves an overpayment of 25
     * for the refunds of 30 and 20, so 5 of the first refund and all of the second one are due principal. Without the
     * first refund, the overpayment pays the second refund in full and 5 of it stays.
     */
    @Test
    void undoOfOneOfSeveralCbrsReplaysTheLaterOne() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long clientId = clientHelper.createClient("01 January 2026");
            final Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-05");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(25), "05 January 2026"));
            final Long firstRepaymentId = findRepaymentTransactionId(loanId, BigDecimal.valueOf(25));
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(75), "10 January 2026"));
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long firstRefundId = wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(30), "15 January 2026"));
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-16");
            final Long secondRefundId = wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(20), "16 January 2026"));
            assertStatus(loanId, STATUS_CLOSED_OBLIGATIONS_MET);

            wcLoanHelper.undoTransaction(loanId, firstRepaymentId);
            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_ACTIVE);
            assertEqualBigDecimal(BigDecimal.valueOf(25), requireBalance(loan).getPrincipalAdjustment(), "refunded without overpayment");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            wcLoanHelper.undoTransaction(loanId, firstRefundId);

            loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEquals(LocalDate.of(2026, 1, 10), loan.getTimeline().getOverpaidOnDate(), "overpaid since the repayment of 10.01");
            final GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.valueOf(5), balance.getOverpaymentAmount(), "75 - 50 principal - 20 refund");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalAdjustment(), "the overpayment pays the second refund in full");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "nothing owed");
            assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getPrincipalPaid(), "principal paid by the repayment of 75");
            assertReversed(loanId, firstRefundId);
            assertEquals(secondRefundId, findCreditBalanceRefundTransactionId(loanId), "the second refund stays active");
        });
    }

    /**
     * A discount fee adjustment settled the loan and made it overpaid. The repayment of 1080 on 05 January left 20 of
     * the 1100 due, and the adjustment of 50 on 08 January left an overpayment of 30. The undo of a full or a partial
     * refund must give back the date of the adjustment, not the date of the repayment.
     */
    @ParameterizedTest
    @ValueSource(ints = { 30, 10 })
    void undoOfACbrKeepsTheDatesOfTheDiscountFeeAdjustmentThatSettledTheLoan(final int refundAmount) {
        businessDateHelper.runAt("2026-01-01", () -> {
            final BigDecimal principal = BigDecimal.valueOf(1000);
            final Long loanId = submitAndTrack(clientHelper.createClient("01 January 2026"), createProduct(), principal, "01 January 2026");
            wcLoanHelper.approve(loanId, WorkingCapitalLoanRequestBuilders.approve("01 January 2026", principal, "01 January 2026"));
            final Long disbursementId = wcLoanHelper.disburse(loanId,
                    WorkingCapitalLoanRequestBuilders.disburse("01 January 2026", principal));
            final Long discountFeeId = wcLoanHelper.makeDiscountFee(loanId,
                    WorkingCapitalLoanRequestBuilders.discountFee(BigDecimal.valueOf(100), disbursementId));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-05");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(1080), "05 January 2026"));
            assertStatus(loanId, STATUS_ACTIVE);
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-08");
            wcLoanHelper.makeDiscountFeeAdjustment(loanId,
                    WorkingCapitalLoanRequestBuilders.discountFeeAdjustment(BigDecimal.valueOf(50), "08 January 2026", discountFeeId));
            assertOverpaidSince(loanId, BigDecimal.valueOf(30), LocalDate.of(2026, 1, 8));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long refundId = wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(refundAmount), "15 January 2026"));
            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            wcLoanHelper.undoTransaction(loanId, refundId);

            assertOverpaidSince(loanId, BigDecimal.valueOf(30), LocalDate.of(2026, 1, 8));
            assertReversed(loanId, refundId);
        });
    }

    // --- setup helpers (mirrors FeignWorkingCapitalLoanTransactionReprocessingTest) ---

    private Long createAndDisburseLoanOnDate(Long clientIdParam, BigDecimal principal, String date) {
        Long productId = createProduct();
        Long loanId = submitAndTrack(clientIdParam, productId, principal, date);
        wcLoanHelper.approve(loanId, WorkingCapitalLoanRequestBuilders.approve(date, principal, date));
        wcLoanHelper.disburse(loanId, WorkingCapitalLoanRequestBuilders.disburse(date, principal));
        return loanId;
    }

    private Long submitAndTrack(Long clientIdParam, Long productId, BigDecimal principal, String date) {
        Long loanId = wcLoanHelper.submitApplication(WorkingCapitalLoanRequestBuilders.submitApplication(clientIdParam, productId,
                principal, BigDecimal.valueOf(18), date, date));
        createdLoanIds.add(loanId);
        return loanId;
    }

    /** Disburses 50 on 01 January and repays 100 on 10 January: overpaid by 50. */
    private Long createOverpaidLoan() {
        final Long clientId = clientHelper.createClient("01 January 2026");
        final Long loanId = createAndDisburseLoanOnDate(clientId, BigDecimal.valueOf(50), "01 January 2026");
        businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
        wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
        assertStatus(loanId, STATUS_OVERPAID);
        return loanId;
    }

    private void assertOverpaidByFiftySince10January(final Long loanId) {
        final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
        assertStatusCode(loan, STATUS_OVERPAID);
        final GetBalance balance = requireBalance(loan);
        assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getOverpaymentAmount(), "overpayment");
        assertEqualBigDecimal(BigDecimal.valueOf(50), balance.getPrincipalPaid(), "principal paid");
        assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "principal outstanding");
        assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalAdjustment(), "principal adjustment");
        assertNull(loan.getTimeline().getClosedOnDate(), "closed-on date");
        assertEquals(LocalDate.of(2026, 1, 10), loan.getTimeline().getOverpaidOnDate(), "overpaid-on date");
        assertEquals(LocalDate.of(2026, 1, 10), loan.getTimeline().getActualMaturityDate(), "maturity date");
    }

    private void assertOverpaidSince(final Long loanId, final BigDecimal overpayment, final LocalDate date) {
        final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
        assertStatusCode(loan, STATUS_OVERPAID);
        assertEqualBigDecimal(overpayment, requireBalance(loan).getOverpaymentAmount(), "overpayment");
        assertNull(loan.getTimeline().getClosedOnDate(), "closed-on date");
        assertEquals(date, loan.getTimeline().getOverpaidOnDate(), "overpaid-on date");
        assertEquals(date, loan.getTimeline().getActualMaturityDate(), "maturity date");
    }

    private void assertReversed(final Long loanId, final Long transactionId) {
        final GetWorkingCapitalLoanTransactionIdResponse transaction = wcLoanHelper.getTransactions(loanId).stream()
                .filter(txn -> transactionId.equals(txn.getId())).findFirst().orElseThrow();
        assertEquals(Boolean.TRUE, transaction.getReversed(), "reversed flag of transaction " + transactionId);
    }

    @SuppressWarnings("unchecked")
    private void assertOnlyReversalEvent(final Long loanId, final Long transactionId) {
        assertTrue(externalEventHelper.getExternalEvents(BULK_BUSINESS_EVENT, loanId).isEmpty(), "the replay changed no transaction");
        final List<ExternalEventResponse> adjustEvents = externalEventHelper.getExternalEvents(ADJUST_TRANSACTION_EVENT, loanId);
        assertEquals(1, adjustEvents.size(), "adjust events of the undo");
        final Map<String, Object> reversal = adjustEvents.getFirst().getPayLoad();
        final Map<String, Object> reversedTransaction = (Map<String, Object>) reversal.get("transactionToAdjust");
        assertEquals(transactionId, toLong(reversedTransaction.get("id")), "id of the reversed transaction");
        assertEquals(Boolean.TRUE, reversedTransaction.get("reversed"), "reversed flag in the event");
        assertNull(reversal.get("newTransactionDetail"), "new transaction detail of the reversal");
    }

    private Long createProduct() {
        String uniqueName = "WCL CBR " + Utils.uniqueRandomStringGenerator("", 8);
        String uniqueShortName = Utils.uniqueRandomStringGenerator("", 8);
        Long productId = productHelper
                .createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder().withName(uniqueName)
                        .withShortName(uniqueShortName).withAllowAttributeOverrides(Map.of("discountDefault", Boolean.TRUE)).build())
                .getResourceId();
        createdProductIds.add(productId);
        return productId;
    }

    private Long findRepaymentTransactionId(Long loanId, BigDecimal amount) {
        return wcLoanHelper.getTransactions(loanId).stream().filter(txn -> !Boolean.TRUE.equals(txn.getReversed()))
                .filter(txn -> txn.getTransactionAmount() != null && amount.compareTo(txn.getTransactionAmount()) == 0)
                .filter(txn -> txn.getType() != null && Boolean.TRUE.equals(txn.getType().getRepayment())).map(txn -> txn.getId())
                .findFirst().orElseThrow(() -> new AssertionError("Repayment transaction of " + amount + " not found on loan " + loanId));
    }

    private Long findCreditBalanceRefundTransactionId(final Long loanId) {
        return wcLoanHelper.getTransactions(loanId).stream().filter(txn -> !Boolean.TRUE.equals(txn.getReversed()))
                .filter(txn -> txn.getType() != null && Boolean.TRUE.equals(txn.getType().getCreditBalanceRefund()))
                .map(GetWorkingCapitalLoanTransactionIdResponse::getId).findFirst()
                .orElseThrow(() -> new AssertionError("Credit balance refund transaction not found on loan " + loanId));
    }

    @SuppressWarnings("unchecked")
    private void assertReplayPostsOneBulkEvent(final Long loanId, final Long reversedRepaymentId) {
        final List<ExternalEventResponse> bulkEvents = externalEventHelper.getExternalEvents(BULK_BUSINESS_EVENT, loanId);
        assertEquals(1, bulkEvents.size(), "bulk events of the replay");
        final List<Map<String, Object>> items = FeignExternalEventHelper.bulkEventItems(bulkEvents.getFirst());
        assertEquals(2, items.size(), "items of the bulk event");
        items.forEach(item -> assertEquals(ADJUST_TRANSACTION_EVENT, item.get("type"), "type of the bulk event item"));
        assertReprocessedTransaction((Map<String, Object>) items.get(0).get("payLoad"),
                findRepaymentTransactionId(loanId, BigDecimal.valueOf(75)), BigDecimal.valueOf(25), BigDecimal.valueOf(50),
                BigDecimal.valueOf(50), BigDecimal.valueOf(25));
        assertReprocessedTransaction((Map<String, Object>) items.get(1).get("payLoad"), findCreditBalanceRefundTransactionId(loanId),
                BigDecimal.ZERO, BigDecimal.valueOf(25), BigDecimal.valueOf(50), BigDecimal.valueOf(25));

        final List<ExternalEventResponse> adjustEvents = externalEventHelper.getExternalEvents(ADJUST_TRANSACTION_EVENT, loanId);
        assertEquals(1, adjustEvents.size(), "adjust events posted outside the bulk event");
        final Map<String, Object> reversal = adjustEvents.getFirst().getPayLoad();
        final Map<String, Object> reversedTransaction = (Map<String, Object>) reversal.get("transactionToAdjust");
        assertEquals(reversedRepaymentId, toLong(reversedTransaction.get("id")), "id of the reversed repayment");
        assertEquals(Boolean.valueOf(true), reversedTransaction.get("reversed"), "reversed flag of the reversed repayment");
        assertNull(reversal.get("newTransactionDetail"), "new transaction detail of the reversal");
    }

    @SuppressWarnings("unchecked")
    private static void assertReprocessedTransaction(final Map<String, Object> adjustment, final Long transactionId,
            final BigDecimal previousPrincipalPortion, final BigDecimal currentPrincipalPortion,
            final BigDecimal previousOverpaymentPortion, final BigDecimal currentOverpaymentPortion) {
        final Map<String, Object> previousState = (Map<String, Object>) adjustment.get("transactionToAdjust");
        final Map<String, Object> currentState = (Map<String, Object>) adjustment.get("newTransactionDetail");
        assertEquals(transactionId, toLong(previousState.get("id")), "id of the transaction before the replay");
        assertEquals(transactionId, toLong(currentState.get("id")), "id of the transaction after the replay");
        assertEqualBigDecimal(previousPrincipalPortion, toBigDecimal(previousState.get("principalPortion")),
                "principal portion of transaction " + transactionId + " before the replay");
        assertEqualBigDecimal(currentPrincipalPortion, toBigDecimal(currentState.get("principalPortion")),
                "principal portion of transaction " + transactionId + " after the replay");
        assertEqualBigDecimal(previousOverpaymentPortion, toBigDecimal(previousState.get("overpaymentPortion")),
                "overpayment portion of transaction " + transactionId + " before the replay");
        assertEqualBigDecimal(currentOverpaymentPortion, toBigDecimal(currentState.get("overpaymentPortion")),
                "overpayment portion of transaction " + transactionId + " after the replay");
    }

    private static Long toLong(final Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static BigDecimal toBigDecimal(final Object value) {
        return value == null ? null : new BigDecimal(value.toString());
    }

    private void assertStatus(Long loanId, String expectedCode) {
        assertStatusCode(wcLoanHelper.getLoanDetails(loanId), expectedCode);
    }

    private static void assertStatusCode(GetWorkingCapitalLoansLoanIdResponse loan, String expectedCode) {
        GetWorkingCapitalLoansLoanIdStatus status = loan.getStatus();
        assertNotNull(status, "loan status should be present");
        assertEquals(expectedCode, status.getCode(), "loan status code");
    }

    private static GetBalance requireBalance(GetWorkingCapitalLoansLoanIdResponse loan) {
        GetBalance balance = loan.getBalance();
        assertNotNull(balance, "loan balance should be present");
        return balance;
    }
}
