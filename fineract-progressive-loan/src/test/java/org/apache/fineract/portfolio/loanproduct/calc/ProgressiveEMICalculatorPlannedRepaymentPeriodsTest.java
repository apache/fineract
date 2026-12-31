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

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.DefaultScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModelRepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.calc.data.PlannedRepaymentPeriodData;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ProgressiveEMICalculatorPlannedRepaymentPeriodsTest {

    private static final CurrencyData EUR = new CurrencyData("EUR", "EUR", 2, 1, "€", "EUR");
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private final ProgressiveEMICalculator emiCalculator = new ProgressiveEMICalculator(new DefaultScheduledDateGenerator());

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START)));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void yearFractionFollowsTheInterestCalculationOfTheLoan() {
        assertYearFraction(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, START, START.plusMonths(1), "0.083333333333");
        assertYearFraction(DaysInYearType.DAYS_365, DaysInMonthType.ACTUAL, START, START.plusMonths(1), "0.084931506849");
        assertYearFraction(DaysInYearType.ACTUAL, DaysInMonthType.ACTUAL, START, START.plusMonths(1), "0.084931506849");
        assertYearFraction(DaysInYearType.DAYS_360, DaysInMonthType.ACTUAL, START, START.plusMonths(1), "0.086111111111");
        assertYearFraction(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, START.plusDays(15), START.plusMonths(1), "0.043010752688");
        assertYearFraction(DaysInYearType.DAYS_365, DaysInMonthType.ACTUAL, START.plusDays(15), START.plusMonths(1), "0.043835616438");
    }

    @Test
    void planContainsThePrincipalAndTheInterestOfEachPeriod() {
        final ProgressiveLoanInterestScheduleModel model = sixMonthModel(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, 0);

        final List<PlannedRepaymentPeriodData> plan = emiCalculator.getPlannedRepaymentPeriods(model, START);

        assertThat(plan).extracting(period -> period.plannedAmount().stripTrailingZeros()).containsExactly(amount("1725.48"),
                amount("1725.48"), amount("1725.48"), amount("1725.48"), amount("1725.48"), amount("1725.51"));
        assertThat(plan).extracting(period -> period.interestEarned().stripTrailingZeros()).containsExactly(amount("100"), amount("83.75"),
                amount("67.33"), amount("50.75"), amount("34"), amount("17.08"));
        assertThat(carriedPrincipal(plan)).isEqualByComparingTo("10000");
    }

    @Test
    void planFromTheMiddleOfAPeriodContainsOnlyTheRemainingDays() {
        final ProgressiveLoanInterestScheduleModel model = sixMonthModel(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, 0);

        final List<PlannedRepaymentPeriodData> plan = emiCalculator.getPlannedRepaymentPeriods(model, START.plusDays(15));

        assertThat(plan).hasSize(6);
        assertThat(plan.getFirst().fromDate()).isEqualTo(START.plusDays(15));
        assertThat(plan.getFirst().plannedAmount()).isEqualByComparingTo("1725.48");
        assertThat(plan.getFirst().interestEarned()).isCloseTo(new BigDecimal("51.612903"),
                org.assertj.core.data.Offset.offset(new BigDecimal("0.001")));
    }

    @Test
    void overdueInterestIsNotPartOfThePlan() {
        final ProgressiveLoanInterestScheduleModel model = sixMonthModel(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, 0);
        final LocalDate today = START.plusMonths(3).plusDays(10);
        final List<PlannedRepaymentPeriodData> before = emiCalculator.getPlannedRepaymentPeriods(model, today);

        emiCalculator.recalculateModelOverdueAmountsTillDate(model, today, false);

        assertThat(model.overdueCorrections()).isNotEmpty();
        final BigDecimal overdueInterest = model.repaymentPeriods().stream().map(RepaymentPeriod::getDueInterest).map(Money::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(overdueInterest).isGreaterThan(new BigDecimal("353.91"));
        final List<PlannedRepaymentPeriodData> after = emiCalculator.getPlannedRepaymentPeriods(model, today);
        assertThat(after).hasSameSizeAs(before);
        for (int i = 0; i < before.size(); i++) {
            assertThat(after.get(i).plannedAmount()).isEqualByComparingTo(before.get(i).plannedAmount());
            assertThat(after.get(i).interestEarned()).isEqualByComparingTo(before.get(i).interestEarned());
        }
        assertThat(model.overdueCorrections()).isNotEmpty();
    }

    @Test
    void prepaymentIsReportedSeparately() {
        final ProgressiveLoanInterestScheduleModel model = sixMonthModel(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, 0);
        final LocalDate today = START.plusDays(15);
        emiCalculator.payPrincipal(model, START.plusMonths(5), START.plusMonths(6), today,
                Money.of(new MonetaryCurrency("EUR", 2, 1), new BigDecimal("1000")));

        final List<PlannedRepaymentPeriodData> plan = emiCalculator.getPlannedRepaymentPeriods(model, today);

        assertThat(plan.getLast().prepaidAmount()).isEqualByComparingTo("1000");
        final BigDecimal carryingAmount = plan.stream().map(period -> period.cashFlow().subtract(period.interestEarned()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(carryingAmount).isCloseTo(new BigDecimal("9048.387097"),
                org.assertj.core.data.Offset.offset(new BigDecimal("0.000001")));
    }

    @Test
    void graceOnInterestPaymentKeepsTheInterestInThePeriodThatEarnsIt() {
        final ProgressiveLoanInterestScheduleModel model = sixMonthModel(DaysInYearType.DAYS_360, DaysInMonthType.DAYS_30, 2);

        final List<PlannedRepaymentPeriodData> plan = emiCalculator.getPlannedRepaymentPeriods(model, START);

        assertThat(model.repaymentPeriods().getFirst().getDueInterest().getAmount()).isEqualByComparingTo("0");
        assertThat(plan.getFirst().interestEarned()).isEqualByComparingTo("100");
        assertThat(carriedPrincipal(plan)).isEqualByComparingTo("10000");
    }

    private void assertYearFraction(final DaysInYearType daysInYear, final DaysInMonthType daysInMonth, final LocalDate from,
            final LocalDate to, final String expected) {
        final ProgressiveLoanInterestScheduleModel model = sixMonthModel(daysInYear, daysInMonth, 0);
        assertThat(emiCalculator.calculateYearFraction(model, model.repaymentPeriods().getFirst(), from, to))
                .isCloseTo(new BigDecimal(expected), org.assertj.core.data.Offset.offset(new BigDecimal("0.000000001")));
    }

    private static BigDecimal carriedPrincipal(final List<PlannedRepaymentPeriodData> plan) {
        return plan.stream().map(period -> period.plannedAmount().subtract(period.interestEarned())).reduce(BigDecimal.ZERO,
                BigDecimal::add);
    }

    private static BigDecimal amount(final String value) {
        return new BigDecimal(value).stripTrailingZeros();
    }

    private ProgressiveLoanInterestScheduleModel sixMonthModel(final DaysInYearType daysInYear, final DaysInMonthType daysInMonth,
            final int graceOnInterestPayment) {
        final ILoanConfigurationDetails detail = Mockito.mock(ILoanConfigurationDetails.class);
        Mockito.when(detail.getCurrencyData()).thenReturn(EUR);
        Mockito.when(detail.getInterestMethod()).thenReturn(InterestMethod.DECLINING_BALANCE);
        Mockito.when(detail.getInterestCalculationPeriodMethod()).thenReturn(InterestCalculationPeriodMethod.DAILY);
        Mockito.when(detail.isAllowPartialPeriodInterestCalculation()).thenReturn(false);
        Mockito.when(detail.getGraceOnPrincipalPayment()).thenReturn(0);
        Mockito.when(detail.getGraceOnInterestPayment()).thenReturn(graceOnInterestPayment);
        Mockito.when(detail.isAllowFullTermForTranche()).thenReturn(false);
        Mockito.when(detail.isInterestRecognitionOnDisbursementDate()).thenReturn(false);
        Mockito.when(detail.getDaysInYearCustomStrategy()).thenReturn(null);
        Mockito.when(detail.getAnnualNominalInterestRate()).thenReturn(new BigDecimal("12"));
        Mockito.when(detail.getDaysInYearType()).thenReturn(daysInYear.getValue());
        Mockito.when(detail.getDaysInMonthType()).thenReturn(daysInMonth.getValue());
        Mockito.when(detail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(detail.getRepayEvery()).thenReturn(1);
        Mockito.when(detail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);

        final MathContext mc = MoneyHelper.getMathContext();
        final List<LoanScheduleModelRepaymentPeriod> periods = new ArrayList<>();
        LocalDate from = START;
        for (int i = 0; i < 6; i++) {
            final LocalDate due = from.plusMonths(1);
            periods.add(LoanScheduleModelRepaymentPeriod.repayment(0, from, due, null, null, null, null, null, null, false, mc));
            from = due;
        }
        final ProgressiveLoanInterestScheduleModel model = emiCalculator.generatePeriodInterestScheduleModel(periods, detail, null, mc);
        emiCalculator.addDisbursement(model, START, Money.of(new MonetaryCurrency("EUR", 2, 1), new BigDecimal("10000")));
        return model;
    }
}
