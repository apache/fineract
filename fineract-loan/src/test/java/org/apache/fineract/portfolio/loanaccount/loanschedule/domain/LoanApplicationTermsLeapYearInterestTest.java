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
package org.apache.fineract.portfolio.loanaccount.loanschedule.domain;

import static java.math.BigDecimal.ZERO;
import static java.util.Collections.emptyList;
import static org.apache.fineract.organisation.monetary.domain.MonetaryCurrency.fromApplicationCurrency;
import static org.apache.fineract.organisation.workingdays.domain.RepaymentRescheduleType.MOVE_TO_NEXT_WORKING_DAY;
import static org.apache.fineract.portfolio.common.domain.DayOfWeekType.INVALID;
import static org.apache.fineract.portfolio.common.domain.PeriodFrequencyType.MONTHS;
import static org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType.CUMULATIVE;
import static org.apache.fineract.portfolio.loanproduct.domain.AmortizationMethod.EQUAL_INSTALLMENTS;
import static org.apache.fineract.portfolio.loanproduct.domain.InterestMethod.DECLINING_BALANCE;
import static org.apache.fineract.portfolio.loanproduct.domain.InterestMethod.FLAT;
import static org.apache.fineract.portfolio.loanproduct.domain.LoanPreCloseInterestCalculationStrategy.NONE;
import static org.apache.fineract.portfolio.loanproduct.domain.RepaymentStartDateType.DISBURSEMENT_DATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.ApplicationCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.monetary.mapper.CurrencyMapper;
import org.apache.fineract.organisation.workingdays.domain.WorkingDays;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.data.HolidayDetailDTO;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

/**
 * Cumulative loans with DAILY interest and ACTUAL days in year must use 366 days in a leap year and split a period that
 * crosses a year boundary by calendar year (same as the progressive engine). This holds for declining balance interest
 * (per period) and for flat interest (the whole loan term). 12% a year on 10,000 unless stated otherwise.
 */
class LoanApplicationTermsLeapYearInterestTest {

    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_EVEN);
    private static final BigDecimal TEN_THOUSAND = BigDecimal.valueOf(10_000);

    private ApplicationCurrency currency;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil
                .setBusinessDates(new HashMap<>(new EnumMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 1, 1)))));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        currency = new ApplicationCurrency("USD", "US Dollar", 2, 0, "currency.USD", "$");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest(name = "{0} to {1} = {2}")
    @CsvSource({
            // non-leap year: 31/365
            "2023-01-01, 2023-02-01, 101.92",
            // leap year: 31/366
            "2024-01-01, 2024-02-01, 101.64",
            // 16/365 + 15/366 and 16/366 + 15/365
            "2023-12-15, 2024-01-15, 101.78", "2024-12-15, 2025-01-15, 101.77",
            // Feb 29 inside the period: 29/366
            "2024-02-15, 2024-03-15, 95.08",
            // more than two calendar years: 60/365 + 365/365 + 366/366 + 32/365
            "2022-11-01, 2025-02-01, 2702.47",
            // one day: Feb 29 and the first day of a new year take the year they end in
            "2024-02-29, 2024-03-01, 3.28", "2024-12-31, 2025-01-01, 3.29", "2023-12-31, 2024-01-01, 3.28",
            // 2100 is not a leap year, 2000 is
            "2099-12-15, 2100-01-15, 101.92", "2100-02-01, 2100-03-01, 92.05", "2000-02-01, 2000-03-01, 95.08",
            "1999-12-15, 2000-01-15, 101.78",
            // starting or ending on Jan 1 and Dec 31
            "2024-01-01, 2024-03-01, 196.72", "2023-12-01, 2023-12-31, 98.63", "2024-12-01, 2024-12-31, 98.36",
            "2023-12-31, 2024-02-01, 104.92", "2023-12-01, 2024-01-01, 101.91", "2024-12-01, 2025-01-01, 101.65" })
    void dailyActualInterestIsLeapYearAware(String periodStart, String periodEnd, String expectedInterest) {
        assertThat(interest(DaysInYearType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, periodStart, periodEnd))
                .isEqualByComparingTo(expectedInterest);
    }

    @Test
    void periodAcrossTwoNonLeapYearsEqualsTheFormerSingleMultiply() {
        // 100 billion makes a difference of 1e-12 in the rate visible in the 2 decimals of the interest
        final BigDecimal principal = new BigDecimal("100000000000");
        final BigDecimal oneDayRate = BigDecimal.valueOf(12).divide(BigDecimal.valueOf(365), MC).divide(BigDecimal.valueOf(100), MC);
        for (LocalDate start = LocalDate.of(2025, 1, 1); start.getYear() == 2025; start = start.plusDays(1)) {
            for (int days = 1; days <= 360; days++) {
                final LocalDate end = start.plusDays(days);
                if (end.getYear() != 2026) {
                    continue;
                }
                final BigDecimal expected = Money.of(fromApplicationCurrency(currency), principal)
                        .multiplyRetainScale(oneDayRate.multiply(BigDecimal.valueOf(days), MC), MC).getAmount();
                assertThat(
                        interest(DaysInYearType.ACTUAL, InterestCalculationPeriodMethod.DAILY, principal, start.toString(), end.toString()))
                        .as("%s to %s", start, end).isEqualByComparingTo(expected);
            }
        }
    }

    @ParameterizedTest(name = "{0} to {1} = {2}")
    @CsvSource({ "2024-03-01, 2024-03-01, 0.00", "2024-03-05, 2024-03-01, -13.15", "2024-01-01, 2023-01-01, -1200.00" })
    void periodNotEndingAfterItsStartKeepsTheFormerFormula(String periodStart, String periodEnd, String expectedInterest) {
        // days / 365 as before, even where the dates are in different years
        assertThat(interest(DaysInYearType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, periodStart, periodEnd))
                .isEqualByComparingTo(expectedInterest);
    }

    @Test
    void fixedDaysInYearTypesAreUnchangedInLeapYear() {
        assertThat(interest(DaysInYearType.DAYS_365, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, "2024-01-01", "2024-02-01"))
                .isEqualByComparingTo("101.92");
        assertThat(interest(DaysInYearType.DAYS_365, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, "2023-12-15", "2024-01-15"))
                .isEqualByComparingTo("101.92");
        assertThat(interest(DaysInYearType.DAYS_360, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, "2024-01-01", "2024-02-01"))
                .isEqualByComparingTo("103.33");
    }

    @Test
    void sameAsRepaymentPeriodIsUnchangedInLeapYear() {
        // 10000 * 12% / 12 whatever the days in the period
        assertThat(interest(DaysInYearType.ACTUAL, InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD, TEN_THOUSAND, "2024-01-01",
                "2024-02-01")).isEqualByComparingTo("100.00");
    }

    @ParameterizedTest(name = "{0} to {1} = {2}")
    @CsvSource({ "2023-01-01, 2023-02-01, 98.63", "2024-01-01, 2024-02-01, 98.63", "2023-12-15, 2024-01-15, 98.63" })
    void thirtyDayMonthsWithActualDaysInYearStayAtThirtyOver365(String periodStart, String periodEnd, String expectedInterest) {
        // MONTHS repayment with 30-day months charges a nominal 30 days a month, so it stays 30/365 (10000 * 12% * 30 /
        // 365)
        // in a leap year and across a year end. The progressive engine uses 30/366 here, a known limit tracked in
        // FINERACT-3194.
        assertThat(interest(DaysInYearType.ACTUAL, DaysInMonthType.DAYS_30, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                periodStart, periodEnd)).isEqualByComparingTo(expectedInterest);
    }

    @ParameterizedTest(name = "disbursed {0}: first interest {1}, total interest {2}")
    @CsvSource({ "2024-01-01, 101.64, 660.86", "2023-01-01, 101.92, 659.44" })
    void generatedScheduleOfTwelveMonthlyInstallments(String disbursement, String firstInterest, String totalInterest) {
        final LoanApplicationTerms terms = terms(DaysInYearType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                LocalDate.parse(disbursement));
        final CumulativeDecliningBalanceInterestLoanScheduleGenerator generator = new CumulativeDecliningBalanceInterestLoanScheduleGenerator(
                new DefaultScheduledDateGenerator(), new DefaultPaymentPeriodsInOneYearCalculator(),
                Mockito.mock(LoanTransactionRepository.class), Mockito.mock(CurrencyMapper.class));
        final HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);

        final LoanScheduleModel schedule = generator.generate(MC, terms, new HashSet<>(), holidayDetailDTO);

        BigDecimal interest = ZERO;
        BigDecimal principal = ZERO;
        BigDecimal first = null;
        for (LoanScheduleModelPeriod period : schedule.getPeriods()) {
            if (period.isRepaymentPeriod()) {
                first = first == null ? period.interestDue() : first;
                interest = interest.add(period.interestDue());
                principal = principal.add(period.principalDue());
            }
        }
        assertThat(first).isEqualByComparingTo(firstInterest);
        assertThat(interest).isEqualByComparingTo(totalInterest);
        assertThat(principal).isEqualByComparingTo("10000.00");
    }

    @ParameterizedTest(name = "{0} to {1} = {2}")
    @CsvSource({
            // 31/366
            "2024-01-01, 2024-02-01, 101.64",
            // one year starting on Jan 1 of a leap year: 365/366 + 1/365 (the day ending on Jan 1 takes the new year)
            "2024-01-01, 2025-01-01, 1200.01",
            // 16/365 + 350/366
            "2023-12-15, 2024-12-15, 1200.14",
            // no leap year: unchanged
            "2025-01-01, 2026-01-01, 1200.00", "2023-06-15, 2023-12-15, 601.64",
            // 364/365 + 1/366
            "2023-01-01, 2024-01-01, 1199.99",
            // one year across a leap day
            "2023-06-15, 2024-06-15, 1201.79", "2024-06-15, 2025-06-15, 1198.21",
            // Feb 29 and the first day of a year take the year they end in
            "2024-02-29, 2024-03-01, 3.28", "2023-12-31, 2024-01-01, 3.28", "2024-12-31, 2025-01-01, 3.29",
            // more than two calendar years: 60/365 + 365/365 + 366/366 + 32/365
            "2022-11-01, 2025-02-01, 2702.47",
            // 2100 is not a leap year, 2000 is
            "2099-12-15, 2100-12-15, 1200.00", "2100-01-01, 2101-01-01, 1200.00", "2000-01-01, 2001-01-01, 1200.01" })
    void flatDailyActualInterestIsLeapYearAware(String loanStart, String loanEnd, String expectedInterest) {
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                loanStart, null, loanEnd)).isEqualByComparingTo(expectedInterest);
    }

    @Test
    void flatTermWithoutLeapYearEqualsTheFormerSingleMultiply() {
        // 100 billion makes a difference of 1e-12 in the rate visible in the 2 decimals of the interest
        final BigDecimal principal = new BigDecimal("100000000000");
        final BigDecimal oneDayRate = BigDecimal.valueOf(12).divide(BigDecimal.valueOf(365), MC).divide(BigDecimal.valueOf(100), MC);
        for (LocalDate start = LocalDate.of(2025, 1, 1); start.getYear() == 2025; start = start.plusDays(7)) {
            for (int days = 1; days <= 360; days += 3) {
                final LocalDate end = start.plusDays(days);
                final BigDecimal expected = Money.of(fromApplicationCurrency(currency), principal)
                        .multiplyRetainScale(oneDayRate.multiply(BigDecimal.valueOf(days), MC), MC).getAmount();
                assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, principal,
                        start.toString(), null, end.toString())).as("%s to %s", start, end).isEqualByComparingTo(expected);
            }
        }
    }

    @ParameterizedTest(name = "{0} to {1} = {2}")
    @CsvSource({ "2024-03-01, 2024-03-01, 0.00", "2024-03-05, 2024-03-01, -13.15", "2024-01-01, 2023-01-01, -1200.00" })
    void flatTermNotEndingAfterItsStartKeepsTheFormerFormula(String loanStart, String loanEnd, String expectedInterest) {
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                loanStart, null, loanEnd)).isEqualByComparingTo(expectedInterest);
    }

    @Test
    void flatTermStartsAtTheInterestChargedFromDateWhenItIsLater() {
        // charged from 2024-01-01: 31 days of a leap year, not the 48 days from the disbursement on 2023-12-15
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                "2023-12-15", "2024-01-01", "2024-02-01")).isEqualByComparingTo("101.64");
        // an interest charged from date before the disbursement is ignored: 16/365 + 32/366
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                "2023-12-15", "2023-11-01", "2024-02-01")).isEqualByComparingTo("157.52");
    }

    @Test
    void flatInterestWithoutALoanEndDateFailsAsBefore() {
        final LoanApplicationTerms terms = terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY,
                TEN_THOUSAND, LocalDate.parse("2024-01-01"), null);

        assertThrows(IllegalArgumentException.class,
                () -> terms.calculateTotalInterestCharged(new DefaultPaymentPeriodsInOneYearCalculator(), MC));
    }

    @Test
    void flatInterestOfFixedDaysInYearTypesIsUnchangedInLeapYear() {
        assertThat(flatInterest(DaysInYearType.DAYS_365, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                "2024-01-01", null, "2025-01-01")).isEqualByComparingTo("1203.29");
        assertThat(flatInterest(DaysInYearType.DAYS_364, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                "2024-01-01", null, "2025-01-01")).isEqualByComparingTo("1206.59");
        assertThat(flatInterest(DaysInYearType.DAYS_360, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                "2024-01-01", null, "2025-01-01")).isEqualByComparingTo("1220.00");
    }

    @Test
    void flatInterestChargedForTheRepaymentPeriodIsUnchangedInLeapYear() {
        // 10000 * 12% * 12 months / 12 whatever the days of the term
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD,
                TEN_THOUSAND, "2024-01-01", null, "2025-01-01")).isEqualByComparingTo("1200.00");
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD,
                TEN_THOUSAND, "2025-01-01", null, "2026-01-01")).isEqualByComparingTo("1200.00");
    }

    @Test
    void flatDailyInterestIsChargedForTheActualDaysWithThirtyDayMonths() {
        // flat interest never used a nominal 30 day month: the days of the term count, 366 days in a leap year
        assertThat(flatInterest(DaysInYearType.ACTUAL, DaysInMonthType.DAYS_30, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                "2024-01-01", null, "2024-02-01")).isEqualByComparingTo("101.64");
    }

    @ParameterizedTest(name = "disbursed {0}: interest of each installment {1}, total interest {2}")
    @CsvSource({ "2024-01-01, 100.00, 1200.01", "2023-12-15, 100.01, 1200.14", "2025-01-01, 100.00, 1200.00" })
    void generatedFlatScheduleOfTwelveMonthlyInstallmentsSharesTheTotalEqually(String disbursement, String installmentInterest,
            String totalInterest) {
        final List<BigDecimal> interests = flatScheduleInterests(terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL,
                InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, LocalDate.parse(disbursement), null));

        assertThat(interests).hasSize(12);
        assertThat(interests.get(0)).isEqualByComparingTo(installmentInterest);
        assertThat(sum(interests)).isEqualByComparingTo(totalInterest);
    }

    @Test
    void flatInterestGraceOnInterestChargedTakesTheLeapYearTotalOutOfTheGraceInstallments() {
        // the 2 grace installments are charged no interest and each takes 1/12 of the total (100.00) out of it:
        // 1200.01 - 2 * 100.00 = 1000.01 is shared by the other 10 installments
        // (with 365 days a year it was 1203.29 - 2 * 100.27 = 1002.75)
        final List<BigDecimal> interests = flatScheduleInterests(terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL,
                InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, LocalDate.parse("2024-01-01"), null, 2, emptyList()));

        assertThat(interests).hasSize(12);
        assertThat(interests.get(0)).isEqualByComparingTo("0.00");
        assertThat(interests.get(1)).isEqualByComparingTo("0.00");
        assertThat(interests.get(2)).isEqualByComparingTo("100.00");
        assertThat(sum(interests)).isEqualByComparingTo("1000.01");
    }

    @Test
    void flatInterestOfAnExtendedRepaymentPeriodSharesTheLeapYearTotalOverTheNewInstallments() {
        // 2 installments are added from the 6th one, due 2024-07-01. The 5 before it are kept, and the 700.01 that is
        // left of the 1200.01 total is shared by the 9 installments that follow.
        final LoanTermVariationsData extendRepaymentPeriod = new LoanTermVariationsData(null, 9, LocalDate.parse("2024-07-01"),
                BigDecimal.valueOf(2), null, false);
        final List<BigDecimal> interests = flatScheduleInterests(
                terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                        LocalDate.parse("2024-01-01"), null, null, new ArrayList<>(List.of(extendRepaymentPeriod))));

        assertThat(interests).hasSize(14);
        assertThat(interests.subList(0, 5)).allSatisfy(interest -> assertThat(interest).isEqualByComparingTo("100.00"));
        assertThat(interests.subList(5, 13)).allSatisfy(interest -> assertThat(interest).isEqualByComparingTo("77.78"));
        assertThat(interests.get(13)).isEqualByComparingTo("77.77");
        assertThat(sum(interests)).isEqualByComparingTo("1200.01");
    }

    @Test
    void flatInterestRateFromInstallmentChargesTheNewRateOverTheLeapYearTerm() {
        // 24% instead of 12% from the 6th installment, due 2024-07-01.
        // The principal that is left, 5833.35 (10000 - 5 * 833.33), is charged 24% * (365/366 + 1/365) for the term:
        // 1400.01. The 500.00 of the first 5 installments is added: 1900.01.
        final LoanTermVariationsData newRate = new LoanTermVariationsData(null, 10, LocalDate.parse("2024-07-01"), BigDecimal.valueOf(24),
                null, false);
        final List<BigDecimal> interests = flatScheduleInterests(
                terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                        LocalDate.parse("2024-01-01"), null, null, new ArrayList<>(List.of(newRate))));

        assertThat(interests).hasSize(12);
        assertThat(interests.subList(0, 5)).allSatisfy(interest -> assertThat(interest).isEqualByComparingTo("100.00"));
        assertThat(interests.subList(5, 11)).allSatisfy(interest -> assertThat(interest).isEqualByComparingTo("200.00"));
        assertThat(interests.get(11)).isEqualByComparingTo("200.01");
        assertThat(sum(interests)).isEqualByComparingTo("1900.01");
    }

    @ParameterizedTest(name = "0.1% a day from {0} to {1} = {2}")
    @CsvSource({ "2024-01-01, 2024-02-01, 310.00", "2025-01-01, 2025-02-01, 310.00", "2023-12-15, 2024-01-15, 310.00",
            "2024-01-01, 2025-01-01, 3660.00" })
    void flatInterestOfARateEnteredPerDayIsChargedAsEntered(String loanStart, String loanEnd, String expectedInterest) {
        // 0.1% a day is stored as 36.5% a year (0.1 * 365). It is charged as entered on every day, also in a leap year
        // (FINERACT-3201): 10000 * 0.1% * 31 days = 310.00, not 36.5% / 366 * 31 = 309.15
        assertThat(flatInterestWithRate(PeriodFrequencyType.DAYS, "0.1", "36.5", MONTHS, loanStart, loanEnd))
                .isEqualByComparingTo(expectedInterest);
    }

    @Test
    void flatInterestOfAWholeTermRateWithDailyRepaymentsIsChargedAsEntered() {
        // 3% for a term of 30 daily repayments is stored as 0.1% * 365 = 36.5% a year: 10000 * 3% = 300.00 over the 30
        // days
        // that include Feb 29, not 36.5% / 366 * 30 = 299.18
        assertThat(flatInterestWithRate(PeriodFrequencyType.WHOLE_TERM, "3", "36.5", PeriodFrequencyType.DAYS, "2024-02-15", "2024-03-16"))
                .isEqualByComparingTo("300.00");
    }

    @Test
    void flatInterestOfAWholeTermRateWithMonthlyRepaymentsIsLeapYearAware() {
        // 12% for 12 monthly repayments is stored as 12% a year, an annual rate like any other: 365/366 + 1/365
        assertThat(flatInterestWithRate(PeriodFrequencyType.WHOLE_TERM, "12", "12", MONTHS, "2024-01-01", "2025-01-01"))
                .isEqualByComparingTo("1200.01");
    }

    @Test
    void generatedFlatScheduleOfARateEnteredPerDayChargesTheRateOnEveryDayOfALeapYear() {
        // 10000 * 0.1% * 366 days = 3660.00, shared by the 12 installments
        final List<BigDecimal> interests = flatScheduleInterests(terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL,
                InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND, LocalDate.parse("2024-01-01"), null, null, emptyList(),
                PeriodFrequencyType.DAYS, new BigDecimal("0.1"), new BigDecimal("36.5"), MONTHS));

        assertThat(interests).hasSize(12);
        assertThat(interests).allSatisfy(interest -> assertThat(interest).isEqualByComparingTo("305.00"));
        assertThat(sum(interests)).isEqualByComparingTo("3660.00");
    }

    @ParameterizedTest(name = "0.1% a day from {0} to {1} = {2}")
    @CsvSource({ "2024-01-01, 2024-02-01, 310.00", "2023-12-15, 2024-01-15, 310.00", "2025-01-01, 2025-02-01, 310.00" })
    void decliningInterestOfARateEnteredPerDayIsChargedAsEntered(String periodStart, String periodEnd, String expectedInterest) {
        assertThat(periodInterest(dailyRateTerms(PeriodFrequencyType.DAYS, "0.1", MONTHS), periodStart, periodEnd))
                .isEqualByComparingTo(expectedInterest);
    }

    @Test
    void decliningInterestOfARateNotEnteredPerDayStaysLeapYearAware() {
        assertThat(periodInterest(dailyRateTerms(MONTHS, "3", MONTHS), "2024-01-01", "2024-02-01")).isEqualByComparingTo("309.15");
    }

    @Test
    void decliningInterestOfAWholeTermRateWithDailyRepaymentsIsChargedAsEntered() {
        // 12% for 3 installments of 30 days: 12 / 90 * 365 = 48.666665% a year, 4% for 30 days
        assertThat(periodInterest(dailyRateTerms(PeriodFrequencyType.WHOLE_TERM, "12", "48.666665", PeriodFrequencyType.DAYS), "2024-01-01",
                "2024-01-31")).isEqualByComparingTo("400.00");
    }

    @Test
    void decliningInterestOfAWholeTermRateWithMonthlyRepaymentsStaysLeapYearAware() {
        // 12% for 3 months: 12 / 3 * 12 = 48% a year
        assertThat(periodInterest(dailyRateTerms(PeriodFrequencyType.WHOLE_TERM, "12", "48", MONTHS), "2024-01-01", "2024-02-01"))
                .isEqualByComparingTo("406.56");
    }

    @Test
    void aChangedRateOfARateEnteredPerDayIsConvertedWithTheSame365() {
        final LoanApplicationTerms terms = dailyRateTerms(PeriodFrequencyType.DAYS, "0.1", MONTHS);
        // 73% a year is 0.2% a day
        terms.updateAnnualNominalInterestRate(new BigDecimal("73"));

        assertThat(periodInterest(terms, "2024-01-01", "2024-02-01")).isEqualByComparingTo("620.00");
    }

    private LoanApplicationTerms dailyRateTerms(PeriodFrequencyType interestRatePeriodFrequencyType, String interestRatePerPeriod,
            PeriodFrequencyType repaymentFrequencyType) {
        return dailyRateTerms(interestRatePeriodFrequencyType, interestRatePerPeriod, "36.5", repaymentFrequencyType);
    }

    private LoanApplicationTerms dailyRateTerms(PeriodFrequencyType interestRatePeriodFrequencyType, String interestRatePerPeriod,
            String annualRate, PeriodFrequencyType repaymentFrequencyType) {
        return terms(DECLINING_BALANCE, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY, TEN_THOUSAND,
                LocalDate.of(2024, 1, 1), null, null, emptyList(), interestRatePeriodFrequencyType, new BigDecimal(interestRatePerPeriod),
                new BigDecimal(annualRate), repaymentFrequencyType);
    }

    private BigDecimal periodInterest(LoanApplicationTerms terms, String periodStart, String periodEnd) {
        return terms.calculateTotalInterestForPeriod(new DefaultPaymentPeriodsInOneYearCalculator(), ZERO, 1, MC,
                Money.zero(fromApplicationCurrency(currency)), terms.getPrincipal(), LocalDate.parse(periodStart),
                LocalDate.parse(periodEnd)).interest().getAmount();
    }

    private BigDecimal flatInterestWithRate(PeriodFrequencyType interestRatePeriodFrequencyType, String interestRatePerPeriod,
            String annualRate, PeriodFrequencyType repaymentFrequencyType, String loanStart, String loanEnd) {
        final LoanApplicationTerms terms = terms(FLAT, DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, InterestCalculationPeriodMethod.DAILY,
                TEN_THOUSAND, LocalDate.parse(loanStart), null, null, emptyList(), interestRatePeriodFrequencyType,
                new BigDecimal(interestRatePerPeriod), new BigDecimal(annualRate), repaymentFrequencyType);
        terms.updateLoanEndDate(LocalDate.parse(loanEnd));
        return terms.calculateTotalInterestCharged(new DefaultPaymentPeriodsInOneYearCalculator(), MC).getAmount();
    }

    private List<BigDecimal> flatScheduleInterests(LoanApplicationTerms terms) {
        final CumulativeFlatInterestLoanScheduleGenerator generator = new CumulativeFlatInterestLoanScheduleGenerator(
                new DefaultScheduledDateGenerator(), new DefaultPaymentPeriodsInOneYearCalculator(),
                Mockito.mock(LoanTransactionRepository.class), Mockito.mock(CurrencyMapper.class));
        final HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);

        final LoanScheduleModel schedule = generator.generate(MC, terms, new HashSet<>(), holidayDetailDTO);

        final List<BigDecimal> interests = new ArrayList<>();
        BigDecimal principal = ZERO;
        for (LoanScheduleModelPeriod period : schedule.getPeriods()) {
            if (period.isRepaymentPeriod()) {
                interests.add(period.interestDue());
                principal = principal.add(period.principalDue());
            }
        }
        assertThat(principal).isEqualByComparingTo("10000.00");
        return interests;
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().reduce(ZERO, BigDecimal::add);
    }

    private BigDecimal flatInterest(DaysInYearType daysInYearType, DaysInMonthType daysInMonthType,
            InterestCalculationPeriodMethod interestCalculationPeriodMethod, BigDecimal principal, String disbursementDate,
            String interestChargedFromDate, String loanEndDate) {
        final LoanApplicationTerms terms = terms(FLAT, daysInYearType, daysInMonthType, interestCalculationPeriodMethod, principal,
                LocalDate.parse(disbursementDate), interestChargedFromDate == null ? null : LocalDate.parse(interestChargedFromDate));
        terms.updateLoanEndDate(LocalDate.parse(loanEndDate));
        return terms.calculateTotalInterestCharged(new DefaultPaymentPeriodsInOneYearCalculator(), MC).getAmount();
    }

    private BigDecimal interest(DaysInYearType daysInYearType, InterestCalculationPeriodMethod interestCalculationPeriodMethod,
            BigDecimal principal, String periodStart, String periodEnd) {
        return interest(daysInYearType, DaysInMonthType.ACTUAL, interestCalculationPeriodMethod, principal, periodStart, periodEnd);
    }

    private BigDecimal interest(DaysInYearType daysInYearType, DaysInMonthType daysInMonthType,
            InterestCalculationPeriodMethod interestCalculationPeriodMethod, BigDecimal principal, String periodStart, String periodEnd) {
        LoanApplicationTerms terms = terms(daysInYearType, daysInMonthType, interestCalculationPeriodMethod, principal,
                LocalDate.of(2024, 1, 1));
        return terms.calculateTotalInterestForPeriod(new DefaultPaymentPeriodsInOneYearCalculator(), ZERO, 1, MC,
                Money.zero(fromApplicationCurrency(currency)), terms.getPrincipal(), LocalDate.parse(periodStart),
                LocalDate.parse(periodEnd)).interest().getAmount();
    }

    private LoanApplicationTerms terms(DaysInYearType daysInYearType, InterestCalculationPeriodMethod interestCalculationPeriodMethod,
            BigDecimal principal, LocalDate disbursementDate) {
        return terms(daysInYearType, DaysInMonthType.ACTUAL, interestCalculationPeriodMethod, principal, disbursementDate);
    }

    private LoanApplicationTerms terms(DaysInYearType daysInYearType, DaysInMonthType daysInMonthType,
            InterestCalculationPeriodMethod interestCalculationPeriodMethod, BigDecimal principal, LocalDate disbursementDate) {
        return terms(DECLINING_BALANCE, daysInYearType, daysInMonthType, interestCalculationPeriodMethod, principal, disbursementDate,
                null);
    }

    private LoanApplicationTerms terms(InterestMethod interestMethod, DaysInYearType daysInYearType, DaysInMonthType daysInMonthType,
            InterestCalculationPeriodMethod interestCalculationPeriodMethod, BigDecimal principal, LocalDate disbursementDate,
            LocalDate interestChargedFromDate) {
        return terms(interestMethod, daysInYearType, daysInMonthType, interestCalculationPeriodMethod, principal, disbursementDate,
                interestChargedFromDate, null, emptyList());
    }

    private LoanApplicationTerms terms(InterestMethod interestMethod, DaysInYearType daysInYearType, DaysInMonthType daysInMonthType,
            InterestCalculationPeriodMethod interestCalculationPeriodMethod, BigDecimal principal, LocalDate disbursementDate,
            LocalDate interestChargedFromDate, Integer graceOnInterestCharged, List<LoanTermVariationsData> loanTermVariations) {
        return terms(interestMethod, daysInYearType, daysInMonthType, interestCalculationPeriodMethod, principal, disbursementDate,
                interestChargedFromDate, graceOnInterestCharged, loanTermVariations, MONTHS, BigDecimal.valueOf(12), BigDecimal.valueOf(12),
                MONTHS);
    }

    private LoanApplicationTerms terms(InterestMethod interestMethod, DaysInYearType daysInYearType, DaysInMonthType daysInMonthType,
            InterestCalculationPeriodMethod interestCalculationPeriodMethod, BigDecimal principal, LocalDate disbursementDate,
            LocalDate interestChargedFromDate, Integer graceOnInterestCharged, List<LoanTermVariationsData> loanTermVariations,
            PeriodFrequencyType interestRatePeriodFrequencyType, BigDecimal interestRatePerPeriod, BigDecimal annualRate,
            PeriodFrequencyType repaymentFrequencyType) {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        Money principalAmount = Money.of(fromApplicationCurrency(currency), principal);
        return LoanApplicationTerms.assembleFrom(currency.toData(), 12, MONTHS, 12, 1, repaymentFrequencyType, null, null, null, INVALID,
                EQUAL_INSTALLMENTS, interestMethod, interestRatePerPeriod, interestRatePeriodFrequencyType, annualRate,
                interestCalculationPeriodMethod, false, principalAmount, disbursementDate, null, disbursementDate.plusMonths(1), null, null,
                null, graceOnInterestCharged, interestChargedFromDate, Money.of(fromApplicationCurrency(currency), ZERO), false, null,
                emptyList(), null, null, daysInMonthType, daysInYearType, false, null, null, null, null, null, ZERO, null, NONE, null, ZERO,
                loanTermVariations, true, 0, false, holidayDetailDTO, false, false, false, null, false, false, null, false,
                DISBURSEMENT_DATE, disbursementDate, CUMULATIVE, LoanScheduleProcessingType.HORIZONTAL, null, false, null, null, null,
                false, null, false, null, null, null, false, null, null, null, false, false, null);
    }
}
