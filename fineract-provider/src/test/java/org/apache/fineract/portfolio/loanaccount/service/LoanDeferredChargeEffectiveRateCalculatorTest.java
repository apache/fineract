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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeEffectiveRatePlan.Period;
import org.apache.fineract.portfolio.loanproduct.calc.data.PlannedRepaymentPeriodData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeEffectiveRateCalculatorTest {

    private static final MonetaryCurrency EUR = new MonetaryCurrency("EUR", 2, null);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    @Mock
    private LoanPlannedCashFlowReader plannedCashFlowReader;

    private LoanDeferredChargeEffectiveRateCalculator calculator;
    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START, BusinessDateType.COB_DATE, START.minusDays(1))));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
        calculator = new LoanDeferredChargeEffectiveRateCalculator(plannedCashFlowReader);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void initialCarryingAmountSubtractsGrossPrincipalDownPaymentAndChargesEffectiveOnDisbursement() {
        final Loan loan = mock(Loan.class);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(EUR, new BigDecimal("10000")));
        final LoanRepaymentScheduleInstallment downPayment = mock(LoanRepaymentScheduleInstallment.class);
        when(downPayment.isDownPayment()).thenReturn(true);
        when(downPayment.getDueDate()).thenReturn(START);
        when(downPayment.getPrincipal()).thenReturn(new BigDecimal("1000"));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(downPayment));

        final LoanDeferredChargeBalance atDisbursement = erBalance(new BigDecimal("300"), START);
        final LoanDeferredChargeBalance later = erBalance(new BigDecimal("50"), START.plusDays(10));

        final BigDecimal carrying = calculator.initialCarryingAmount(loan, START, List.of(atDisbursement, later));

        assertThat(carrying).isEqualByComparingTo("8700");
    }

    @Test
    void laterCarryingAmountUsesRemainingCashFlowsAndInterestEarned() {
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(EUR);
        when(loan.getDisbursementDate()).thenReturn(START);
        final LocalDate asOfDate = START.plusDays(14);
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(asOfDate)))
                .thenReturn(List.of(new PlannedRepaymentPeriodData(asOfDate, START.plusDays(30), new BigDecimal("0.043835616438"),
                        new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO)));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, asOfDate,
                List.of(erBalance(new BigDecimal("10.00"), asOfDate)), false);

        assertThat(plan.carryingAmount()).isEqualByComparingTo("990.00");
        assertThat(plan.unrecognizedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void disbursementDayRecalculationUsesLaterCarryingAmountAfterUnrecognizedChanges() {
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(EUR);
        when(loan.getDisbursementDate()).thenReturn(START);
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(List.of(new PlannedRepaymentPeriodData(START,
                START.plusDays(30), new BigDecimal("0.082191780822"), new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO)));
        final LoanDeferredChargeBalance balance = erBalance(new BigDecimal("10.00"), START);
        balance.setUnrecognizedAmount(new BigDecimal("6.00"));
        balance.setAmountAdjustment(new BigDecimal("4.00"));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(balance), false);

        assertThat(plan.carryingAmount()).isEqualByComparingTo("994.00");
        assertThat(plan.unrecognizedAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void rollForwardSubtractsInterestEarnedAndLastPeriodTakesTheRemainder() {
        final Loan loan = workedExampleLoan();
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(workedExamplePeriods());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("300"), START)),
                true);

        assertThat(plan.rate()).isCloseTo(new BigDecimal("0.25245"), org.assertj.core.data.Offset.offset(new BigDecimal("0.00001")));
        assertThat(plan.periods()).hasSize(6);
        assertThat(plan.periods().get(0).interestEarned()).isEqualByComparingTo("100.00");
        assertThat(plan.periods().get(0).amortization()).isEqualByComparingTo("83.67");
        assertThat(plan.periods().get(1).amortization()).isEqualByComparingTo("70.73");
        assertThat(plan.periods().get(2).amortization()).isEqualByComparingTo("57.40");
        assertThat(plan.periods().get(3).amortization()).isEqualByComparingTo("43.67");
        assertThat(plan.periods().get(4).amortization()).isEqualByComparingTo("29.54");
        assertThat(plan.periods().get(5).amortization()).isEqualByComparingTo("14.99");
        final BigDecimal total = plan.periods().stream().map(Period::amortization).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("300.00");
        assertThat(plan.periods().get(0).eirIncome().subtract(plan.periods().get(0).interestEarned()))
                .isEqualByComparingTo(plan.periods().get(0).amortization());
        assertThat(plan.periods().stream().map(Period::closingCarryingAmount).toList()).containsExactly(new BigDecimal("8158.19"),
                new BigDecimal("6587.19"), new BigDecimal("4986.44"), new BigDecimal("3355.38"), new BigDecimal("1693.44"),
                BigDecimal.ZERO);
        assertThat(plan.periods().get(5).unrecognizedAmount()).isEqualByComparingTo("0");
    }

    @Test
    void laterFeeStartsANewCalculationForTheRemainingPeriods() {
        final Loan loan = workedExampleLoan();
        final LocalDate asOfDate = START.plusMonths(2);
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(asOfDate))).thenReturn(workedExamplePeriods().subList(2, 6));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, asOfDate,
                List.of(erBalance(new BigDecimal("245.60"), asOfDate)), false);

        assertThat(plan.carryingAmount()).isEqualByComparingTo("6487.19");
        assertThat(plan.periods()).hasSize(4);
        assertThat(plan.periods().get(0).amortization()).isEqualByComparingTo("96.53");
        assertThat(plan.periods().get(1).amortization()).isEqualByComparingTo("73.67");
        assertThat(plan.periods().get(2).amortization()).isEqualByComparingTo("49.97");
        assertThat(plan.periods().get(3).amortization()).isEqualByComparingTo("25.43");
        final BigDecimal total = plan.periods().stream().map(Period::amortization).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("245.60");
    }

    @Test
    void calculationInTheMiddleOfAPeriodAddsUpToTheUnrecognizedAmount() {
        final Loan loan = workedExampleLoan();
        final LocalDate asOfDate = LocalDate.of(2026, 2, 15);
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(asOfDate))).thenReturn(midFebruaryRemainingPeriods());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, asOfDate,
                List.of(erBalance(new BigDecimal("180.00"), asOfDate)), false);

        assertThat(plan.carryingAmount()).isEqualByComparingTo("8236.395");
        assertThat(plan.periods()).hasSize(5);
        final BigDecimal total = plan.periods().stream().map(Period::amortization).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("180.00");
        assertThat(plan.rate()).isBetween(new BigDecimal("0.24"), new BigDecimal("0.26"));
    }

    @Test
    void prepaidAmountIsNotPartOfTheCashFlowsOrTheCarryingAmount() {
        final Loan loan = workedExampleLoan();
        final LocalDate asOfDate = START.plusDays(1);
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(asOfDate))).thenReturn(List.of(
                new PlannedRepaymentPeriodData(START, START.plusMonths(1), new BigDecimal("0.083333333333"), new BigDecimal("1000"),
                        BigDecimal.ZERO, BigDecimal.ZERO),
                new PlannedRepaymentPeriodData(START.plusMonths(1), START.plusMonths(2), new BigDecimal("0.083333333333"),
                        new BigDecimal("1000"), new BigDecimal("400"), BigDecimal.ZERO)));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, asOfDate,
                List.of(erBalance(new BigDecimal("100"), asOfDate)), false);

        assertThat(plan.carryingAmount()).isEqualByComparingTo("1500");
        assertThat(plan.periods().get(1).cashFlow()).isEqualByComparingTo("600");
        assertThat(plan.periods().get(1).prepaidAmount()).isEqualByComparingTo("400");
    }

    @Test
    void amortizationIsNegativeWhenTheContractualInterestIsAboveTheEffectiveIncome() {
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(EUR);
        when(loan.getDisbursementDate()).thenReturn(START);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(EUR, new BigDecimal("1000")));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(
                List.of(period(START, START.plusMonths(1), "0", "300"), period(START.plusMonths(1), START.plusMonths(2), "0", "10"),
                        period(START.plusMonths(2), START.plusMonths(3), "1310", "0")));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("30"), START)),
                true);

        assertThat(plan.periods().get(0).amortization()).isNegative();
        final BigDecimal total = plan.periods().stream().map(Period::amortization).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("30");
    }

    @Test
    void equalDailyAmountsAreUsedWhenNoRateExists() {
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(EUR);
        when(loan.getDisbursementDate()).thenReturn(START);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(EUR, new BigDecimal("100")));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(
                List.of(period(START, START.plusMonths(1), "50", "0"), period(START.plusMonths(1), START.plusMonths(2), "50", "0")));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("118"), START)),
                true);

        assertThat(plan.rate()).isNull();
        assertThat(plan.periods().get(0).amortization()).isEqualByComparingTo("62.00");
        assertThat(plan.periods().get(1).amortization()).isEqualByComparingTo("56.00");
    }

    @Test
    void fullAmountIsRecognizedAtOnceWhenNoPeriodRemains() {
        final Loan loan = workedExampleLoan();
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START.plusMonths(6)))).thenReturn(List.of());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START.plusMonths(6),
                List.of(erBalance(new BigDecimal("50"), START)), false);

        assertThat(plan.rate()).isNull();
        assertThat(calculator.groupDailyAmount(plan, START.plusMonths(6), EUR)).isEqualByComparingTo("50");
        assertThat(calculator.groupDailyAmount(plan, START.plusMonths(6).plusDays(1), EUR)).isEqualByComparingTo("0");
        assertThat(calculator.groupRecognizable(plan, START.plusMonths(6).plusDays(5), EUR)).isEqualByComparingTo("50");
    }

    @Test
    void firstSolveForAPastDisbursementDateUsesThePlannedPrincipalOfAllTranches() {
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START.plusDays(40), BusinessDateType.COB_DATE, START.plusDays(39))));
        final Loan loan = workedExampleLoan();
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(workedExamplePeriods());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("300"), START)),
                true);

        final BigDecimal plannedPrincipal = workedExamplePeriods().stream()
                .map(period -> period.cashFlow().subtract(period.interestEarned())).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(plan.carryingAmount()).isEqualByComparingTo(plannedPrincipal.subtract(new BigDecimal("300")));
    }

    @Test
    void fullyRecognizedGroupHasNoFurtherDailyIncome() {
        final Loan loan = workedExampleLoan();
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(workedExamplePeriods());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(BigDecimal.ZERO, START)), true);

        assertThat(plan.periods()).isEmpty();
        assertThat(calculator.groupDailyAmount(plan, START, EUR)).isEqualByComparingTo("0");
    }

    @Test
    void equalInterestInAllPeriodsDoesNotRecognizeMoreThanTheDeferredAmount() {
        final Loan loan = workedExampleLoan();
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(equalInterestPeriods());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("120"), START)),
                true);

        final BigDecimal total = plan.periods().stream().map(Period::amortization).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("120");
        assertThat(plan.periods()).allSatisfy(period -> assertThat(period.unrecognizedAmount()).isGreaterThanOrEqualTo(BigDecimal.ZERO));
        assertThat(calculator.groupRecognizable(plan, START.plusMonths(6), EUR)).isEqualByComparingTo("120");
        plan.periods().stream().filter(period -> period.unrecognizedAmount().signum() == 0).findFirst().ifPresent(fullyRecognized -> {
            final int index = plan.periods().indexOf(fullyRecognized);
            for (int i = index + 1; i < plan.periods().size(); i++) {
                assertThat(plan.periods().get(i).amortization()).isEqualByComparingTo("0");
            }
        });
    }

    @Test
    void nonPositiveCarryingAmountFallsBackToEqualDailyAmounts() {
        final Loan loan = workedExampleLoan();
        when(loan.getPrincipal()).thenReturn(Money.of(EUR, new BigDecimal("300")));
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(workedExamplePeriods());

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("300"), START)),
                true);

        assertThat(plan.rate()).isNull();
        assertThat(plan.carryingAmount()).isEqualByComparingTo("0");
        final BigDecimal total = plan.periods().stream().map(Period::amortization).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("300.00");
        assertThat(plan.periods().get(5).unrecognizedAmount()).isEqualByComparingTo("0");
    }

    @Test
    void recognitionStopsWhenTheDeferredAmountIsFullyRecognized() {
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(EUR);
        when(loan.getDisbursementDate()).thenReturn(START);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(EUR, new BigDecimal("1000")));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        when(plannedCashFlowReader.retrievePlannedPeriods(eq(loan), eq(START))).thenReturn(List.of(
                period(START, START.plusMonths(1), "510.00", "0.00"), period(START.plusMonths(1), START.plusMonths(2), "510.00", "0.00")));

        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, START, List.of(erBalance(new BigDecimal("10.00"), START)),
                true);

        assertThat(plan.periods().get(0).amortization()).isEqualByComparingTo("10.00");
        assertThat(plan.periods().get(1).amortization()).isEqualByComparingTo("0");
        assertThat(calculator.groupDailyAmount(plan, START.plusMonths(1), EUR)).isEqualByComparingTo("0");
    }

    @Test
    void dailySplitRoundsTheCumulativeAmountAndFebruaryKeepsCalendarDays() {
        final LocalDate februaryStart = LocalDate.of(2026, 2, 1);
        final LocalDate marchStart = LocalDate.of(2026, 3, 1);
        final Period period = new Period(februaryStart, marchStart, new BigDecimal("0.083333333333"), new BigDecimal("9700"),
                new BigDecimal("183.67"), new BigDecimal("100.00"), new BigDecimal("1725.48"), BigDecimal.ZERO, new BigDecimal("83.67"),
                new BigDecimal("8158.19"), new BigDecimal("216.33"));
        final LoanDeferredChargeEffectiveRatePlan plan = new LoanDeferredChargeEffectiveRatePlan(new BigDecimal("0.25245"),
                new BigDecimal("9700"), new BigDecimal("300"), februaryStart, List.of(period));

        final BigDecimal firstDay = calculator.groupRecognizable(plan, februaryStart.plusDays(1), EUR);
        final BigDecimal throughFebruary = calculator.groupRecognizable(plan, marchStart, EUR);
        BigDecimal dailySum = BigDecimal.ZERO;
        for (LocalDate day = februaryStart; day.isBefore(marchStart); day = day.plusDays(1)) {
            dailySum = dailySum.add(calculator.groupDailyAmount(plan, day, EUR));
        }

        assertThat(firstDay).isEqualByComparingTo("2.99");
        assertThat(throughFebruary).isEqualByComparingTo("83.67");
        assertThat(dailySum).isEqualByComparingTo("83.67");
        assertThat(calculator.groupDailyAmount(plan, marchStart.minusDays(1), EUR)).isEqualByComparingTo("2.99");
    }

    @Test
    void dailyIncomeIsNeverReversedWhenTheDailyAmountRoundsUp() {
        final LocalDate end = START.plusDays(31);
        final Period period = new Period(START, end, new BigDecimal("0.083333333333"), new BigDecimal("990"), new BigDecimal("0.80"),
                BigDecimal.ZERO, new BigDecimal("990.80"), BigDecimal.ZERO, new BigDecimal("0.80"), BigDecimal.ZERO, BigDecimal.ZERO);
        final LoanDeferredChargeEffectiveRatePlan plan = new LoanDeferredChargeEffectiveRatePlan(new BigDecimal("0.10"),
                new BigDecimal("990"), new BigDecimal("0.80"), START, List.of(period));

        for (LocalDate day = START; day.isBefore(end); day = day.plusDays(1)) {
            assertThat(calculator.groupDailyAmount(plan, day, EUR)).isNotNegative();
        }
        assertThat(calculator.groupRecognizable(plan, end.minusDays(1), EUR)).isEqualByComparingTo("0.77");
        assertThat(calculator.groupRecognizable(plan, end, EUR)).isEqualByComparingTo("0.80");
    }

    private Loan workedExampleLoan() {
        final Loan loan = mock(Loan.class);
        lenient().when(loan.getCurrency()).thenReturn(EUR);
        lenient().when(loan.getDisbursementDate()).thenReturn(START);
        lenient().when(loan.isMultiDisburmentLoan()).thenReturn(false);
        lenient().when(loan.getPrincipal()).thenReturn(Money.of(EUR, new BigDecimal("10000")));
        lenient().when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        return loan;
    }

    private List<PlannedRepaymentPeriodData> midFebruaryRemainingPeriods() {
        final List<PlannedRepaymentPeriodData> periods = new ArrayList<>();
        periods.add(new PlannedRepaymentPeriodData(LocalDate.of(2026, 2, 15), START.plusMonths(2), new BigDecimal("0.038888888889"),
                new BigDecimal("1725.48"), BigDecimal.ZERO, new BigDecimal("41.875")));
        periods.addAll(workedExamplePeriods().subList(2, 6));
        return periods;
    }

    private List<PlannedRepaymentPeriodData> equalInterestPeriods() {
        final List<PlannedRepaymentPeriodData> periods = new ArrayList<>();
        LocalDate from = START;
        final String[] planned = { "1707.53", "1707.53", "1707.53", "1707.53", "1707.53", "1707.51" };
        for (int i = 0; i < 6; i++) {
            final LocalDate due = from.plusMonths(1);
            periods.add(period(from, due, planned[i], "40.86"));
            from = due;
        }
        return periods;
    }

    private List<PlannedRepaymentPeriodData> workedExamplePeriods() {
        final List<PlannedRepaymentPeriodData> periods = new ArrayList<>();
        LocalDate from = START;
        final String[] principals = { "1625.48", "1641.73", "1658.15", "1674.73", "1691.48", "1708.43" };
        final String[] interests = { "100.00", "83.75", "67.33", "50.75", "34.00", "17.08" };
        for (int i = 0; i < 6; i++) {
            final LocalDate due = from.plusMonths(1);
            periods.add(period(from, due, new BigDecimal(principals[i]).add(new BigDecimal(interests[i])).toPlainString(), interests[i]));
            from = due;
        }
        return periods;
    }

    private static PlannedRepaymentPeriodData period(final LocalDate from, final LocalDate due, final String cashFlow,
            final String interestEarned) {
        return new PlannedRepaymentPeriodData(from, due, BigDecimal.valueOf(java.time.temporal.ChronoUnit.MONTHS.between(from, due))
                .divide(BigDecimal.valueOf(12), MoneyHelper.getMathContext()), new BigDecimal(cashFlow), BigDecimal.ZERO,
                new BigDecimal(interestEarned));
    }

    private static LoanDeferredChargeBalance erBalance(final BigDecimal amount, final LocalDate date) {
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setAmount(amount);
        balance.setUnrecognizedAmount(amount);
        balance.setDate(date);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setDeleted(false);
        balance.setClosed(false);
        return balance;
    }
}
