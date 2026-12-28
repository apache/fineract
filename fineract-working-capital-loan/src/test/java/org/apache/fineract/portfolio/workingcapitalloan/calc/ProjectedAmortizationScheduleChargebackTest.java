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
package org.apache.fineract.portfolio.workingcapitalloan.calc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.service.ProjectedAmortizationScheduleModelParserServiceGsonImpl;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Covers {@link ProjectedAmortizationScheduleModel#applyChargeback(LocalDate, BigDecimal)}: the principal of a
 * chargeback is a negative payment on its own date. The loan is the worked example of the design: 9,000 net, a 1,000
 * discount fee and a daily expected payment of 50. The repayments of 2026-01-02 and 2026-01-03 are made, and the
 * chargeback is posted on 2026-01-04.
 */
class ProjectedAmortizationScheduleChargebackTest {

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final CurrencyData CURRENCY = new CurrencyData("EUR", 2, null);
    private static final BigDecimal DISCOUNT_FEE = new BigDecimal("1000");
    private static final LocalDate DISBURSEMENT = LocalDate.of(2026, 1, 1);
    private static final LocalDate FIRST_REPAYMENT = LocalDate.of(2026, 1, 2);
    private static final LocalDate SECOND_REPAYMENT = LocalDate.of(2026, 1, 3);
    private static final LocalDate CHARGEBACK_DATE = LocalDate.of(2026, 1, 4);
    private static final LocalDate PLANNED_MATURITY = LocalDate.of(2026, 7, 20);
    private static final BigDecimal INSTALMENT = new BigDecimal("50");
    private static final BigDecimal FEE_EARNED_BEFORE_THE_CHARGEBACK = new BigDecimal("19.18");

    /** The worked example with the two repayments before the chargeback date already made. */
    private static ProjectedAmortizationScheduleModel repaidTwice() {
        final ProjectedAmortizationScheduleModel model = ProjectedAmortizationScheduleModel.generate(WorkingCapitalAmortizationType.EIR,
                DISCOUNT_FEE, new BigDecimal("9000"), new BigDecimal("100000"), new BigDecimal("18"), 360,
                WorkingCapitalLoanPeriodFrequencyType.DAYS, 1, DISBURSEMENT, MC, CURRENCY, DISBURSEMENT);
        model.applyPayment(FIRST_REPAYMENT, INSTALMENT);
        model.applyPayment(SECOND_REPAYMENT, INSTALMENT);
        return model;
    }

    private static ProjectedPayment rowOn(final ProjectedAmortizationScheduleModel model, final LocalDate date) {
        return model.projectedPayments().stream().filter(payment -> payment.paymentNo() > 0 && date.equals(payment.date())).findFirst()
                .orElseThrow();
    }

    private static ProjectedPayment lastRow(final ProjectedAmortizationScheduleModel model) {
        return model.projectedPayments().getLast();
    }

    /** What COB posts on the chargeback date: the total earned on it, less what was earned before it. */
    private static BigDecimal cobDeltaOnTheChargebackDate(final ProjectedAmortizationScheduleModel model) {
        return model.totalActualAmortizationAsOf(DISCOUNT_FEE, CHARGEBACK_DATE).subtract(FEE_EARNED_BEFORE_THE_CHARGEBACK);
    }

    private static void assertAmount(final String expected, final Money actual, final String what) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual.getAmount()), what + " was " + actual.getAmount());
    }

    private static void assertAmount(final String expected, final BigDecimal actual, final String what) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), what + " was " + actual);
    }

    /** Every figure of every row, so two schedules can be compared. */
    private static List<String> figures(final ProjectedAmortizationScheduleModel model) {
        return model.projectedPayments().stream().map(row -> row.paymentNo() + " " + row.date() + " "
                + Stream.of(row.expectedPaymentAmount(), row.npvValue(), row.expectedBalance(), row.actualBalance(),
                        row.expectedAmortizationAmount(), row.actualPaymentAmount(), row.actualAmortizationAmount(), row.chargebackAmount(),
                        row.chargebackAmortizationAmount(), row.incomeModification(), row.expectedDiscountFeeBalance(),
                        row.actualDiscountFeeBalance()).map(money -> money == null ? "-" : money.getAmount().toPlainString()).toList())
                .toList();
    }

    private static List<String> chargebackFigures(final ProjectedAmortizationScheduleModel model) {
        return model.chargebacks().stream()
                .map(chargeback -> chargeback.date() + " " + chargeback.amount().getAmount() + " " + chargeback.chargebackDate()).toList();
    }

    /**
     * The fee the loan earns over its whole life: what the known rows really earned (payments and chargebacks), plus
     * what the rows still to come are projected to earn.
     */
    private static BigDecimal lifetimeFee(final ProjectedAmortizationScheduleModel model) {
        return model.projectedPayments().stream().filter(payment -> payment.paymentNo() > 0).map(payment -> {
            if (payment.actualAmortizationAmount() == null) {
                return payment.expectedAmortizationAmount().getAmount();
            }
            return payment.actualAmortizationAmount().getAmount().add(payment.chargebackAmortizationAmount().getAmount());
        }).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void beforeTheChargeback_TheWorkedExampleIsOnPlan() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();

        assertAmount("9.61", rowOn(model, FIRST_REPAYMENT).actualAmortizationAmount(), "amortization of 01-02");
        assertAmount("9.57", rowOn(model, SECOND_REPAYMENT).actualAmortizationAmount(), "amortization of 01-03");
        assertAmount("0.001067814478737866356872519990442", model.effectiveInterestRate(), "daily EIR");
        assertEquals(PLANNED_MATURITY, lastRow(model).date());
        assertAmount(FEE_EARNED_BEFORE_THE_CHARGEBACK.toPlainString(), model.totalActualAmortization(), "fee earned");
    }

    /** S1: the chargeback and the instalment of the day cancel out, so COB posts nothing. */
    @Test
    void s1_chargebackWithTheInstalmentPaid_NetsToNothingAndMovesMaturityOnePeriod() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        final BigDecimal eirBefore = model.effectiveInterestRate();
        model.applyPayment(CHARGEBACK_DATE, INSTALMENT);
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);

        final ProjectedPayment row = rowOn(model, CHARGEBACK_DATE);
        assertAmount("50", row.actualPaymentAmount(), "repayment on the row");
        assertAmount("50", row.chargebackAmount(), "chargeback on the row");
        assertAmount("9.52", row.actualAmortizationAmount(), "payment amortization");
        assertAmount("-9.52", row.chargebackAmortizationAmount(), "chargeback amortization");
        assertAmount("100", row.expectedPaymentAmount(), "expected payment");
        assertAmount("9.52", row.expectedAmortizationAmount(), "expected amortization");
        assertAmount("8878.70", row.expectedBalance(), "expected balance");
        assertAmount("8919.18", row.actualBalance(), "actual balance");
        assertAmount("980.82", row.actualDiscountFeeBalance(), "actual discount fee balance");
        assertAmount("0", cobDeltaOnTheChargebackDate(model), "COB amount on the chargeback date");

        assertAmount("50", rowOn(model, CHARGEBACK_DATE.plusDays(1)).expectedPaymentAmount(), "expected payment of 01-05");
        assertAmount("9.52", rowOn(model, CHARGEBACK_DATE.plusDays(1)).expectedAmortizationAmount(), "expected amortization of 01-05");
        assertAmount("9.48", rowOn(model, CHARGEBACK_DATE.plusDays(2)).expectedAmortizationAmount(), "expected amortization of 01-06");
        assertEquals(LocalDate.of(2026, 7, 21), lastRow(model).date());
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
        assertEquals(0, eirBefore.compareTo(model.effectiveInterestRate()), "a chargeback must not change the EIR");
    }

    /** S2: a chargeback on a day with no repayment has a negative net, so COB posts an adjustment. */
    @Test
    void s2_chargebackWithoutARepayment_TakesBackTheFeeOfTheLastRepayment() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);

        final ProjectedPayment row = rowOn(model, CHARGEBACK_DATE);
        assertAmount("0", row.actualPaymentAmount(), "repayment on the row");
        assertAmount("50", row.chargebackAmount(), "chargeback on the row");
        assertAmount("0", row.actualAmortizationAmount(), "payment amortization");
        assertAmount("-9.57", row.chargebackAmortizationAmount(), "chargeback amortization");
        assertAmount("100", row.expectedPaymentAmount(), "expected payment");
        assertAmount("8878.70", row.expectedBalance(), "expected balance");
        assertAmount("8959.61", row.actualBalance(), "actual balance");
        assertAmount("-9.57", cobDeltaOnTheChargebackDate(model), "COB amount on the chargeback date");

        assertEquals(LocalDate.of(2026, 7, 22), lastRow(model).date());
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
    }

    /** S3: the borrower pays the instalment and the chargeback on the day, so the loan is back on plan. */
    @Test
    void s3_chargebackRepaidOnTheDay_KeepsThePlannedMaturity() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(CHARGEBACK_DATE, new BigDecimal("100"));
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);

        final ProjectedPayment row = rowOn(model, CHARGEBACK_DATE);
        assertAmount("19.00", row.actualAmortizationAmount(), "payment amortization");
        assertAmount("-9.48", row.chargebackAmortizationAmount(), "chargeback amortization");
        assertAmount("8878.70", row.actualBalance(), "actual balance");
        assertAmount("9.52", cobDeltaOnTheChargebackDate(model), "COB amount on the chargeback date");

        assertEquals(PLANNED_MATURITY, lastRow(model).date());
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
    }

    /** S4: S1, then no repayment on the next day. Nothing is earned on either day, and maturity moves two periods. */
    @Test
    void s4_unpaidDayAfterTheChargeback_EarnsNothingAndMovesMaturityAgain() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(CHARGEBACK_DATE, INSTALMENT);
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);
        model.acknowledgeElapsedPeriods(CHARGEBACK_DATE.plusDays(2));

        assertAmount("0", cobDeltaOnTheChargebackDate(model), "COB amount on the chargeback date");
        assertAmount(FEE_EARNED_BEFORE_THE_CHARGEBACK.toPlainString(),
                model.totalActualAmortizationAsOf(DISCOUNT_FEE, CHARGEBACK_DATE.plusDays(1)), "fee earned up to the unpaid day");
        assertEquals(LocalDate.of(2026, 7, 22), lastRow(model).date());
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
    }

    /** S5: a partial chargeback. The last instalment is the part charged back. */
    @Test
    void s5_partialChargeback_TakesBackAProportionalFeeAndLeavesAShortLastInstalment() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(CHARGEBACK_DATE, INSTALMENT);
        model.applyChargeback(CHARGEBACK_DATE, new BigDecimal("20"));

        final ProjectedPayment row = rowOn(model, CHARGEBACK_DATE);
        assertAmount("9.52", row.actualAmortizationAmount(), "payment amortization");
        assertAmount("-3.81", row.chargebackAmortizationAmount(), "chargeback amortization");
        assertAmount("70", row.expectedPaymentAmount(), "expected payment");
        assertAmount("5.71", cobDeltaOnTheChargebackDate(model), "COB amount on the chargeback date");

        assertEquals(LocalDate.of(2026, 7, 21), lastRow(model).date());
        assertAmount("20", lastRow(model).expectedPaymentAmount(), "last instalment");
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
    }

    /**
     * After a chargeback the plan is read at a lower total than before. The fee it gives there must be the fee a plan
     * that never went past that total gives, within a step and on the boundary of a step.
     */
    @Test
    void planCursor_ReadsBackAtALowerTotalAsIfItHadNeverGonePastIt() {
        final PlanCursor walkedBack = new PlanCursor(WorkingCapitalAmortizationType.EIR, null, new BigDecimal("9000"), DISCOUNT_FEE,
                new BigDecimal("100000"), new BigDecimal("18"), 360, RepaymentFrequency.DAILY, 2, MC);
        walkedBack.feeEarnedAt(new BigDecimal("400"));

        for (final String total : List.of("150", "100", "75", "20", "0")) {
            final PlanCursor fresh = new PlanCursor(WorkingCapitalAmortizationType.EIR, null, new BigDecimal("9000"), DISCOUNT_FEE,
                    new BigDecimal("100000"), new BigDecimal("18"), 360, RepaymentFrequency.DAILY, 2, MC);
            assertEquals(0, fresh.feeEarnedAt(new BigDecimal(total)).compareTo(walkedBack.feeEarnedAt(new BigDecimal(total))),
                    "fee earned at " + total);
        }
        assertEquals(0,
                walkedBack.feeEarnedAt(new BigDecimal("400"))
                        .compareTo(new PlanCursor(WorkingCapitalAmortizationType.EIR, null, new BigDecimal("9000"), DISCOUNT_FEE,
                                new BigDecimal("100000"), new BigDecimal("18"), 360, RepaymentFrequency.DAILY, 2, MC)
                                .feeEarnedAt(new BigDecimal("400"))),
                "reading forward again after a read back");
    }

    @Test
    void chargeback_LeavesTheRowsBeforeItsDateAsTheyWere() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);

        final ProjectedPayment first = rowOn(model, FIRST_REPAYMENT);
        final ProjectedPayment second = rowOn(model, SECOND_REPAYMENT);
        assertAmount("9.61", first.actualAmortizationAmount(), "amortization of 01-02");
        assertAmount("9.57", second.actualAmortizationAmount(), "amortization of 01-03");
        assertAmount("0", second.chargebackAmount(), "chargeback of 01-03");
        assertAmount("0", second.chargebackAmortizationAmount(), "chargeback amortization of 01-03");
        assertAmount(FEE_EARNED_BEFORE_THE_CHARGEBACK.toPlainString(), model.totalActualAmortizationAsOf(DISCOUNT_FEE, SECOND_REPAYMENT),
                "fee earned before the chargeback");
        assertNull(rowOn(model, CHARGEBACK_DATE.plusDays(1)).chargebackAmount(), "a projected row has no actual columns");
    }

    @Test
    void undoChargeback_RestoresTheScheduleWithoutIt() {
        final ProjectedAmortizationScheduleModel withoutChargeback = repaidTwice();
        withoutChargeback.applyPayment(CHARGEBACK_DATE, INSTALMENT);
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(CHARGEBACK_DATE, INSTALMENT);
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);

        model.undoChargeback(CHARGEBACK_DATE, INSTALMENT);

        assertTrue(model.chargebacks().isEmpty());
        assertEquals(figures(withoutChargeback), figures(model));
        assertThrows(IllegalStateException.class, () -> model.undoChargeback(CHARGEBACK_DATE, INSTALMENT));
    }

    @Test
    void chargebacks_SurviveTheStoredModel() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(CHARGEBACK_DATE, INSTALMENT);
        model.applyChargeback(CHARGEBACK_DATE, INSTALMENT);
        final ProjectedAmortizationScheduleModelParserServiceGsonImpl parser = new ProjectedAmortizationScheduleModelParserServiceGsonImpl();

        final ProjectedAmortizationScheduleModel restored = parser.fromJson(parser.toJson(model), MC, CURRENCY);

        assertEquals(List.of("2026-01-04 50.00 2026-01-04"), chargebackFigures(restored));
        assertEquals(figures(model), figures(restored));
    }

    /** A model stored before chargebacks were kept has no chargeback list: it reads as no chargebacks. */
    @Test
    void storedModelWithoutChargebacks_ReadsAsNoChargebacks() {
        final ProjectedAmortizationScheduleModelParserServiceGsonImpl parser = new ProjectedAmortizationScheduleModelParserServiceGsonImpl();
        final String json = parser.toJson(repaidTwice()).replace("\"chargebacks\":[],", "");

        final ProjectedAmortizationScheduleModel restored = parser.fromJson(json, MC, CURRENCY);

        assertTrue(restored.chargebacks().isEmpty());
        restored.applyChargeback(CHARGEBACK_DATE, INSTALMENT);
        assertAmount("-9.57", rowOn(restored, CHARGEBACK_DATE).chargebackAmortizationAmount(), "chargeback amortization");
    }

    /** A loan of 10000 that a single repayment pays off, and a chargeback ten days after the payoff row. */
    @Test
    void chargebackAfterThePayoffRow_LandsOnItsOwnDateWithEmptyRowsBeforeIt() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        final LocalDate payoffDate = CHARGEBACK_DATE;
        final LocalDate chargebackDate = payoffDate.plusDays(10);
        model.applyPayment(payoffDate, new BigDecimal("9900"));
        assertEquals(payoffDate, lastRow(model).date());
        final List<String> closedSchedule = figures(model);

        model.applyChargeback(chargebackDate, INSTALMENT);

        assertEquals(closedSchedule, figures(model).subList(0, closedSchedule.size()), "rows up to the payoff");
        for (LocalDate date = payoffDate.plusDays(1); date.isBefore(chargebackDate); date = date.plusDays(1)) {
            final ProjectedPayment gapRow = rowOn(model, date);
            assertAmount("0", gapRow.expectedPaymentAmount(), "expected payment of " + date);
            assertAmount("0", gapRow.actualPaymentAmount(), "actual payment of " + date);
            assertAmount("0", gapRow.expectedAmortizationAmount(), "expected amortization of " + date);
            assertAmount("0", gapRow.actualAmortizationAmount(), "actual amortization of " + date);
            assertAmount("0", gapRow.chargebackAmount(), "chargeback of " + date);
            assertAmount("0", gapRow.actualBalance(), "actual balance of " + date);
        }
        final ProjectedPayment row = rowOn(model, chargebackDate);
        assertAmount("50", row.chargebackAmount(), "chargeback on the row");
        assertAmount("50", row.expectedPaymentAmount(), "expected payment");
        assertTrue(row.chargebackAmortizationAmount().getAmount().signum() < 0, "chargeback amortization");
        assertEquals(chargebackDate.plusDays(1), lastRow(model).date());
        assertAmount("50", lastRow(model).expectedPaymentAmount(), "expected payment after the chargeback");
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");

        model.undoChargeback(chargebackDate, INSTALMENT);
        assertEquals(closedSchedule, figures(model), "schedule after the undo");
    }

    @Test
    void chargebackAfterThePayoffRow_SurvivesTheStoredModelAndABackdatedRepayment() {
        final LocalDate payoffDate = CHARGEBACK_DATE;
        final LocalDate chargebackDate = payoffDate.plusDays(10);
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(payoffDate, new BigDecimal("9900"));
        model.applyChargeback(chargebackDate, new BigDecimal("500"));
        final ProjectedAmortizationScheduleModelParserServiceGsonImpl parser = new ProjectedAmortizationScheduleModelParserServiceGsonImpl();

        final ProjectedAmortizationScheduleModel restored = parser.fromJson(parser.toJson(model), MC, CURRENCY);
        assertEquals(figures(model), figures(restored));

        final BigDecimal expectedOnTheChargebackDate = rowOn(model, chargebackDate).expectedPaymentAmount().getAmount();
        restored.undoPayment(payoffDate, new BigDecimal("9900"));
        restored.applyPayment(payoffDate.minusDays(1), new BigDecimal("100"));
        restored.applyPayment(payoffDate, new BigDecimal("9800"));
        assertAmount(expectedOnTheChargebackDate.toPlainString(), rowOn(restored, chargebackDate).expectedPaymentAmount(),
                "expected payment on the chargeback date");
        assertAmount("500", rowOn(restored, chargebackDate).actualBalance().getAmount().add(lifetimeFeeStillToEarn(restored)),
                "money still to collect");
        assertEquals(lastRow(model).date(), lastRow(restored).date());
    }

    /** The fee that the rows after the last known row still earn. */
    private static BigDecimal lifetimeFeeStillToEarn(final ProjectedAmortizationScheduleModel model) {
        return model.projectedPayments().stream().filter(row -> row.paymentNo() > 0 && row.actualAmortizationAmount() == null)
                .map(row -> row.expectedAmortizationAmount().getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** With weekly instalments the row carries the due date. */
    @Test
    void chargebackAfterThePayoff_WithWeeklyInstalments() {
        final ProjectedAmortizationScheduleModel model = ProjectedAmortizationScheduleModel.generate(WorkingCapitalAmortizationType.EIR,
                DISCOUNT_FEE, new BigDecimal("9000"), new BigDecimal("100000"), new BigDecimal("18"), 360,
                WorkingCapitalLoanPeriodFrequencyType.WEEKS, 1, DISBURSEMENT, MC, CURRENCY, DISBURSEMENT);
        model.applyPayment(LocalDate.of(2026, 1, 6), new BigDecimal("10000"));
        assertEquals(LocalDate.of(2026, 1, 8), lastRow(model).date());

        model.applyChargeback(LocalDate.of(2026, 1, 28), INSTALMENT);

        assertAmount("50", rowOn(model, LocalDate.of(2026, 1, 29)).chargebackAmount(), "chargeback");
        assertAmount("0", rowOn(model, LocalDate.of(2026, 1, 15)).expectedPaymentAmount(), "expected payment of a gap row");
        assertAmount("0", rowOn(model, LocalDate.of(2026, 1, 22)).expectedPaymentAmount(), "expected payment of a gap row");
    }

    /** The payoff is dated before the rate change, so the change has nothing to re-price until the chargeback. */
    @Test
    void chargebackAfterThePayoffRow_BillsAtTheLatestRate() {
        final LocalDate rateChangeDate = CHARGEBACK_DATE.plusDays(4);
        final LocalDate chargebackDate = CHARGEBACK_DATE.plusDays(10);
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyRateChange(new BigDecimal("36"), rateChangeDate, rateChangeDate);
        model.applyPayment(CHARGEBACK_DATE, new BigDecimal("9900"));

        model.applyChargeback(chargebackDate, new BigDecimal("1000"));

        assertAmount("100", rowOn(model, chargebackDate.plusDays(1)).expectedPaymentAmount(), "expected payment after the chargeback");
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
    }

    /**
     * A rebuild replays the history in date order, so the rate change comes when the loan is paid off. A change that is
     * recorded before the payoff gives the same schedule.
     */
    @ParameterizedTest
    @ValueSource(ints = { 1, 4, 9 })
    void rateChangeReplayedAfterThePayoff_BuildsTheSameSchedule(final int daysAfterThePayoff) {
        final LocalDate rateChangeDate = CHARGEBACK_DATE.plusDays(daysAfterThePayoff);
        final LocalDate chargebackDate = CHARGEBACK_DATE.plusDays(10);
        final BigDecimal newRate = new BigDecimal("36");
        final ProjectedAmortizationScheduleModel booked = repaidTwice();
        booked.applyRateChange(newRate, rateChangeDate, CHARGEBACK_DATE);
        booked.applyPayment(CHARGEBACK_DATE, new BigDecimal("9900"));
        booked.applyChargeback(chargebackDate, new BigDecimal("1000"));

        final ProjectedAmortizationScheduleModel replayed = repaidTwice();
        replayed.applyPayment(CHARGEBACK_DATE, new BigDecimal("9900"));
        final List<String> closedSchedule = figures(replayed);
        replayed.applyRateChange(newRate, rateChangeDate, chargebackDate);
        assertEquals(closedSchedule, figures(replayed), "the change re-prices nothing on a paid off loan");
        replayed.applyChargeback(chargebackDate, new BigDecimal("1000"));

        assertEquals(booked.rateChanges(), replayed.rateChanges());
        assertEquals(figures(booked), figures(replayed));
        assertAmount("100", rowOn(replayed, chargebackDate.plusDays(1)).expectedPaymentAmount(), "expected payment after the chargeback");
    }

    /** The empty rows before the first chargeback are known rows with a balance of zero. */
    @Test
    void rateChangeBetweenThePayoffAndALaterRow_IsAccepted() {
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyPayment(CHARGEBACK_DATE, new BigDecimal("9900"));
        model.applyChargeback(CHARGEBACK_DATE.plusDays(10), new BigDecimal("1000"));

        model.applyRateChange(new BigDecimal("36"), CHARGEBACK_DATE.plusDays(4), CHARGEBACK_DATE.plusDays(10));

        assertAmount("100", rowOn(model, CHARGEBACK_DATE.plusDays(11)).expectedPaymentAmount(), "expected payment after the chargeback");
    }

    /** Without a discount fee nothing is left to earn, but the new rate still sets the instalment. */
    @ParameterizedTest
    @EnumSource(WorkingCapitalAmortizationType.class)
    void chargebackAfterThePayoffRow_BillsAtTheLatestRateWithoutADiscountFee(final WorkingCapitalAmortizationType amortizationType) {
        final LocalDate chargebackDate = CHARGEBACK_DATE.plusDays(10);
        final ProjectedAmortizationScheduleModel model = ProjectedAmortizationScheduleModel.generate(amortizationType, BigDecimal.ZERO,
                new BigDecimal("9000"), new BigDecimal("100000"), new BigDecimal("18"), 360, WorkingCapitalLoanPeriodFrequencyType.DAYS, 1,
                DISBURSEMENT, MC, CURRENCY, DISBURSEMENT);
        model.applyRateChange(new BigDecimal("36"), CHARGEBACK_DATE.plusDays(4), CHARGEBACK_DATE);
        model.applyPayment(CHARGEBACK_DATE, new BigDecimal("9000"));

        model.applyChargeback(chargebackDate, new BigDecimal("1000"));

        assertAmount("100", rowOn(model, chargebackDate.plusDays(1)).expectedPaymentAmount(), "expected payment after the chargeback");
        assertEquals(chargebackDate.plusDays(10), lastRow(model).date());
    }

    /** A day that goes by unpaid keeps the expected payment that it had before. */
    @Test
    void chargebackAfterThePayoffRow_BillsAtTheLatestRateOnElapsedDaysToo() {
        final LocalDate chargebackDate = CHARGEBACK_DATE.plusDays(10);
        final ProjectedAmortizationScheduleModel model = repaidTwice();
        model.applyRateChange(new BigDecimal("36"), CHARGEBACK_DATE.plusDays(4), CHARGEBACK_DATE);
        model.applyPayment(CHARGEBACK_DATE, new BigDecimal("9900"));
        model.applyChargeback(chargebackDate, new BigDecimal("1000"));

        model.applyPayment(chargebackDate.plusDays(3), INSTALMENT);

        for (int day = 1; day <= 4; day++) {
            assertAmount("100", rowOn(model, chargebackDate.plusDays(day)).expectedPaymentAmount(), "expected payment on day " + day);
        }
        assertAmount("1000.00", lifetimeFee(model), "fee over the life of the loan");
    }
}
