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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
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
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ExecuteWorkingCapitalLoanTransactionCommandRequest;
import org.apache.fineract.client.models.ExecuteWorkingCapitalLoanTransactionCommandResponse;
import org.apache.fineract.client.models.GetBalance;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionRelationData;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdStatus;
import org.apache.fineract.client.models.PostWorkingCapitalLoanTransactionsRequest;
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

/**
 * Chargeback of a repayment on a working capital loan (PRINCIPAL_ONLY): the principal is owed again, an overpayment
 * that a backdated repayment makes before the chargeback pays the chargeback back first, a paid off loan does not
 * accept a chargeback, and undo restores the state before it.
 */
public class FeignWorkingCapitalLoanChargebackTest extends FeignIntegrationTest {

    private static final String STATUS_ACTIVE = "loanStatusType.active";
    private static final String STATUS_CLOSED_WRITTEN_OFF = "loanStatusType.closed.written.off";
    private static final String STATUS_OVERPAID = "loanStatusType.overpaid";
    private static final String STATUS_CLOSED_OBLIGATIONS_MET = "loanStatusType.closed.obligations.met";
    private static final String CHARGEBACK_TYPE_CODE = "loanTransactionType.chargeback";
    private static final String CHARGEBACK_EVENT = "WorkingCapitalLoanChargebackTransactionBusinessEvent";

    private FeignWorkingCapitalLoanHelper wcLoanHelper;
    private FeignClientHelper clientHelper;
    private FeignBusinessDateHelper businessDateHelper;
    private FeignExternalEventHelper externalEventHelper;
    private WorkingCapitalLoanProductHelper productHelper;

    private final List<Long> createdLoanIds = new ArrayList<>();

    @BeforeAll
    void setupChargebackHelpers() {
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
    }

    @Test
    void chargebackOnActiveLoanMakesThePrincipalOwedAgain() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(400), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(400));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Map<String, Boolean> previousEventStates = externalEventHelper.enableBusinessEvents(List.of(CHARGEBACK_EVENT));
            final Long chargebackId;
            try {
                externalEventHelper.deleteAllExternalEvents();
                chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                        WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(150)));
                final List<ExternalEventResponse> events = externalEventHelper.getExternalEvents(CHARGEBACK_EVENT, loanId);
                assertEquals(1, events.size(), "chargeback events");
            } finally {
                externalEventHelper.restoreBusinessEvents(previousEventStates);
            }

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_ACTIVE);
            final GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.valueOf(150), balance.getPrincipalChargedBack(), "principal charged back");
            assertEqualBigDecimal(BigDecimal.valueOf(400), balance.getPrincipalPaid(), "principal paid stays as it was");
            assertEqualBigDecimal(BigDecimal.valueOf(750), balance.getPrincipalOutstanding(), "1000 - 400 + 150");

            final GetWorkingCapitalLoanTransactionIdResponse chargeback = wcLoanHelper.getTransaction(loanId, chargebackId);
            assertEquals(CHARGEBACK_TYPE_CODE, chargeback.getType().getCode(), "type of the chargeback");
            assertEquals("2026-01-15", String.valueOf(chargeback.getTransactionDate()), "a chargeback is booked on the business date");
            assertEqualBigDecimal(BigDecimal.valueOf(150), chargeback.getPrincipalPortion(), "principal portion of the chargeback");
            assertEqualBigDecimal(BigDecimal.ZERO, chargeback.getOverpaymentPortion(), "overpayment portion of the chargeback");
            assertNotNull(chargeback.getTransactionRelations(), "relations of the chargeback");
            assertEquals(1, chargeback.getTransactionRelations().size(), "relations of the chargeback");
            final GetWorkingCapitalLoanTransactionRelationData relation = chargeback.getTransactionRelations().getFirst();
            assertEquals("CHARGEBACK", relation.getRelationType(), "relation type");
            assertEquals(chargebackId, relation.getFromLoanTransaction(), "relation from the chargeback");
            assertEquals(repaymentId, relation.getToLoanTransaction(), "relation to the charged-back repayment");

            // The transaction list loads the relations of the whole page at once: only the chargeback has one
            for (final GetWorkingCapitalLoanTransactionIdResponse txn : wcLoanHelper.getTransactions(loanId)) {
                final List<GetWorkingCapitalLoanTransactionRelationData> relations = txn.getTransactionRelations() == null ? List.of()
                        : txn.getTransactionRelations();
                if (chargebackId.equals(txn.getId())) {
                    assertEquals(1, relations.size(), "relations of the chargeback in the transaction list");
                    assertEquals(repaymentId, relations.getFirst().getToLoanTransaction(), "relation in the transaction list");
                    assertEqualBigDecimal(BigDecimal.valueOf(400), relations.getFirst().getAmount(),
                            "amount of the charged-back repayment");
                } else {
                    assertTrue(relations.isEmpty(), "no relations on transaction " + txn.getId());
                }
            }
        });
    }

    @Test
    void overpaymentPaysTheChargebackBackFirstAndUndoRestoresIt() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(30), "12 January 2026"));

            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_ACTIVE);
            GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getOverpaymentAmount(), "overpayment used up by the chargeback");
            assertEqualBigDecimal(BigDecimal.valueOf(10), balance.getPrincipalChargedBack(), "30 - 20 overpayment");
            assertEqualBigDecimal(BigDecimal.valueOf(10), balance.getPrincipalOutstanding(), "principal owed again");
            final GetWorkingCapitalLoanTransactionIdResponse chargeback = wcLoanHelper.getTransaction(loanId, chargebackId);
            assertEqualBigDecimal(BigDecimal.valueOf(10), chargeback.getPrincipalPortion(), "principal portion of the chargeback");
            assertEqualBigDecimal(BigDecimal.valueOf(20), chargeback.getOverpaymentPortion(), "overpayment portion of the chargeback");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-16");
            wcLoanHelper.undoTransaction(loanId, chargebackId);

            loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.valueOf(20), balance.getOverpaymentAmount(), "overpayment back after the undo");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalChargedBack(), "nothing charged back after the undo");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "nothing owed after the undo");
            assertTrue(Boolean.TRUE.equals(wcLoanHelper.getTransaction(loanId, chargebackId).getReversed()), "chargeback reversed");
            assertEquals(LocalDate.of(2026, 1, 12), loan.getTimeline().getOverpaidOnDate(), "overpaid since the overpaying repayment");
        });
    }

    @Test
    void sameDayUndoOfAChargebackRestoresTheOverpaidOnDate() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(30), "12 January 2026"));
            GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_ACTIVE);
            assertNull(loan.getTimeline().getOverpaidOnDate(), "not overpaid while the chargeback stands");

            wcLoanHelper.undoTransaction(loanId, chargebackId);

            loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEquals(LocalDate.of(2026, 1, 12), loan.getTimeline().getOverpaidOnDate(),
                    "overpaid since the overpaying repayment, not since the undo");
        });
    }

    @Test
    void undoOfAChargebackKeepsTheOverpaidOnDateOfTheLatestOverpayment() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(10)));
            assertStatus(loanId, STATUS_ACTIVE);

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-20");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(30), "20 January 2026"));
            assertEquals(LocalDate.of(2026, 1, 20), wcLoanHelper.getLoanDetails(loanId).getTimeline().getOverpaidOnDate(),
                    "overpaid since the repayment of 20.01");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-22");
            wcLoanHelper.undoTransaction(loanId, chargebackId);

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEqualBigDecimal(BigDecimal.valueOf(20), requireBalance(loan).getOverpaymentAmount(), "10 + the 10 charged back");
            assertEquals(LocalDate.of(2026, 1, 20), loan.getTimeline().getOverpaidOnDate(),
                    "still overpaid since the repayment of 20.01, because the loan was not paid off before it");
        });
    }

    @Test
    void undoOfAnEarlierChargebackMovesTheOverpaidOnDateBack() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));
            assertStatus(loanId, STATUS_ACTIVE);

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-16");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(20), "16 January 2026"));
            assertStatus(loanId, STATUS_ACTIVE);

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-18");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(50), "18 January 2026"));
            assertEquals(LocalDate.of(2026, 1, 18), wcLoanHelper.getLoanDetails(loanId).getTimeline().getOverpaidOnDate(),
                    "overpaid since the repayment of 18.01");

            wcLoanHelper.undoTransaction(loanId, chargebackId);

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEqualBigDecimal(BigDecimal.valueOf(60), requireBalance(loan).getOverpaymentAmount(), "30 + the 30 charged back");
            assertEquals(LocalDate.of(2026, 1, 16), loan.getTimeline().getOverpaidOnDate(),
                    "without the chargeback, the loan is overpaid since the repayment of 16.01");
        });
    }

    @Test
    void undoOfAChargebackAfterARefundMovesTheOverpaidOnDateBackToTheOverpaymentBeforeTheRefund() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-11");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(20)));
            assertStatus(loanId, STATUS_ACTIVE);

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-12");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(80), "12 January 2026"));
            assertEquals(LocalDate.of(2026, 1, 12), wcLoanHelper.getLoanDetails(loanId).getTimeline().getOverpaidOnDate(),
                    "overpaid since the repayment of 12.01");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-13");
            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(50), "13 January 2026"));
            assertStatus(loanId, STATUS_CLOSED_OBLIGATIONS_MET);

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-14");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(30), "14 January 2026"));
            assertEquals(LocalDate.of(2026, 1, 14), wcLoanHelper.getLoanDetails(loanId).getTimeline().getOverpaidOnDate(),
                    "overpaid again since the repayment of 14.01");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-16");
            wcLoanHelper.undoTransaction(loanId, chargebackId);

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEqualBigDecimal(BigDecimal.valueOf(50), requireBalance(loan).getOverpaymentAmount(), "30 + the 20 charged back");
            assertEquals(LocalDate.of(2026, 1, 12), loan.getTimeline().getOverpaidOnDate(),
                    "without the chargeback, the refund did not return all of the overpayment of 12.01");
        });
    }

    @Test
    void sameDayUndoOfAChargebackAfterASameDayRepaymentMovesTheOverpaidOnDateBack() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));
            assertStatus(loanId, STATUS_ACTIVE);
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(20), "12 January 2026"));
            assertStatus(loanId, STATUS_ACTIVE);
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(50), "15 January 2026"));
            assertEquals(LocalDate.of(2026, 1, 15), wcLoanHelper.getLoanDetails(loanId).getTimeline().getOverpaidOnDate(),
                    "overpaid since the repayment of 15.01");

            wcLoanHelper.undoTransaction(loanId, chargebackId);

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            assertEqualBigDecimal(BigDecimal.valueOf(60), requireBalance(loan).getOverpaymentAmount(), "30 + the 30 charged back");
            assertEquals(LocalDate.of(2026, 1, 12), loan.getTimeline().getOverpaidOnDate(),
                    "without the chargeback, the loan is overpaid since the repayment of 12.01");
        });
    }

    @Test
    void chargebackIsRejectedOnAPaidOffLoan() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long closedLoanId = createAndDisburseLoan(BigDecimal.valueOf(50));
            final Long overpaidLoanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(closedLoanId,
                    WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(50), "10 January 2026"));
            wcLoanHelper.makeRepayment(overpaidLoanId,
                    WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));

            // The payoff date, and a later date
            for (final String businessDate : List.of("2026-01-10", "2026-01-15")) {
                businessDateHelper.updateBusinessDate("BUSINESS_DATE", businessDate);
                assertChargebackRejected(closedLoanId, findRepaymentId(closedLoanId, BigDecimal.valueOf(50)),
                        STATUS_CLOSED_OBLIGATIONS_MET);
                assertChargebackRejected(overpaidLoanId, findRepaymentId(overpaidLoanId, BigDecimal.valueOf(100)), STATUS_OVERPAID);
            }
        });
    }

    @Test
    void chargebacksOfARepaymentCannotExceedIt() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(100));

            wcLoanHelper.chargeback(loanId, repaymentId, WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(60)));

            final CallFailedRuntimeException ex = wcLoanHelper.chargebackExpectingFailure(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(41)));
            assertEquals(400, ex.getStatus(), "a chargeback above what is left of the repayment");
            assertTrue(FeignWorkingCapitalLoanHelper.errorCodesOf(ex).stream()
                    .anyMatch(code -> code.endsWith("chargeback.amount.exceeds.transaction.amount")), ex.getMessage());

            wcLoanHelper.chargeback(loanId, repaymentId, WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(40)));
            assertEqualBigDecimal(BigDecimal.valueOf(100), requireBalance(wcLoanHelper.getLoanDetails(loanId)).getPrincipalChargedBack(),
                    "both chargebacks together");
        });
    }

    /**
     * A repayment after the chargeback makes its undo replay the transactions: without the chargeback, that repayment
     * pays less principal and the rest of it becomes overpayment.
     */
    @Test
    void undoOfAChargebackBeforeALaterRepaymentReplaysIt() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(40));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-16");
            final Long laterRepaymentId = wcLoanHelper.makeRepayment(loanId,
                    WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(40), "16 January 2026"));
            assertStatus(loanId, STATUS_CLOSED_OBLIGATIONS_MET);
            assertEqualBigDecimal(BigDecimal.valueOf(40), wcLoanHelper.getTransaction(loanId, laterRepaymentId).getPrincipalPortion(),
                    "the later repayment pays the 10 left and the 30 charged back");

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-17");
            wcLoanHelper.undoTransaction(loanId, chargebackId);

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_OVERPAID);
            final GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalChargedBack(), "nothing charged back after the undo");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalOutstanding(), "nothing owed after the undo");
            assertEqualBigDecimal(BigDecimal.valueOf(30), balance.getOverpaymentAmount(), "40 + 40 - 50");
            final GetWorkingCapitalLoanTransactionIdResponse laterRepayment = wcLoanHelper.getTransaction(loanId, laterRepaymentId);
            assertEqualBigDecimal(BigDecimal.valueOf(10), laterRepayment.getPrincipalPortion(), "the replayed repayment pays the 10 left");
            assertEqualBigDecimal(BigDecimal.valueOf(30), laterRepayment.getOverpaymentPortion(),
                    "the rest of the replayed repayment is overpayment");
            assertTrue(Boolean.TRUE.equals(wcLoanHelper.getTransaction(loanId, chargebackId).getReversed()), "chargeback reversed");
        });
    }

    @Test
    void chargedBackRepaymentCannotBeAdjustedUntilTheChargebackIsUndone() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(100));
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));

            for (final String command : List.of("adjust", "adjustByDelta")) {
                final CallFailedRuntimeException ex = fail(() -> fineractClient().workingCapitalLoanTransactions()
                        .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, repaymentId, command,
                                new ExecuteWorkingCapitalLoanTransactionCommandRequest().transactionAmount(BigDecimal.valueOf(80))
                                        .transactionDate("10 January 2026").locale("en").dateFormat("dd MMMM yyyy")));
                assertEquals(403, ex.getStatus(), command + " of a charged-back repayment");
                assertEquals(List.of("error.msg.wc.loan.transaction.has.active.chargeback"), FeignWorkingCapitalLoanHelper.errorCodesOf(ex),
                        command);
            }

            wcLoanHelper.undoTransaction(loanId, chargebackId);
            ok(() -> fineractClient().workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                    loanId, repaymentId, "adjust",
                    new ExecuteWorkingCapitalLoanTransactionCommandRequest().transactionAmount(BigDecimal.valueOf(80))
                            .transactionDate("10 January 2026").locale("en").dateFormat("dd MMMM yyyy")));
            assertEqualBigDecimal(BigDecimal.valueOf(920), requireBalance(wcLoanHelper.getLoanDetails(loanId)).getPrincipalOutstanding(),
                    "the repayment adjusted to 80 once the chargeback is undone");
        });
    }

    @Test
    void chargebackIsRejectedOnAWrittenOffLoan() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(100));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            ok(() -> fineractClient().workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(loanId, "writeOff",
                    new PostWorkingCapitalLoanTransactionsRequest().transactionDate("15 January 2026").locale("en")
                            .dateFormat("dd MMMM yyyy")));

            assertChargebackRejected(loanId, repaymentId, STATUS_CLOSED_WRITTEN_OFF);
        });
    }

    @Test
    void chargebackIsOnlyTakenAgainstARepayment() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000));
            final Long disbursementId = wcLoanHelper.getTransactions(loanId).stream()
                    .filter(txn -> "loanTransactionType.disbursement".equals(txn.getType().getCode()))
                    .map(GetWorkingCapitalLoanTransactionIdResponse::getId).findFirst().orElseThrow();

            final CallFailedRuntimeException ex = wcLoanHelper.chargebackExpectingFailure(loanId, disbursementId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(10)));
            assertEquals(403, ex.getStatus(), "a chargeback of a disbursement");
            assertEquals(List.of("error.msg.wc.loan.chargeback.transaction.type.not.supported"),
                    FeignWorkingCapitalLoanHelper.errorCodesOf(ex));
        });
    }

    @Test
    void chargedBackRepaymentCannotBeUndoneUntilTheChargebackIs() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(100), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(100));
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));

            final CallFailedRuntimeException ex = wcLoanHelper.undoTransactionExpectingFailure(loanId, repaymentId);
            assertEquals(403, ex.getStatus(), "undo of a charged-back repayment");
            assertEquals(List.of("error.msg.wc.loan.transaction.has.active.chargeback"), FeignWorkingCapitalLoanHelper.errorCodesOf(ex));

            wcLoanHelper.undoTransaction(loanId, chargebackId);
            wcLoanHelper.undoTransaction(loanId, repaymentId);

            final GetBalance balance = requireBalance(wcLoanHelper.getLoanDetails(loanId));
            assertEqualBigDecimal(BigDecimal.valueOf(1000), balance.getPrincipalOutstanding(), "both undone");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalChargedBack(), "nothing charged back");
        });
    }

    /**
     * A repayment slotted in before a chargeback creates overpayment in front of it, so the replay moves the chargeback
     * onto that overpayment: no principal is owed again any more.
     */
    @Test
    void backdatedRepaymentBeforeAChargebackReplaysIt() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(80));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(50), "10 January 2026"));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(50));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final Long chargebackId = wcLoanHelper.chargeback(loanId, repaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(30)));
            assertStatus(loanId, STATUS_ACTIVE);

            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(60), "12 January 2026"));

            final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
            assertStatusCode(loan, STATUS_CLOSED_OBLIGATIONS_MET);
            final GetBalance balance = requireBalance(loan);
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPrincipalChargedBack(), "the chargeback is paid back by the overpayment");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getOverpaymentAmount(), "overpayment used up by the chargeback");
            final GetWorkingCapitalLoanTransactionIdResponse chargeback = wcLoanHelper.getTransaction(loanId, chargebackId);
            assertEqualBigDecimal(BigDecimal.ZERO, chargeback.getPrincipalPortion(), "principal portion after the replay");
            assertEqualBigDecimal(BigDecimal.valueOf(30), chargeback.getOverpaymentPortion(), "overpayment portion after the replay");
        });
    }

    @Test
    void chargebackResolvesTheLoanAndTheRepaymentByExternalId() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final String loanExternalId = Utils.randomStringGenerator("wc-cb-loan-", 12);
            final String repaymentExternalId = Utils.randomStringGenerator("wc-cb-repayment-", 12);
            final Long loanId = createAndDisburseLoan(BigDecimal.valueOf(1000), loanExternalId);
            final Long otherLoanId = createAndDisburseLoan(BigDecimal.valueOf(1000));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(600), "10 January 2026")
                    .externalId(repaymentExternalId));
            final Long repaymentId = findRepaymentId(loanId, BigDecimal.valueOf(600));
            wcLoanHelper.makeRepayment(otherLoanId,
                    WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(500), "10 January 2026"));
            final Long otherLoanRepaymentId = findRepaymentId(otherLoanId, BigDecimal.valueOf(500));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final List<ExecuteWorkingCapitalLoanTransactionCommandResponse> responses = List.of(
                    ok(() -> fineractClient().workingCapitalLoanTransactions()
                            .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionExternalId(loanId, repaymentExternalId,
                                    "chargeback", WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(100)))),
                    ok(() -> fineractClient().workingCapitalLoanTransactions()
                            .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionId(loanExternalId, repaymentId,
                                    "chargeback", WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(100)))),
                    ok(() -> fineractClient().workingCapitalLoanTransactions()
                            .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionExternalId(loanExternalId,
                                    repaymentExternalId, "chargeback",
                                    WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(100)))));

            for (final ExecuteWorkingCapitalLoanTransactionCommandResponse response : responses) {
                assertEquals(loanId, response.getLoanId(), "loan of the chargeback");
                assertEquals(repaymentId, response.getSubResourceId(), "the charged back repayment");
                final GetWorkingCapitalLoanTransactionIdResponse chargeback = wcLoanHelper.getTransaction(loanId, response.getResourceId());
                assertEquals(CHARGEBACK_TYPE_CODE, chargeback.getType().getCode(), "type of the chargeback");
                assertEqualBigDecimal(BigDecimal.valueOf(100), chargeback.getTransactionAmount(), "amount of the chargeback");
                assertEquals(repaymentId, chargeback.getTransactionRelations().getFirst().getToLoanTransaction(),
                        "relation to the charged back repayment");
            }
            final GetBalance balance = requireBalance(wcLoanHelper.getLoanDetails(loanId));
            assertEqualBigDecimal(BigDecimal.valueOf(300), balance.getPrincipalChargedBack(), "three chargebacks of 100");

            final CallFailedRuntimeException unknownExternalId = fail(() -> fineractClient().workingCapitalLoanTransactions()
                    .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionExternalId(loanExternalId,
                            Utils.randomStringGenerator("wc-cb-unknown-", 12), "chargeback",
                            WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(10))));
            assertEquals(404, unknownExternalId.getStatus(), "a transaction external id the loan does not have");
            final CallFailedRuntimeException repaymentOfAnotherLoan = fail(() -> fineractClient().workingCapitalLoanTransactions()
                    .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionId(loanExternalId, otherLoanRepaymentId,
                            "chargeback", WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(10))));
            assertEquals(404, repaymentOfAnotherLoan.getStatus(), "a repayment of another loan");
            assertEqualBigDecimal(BigDecimal.ZERO, requireBalance(wcLoanHelper.getLoanDetails(otherLoanId)).getPrincipalChargedBack(),
                    "the other loan is not charged back");
        });
    }

    private Long createAndDisburseLoan(final BigDecimal principal) {
        return createAndDisburseLoan(principal, null);
    }

    private Long createAndDisburseLoan(final BigDecimal principal, final String externalId) {
        final String date = "01 January 2026";
        final Long clientId = clientHelper.createClient(date);
        final Long productId = productHelper.createWorkingCapitalLoanProduct(
                new WorkingCapitalLoanProductTestBuilder().withName("WCL CB " + Utils.uniqueRandomStringGenerator("", 8))
                        .withShortName(Utils.uniqueRandomStringGenerator("", 4)).build())
                .getResourceId();
        final Long loanId = wcLoanHelper.submitApplication(WorkingCapitalLoanRequestBuilders
                .submitApplication(clientId, productId, principal, BigDecimal.valueOf(18), date, date).externalId(externalId));
        createdLoanIds.add(loanId);
        wcLoanHelper.approve(loanId, WorkingCapitalLoanRequestBuilders.approve(date, principal, date));
        wcLoanHelper.disburse(loanId, WorkingCapitalLoanRequestBuilders.disburse(date, principal));
        return loanId;
    }

    private Long findRepaymentId(final Long loanId, final BigDecimal amount) {
        return wcLoanHelper.getTransactions(loanId).stream().filter(txn -> !Boolean.TRUE.equals(txn.getReversed()))
                .filter(txn -> txn.getTransactionAmount() != null && amount.compareTo(txn.getTransactionAmount()) == 0)
                .filter(txn -> txn.getType() != null && Boolean.TRUE.equals(txn.getType().getRepayment()))
                .map(GetWorkingCapitalLoanTransactionIdResponse::getId).findFirst()
                .orElseThrow(() -> new AssertionError("Repayment of " + amount + " not found on loan " + loanId));
    }

    private void assertChargebackRejected(final Long loanId, final Long repaymentId, final String loanStatus) {
        final CallFailedRuntimeException ex = wcLoanHelper.chargebackExpectingFailure(loanId, repaymentId,
                WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(10)));
        assertEquals(400, ex.getStatus(), "a chargeback on a loan with status " + loanStatus);
        assertTrue(FeignWorkingCapitalLoanHelper.errorCodesOf(ex).stream()
                .anyMatch(code -> code.endsWith("chargeback.not.allowed.for.loan.status")), ex.getMessage());
        final GetWorkingCapitalLoansLoanIdResponse loan = wcLoanHelper.getLoanDetails(loanId);
        assertStatusCode(loan, loanStatus);
        assertEqualBigDecimal(BigDecimal.ZERO, requireBalance(loan).getPrincipalChargedBack(), "nothing charged back");
    }

    private void assertStatus(final Long loanId, final String expectedCode) {
        assertStatusCode(wcLoanHelper.getLoanDetails(loanId), expectedCode);
    }

    private static void assertStatusCode(final GetWorkingCapitalLoansLoanIdResponse loan, final String expectedCode) {
        final GetWorkingCapitalLoansLoanIdStatus status = loan.getStatus();
        assertNotNull(status, "loan status should be present");
        assertEquals(expectedCode, status.getCode(), "loan status code");
    }

    private static GetBalance requireBalance(final GetWorkingCapitalLoansLoanIdResponse loan) {
        final GetBalance balance = loan.getBalance();
        assertNotNull(balance, "loan balance should be present");
        return balance;
    }
}
