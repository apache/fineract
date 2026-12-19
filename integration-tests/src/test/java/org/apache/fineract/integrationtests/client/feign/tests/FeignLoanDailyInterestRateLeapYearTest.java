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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 0.1% a day with ACTUAL days in year: every installment is charged the outstanding principal * 0.1% * its days, in a
 * leap year, across a year end and in a non leap year. January 2024 on 10,000 is 310.00, not 36.5% / 366 * 31 = 309.15.
 */
public class FeignLoanDailyInterestRateLeapYearTest extends FeignLoanTestBase {

    private static final double PRINCIPAL = 10000.0;
    private static final double DAILY_RATE = 0.1;
    private static final int PER_DAY = 0;
    private static final java.util.function.UnaryOperator<PostLoanProductsRequest> RECALC = product -> product//
            .isInterestRecalculationEnabled(true)//
            .interestRecalculationCompoundingMethod(LoanTestData.InterestRecalculationCompoundingMethod.NONE)//
            .rescheduleStrategyMethod(LoanTestData.RescheduleStrategyMethod.ADJUST_LAST_UNPAID_PERIOD)//
            .recalculationRestFrequencyType(LoanTestData.RecalculationRestFrequencyType.DAILY)//
            .recalculationRestFrequencyInterval(1);

    @ParameterizedTest
    @ValueSource(strings = { "01 January 2024", "15 December 2023", "01 January 2025" })
    void cumulativeLoanChargesTheRateEnteredPerDay(String startDate) {
        assertScheduleInterest(fourInstallmentsCumulative(), false, startDate);
    }

    @ParameterizedTest
    @ValueSource(strings = { "01 January 2024", "15 December 2023", "01 January 2025" })
    void progressiveLoanChargesTheRateEnteredPerDay(String startDate) {
        assertScheduleInterest(fourInstallmentsProgressiveWithAdvancedAllocation(), true, startDate);
    }

    private void assertScheduleInterest(PostLoanProductsRequest product, boolean progressive, String startDate) {
        runAt(startDate, () -> {
            final Long clientId = createClient(startDate);
            final Long productId = createLoanProduct(product//
                    .principal(PRINCIPAL)//
                    .maxPrincipal(PRINCIPAL)//
                    .interestRatePerPeriod(DAILY_RATE)//
                    .interestRateFrequencyType(PER_DAY)//
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)//
                    .daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL)//
                    .daysInYearType(LoanTestData.DaysInYearType.ACTUAL));

            final PostLoansRequest application = progressive
                    ? LoanRequestBuilders.applyProgressiveLoan(clientId, productId, startDate, PRINCIPAL, 4, DAILY_RATE)
                    : LoanRequestBuilders.applyCumulativeLoan(clientId, productId, startDate, PRINCIPAL, 4, DAILY_RATE);
            final Long loanId = applyForLoan(application);
            approveLoan(loanId, LoanRequestBuilders.approveLoan(PRINCIPAL, startDate));
            disburseLoan(loanId, LoanRequestBuilders.disburseLoan(PRINCIPAL, startDate));

            // period 0 is the disbursement
            final var periods = getLoanDetails(loanId).getRepaymentSchedule().getPeriods();
            BigDecimal outstanding = BigDecimal.valueOf(PRINCIPAL);
            for (var period : periods.subList(1, periods.size())) {
                final long days = ChronoUnit.DAYS.between(period.getFromDate(), period.getDueDate());
                final BigDecimal expected = outstanding.multiply(new BigDecimal("0.001")).multiply(BigDecimal.valueOf(days)).setScale(2,
                        RoundingMode.HALF_EVEN);
                final BigDecimal interest = period.getInterestOriginalDue();
                assertEquals(0, expected.compareTo(interest),
                        () -> "interest of the installment due " + period.getDueDate() + " was " + interest + ", expected " + expected);
                outstanding = outstanding.subtract(period.getPrincipalDue());
            }
        });
    }

    @org.junit.jupiter.api.Test
    void progressiveLoanWithDownPaymentChargesTheRateEnteredPerDayOnWhatIsLeft() {
        final String startDate = "01 January 2024";
        runAt(startDate, () -> {
            final Long loanId = createDisbursedLoan(startDate, product -> product//
                    .enableDownPayment(true)//
                    .disbursedAmountPercentageForDownPayment(new BigDecimal("25"))//
                    .enableAutoRepaymentForDownPayment(true));

            // 25% of 10,000 is taken at disbursement, the daily rate is charged on the 7,500 left
            final var periods = getLoanDetails(loanId).getRepaymentSchedule().getPeriods();
            BigDecimal outstanding = BigDecimal.valueOf(PRINCIPAL);
            for (var period : periods.subList(1, periods.size())) {
                if (Boolean.TRUE.equals(period.getDownPaymentPeriod())) {
                    outstanding = outstanding.subtract(period.getPrincipalDue());
                    continue;
                }
                assertInterest(period, outstanding, 0);
                outstanding = outstanding.subtract(period.getPrincipalDue());
            }
        });
    }

    @org.junit.jupiter.api.Test
    void progressiveLoanChargesTheRateEnteredPerDayAfterAReAmortization() {
        final String startDate = "01 January 2024";
        final java.util.concurrent.atomic.AtomicReference<Long> loanIdRef = new java.util.concurrent.atomic.AtomicReference<>();
        runAt(startDate, () -> loanIdRef.set(createDisbursedLoan(startDate, RECALC)));
        runAt("10 February 2024", () -> reAmortizeLoan(loanIdRef.get(), "DEFAULT"));
        runAt("10 February 2024", () -> {
            final var periods = getLoanDetails(loanIdRef.get()).getRepaymentSchedule().getPeriods();
            // the installments after the one the re-amortization falls in carry no moved interest
            BigDecimal outstanding = BigDecimal.valueOf(PRINCIPAL);
            int checked = 0;
            for (var period : periods.subList(1, periods.size())) {
                if (period.getFromDate().isAfter(java.time.LocalDate.of(2024, 2, 10))) {
                    assertInterest(period, outstanding, 0);
                    checked++;
                }
                outstanding = outstanding.subtract(period.getPrincipalDue());
            }
            assertEquals(true, checked >= 1, "installments checked after the re-amortization");
        });
    }

    @org.junit.jupiter.api.Test
    void progressiveLoanSkipsOnlyThePausedDaysAtTheRateEnteredPerDay() {
        final String startDate = "01 January 2024";
        runAt(startDate, () -> {
            final Long loanId = createDisbursedLoan(startDate, RECALC);
            // the end date is included: 10 to 20 February are 11 days
            loanHelper.createInterestPause(loanId, new org.apache.fineract.client.models.InterestPauseRequestDto().startDate("2024-02-10")
                    .endDate("2024-02-20").dateFormat("yyyy-MM-dd").locale("en"));

            final var periods = getLoanDetails(loanId).getRepaymentSchedule().getPeriods();
            BigDecimal outstanding = BigDecimal.valueOf(PRINCIPAL);
            for (var period : periods.subList(1, periods.size())) {
                final boolean february = period.getDueDate().equals(java.time.LocalDate.of(2024, 3, 1));
                assertInterest(period, outstanding, february ? 11 : 0);
                outstanding = outstanding.subtract(period.getPrincipalDue());
            }
        });
    }

    private Long createDisbursedLoan(String startDate, java.util.function.UnaryOperator<PostLoanProductsRequest> customizer) {
        final Long clientId = createClient(startDate);
        final Long productId = createLoanProduct(customizer.apply(fourInstallmentsProgressiveWithAdvancedAllocation()//
                .principal(PRINCIPAL)//
                .maxPrincipal(PRINCIPAL)//
                .interestRatePerPeriod(DAILY_RATE)//
                .interestRateFrequencyType(PER_DAY)//
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)//
                .daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL)//
                .daysInYearType(LoanTestData.DaysInYearType.ACTUAL)));
        final Long loanId = applyForLoan(
                LoanRequestBuilders.applyProgressiveLoan(clientId, productId, startDate, PRINCIPAL, 4, DAILY_RATE));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(PRINCIPAL, startDate));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(PRINCIPAL, startDate));
        return loanId;
    }

    /** balance * 0.1% * (days of the installment - the paused days) */
    private static void assertInterest(org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod period, BigDecimal outstanding,
            long pausedDays) {
        final long days = ChronoUnit.DAYS.between(period.getFromDate(), period.getDueDate()) - pausedDays;
        final BigDecimal expected = outstanding.multiply(new BigDecimal("0.001")).multiply(BigDecimal.valueOf(days)).setScale(2,
                RoundingMode.HALF_EVEN);
        assertEquals(0, expected.compareTo(period.getInterestOriginalDue()), () -> "interest of the installment due " + period.getDueDate()
                + " was " + period.getInterestOriginalDue() + ", expected " + expected);
    }
}
