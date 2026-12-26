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
import org.apache.fineract.client.models.ProjectedAmortizationSchedulePaymentData;
import org.apache.fineract.client.models.WorkingCapitalLoanBreachScheduleData;
import org.apache.fineract.client.models.WorkingCapitalLoanDelinquencyRangeScheduleData;
import org.apache.fineract.integrationtests.client.feign.FeignWorkingCapitalTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.WorkingCapitalLoanRequestBuilders;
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

    private Long createProduct(final Boolean raisesDelinquency, final Boolean raisesBreach) {
        final Long rangeId = createDelinquencyRange(Utils.uniqueRandomStringGenerator("WCL_CBM_", 8), 1, 30);
        final Long bucketId = WorkingCapitalLoanDelinquencyRangeScheduleHelper
                .createWorkingCapitalLoanDelinquencyBucket(List.of(rangeId), 30, 0, BigDecimal.valueOf(1000), FLAT_MINIMUM_PAYMENT)
                .getResourceId();
        final Long breachId = breachHelper.create(breachHelper.createBreachRequest(Utils.randomStringGenerator("WC_BREACH_", 8), 30, "DAYS",
                "FLAT", BigDecimal.valueOf(1000)));
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder()
                .withName("WCL CB mat " + Utils.uniqueRandomStringGenerator("", 8)).withShortName(Utils.uniqueRandomStringGenerator("", 4))
                .withDelinquencyBucketId(bucketId).withBreachId(breachId).withBreachGraceDays(0).build()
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

    private void assertPrincipalOutstanding(final Long loanId, final long expected) {
        assertEqualBigDecimal(BigDecimal.valueOf(expected), getWcLoanDetails(loanId).getBalance().getPrincipalOutstanding(),
                "principal outstanding");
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
