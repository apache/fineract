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
import java.util.List;
import org.apache.fineract.client.models.GetWorkingCapitalLoanProductsProductIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanProductsTemplateResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.PutWorkingCapitalLoanProductsProductIdRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoansLoanIdRequest;
import org.apache.fineract.client.models.WorkingCapitalLoanBreachScheduleData;
import org.apache.fineract.client.models.WorkingCapitalLoanDelinquencyRangeScheduleData;
import org.apache.fineract.client.models.WorkingCapitalNearBreachRequest;
import org.apache.fineract.integrationtests.client.feign.FeignWorkingCapitalTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.WorkingCapitalLoanRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanDelinquencyRangeScheduleHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloannearbreach.WorkingCapitalNearBreachHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A chargeback raises the minimum payment of the delinquency range period and of the breach period that contain its
 * date. Each schedule has its own loan product setting. The two schedules have 30-day periods with a minimum payment of
 * 1,000: period 1 is 1 to 30 January 2026 and period 2 is 31 January to 1 March 2026.
 */
public class FeignWorkingCapitalLoanChargebackMinimumPaymentTest extends FeignWorkingCapitalTestBase {

    private static final String START = "2026-01-01";
    private static final String START_DATE = "01 January 2026";
    private static final int FLAT_MINIMUM_PAYMENT = 2;

    private final WorkingCapitalNearBreachHelper nearBreachHelper = new WorkingCapitalNearBreachHelper();

    @Test
    void productSettingsAreTrueByDefaultAndCanBeChanged() {
        final GetWorkingCapitalLoanProductsTemplateResponse template = productHelper.retrieveTemplate();
        assertTrue(template.getChargebackRaisesDelinquencyMinimumPayment(), "delinquency setting of the template");
        assertTrue(template.getChargebackRaisesBreachMinimumPayment(), "breach setting of the template");

        final Long productId = createProduct(null, null);
        assertProductSettings(productId, true, true);

        productHelper.updateWorkingCapitalLoanProductById(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().chargebackRaisesDelinquencyMinimumPayment(false));
        assertProductSettings(productId, false, true);

        productHelper.updateWorkingCapitalLoanProductById(productId, new PutWorkingCapitalLoanProductsProductIdRequest()
                .chargebackRaisesDelinquencyMinimumPayment(true).chargebackRaisesBreachMinimumPayment(false));
        assertProductSettings(productId, true, false);

        productHelper.updateWorkingCapitalLoanProductById(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().description("settings kept"));
        assertProductSettings(productId, true, false);

        assertProductSettings(createProduct(false, false), false, false);
    }

    @Test
    void loanCopiesTheSettingsAndAProductChangeDoesNotAffectIt() {
        runAt(START, () -> {
            final Long productId = createProduct(false, true);
            final Long loanId = disburse(productId, 9000);
            assertLoanSettings(loanId, false, true);

            productHelper.updateWorkingCapitalLoanProductById(productId, new PutWorkingCapitalLoanProductsProductIdRequest()
                    .chargebackRaisesDelinquencyMinimumPayment(true).chargebackRaisesBreachMinimumPayment(false));

            assertLoanSettings(loanId, false, true);
            assertLoanSettings(disburse(productId, 9000), true, false);
        });
    }

    @Test
    void loanTakesTheSettingsOfTheNewProductWhenItsProductChanges() {
        runAt(START, () -> {
            final Long loanId = wcLoanHelper.submitApplication(WorkingCapitalLoanRequestBuilders.submitApplication(createClient(START_DATE),
                    createProduct(true, false), BigDecimal.valueOf(9000), BigDecimal.valueOf(18), START_DATE, START_DATE));
            assertLoanSettings(loanId, true, false);

            wcLoanHelper.modifyApplication(loanId, new PutWorkingCapitalLoansLoanIdRequest().productId(createProduct(false, true))
                    .locale("en").dateFormat("dd MMMM yyyy"));

            assertLoanSettings(loanId, false, true);
        });
    }

    @Test
    void chargebackRaisesBothMinimumPaymentsAndTheMissingPartMakesThePeriodDelinquentAndBreached() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            chargeback(loanId, repaymentId, "2026-01-20", 50);

            assertDelinquency(loanId, 1, 1050, 1000, 50);
            assertBreach(loanId, 1, 1050, 1000, 50);

            advanceBusinessDateWithCob(loanId, "2026-01-20", "2026-02-02");

            assertDelinquency(loanId, 1, 1050, 1000, 50);
            assertFalse(delinquencyPeriod(loanId, 1).getMinPaymentCriteriaMet(), "period 1 is delinquent");
            assertDelinquency(loanId, 2, 1000, 0, 1000);
            assertBreach(loanId, 1, 1050, 1000, 50);
            assertTrue(breachPeriod(loanId, 1).getBreach(), "period 1 is breached");
            assertBreach(loanId, 2, 1000, 0, 1000);
            assertEqualBigDecimal(BigDecimal.valueOf(50), getBreachPastDueAmount(loanId), "breach past due amount");
        });
    }

    @Test
    void raisedMinimumPaymentIsMetWhenTheBorrowerPaysTheAmountAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            chargeback(loanId, repaymentId, "2026-01-20", 50);
            repay(loanId, "2026-01-25", "25 January 2026", 50);

            advanceBusinessDateWithCob(loanId, "2026-01-25", "2026-02-02");

            assertDelinquency(loanId, 1, 1050, 1050, 0);
            assertTrue(delinquencyPeriod(loanId, 1).getMinPaymentCriteriaMet(), "period 1 is met");
            assertBreach(loanId, 1, 1050, 1050, 0);
            assertFalse(breachPeriod(loanId, 1).getBreach(), "period 1 is not breached");
        });
    }

    @Test
    void chargebackInTheSecondPeriodDoesNotChangeTheFirstPeriod() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            advanceBusinessDateWithCob(loanId, "2026-01-06", "2026-02-05");
            chargeback(loanId, repaymentId, "2026-02-05", 50);

            assertDelinquency(loanId, 1, 1000, 1000, 0);
            assertTrue(delinquencyPeriod(loanId, 1).getMinPaymentCriteriaMet(), "period 1 stays met");
            assertDelinquency(loanId, 2, 1050, 0, 1050);
            assertBreach(loanId, 1, 1000, 1000, 0);
            assertFalse(breachPeriod(loanId, 1).getBreach(), "period 1 stays not breached");
            assertBreach(loanId, 2, 1050, 0, 1050);
        });
    }

    @Test
    void delinquencySettingOffKeepsOnlyTheDelinquencyMinimumPayment() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(false, null), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            final Long chargebackId = chargeback(loanId, repaymentId, "2026-01-20", 50);

            assertDelinquency(loanId, 1, 1000, 1000, 0);
            assertBreach(loanId, 1, 1050, 1000, 50);

            undoWcTransaction(loanId, chargebackId);

            assertDelinquency(loanId, 1, 1000, 1000, 0);
            assertBreach(loanId, 1, 1000, 1000, 0);
        });
    }

    @Test
    void breachSettingOffKeepsOnlyTheBreachMinimumPayment() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, false), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            final Long chargebackId = chargeback(loanId, repaymentId, "2026-01-20", 50);

            assertDelinquency(loanId, 1, 1050, 1000, 50);
            assertBreach(loanId, 1, 1000, 1000, 0);

            undoWcTransaction(loanId, chargebackId);

            assertDelinquency(loanId, 1, 1000, 1000, 0);
            assertBreach(loanId, 1, 1000, 1000, 0);
        });
    }

    @Test
    void bothSettingsOffKeepTheMinimumPaymentsAndThePrincipalIsStillOwedAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(false, false), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            chargeback(loanId, repaymentId, "2026-01-20", 50);

            advanceBusinessDateWithCob(loanId, "2026-01-20", "2026-02-02");

            assertDelinquency(loanId, 1, 1000, 1000, 0);
            assertTrue(delinquencyPeriod(loanId, 1).getMinPaymentCriteriaMet(), "period 1 is met");
            assertBreach(loanId, 1, 1000, 1000, 0);
            assertFalse(breachPeriod(loanId, 1).getBreach(), "period 1 is not breached");
            assertPrincipalOutstanding(loanId, 8050);
        });
    }

    @Test
    void undoInALaterPeriodTakesTheChargebackBackFromItsOwnPeriod() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 1000);
            final Long chargebackId = chargeback(loanId, repaymentId, "2026-01-20", 50);
            advanceBusinessDateWithCob(loanId, "2026-01-20", "2026-02-05");

            undoWcTransaction(loanId, chargebackId);

            assertDelinquency(loanId, 1, 1000, 1000, 0);
            assertTrue(delinquencyPeriod(loanId, 1).getMinPaymentCriteriaMet(), "period 1 is met without the chargeback");
            assertDelinquency(loanId, 2, 1000, 0, 1000);
            assertBreach(loanId, 1, 1000, 1000, 0);
            assertFalse(breachPeriod(loanId, 1).getBreach(), "period 1 is not breached without the chargeback");
            assertBreach(loanId, 2, 1000, 0, 1000);
            assertEqualBigDecimal(BigDecimal.ZERO, getBreachPastDueAmount(loanId), "breach past due amount");
        });
    }

    /**
     * The backdated repayment pays 20 of the chargeback with an overpayment, and these 20 must not count two times. It
     * also pays the loan off before the chargeback, so a new period starts on the chargeback date.
     */
    @Test
    void overpaymentOfABackdatedRepaymentCountsOnce() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 1000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 500);
            final Long chargebackId = chargeback(loanId, repaymentId, "2026-01-20", 50);
            assertDelinquency(loanId, 1, 1050, 500, 550);
            assertBreach(loanId, 1, 1050, 500, 550);

            repay(loanId, "2026-01-21", "10 January 2026", 520);

            assertPrincipalOutstanding(loanId, 30);
            assertDelinquency(loanId, 1, 1000, 1020, 0);
            assertBreach(loanId, 1, 1000, 1020, 0);
            assertDelinquency(loanId, 2, 30, 0, 30);
            assertBreach(loanId, 2, 30, 0, 30);

            undoWcTransaction(loanId, chargebackId);

            assertEquals(1, wcLoanHelper.getDelinquencyRangeSchedule(loanId).size(), "delinquency periods after the undo");
            assertEquals(1, getBreachSchedule(loanId).size(), "breach periods after the undo");

            assertDelinquency(loanId, 1, 1000, 1020, 0);
            assertBreach(loanId, 1, 1000, 1020, 0);
        });
    }

    /**
     * The overpayment of 30 pays the full chargeback, so no breach period starts on it. The undo of the payoff opens
     * the loan again, and the next COB makes the period. The period must include the chargeback.
     */
    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void aBreachPeriodThatStartsAfterTheUndoOfThePayoffIncludesTheChargeback(final boolean raisesMinimumPayments) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(raisesMinimumPayments, raisesMinimumPayments), 3000);
            final Long payoffId = repay(loanId, "2026-01-10", "10 January 2026", 3000);
            final Long repaymentId = repay(loanId, "2026-01-10", "10 January 2026", 30);
            final Long chargebackId = chargeback(loanId, repaymentId, "2026-02-10", 5);
            setBusinessDate("2026-02-20");
            undoWcTransaction(loanId, payoffId);

            advanceBusinessDateWithCob(loanId, "2026-02-20", "2026-02-21");

            final long expected = raisesMinimumPayments ? 1005 : 1000;
            assertPrincipalOutstanding(loanId, 2975);
            assertBreach(loanId, 1, 1000, 30, 970);
            assertBreach(loanId, 2, expected, 0, expected);

            advanceBusinessDateWithCob(loanId, "2026-02-21", "2026-03-03");

            assertTrue(breachPeriod(loanId, 2).getBreach(), "period 2 is breached");
            assertBreach(loanId, 3, 1000, 0, 1000);
            assertEqualBigDecimal(BigDecimal.valueOf(970 + expected), getBreachPastDueAmount(loanId), "breach past due amount");

            undoWcTransaction(loanId, chargebackId);

            assertBreach(loanId, 2, 1000, 0, 1000);
            assertEqualBigDecimal(BigDecimal.valueOf(1970), getBreachPastDueAmount(loanId), "breach past due amount after the undo");
        });
    }

    /**
     * The customer pays in February while the loan is overpaid, so the repayment is in no breach period. The undo of
     * the payoff opens the loan again, and the next COB makes the period. The period must count the repayment.
     */
    @ParameterizedTest
    @ValueSource(longs = { 30, 1000 })
    void aBreachPeriodThatStartsAfterTheUndoOfThePayoffCountsTheRepayment(final long paid) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(null, null), 5000);
            final Long payoffId = repay(loanId, "2026-01-10", "10 January 2026", 5000);
            final Long repaymentId = repay(loanId, "2026-02-10", "10 February 2026", paid);
            setBusinessDate("2026-02-20");
            undoWcTransaction(loanId, payoffId);

            advanceBusinessDateWithCob(loanId, "2026-02-20", "2026-02-21");

            assertBreach(loanId, 1, 1000, 0, 1000);
            assertBreach(loanId, 2, 1000, paid, 1000 - paid);

            advanceBusinessDateWithCob(loanId, "2026-02-21", "2026-03-03");

            assertEquals(paid < 1000, breachPeriod(loanId, 2).getBreach(), "breach of period 2");
            assertEqualBigDecimal(BigDecimal.valueOf(2000 - paid), getBreachPastDueAmount(loanId), "breach past due amount");

            undoWcTransaction(loanId, repaymentId);

            assertBreach(loanId, 2, 1000, 0, 1000);
            assertTrue(breachPeriod(loanId, 2).getBreach(), "period 2 is breached after the undo");
        });
    }

    /** Period 1 ends with 400 paid and 500 principal outstanding, so its minimum payment is 900 and not 1,000. */
    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void chargebackAfterACappedPeriodDoesNotChangeThatPeriod(final boolean raisesMinimumPayments) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(raisesMinimumPayments, raisesMinimumPayments), 900);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 400);
            advanceBusinessDateWithCob(loanId, "2026-01-06", "2026-02-05");
            assertDelinquency(loanId, 1, 900, 400, 500);
            assertBreach(loanId, 1, 900, 400, 500);

            final Long chargebackId = chargeback(loanId, repaymentId, "2026-02-05", 100);

            assertPrincipalOutstanding(loanId, 600);
            assertDelinquency(loanId, 1, 900, 400, 500);
            assertBreach(loanId, 1, 900, 400, 500);
            assertDelinquency(loanId, 2, 600, 0, 600);
            assertBreach(loanId, 2, 600, 0, 600);

            undoWcTransaction(loanId, chargebackId);

            assertDelinquency(loanId, 1, 900, 400, 500);
            assertBreach(loanId, 1, 900, 400, 500);
            assertDelinquency(loanId, 2, 500, 0, 500);
            assertBreach(loanId, 2, 500, 0, 500);
        });
    }

    /**
     * Period 2 ends with 400 paid and 500 principal outstanding, so its minimum payment is 900. The repayment of 600
     * after the chargeback pays 500 into period 2 and 100 into period 3. A new calculation must give the same amounts.
     */
    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void reprocessKeepsARepaymentThatPaidACappedPeriodAfterAChargeback(final boolean raisesDelinquency) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(raisesDelinquency, null), 2900);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 2000);
            advanceBusinessDateWithCob(loanId, "2026-01-06", "2026-02-05");
            repay(loanId, "2026-02-05", "05 February 2026", 400);
            advanceBusinessDateWithCob(loanId, "2026-02-05", "2026-03-10");
            assertDelinquency(loanId, 2, 900, 400, 500);

            chargeback(loanId, repaymentId, "2026-03-10", 1500);
            repay(loanId, "2026-03-10", "10 March 2026", 600);

            final long expected = raisesDelinquency ? 1500 : 1000;
            assertDelinquency(loanId, 2, 900, 900, 0);
            assertDelinquency(loanId, 3, expected, 100, expected - 100);

            final Long chargebackId = chargeback(loanId, repaymentId, "2026-03-10", 10);
            undoWcTransaction(loanId, chargebackId);

            assertPrincipalOutstanding(loanId, 1400);
            assertDelinquency(loanId, 1, 1000, 2000, 0);
            assertDelinquency(loanId, 2, 900, 900, 0);
            assertDelinquency(loanId, 3, expected, 100, expected - 100);
        });
    }

    /**
     * The checkpoint of 14 January needs 50% of the minimum payment. The 500 paid is sufficient for a minimum payment
     * of 1,000, but not for 1,050.
     */
    @Test
    void nearBreachUsesTheRaisedMinimumPaymentAtACheckpointInThePast() {
        runAt(START, () -> {
            final Long nearBreachId = nearBreachHelper
                    .create(new WorkingCapitalNearBreachRequest().nearBreachName(Utils.uniqueRandomStringGenerator("WC_NB_", 8))
                            .nearBreachThreshold(BigDecimal.valueOf(50)).nearBreachFrequency(14).nearBreachFrequencyType("DAYS"))
                    .getResourceId();
            final Long loanId = disburse(createProduct(null, null, nearBreachId), 9000);
            final Long repaymentId = repay(loanId, "2026-01-06", "06 January 2026", 500);
            advanceBusinessDateWithCob(loanId, "2026-01-06", "2026-01-20");
            assertFalse(breachPeriod(loanId, 1).getNearBreach(), "near breach before the chargeback");

            final Long chargebackId = chargeback(loanId, repaymentId, "2026-01-20", 50);

            assertBreach(loanId, 1, 1050, 500, 550);
            assertTrue(breachPeriod(loanId, 1).getNearBreach(), "near breach after the chargeback");

            undoWcTransaction(loanId, chargebackId);

            assertBreach(loanId, 1, 1000, 500, 500);
            assertFalse(breachPeriod(loanId, 1).getNearBreach(), "near breach after the undo");
        });
    }

    private Long createProduct(final Boolean raisesDelinquency, final Boolean raisesBreach) {
        return createProduct(raisesDelinquency, raisesBreach, null);
    }

    private Long createProduct(final Boolean raisesDelinquency, final Boolean raisesBreach, final Long nearBreachId) {
        final Long rangeId = createDelinquencyRange(Utils.uniqueRandomStringGenerator("WCL_CB_", 8), 1, 30);
        final Long bucketId = WorkingCapitalLoanDelinquencyRangeScheduleHelper
                .createWorkingCapitalLoanDelinquencyBucket(List.of(rangeId), 30, 0, BigDecimal.valueOf(1000), FLAT_MINIMUM_PAYMENT)
                .getResourceId();
        final Long breachId = breachHelper.create(breachHelper.createBreachRequest(Utils.randomStringGenerator("WC_BREACH_", 8), 30, "DAYS",
                "FLAT", BigDecimal.valueOf(1000)));
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder()
                .withName("WCL CB min " + Utils.uniqueRandomStringGenerator("", 8)).withShortName(Utils.uniqueRandomStringGenerator("", 4))
                .withDelinquencyBucketId(bucketId).withBreachId(breachId).withNearBreachId(nearBreachId).withBreachGraceDays(0).build()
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

    private void assertProductSettings(final Long productId, final boolean delinquency, final boolean breach) {
        final GetWorkingCapitalLoanProductsProductIdResponse product = productHelper.retrieveWorkingCapitalLoanProductById(productId);
        assertEquals(delinquency, product.getChargebackRaisesDelinquencyMinimumPayment(), "delinquency setting of the product");
        assertEquals(breach, product.getChargebackRaisesBreachMinimumPayment(), "breach setting of the product");
    }

    private void assertLoanSettings(final Long loanId, final boolean delinquency, final boolean breach) {
        final GetWorkingCapitalLoansLoanIdResponse loan = getWcLoanDetails(loanId);
        assertEquals(delinquency, loan.getChargebackRaisesDelinquencyMinimumPayment(), "delinquency setting of the loan");
        assertEquals(breach, loan.getChargebackRaisesBreachMinimumPayment(), "breach setting of the loan");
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
