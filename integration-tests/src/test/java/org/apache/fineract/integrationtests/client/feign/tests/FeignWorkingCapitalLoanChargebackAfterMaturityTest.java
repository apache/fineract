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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.models.ExecuteWorkingCapitalLoanTransactionCommandRequest;
import org.apache.fineract.client.models.ProjectedAmortizationSchedulePaymentData;
import org.apache.fineract.client.models.WorkingCapitalLoanBreachScheduleData;
import org.apache.fineract.client.models.WorkingCapitalLoanDelinquencyRangeScheduleData;
import org.apache.fineract.integrationtests.client.feign.FeignWorkingCapitalTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.WorkingCapitalLoanRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanDelinquencyActionHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanDelinquencyRangeScheduleHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * A chargeback on a loan that was paid off before the chargeback date. The amortization schedule continues to the
 * chargeback date with empty rows. A new delinquency range period and a new breach period start on the chargeback date.
 * The two schedules have 30-day periods from 1 January 2026 with a minimum payment of 1,000.
 */
public class FeignWorkingCapitalLoanChargebackAfterMaturityTest extends FeignWorkingCapitalTestBase {

    private static final String START = "2026-01-01";
    private static final String START_DATE = "01 January 2026";
    private static final String CHARGEBACK_DATE = "2026-03-10";
    private static final String PAYOFF_DATE = "2026-01-06";
    private static final int FLAT_MINIMUM_PAYMENT = 2;
    private static final String STATUS_ACTIVE = "loanStatusType.active";
    private static final String STATUS_CLOSED = "loanStatusType.closed.obligations.met";
    private static final String STATUS_OVERPAID = "loanStatusType.overpaid";

    /** The balance of 5,000 limits the raised minimum payment of 6,000. */
    @ParameterizedTest
    @CsvSource({ "true, true, 5000, 5000", "false, true, 1000, 5000", "true, false, 5000, 1000", "false, false, 1000, 1000" })
    void newPeriodsStartOnTheChargebackDate(final boolean raisesDelinquency, final boolean raisesBreach, final long delinquencyMinimum,
            final long breachMinimum) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(raisesDelinquency, raisesBreach), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5000);
            assertStatus(loanId, STATUS_CLOSED);

            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 5000);

            assertStatus(loanId, STATUS_ACTIVE);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertDelinquency(loanId, 1, 1000, 5000, 0);
            assertTrue(delinquencyPeriod(loanId, 1).getMinPaymentCriteriaMet(), "delinquency period 1 stays met");
            assertDelinquency(loanId, 2, delinquencyMinimum, 0, delinquencyMinimum);
            assertBreach(loanId, 1, 1000, 5000, 0);
            assertFalse(breachPeriod(loanId, 1).getBreach(), "breach period 1 stays not breached");
            assertBreach(loanId, 2, breachMinimum, 0, breachMinimum);

            advanceBusinessDateWithCob(loanId, CHARGEBACK_DATE, "2026-04-12");

            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08", "3: 2026-04-09 - 2026-05-08");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08", "3: 2026-04-09 - 2026-05-08");
            assertDelinquency(loanId, 2, delinquencyMinimum, 0, delinquencyMinimum);
            assertFalse(delinquencyPeriod(loanId, 2).getMinPaymentCriteriaMet(), "delinquency period 2 is not met");
            assertDelinquency(loanId, 3, 1000, 0, 1000);
            assertBreach(loanId, 2, breachMinimum, 0, breachMinimum);
            assertTrue(breachPeriod(loanId, 2).getBreach(), "breach period 2 is breached");
            assertBreach(loanId, 3, 1000, 0, 1000);
        });
    }

    @Test
    void scheduleContinuesToTheChargebackDateAndUndoRestoresIt() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5000);
            final List<ProjectedAmortizationSchedulePaymentData> rowsBefore = rows(loanId);
            final List<WorkingCapitalLoanDelinquencyRangeScheduleData> delinquencyBefore = wcLoanHelper.getDelinquencyRangeSchedule(loanId);
            final List<WorkingCapitalLoanBreachScheduleData> breachBefore = getBreachSchedule(loanId);
            assertEquals(LocalDate.parse(PAYOFF_DATE), rowsBefore.getLast().getPaymentDate(), "last row of the paid off loan");
            assertEquals(LocalDate.parse(PAYOFF_DATE), maturityDate(loanId), "maturity date of the paid off loan");

            final Long chargebackId = chargeback(loanId, repaymentId, CHARGEBACK_DATE, 300);

            final List<ProjectedAmortizationSchedulePaymentData> rowsAfter = rows(loanId);
            assertEquals(rowsBefore, rowsAfter.subList(0, rowsBefore.size()), "the rows up to the payoff do not change");
            for (LocalDate date = LocalDate.parse(PAYOFF_DATE).plusDays(1); date
                    .isBefore(LocalDate.parse(CHARGEBACK_DATE)); date = date.plusDays(1)) {
                final ProjectedAmortizationSchedulePaymentData row = row(rowsAfter, date);
                assertEqualBigDecimal(BigDecimal.ZERO, row.getExpectedPaymentAmount(), "expected payment on " + date);
                assertEqualBigDecimal(BigDecimal.ZERO, row.getActualPaymentAmount(), "actual payment on " + date);
                assertEqualBigDecimal(BigDecimal.ZERO, row.getExpectedAmortizationAmount(), "expected amortization on " + date);
                assertEqualBigDecimal(BigDecimal.ZERO, row.getActualAmortizationAmount(), "actual amortization on " + date);
                assertEqualBigDecimal(BigDecimal.ZERO, row.getActualBalance(), "balance on " + date);
            }
            final ProjectedAmortizationSchedulePaymentData chargebackRow = row(rowsAfter, LocalDate.parse(CHARGEBACK_DATE));
            assertEqualBigDecimal(BigDecimal.valueOf(300), chargebackRow.getChargebackAmount(), "chargeback amount");
            assertEqualBigDecimal(BigDecimal.valueOf(300), chargebackRow.getActualBalance(), "balance after the chargeback");
            assertTrue(row(rowsAfter, LocalDate.parse(CHARGEBACK_DATE).plusDays(1)).getExpectedPaymentAmount().signum() > 0,
                    "the periodic payments continue after the chargeback");
            assertEquals(rowsAfter.getLast().getPaymentDate(), maturityDate(loanId), "maturity date of the longer schedule");
            assertTrue(maturityDate(loanId).isAfter(LocalDate.parse(CHARGEBACK_DATE)), "maturity date after the chargeback date");

            advanceBusinessDateWithCob(loanId, CHARGEBACK_DATE, "2026-03-20");
            undoWcTransaction(loanId, chargebackId);

            assertStatus(loanId, STATUS_CLOSED);
            assertEquals(rowsBefore, rows(loanId), "the undo removes the added rows");
            assertEquals(LocalDate.parse(PAYOFF_DATE), maturityDate(loanId), "maturity date after the undo");
            assertEquals(delinquencyBefore, wcLoanHelper.getDelinquencyRangeSchedule(loanId), "delinquency periods after the undo");
            assertEquals(breachBefore, getBreachSchedule(loanId), "breach periods after the undo");
        });
    }

    @Test
    void newPeriodsUseTheLatestReschedules() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            setBusinessDate("2026-01-03");
            WorkingCapitalLoanDelinquencyActionHelper.createDelinquencyAction(loanId, WorkingCapitalLoanDelinquencyActionHelper
                    .buildActionRequest("reschedule", LocalDate.of(2026, 1, 3), null).frequency(10).frequencyType("DAYS"));
            createBreachReschedule(loanId, 15, "DAYS");
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5000);

            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 2000);

            final WorkingCapitalLoanDelinquencyRangeScheduleData delinquency = wcLoanHelper.getDelinquencyRangeSchedule(loanId).getLast();
            assertEquals(LocalDate.parse(CHARGEBACK_DATE), delinquency.getFromDate(), "first day of the delinquency period");
            assertEquals(LocalDate.of(2026, 3, 19), delinquency.getToDate(), "last day of the delinquency period");
            final WorkingCapitalLoanBreachScheduleData breach = getBreachSchedule(loanId).getLast();
            assertEquals(LocalDate.parse(CHARGEBACK_DATE), breach.getFromDate(), "first day of the breach period");
            assertEquals(LocalDate.of(2026, 3, 24), breach.getToDate(), "last day of the breach period");
        });
    }

    /**
     * The payoff of 10 January overpays the loan by 500 after the replay, and this amount pays part of the chargeback.
     */
    @Test
    void replayOfABackdatedRepaymentBuildsTheSameSchedules() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 3000);
            repay(loanId, "2026-01-10", "10 January 2026", 2000);
            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 1000);
            assertDelinquency(loanId, 2, 1000, 0, 1000);
            assertBreach(loanId, 2, 1000, 0, 1000);

            repay(loanId, "2026-03-12", "08 January 2026", 500);

            assertStatus(loanId, STATUS_ACTIVE);
            assertPrincipalOutstanding(loanId, 500);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertDelinquency(loanId, 2, 500, 0, 500);
            assertBreach(loanId, 2, 500, 0, 500);
            final List<ProjectedAmortizationSchedulePaymentData> rows = rows(loanId);
            assertEqualBigDecimal(BigDecimal.ZERO, row(rows, LocalDate.parse("2026-01-11")).getExpectedPaymentAmount(), "gap row");
            assertEqualBigDecimal(BigDecimal.ZERO, row(rows, LocalDate.parse("2026-03-09")).getExpectedPaymentAmount(), "gap row");
            assertEqualBigDecimal(BigDecimal.valueOf(500), row(rows, LocalDate.parse(CHARGEBACK_DATE)).getActualBalance(),
                    "balance on the chargeback date");
            assertEquals(rows.getLast().getPaymentDate(), maturityDate(loanId), "maturity date");
        });
    }

    @Test
    void chargebackOnAnOverpaidLoanStartsNewPeriods() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5100);
            assertStatus(loanId, STATUS_OVERPAID);

            final Long coveredChargebackId = chargeback(loanId, repaymentId, CHARGEBACK_DATE, 60);
            assertStatus(loanId, STATUS_OVERPAID);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            undoWcTransaction(loanId, coveredChargebackId);

            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 600);

            assertStatus(loanId, STATUS_ACTIVE);
            assertPrincipalOutstanding(loanId, 500);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertDelinquency(loanId, 2, 500, 0, 500);
            assertBreach(loanId, 2, 500, 0, 500);
        });
    }

    @Test
    void chargebackInsideTheTermAddsNoPeriodsAndNoEmptyRows() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 1000);

            chargeback(loanId, repaymentId, "2026-01-20", 50);

            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            assertTrue(rows(loanId).stream().filter(row -> row.getPaymentNo() > 0)
                    .allMatch(row -> row.getExpectedPaymentAmount().signum() > 0), "no row with an expected payment of 0");
        });
    }

    /**
     * The loan is active on the chargeback date. The backdated repayment then pays it off on 8 January, so the
     * chargeback is after the maturity date. The undo of that repayment reverses this.
     */
    @Test
    void aBackdatedPayoffStartsNewPeriodsOnAnEarlierPostedChargeback() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 4000);
            advanceBusinessDateWithCob(loanId, PAYOFF_DATE, CHARGEBACK_DATE);
            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 2000);
            final String[] periodsBefore = { "1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31" };
            assertDelinquencyPeriods(loanId, periodsBefore);
            assertBreachPeriods(loanId, periodsBefore);

            final Long payoffId = repay(loanId, "2026-03-12", "08 January 2026", 1000);

            assertStatus(loanId, STATUS_ACTIVE);
            final String[] periodsAfter = { "1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-09",
                    "4: 2026-03-10 - 2026-04-08" };
            assertDelinquencyPeriods(loanId, periodsAfter);
            assertBreachPeriods(loanId, periodsAfter);
            assertBreach(loanId, 1, 1000, 5000, 0);
            assertDelinquency(loanId, 2, 0, 0, 0);
            assertBreach(loanId, 2, 0, 0, 0);
            assertFalse(breachPeriod(loanId, 2).getBreach(), "breach period 2 is not breached");
            assertBreachPastDue(loanId, 0);
            assertBreach(loanId, 3, 0, 0, 0);
            assertFalse(breachPeriod(loanId, 3).getBreach(), "breach period 3 is not breached");

            undoWcTransaction(loanId, payoffId);

            assertDelinquencyPeriods(loanId, periodsBefore);
            assertBreachPeriods(loanId, periodsBefore);
            assertBreach(loanId, 1, 1000, 4000, 0);
            assertBreach(loanId, 2, 1000, 0, 1000);
            assertBreachPastDue(loanId, 1000);
        });
    }

    /**
     * The last 200 of principal limit the minimum payment of period 2, which ends before the chargeback. The undo of a
     * repayment makes the loan owe principal in that period again, so the minimum payment follows the principal owed at
     * the end of the period.
     */
    @Test
    void aPeriodLimitedByTheBalanceFollowsTheUndoOfARepayment() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long firstRepaymentId = repay(loanId, PAYOFF_DATE, "05 January 2026", 50);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 4750);
            advanceBusinessDateWithCob(loanId, PAYOFF_DATE, "2026-02-05");
            final Long lastRepaymentId = repay(loanId, "2026-02-05", "05 February 2026", 200);
            assertBreach(loanId, 2, 200, 200, 0);
            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 300);
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-10 - 2026-04-08");
            assertBreach(loanId, 2, 200, 200, 0);

            setBusinessDate("2026-03-12");
            undoWcTransaction(loanId, firstRepaymentId);

            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31");
            assertDelinquency(loanId, 2, 250, 200, 50);
            assertBreach(loanId, 2, 250, 200, 50);
            assertTrue(breachPeriod(loanId, 2).getBreach(), "breach period 2 is breached");
            assertBreachPastDue(loanId, 50);

            repay(loanId, "2026-03-12", "05 January 2026", 50);

            assertDelinquency(loanId, 2, 200, 200, 0);
            assertBreach(loanId, 2, 200, 200, 0);
            assertFalse(breachPeriod(loanId, 2).getBreach(), "breach period 2 is not breached");
            assertBreachPastDue(loanId, 0);

            undoWcTransaction(loanId, lastRepaymentId);

            assertBreach(loanId, 2, 200, 0, 200);
            assertBreachPastDue(loanId, 200);
        });
    }

    /**
     * The undo of the first repayment leaves an overpayment of 100 for the refund of 300, so 200 of principal is owed
     * again. The loan is not paid off on the chargeback date, and the running periods must not stop.
     */
    @Test
    void chargebackWhileTheOverRefundedPrincipalIsOwedKeepsTheRunningPeriods() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(false, false), 5000);
            final Long firstRepaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 200);
            final Long repaymentId = repay(loanId, "2026-01-08", "08 January 2026", 5100);
            setBusinessDate("2026-01-10");
            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(300), "10 January 2026"));
            assertStatus(loanId, STATUS_CLOSED);
            undoWcTransaction(loanId, firstRepaymentId);
            assertStatus(loanId, STATUS_ACTIVE);
            assertPrincipalOutstanding(loanId, 200);
            advanceBusinessDateWithCob(loanId, "2026-01-10", CHARGEBACK_DATE);
            final String[] periods = { "1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31" };
            assertDelinquencyPeriods(loanId, periods);
            assertBreachPeriods(loanId, periods);

            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 1000);

            assertPrincipalOutstanding(loanId, 1200);
            assertDelinquencyPeriods(loanId, periods);
            assertBreachPeriods(loanId, periods);
            assertDelinquency(loanId, 3, 1000, 0, 1000);
            assertBreach(loanId, 3, 1000, 0, 1000);
        });
    }

    /** The adjustment replays the replacement, so each repayment must count one time in the breach period. */
    @Test
    void anAdjustedRepaymentThatPaysTheLoanOffCountsOnce() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 4000);
            final Long secondRepaymentId = repay(loanId, "2026-01-08", "08 January 2026", 500);
            chargeback(loanId, repaymentId, "2026-01-20", 2000);
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");

            adjustRepayment(loanId, secondRepaymentId, 1000);

            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-19", "2: 2026-01-20 - 2026-02-18");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-19", "2: 2026-01-20 - 2026-02-18");
            assertDelinquency(loanId, 1, 1000, 5000, 0);
            assertBreach(loanId, 1, 1000, 5000, 0);
        });
    }

    /** The undo of the overpayment makes the refund of 10 January principal owed again. */
    @Test
    void aChargebackWhileRefundedPrincipalIsOwedAddsNoPeriods() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5000);
            final Long overpaymentId = repay(loanId, "2026-01-08", "08 January 2026", 100);
            setBusinessDate("2026-01-10");
            wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(100), "10 January 2026"));
            assertStatus(loanId, STATUS_CLOSED);
            undoWcTransaction(loanId, overpaymentId);
            assertPrincipalOutstanding(loanId, 100);

            chargeback(loanId, repaymentId, "2026-01-20", 50);

            assertPrincipalOutstanding(loanId, 150);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
        });
    }

    /** The undo of the refund gives the overpayment back, and the overpayment pays a part of the chargeback. */
    @Test
    void theUndoOfARefundKeepsThePeriodsOfTheChargeback() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5100);
            setBusinessDate("2026-01-10");
            final Long refundId = wcLoanHelper.creditBalanceRefund(loanId,
                    WorkingCapitalLoanRequestBuilders.creditBalanceRefund(BigDecimal.valueOf(100), "10 January 2026"));
            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 600);
            assertDelinquency(loanId, 2, 600, 0, 600);
            assertBreach(loanId, 2, 600, 0, 600);

            undoWcTransaction(loanId, refundId);

            assertStatus(loanId, STATUS_ACTIVE);
            assertPrincipalOutstanding(loanId, 500);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30", "2: 2026-03-10 - 2026-04-08");
            assertDelinquency(loanId, 2, 500, 0, 500);
            assertBreach(loanId, 2, 500, 0, 500);
        });
    }

    /** The loan owes 100 on the chargeback date. The later adjustment does not pay it off before that date. */
    @Test
    void aLaterDiscountFeeAdjustmentAddsNoPeriodsToAnEarlierChargeback() {
        runAt(START, () -> {
            final BigDecimal discount = BigDecimal.valueOf(100);
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long disbursementId = wcLoanHelper.getTransactions(loanId).getFirst().getId();
            final Long discountFeeId = wcLoanHelper.makeDiscountFee(loanId,
                    WorkingCapitalLoanRequestBuilders.discountFee(discount, disbursementId));
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5000);
            assertPrincipalOutstanding(loanId, 100);
            chargeback(loanId, repaymentId, "2026-01-15", 200);
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");

            setBusinessDate("2026-01-20");
            wcLoanHelper.makeDiscountFeeAdjustment(loanId,
                    WorkingCapitalLoanRequestBuilders.discountFeeAdjustment(discount, "20 January 2026", discountFeeId));

            assertPrincipalOutstanding(loanId, 200);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
        });
    }

    /** The due date of the monthly instalment is 1 February, but the loan is paid off on 3 January. */
    @ParameterizedTest
    @CsvSource({ "2026-01-25, 2026-01-24, 2026-02-23", "2026-02-05, 2026-01-30, 2026-03-06" })
    void monthlyInstalmentsUseTheDateOfThePayoff(final String chargebackDate, final String period1End, final String period2End) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null, "MONTHS"), 5000);
            final Long repaymentId = repay(loanId, "2026-01-03", "03 January 2026", 5000);
            assertStatus(loanId, STATUS_CLOSED);

            final Long chargebackId = chargeback(loanId, repaymentId, chargebackDate, 2000);

            final String[] periods = { "1: 2026-01-01 - " + period1End, "2: " + chargebackDate + " - " + period2End };
            assertDelinquencyPeriods(loanId, periods);
            assertBreachPeriods(loanId, periods);

            undoWcTransaction(loanId, chargebackId);

            assertStatus(loanId, STATUS_CLOSED);
            assertDelinquencyPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
            assertBreachPeriods(loanId, "1: 2026-01-01 - 2026-01-30");
        });
    }

    /** The loan has no discount fee. The replay of a backdated repayment gives the same instalments. */
    @Test
    void aRateChangeBetweenThePayoffAndTheChargebackSetsTheNextPayments() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final BigDecimal paymentBefore = row(rows(loanId), LocalDate.of(2026, 1, 2)).getExpectedPaymentAmount();
            final BigDecimal newRate = DEFAULT_PERIOD_PAYMENT_RATE.multiply(BigDecimal.TWO);
            wcLoanHelper.updateRate(loanId, WorkingCapitalLoanRequestBuilders.updateRate(newRate, "10 January 2026"));
            final Long repaymentId = repay(loanId, PAYOFF_DATE, "06 January 2026", 5000);

            chargeback(loanId, repaymentId, CHARGEBACK_DATE, 4000);

            final LocalDate nextDay = LocalDate.parse(CHARGEBACK_DATE).plusDays(1);
            final BigDecimal newPayment = row(rows(loanId), nextDay).getExpectedPaymentAmount();
            assertEquals(0, paymentBefore.multiply(BigDecimal.TWO).compareTo(newPayment),
                    "payment " + newPayment + " is not twice the payment " + paymentBefore);

            repay(loanId, "2026-03-13", "03 January 2026", 500);

            assertStatus(loanId, STATUS_ACTIVE);
            assertPrincipalOutstanding(loanId, 3500);
            assertEqualBigDecimal(newPayment, row(rows(loanId), nextDay).getExpectedPaymentAmount(), "payment of an elapsed day");
            assertEqualBigDecimal(newPayment, row(rows(loanId), LocalDate.of(2026, 3, 14)).getExpectedPaymentAmount(), "next payment");

            wcLoanHelper.updateRate(loanId, WorkingCapitalLoanRequestBuilders.updateRate(DEFAULT_PERIOD_PAYMENT_RATE, "01 February 2026"));

            assertEqualBigDecimal(paymentBefore, row(rows(loanId), LocalDate.of(2026, 3, 14)).getExpectedPaymentAmount(),
                    "payment after a second rate change without a balance on its date");
        });
    }

    private Long createProduct(final Boolean raisesDelinquency, final Boolean raisesBreach) {
        return createProduct(raisesDelinquency, raisesBreach, "DAYS");
    }

    private Long createProduct(final Boolean raisesDelinquency, final Boolean raisesBreach, final String repaymentFrequencyType) {
        final Long rangeId = createDelinquencyRange(Utils.uniqueRandomStringGenerator("WCL_CBM_", 8), 1, 30);
        final Long bucketId = WorkingCapitalLoanDelinquencyRangeScheduleHelper
                .createWorkingCapitalLoanDelinquencyBucket(List.of(rangeId), 30, 0, BigDecimal.valueOf(1000), FLAT_MINIMUM_PAYMENT)
                .getResourceId();
        final Long breachId = breachHelper.create(breachHelper.createBreachRequest(Utils.randomStringGenerator("WC_BREACH_", 8), 30, "DAYS",
                "FLAT", BigDecimal.valueOf(1000)));
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder()
                .withName("WCL CB mat " + Utils.uniqueRandomStringGenerator("", 8)).withShortName(Utils.uniqueRandomStringGenerator("", 4))
                .withDelinquencyBucketId(bucketId).withBreachId(breachId).withBreachGraceDays(0).withRepaymentEvery(1)
                .withRepaymentFrequencyType(repaymentFrequencyType).withAllowAttributeOverrides(Map.of("discountDefault", true)).build()
                .chargebackRaisesDelinquencyMinimumPayment(raisesDelinquency).chargebackRaisesBreachMinimumPayment(raisesBreach))
                .getResourceId();
    }

    private Long disburse(final Long productId, final long principal) {
        return createApproveAndDisburseWcLoan(createClient(START_DATE), productId, BigDecimal.valueOf(principal), START_DATE);
    }

    private Long repay(final Long loanId, final String businessDate, final String transactionDate, final long amount) {
        setBusinessDate(businessDate);
        return makeWcRepayment(loanId, BigDecimal.valueOf(amount), transactionDate);
    }

    private Long chargeback(final Long loanId, final Long repaymentId, final String businessDate, final long amount) {
        setBusinessDate(businessDate);
        return wcLoanHelper.chargeback(loanId, repaymentId, WorkingCapitalLoanRequestBuilders.chargeback(BigDecimal.valueOf(amount)));
    }

    private void adjustRepayment(final Long loanId, final Long repaymentId, final long newAmount) {
        ok(() -> FineractFeignClientHelper.getFineractFeignClient().workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, repaymentId, "adjust",
                        new ExecuteWorkingCapitalLoanTransactionCommandRequest().locale("en").dateFormat("dd MMMM yyyy")
                                .transactionDate("08 January 2026").transactionAmount(BigDecimal.valueOf(newAmount))));
    }

    private void assertPrincipalOutstanding(final Long loanId, final long expected) {
        assertEqualBigDecimal(BigDecimal.valueOf(expected), getWcLoanDetails(loanId).getBalance().getPrincipalOutstanding(),
                "principal outstanding");
    }

    private void assertBreachPastDue(final Long loanId, final long expected) {
        assertEqualBigDecimal(BigDecimal.valueOf(expected), getWcLoanDetails(loanId).getBalance().getBreachPastDueAmount(),
                "breach past due amount");
    }

    private void assertStatus(final Long loanId, final String expectedCode) {
        assertEquals(expectedCode, getWcLoanDetails(loanId).getStatus().getCode(), "loan status");
    }

    private static LocalDate maturityDate(final Long loanId) {
        return wcLoanHelper.getLoanDetails(loanId).getTimeline().getExpectedMaturityDate();
    }

    private static List<ProjectedAmortizationSchedulePaymentData> rows(final Long loanId) {
        return wcLoanHelper.getAmortizationSchedule(loanId).getPayments();
    }

    private static ProjectedAmortizationSchedulePaymentData row(final List<ProjectedAmortizationSchedulePaymentData> rows,
            final LocalDate date) {
        return rows.stream().filter(row -> date.equals(row.getPaymentDate())).findFirst()
                .orElseThrow(() -> new AssertionError("No amortization row on " + date));
    }

    private void assertDelinquencyPeriods(final Long loanId, final String... expected) {
        assertEquals(List.of(expected),
                wcLoanHelper.getDelinquencyRangeSchedule(loanId).stream()
                        .map(period -> period.getPeriodNumber() + ": " + period.getFromDate() + " - " + period.getToDate()).toList(),
                "delinquency range periods");
    }

    private void assertBreachPeriods(final Long loanId, final String... expected) {
        assertEquals(List.of(expected),
                getBreachSchedule(loanId).stream()
                        .map(period -> period.getPeriodNumber() + ": " + period.getFromDate() + " - " + period.getToDate()).toList(),
                "breach periods");
    }

    private WorkingCapitalLoanDelinquencyRangeScheduleData delinquencyPeriod(final Long loanId, final int periodNumber) {
        return wcLoanHelper.getDelinquencyRangeSchedule(loanId).stream().filter(period -> periodNumber == period.getPeriodNumber())
                .findFirst().orElseThrow(() -> new AssertionError("No delinquency period " + periodNumber + " on loan " + loanId));
    }

    private WorkingCapitalLoanBreachScheduleData breachPeriod(final Long loanId, final int periodNumber) {
        return getBreachSchedule(loanId).stream().filter(period -> periodNumber == period.getPeriodNumber()).findFirst()
                .orElseThrow(() -> new AssertionError("No breach period " + periodNumber + " on loan " + loanId));
    }

    private void assertDelinquency(final Long loanId, final int periodNumber, final long expected, final long paid,
            final long outstanding) {
        final WorkingCapitalLoanDelinquencyRangeScheduleData period = delinquencyPeriod(loanId, periodNumber);
        assertEqualBigDecimal(BigDecimal.valueOf(expected), period.getExpectedAmount(), "expected amount, delinquency " + periodNumber);
        assertEqualBigDecimal(BigDecimal.valueOf(paid), period.getPaidAmount(), "paid amount, delinquency " + periodNumber);
        assertEqualBigDecimal(BigDecimal.valueOf(outstanding), period.getOutstandingAmount(), "outstanding, delinquency " + periodNumber);
    }

    private void assertBreach(final Long loanId, final int periodNumber, final long minimum, final long paid, final long outstanding) {
        final WorkingCapitalLoanBreachScheduleData period = breachPeriod(loanId, periodNumber);
        assertEqualBigDecimal(BigDecimal.valueOf(minimum), period.getMinPaymentAmount(), "minimum payment, breach " + periodNumber);
        assertEqualBigDecimal(BigDecimal.valueOf(paid), period.getPaidAmount(), "paid amount, breach " + periodNumber);
        assertEqualBigDecimal(BigDecimal.valueOf(outstanding), period.getOutstandingAmount(), "outstanding, breach " + periodNumber);
    }
}
