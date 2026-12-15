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
package org.apache.fineract.portfolio.loanproduct.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearCustomStrategyType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.DefaultScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModelRepaymentPeriod;
import org.apache.fineract.portfolio.loanaccount.service.ProgressiveLoanInterestScheduleModelParserServiceGsonImpl;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.apache.fineract.portfolio.loanproduct.domain.LoanPreCloseInterestCalculationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * A rate entered per day is charged as entered with ACTUAL days in year, also in a leap year. 0.1% a day on 10,000, one
 * repayment period. It is stored as 36.5% a year. A rate change, a series of them (a floating rate), a re-amortization,
 * an interest pause and a down payment charge balance * rate per day * days with the same 365.
 */
class ProgressiveEMICalculatorDailyRateTest {

    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_EVEN);
    private static final CurrencyData CURRENCY = new CurrencyData("USD", "USD", 2, 1, "$", "USD");

    private static final LocalDate[] MONTH_STARTS = { LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1),
            LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1) };

    private final ProgressiveEMICalculator emiCalculator = new ProgressiveEMICalculator(new DefaultScheduledDateGenerator());
    private MockedStatic<ThreadLocalContextUtil> threadLocalContextUtil;
    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        threadLocalContextUtil = Mockito.mockStatic(ThreadLocalContextUtil.class);
        moneyHelper = Mockito.mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(MC);
    }

    @AfterEach
    void tearDown() {
        threadLocalContextUtil.close();
        moneyHelper.close();
    }

    @ParameterizedTest(name = "{0} {1} {2} to {3} = {5}")
    @CsvSource({ //
            "DAYS, ACTUAL, 2024-01-01, 2024-02-01, , 310.00", //
            "DAYS, ACTUAL, 2023-12-15, 2024-01-15, , 310.00", //
            "DAYS, ACTUAL, 2025-01-01, 2025-02-01, , 310.00", //
            "DAYS, DAYS_30, 2024-01-01, 2024-02-01, , 300.00", //
            // with 30 day months a period across a year end is still charged for its actual days
            "DAYS, DAYS_30, 2024-12-15, 2025-01-15, , 310.00", //
            "DAYS, ACTUAL, 2024-02-01, 2024-03-01, FEB_29_PERIOD_ONLY, 290.00", //
            "MONTHS, ACTUAL, 2024-01-01, 2024-02-01, , 309.15", //
            "MONTHS, ACTUAL, 2023-12-15, 2024-01-15, , 309.59" })
    void interestOfOnePeriod(PeriodFrequencyType interestFrequency, DaysInMonthType daysInMonthType, LocalDate from, LocalDate to,
            DaysInYearCustomStrategyType customStrategy, String expectedInterest) {
        final ProgressiveLoanInterestScheduleModel model = model(interestFrequency, daysInMonthType, InterestMethod.DECLINING_BALANCE,
                customStrategy, from, to);

        assertThat(model.repaymentPeriods().getFirst().getDueInterest().getAmount()).isEqualByComparingTo(expectedInterest);
    }

    /**
     * FEB_29_PERIOD_ONLY changes the days in year only for a period that contains 29 February. A rate entered per day
     * is charged as entered whether it does or not, also in a period that crosses 31 December.
     */
    @ParameterizedTest(name = "{0} to {1}: {2}")
    @CsvSource({ //
            "2024-02-01, 2024-03-01, contains 29 February", //
            "2024-04-01, 2024-05-01, in 2024 without 29 February", //
            "2023-12-15, 2024-01-15, crosses 31 December without 29 February", //
            "2023-12-15, 2024-03-15, crosses 31 December and contains 29 February" })
    void aRatePerDayIsChargedAsEnteredWithFeb29PeriodOnly(LocalDate from, LocalDate to, String description) {
        final ProgressiveLoanInterestScheduleModel model = model(PeriodFrequencyType.DAYS, DaysInMonthType.ACTUAL,
                InterestMethod.DECLINING_BALANCE, DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY, from, to);

        // 10,000 * 0.001 * the actual days
        final BigDecimal expectedInterest = BigDecimal.valueOf(10_000).multiply(new BigDecimal("0.001"))
                .multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(from, to)));
        assertThat(model.repaymentPeriods().getFirst().getDueInterest().getAmount()).isEqualByComparingTo(expectedInterest);
    }

    @Test
    void flatInterestIsChargedAsEntered() {
        final ProgressiveLoanInterestScheduleModel model = model(PeriodFrequencyType.DAYS, DaysInMonthType.ACTUAL, InterestMethod.FLAT,
                null, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1));

        assertThat(model.repaymentPeriods().getFirst().getDueInterest().getAmount()).isEqualByComparingTo("310.00");
    }

    @Test
    void aChangedRateIsConvertedWithTheSame365() {
        final ProgressiveLoanInterestScheduleModel model = model(PeriodFrequencyType.DAYS, DaysInMonthType.ACTUAL,
                InterestMethod.DECLINING_BALANCE, null, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1));

        // 73% a year is 0.2% a day. The change applies from the day before, 31 January: 30 days at 0.1% are 300.00 and
        // 1
        // day at 0.2% is 20.00
        emiCalculator.changeInterestRate(model, LocalDate.of(2024, 2, 1), new BigDecimal("73"));

        assertThat(model.repaymentPeriods().getFirst().getDueInterest().getAmount()).isEqualByComparingTo("320.00");
        // February is 73% / 365 * 29 days, not 73% / 366 * 29 days
        assertThat(model.repaymentPeriods().getLast().getInterestPeriods().getLast().getRateFactorTillPeriodDueDate())
                .isCloseTo(new BigDecimal("0.058"), within(new BigDecimal("0.000000000001")));
    }

    @Test
    void aChangedRateIsKeptWhenTheModelIsLoadedAgain() {
        final LocalDate[] dates = { LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1) };
        final ProgressiveLoanInterestScheduleModel model = model(PeriodFrequencyType.DAYS, DaysInMonthType.ACTUAL,
                InterestMethod.DECLINING_BALANCE, null, dates);
        emiCalculator.changeInterestRate(model, dates[1], new BigDecimal("73"));

        final ProgressiveLoanInterestScheduleModel loaded = reload(model, dates);

        assertThat(loaded.repaymentPeriods()).extracting(rp -> rp.getDueInterest().getAmount())
                .containsExactlyElementsOf(model.repaymentPeriods().stream().map(rp -> rp.getDueInterest().getAmount()).toList());
    }

    @Test
    void aSeriesOfRateChangesIsConvertedWithTheSame365() {
        final ProgressiveLoanInterestScheduleModel model = monthlyModel(BigDecimal.valueOf(10_000));

        // a floating rate is a series of rate changes: 73% a year (0.2% a day) from 31 January, 18.25% (0.05% a day)
        // from 29 February
        emiCalculator.changeInterestRate(model, MONTH_STARTS[1], new BigDecimal("73"));
        emiCalculator.changeInterestRate(model, LocalDate.of(2024, 3, 1), new BigDecimal("18.25"));

        final Function<LocalDate, BigDecimal> dailyRate = day -> day.isBefore(LocalDate.of(2024, 1, 31)) ? new BigDecimal("0.001")
                : day.isBefore(LocalDate.of(2024, 2, 29)) ? new BigDecimal("0.002") : new BigDecimal("0.0005");
        // January: 30 days at 0.1% and 1 day at 0.2% on 10,000
        assertThat(dueInterest(model, 0)).isEqualByComparingTo("320.00");
        // February: 28 days at 0.2%, then 1 day at 0.05%. March: 31 days at 0.05%, not 18.25% / 366 * 31
        assertThat(dueInterest(model, 1)).isEqualByComparingTo(expectedInterest(model, 1, dailyRate));
        assertThat(dueInterest(model, 2)).isEqualByComparingTo(expectedInterest(model, 2, dailyRate));
        // the same days at the 366 divisor would be charged less
        assertThat(dueInterest(model, 2)).isEqualByComparingTo(
                model.repaymentPeriods().get(2).getInterestPeriods().getFirst().getOutstandingLoanBalance().getAmount()
                        .multiply(new BigDecimal("0.0005")).multiply(BigDecimal.valueOf(31)).setScale(2, RoundingMode.HALF_EVEN));
    }

    @Test
    void reAmortizationChargesTheRateEnteredPerDay() {
        final ProgressiveLoanInterestScheduleModel model = monthlyModel(BigDecimal.valueOf(10_000));
        emiCalculator.changeInterestRate(model, MONTH_STARTS[1], new BigDecimal("73"));

        emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(model, MONTH_STARTS[1]);

        // the interest of January is moved to the first period after the re-amortization (320.00 + 580.00)
        assertThat(dueInterest(model, 1)).isEqualByComparingTo("900.00");
        // each later period is charged its balance * 0.2% * its days (29, 31 and 30 days)
        for (int i = 1; i < model.repaymentPeriods().size(); i++) {
            final RepaymentPeriod period = model.repaymentPeriods().get(i);
            final BigDecimal carried = i == 1 ? new BigDecimal("320.00") : BigDecimal.ZERO;
            final BigDecimal expected = period.getInterestPeriods().stream().map(ip -> ip.getOutstandingLoanBalance().getAmount()
                    .multiply(new BigDecimal("0.002")).multiply(BigDecimal.valueOf(ip.getLength())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add).add(carried);
            assertThat(period.getDueInterest().getAmount()).isEqualByComparingTo(expected.setScale(2, RoundingMode.HALF_EVEN));
        }
    }

    @Test
    void interestPauseAfterARateChangeSkipsThePausedDaysAtTheSameRate() {
        final ProgressiveLoanInterestScheduleModel model = monthlyModel(BigDecimal.valueOf(10_000));
        emiCalculator.changeInterestRate(model, MONTH_STARTS[1], new BigDecimal("73"));
        assertThat(dueInterest(model, 1)).isEqualByComparingTo(expectedInterest(model, 1, day -> new BigDecimal("0.002")));

        // pause 10 February to 20 February, the end date included: 11 days are not charged
        emiCalculator.applyInterestPause(model, LocalDate.of(2024, 2, 10), LocalDate.of(2024, 2, 20));

        final Function<LocalDate, BigDecimal> dailyRate = day -> !day.isBefore(LocalDate.of(2024, 2, 10))
                && !day.isAfter(LocalDate.of(2024, 2, 20)) ? BigDecimal.ZERO : new BigDecimal("0.002");
        assertThat(dueInterest(model, 1)).isEqualByComparingTo(expectedInterest(model, 1, dailyRate));
        // a period without a pause is still charged at 0.2% a day for its 31 days
        assertThat(dueInterest(model, 2)).isEqualByComparingTo(expectedInterest(model, 2, dailyRate));
    }

    @Test
    void downPaymentReducesTheBalanceTheDailyRateIsChargedOn() {
        // the down payment is taken out of the disbursed amount before it reaches the model: 10,000 with 25% down
        final ProgressiveLoanInterestScheduleModel model = monthlyModel(BigDecimal.valueOf(7_500));

        // 7,500 * 0.1% * 31 days
        assertThat(dueInterest(model, 0)).isEqualByComparingTo("232.50");
        // the balance goes down by the principal of the first installment, each day is still charged 0.1% of it
        assertThat(dueInterest(model, 1)).isEqualByComparingTo(expectedInterest(model, 1, day -> new BigDecimal("0.001")));
        assertThat(dueInterest(model, 2)).isEqualByComparingTo(expectedInterest(model, 2, day -> new BigDecimal("0.001")));
    }

    /** The balance of the period, which does not change inside it, times the rate of each of its days. */
    private static BigDecimal expectedInterest(ProgressiveLoanInterestScheduleModel model, int period,
            Function<LocalDate, BigDecimal> dailyRate) {
        final RepaymentPeriod repaymentPeriod = model.repaymentPeriods().get(period);
        final BigDecimal balance = repaymentPeriod.getInterestPeriods().getFirst().getOutstandingLoanBalance().getAmount();
        return repaymentPeriod.getFromDate().datesUntil(repaymentPeriod.getDueDate()).map(dailyRate).map(balance::multiply)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal dueInterest(ProgressiveLoanInterestScheduleModel model, int period) {
        return model.repaymentPeriods().get(period).getDueInterest().getAmount();
    }

    private ProgressiveLoanInterestScheduleModel reload(ProgressiveLoanInterestScheduleModel model, LocalDate[] dates) {
        final ProgressiveLoanInterestScheduleModelParserServiceGsonImpl parser = new ProgressiveLoanInterestScheduleModelParserServiceGsonImpl();
        final ILoanConfigurationDetails details = model(PeriodFrequencyType.DAYS, DaysInMonthType.ACTUAL, InterestMethod.DECLINING_BALANCE,
                null, dates).loanProductRelatedDetail();
        return parser.fromJson(parser.toJson(model), details, MC, null);
    }

    private ProgressiveLoanInterestScheduleModel monthlyModel(BigDecimal disbursed) {
        return model(PeriodFrequencyType.DAYS, DaysInMonthType.ACTUAL, InterestMethod.DECLINING_BALANCE, null, disbursed, MONTH_STARTS);
    }

    private ProgressiveLoanInterestScheduleModel model(PeriodFrequencyType interestFrequency, DaysInMonthType daysInMonthType,
            InterestMethod interestMethod, DaysInYearCustomStrategyType customStrategy, LocalDate... dates) {
        return model(interestFrequency, daysInMonthType, interestMethod, customStrategy, BigDecimal.valueOf(10_000), dates);
    }

    private ProgressiveLoanInterestScheduleModel model(PeriodFrequencyType interestFrequency, DaysInMonthType daysInMonthType,
            InterestMethod interestMethod, DaysInYearCustomStrategyType customStrategy, BigDecimal disbursed, LocalDate... dates) {
        final ILoanConfigurationDetails details = Mockito.mock(ILoanConfigurationDetails.class);
        Mockito.when(details.getCurrencyData()).thenReturn(CURRENCY);
        Mockito.when(details.getInterestMethod()).thenReturn(interestMethod);
        Mockito.when(details.getInterestCalculationPeriodMethod()).thenReturn(InterestCalculationPeriodMethod.DAILY);
        Mockito.when(details.getInterestPeriodFrequencyType()).thenReturn(interestFrequency);
        Mockito.when(details.getAnnualNominalInterestRate()).thenReturn(new BigDecimal("36.5"));
        Mockito.when(details.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(details.getDaysInMonthType()).thenReturn(daysInMonthType.getValue());
        Mockito.when(details.getDaysInYearCustomStrategy()).thenReturn(customStrategy);
        Mockito.when(details.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(details.getRepayEvery()).thenReturn(1);
        Mockito.when(details.isInterestRecalculationEnabled()).thenReturn(true);
        Mockito.when(details.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
        Mockito.when(details.getPreCloseInterestCalculationStrategy())
                .thenReturn(LoanPreCloseInterestCalculationStrategy.TILL_PRE_CLOSURE_DATE);

        final List<LoanScheduleModelRepaymentPeriod> periods = IntStream.range(1, dates.length).mapToObj(
                i -> LoanScheduleModelRepaymentPeriod.repayment(i, dates[i - 1], dates[i], null, null, null, null, null, null, false, MC))
                .toList();
        final ProgressiveLoanInterestScheduleModel model = emiCalculator.generatePeriodInterestScheduleModel(periods, details, null, MC);
        emiCalculator.addDisbursement(model, dates[0], Money.of(CURRENCY, disbursed));
        return model;
    }
}
