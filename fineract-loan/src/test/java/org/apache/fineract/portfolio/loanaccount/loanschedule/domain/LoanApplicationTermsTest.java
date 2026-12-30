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
import static org.apache.fineract.portfolio.loanproduct.domain.AmortizationMethod.EQUAL_PRINCIPAL;
import static org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD;
import static org.apache.fineract.portfolio.loanproduct.domain.InterestMethod.FLAT;
import static org.apache.fineract.portfolio.loanproduct.domain.LoanPreCloseInterestCalculationStrategy.NONE;
import static org.apache.fineract.portfolio.loanproduct.domain.RepaymentStartDateType.DISBURSEMENT_DATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.ApplicationCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.monetary.mapper.CurrencyMapper;
import org.apache.fineract.organisation.workingdays.domain.WorkingDays;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearCustomStrategyType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.loanaccount.data.HolidayDetailDTO;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

class LoanApplicationTermsTest {

    private static final int NUMBER_OF_REPAYMENTS = 4;
    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_EVEN);

    private ApplicationCurrency currency;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        currency = new ApplicationCurrency("USD", "US Dollar", 2, 0, "currency.USD", "$");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void flatLoan_principalVariationOnLastInstallment_principalPortionsSumToLoanPrincipal() {
        LoanApplicationTerms terms = flatLoanTerms();
        Money cumulativePrincipal = zero();

        for (int period = 1; period < NUMBER_OF_REPAYMENTS; period++) {
            Money principal = terms.calculateTotalPrincipalForPeriod(null, terms.getPrincipal(), period, MC, zero());
            cumulativePrincipal = cumulativePrincipal.plus(principal);
        }

        terms.setCurrentPeriodFixedPrincipalAmount(BigDecimal.valueOf(30));
        Money lastPeriodPrincipal = terms.calculateTotalPrincipalForPeriod(null, terms.getPrincipal(), NUMBER_OF_REPAYMENTS, MC, zero());
        assertThat(lastPeriodPrincipal.getAmount()).isEqualByComparingTo(BigDecimal.valueOf(30));

        cumulativePrincipal = cumulativePrincipal.plus(lastPeriodPrincipal);
        Money adjustedLastPeriodPrincipal = terms.adjustPrincipalIfLastRepaymentPeriod(lastPeriodPrincipal, cumulativePrincipal,
                NUMBER_OF_REPAYMENTS);

        Money totalPrincipal = cumulativePrincipal.minus(lastPeriodPrincipal).plus(adjustedLastPeriodPrincipal);
        assertThat(totalPrincipal.getAmount()).isEqualByComparingTo(terms.getPrincipal().getAmount());
    }

    @Test
    void flatLoan_principalVariationOnMiddleInstallment_spreadsAdjustment() {
        LoanApplicationTerms terms = flatLoanTerms();
        terms.setCurrentPeriodFixedPrincipalAmount(BigDecimal.valueOf(40));

        Money fixedPeriod = terms.calculateTotalPrincipalForPeriod(null, terms.getPrincipal(), 2, MC, zero());
        assertThat(fixedPeriod.getAmount()).isEqualByComparingTo(BigDecimal.valueOf(40));

        // (25 - 40) / (4 - 2) = -7.50 is carried into the following installments
        terms.setCurrentPeriodFixedPrincipalAmount(null);
        Money nextPeriod = terms.calculateTotalPrincipalForPeriod(null, terms.getPrincipal(), 3, MC, zero());
        assertThat(nextPeriod.getAmount()).isEqualByComparingTo(new BigDecimal("17.50"));
    }

    @ParameterizedTest
    @CsvSource({ "0, 2, 2.00", "2, 0, 4.00", "1, 2, 2.00", "2, 2, 2.00", "2, 1, 3.00" })
    void flatEqualPrincipalLoan_interestFreePeriodsInsideInterestPaymentGraceAreNotCharged(final int interestPaymentGrace,
            final int interestChargingGrace, final String expectedTotalInterest) {
        final LoanApplicationTerms terms = flatLoanTermsWithGrace(interestPaymentGrace, interestChargingGrace);
        final PaymentPeriodsInOneYearCalculator calculator = new DefaultPaymentPeriodsInOneYearCalculator();
        Money interestBroughtForward = zero();
        Money totalInterest = zero();
        LocalDate periodStart = LocalDate.of(2024, 1, 1);

        for (int period = 1; period <= NUMBER_OF_REPAYMENTS; period++) {
            final LocalDate periodEnd = periodStart.plusMonths(1);
            final PrincipalInterest result = terms.calculateTotalInterestForPeriod(calculator, ZERO, period, MC, interestBroughtForward,
                    terms.getPrincipal(), periodStart, periodEnd);
            totalInterest = totalInterest.plus(result.interest());
            interestBroughtForward = result.interestPaymentDueToGrace();
            periodStart = periodEnd;
        }

        assertThat(totalInterest.getAmount()).isEqualByComparingTo(expectedTotalInterest);
        assertThat(totalInterest.getAmount()).isEqualByComparingTo(terms.calculateTotalInterestCharged(calculator, MC).getAmount());
        assertThat(interestBroughtForward.getAmount()).isEqualByComparingTo(ZERO);
    }

    private Money zero() {
        return Money.zero(fromApplicationCurrency(currency));
    }

    private LoanApplicationTerms flatLoanTerms() {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        Money principalAmount = Money.of(fromApplicationCurrency(currency), BigDecimal.valueOf(100));
        LocalDate disbursementDate = LocalDate.of(2024, 1, 1);
        LocalDate firstRepaymentDate = LocalDate.of(2024, 2, 1);
        return LoanApplicationTerms.assembleFrom(currency.toData(), 1, MONTHS, NUMBER_OF_REPAYMENTS, 1, MONTHS, null, null, null, INVALID,
                EQUAL_PRINCIPAL, FLAT, ZERO, MONTHS, ZERO, SAME_AS_REPAYMENT_PERIOD, false, principalAmount, disbursementDate, null,
                firstRepaymentDate, null, null, null, null, null, Money.of(fromApplicationCurrency(currency), ZERO), false, null,
                emptyList(), BigDecimal.valueOf(36_000L), null, DaysInMonthType.ACTUAL, DaysInYearType.ACTUAL, false, null, null, null,
                null, null, ZERO, null, NONE, null, ZERO, emptyList(), true, 0, false, holidayDetailDTO, false, false, false, null, false,
                false, null, false, DISBURSEMENT_DATE, disbursementDate, CUMULATIVE, LoanScheduleProcessingType.HORIZONTAL, null, false,
                null, null, null, false, null, false, null, null, null, false, null, null, null, false, false, null);
    }

    private LoanApplicationTerms flatLoanTermsWithGrace(final int graceOnInterestPayment, final int graceOnInterestCharged) {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        Money principalAmount = Money.of(fromApplicationCurrency(currency), BigDecimal.valueOf(100));
        LocalDate disbursementDate = LocalDate.of(2024, 1, 1);
        LocalDate firstRepaymentDate = LocalDate.of(2024, 2, 1);
        return LoanApplicationTerms.assembleFrom(currency.toData(), NUMBER_OF_REPAYMENTS, MONTHS, NUMBER_OF_REPAYMENTS, 1, MONTHS, null,
                null, null, INVALID, EQUAL_PRINCIPAL, FLAT, BigDecimal.ONE, MONTHS, BigDecimal.valueOf(12), SAME_AS_REPAYMENT_PERIOD, false,
                principalAmount, disbursementDate, null, firstRepaymentDate, null, null,
                graceOnInterestPayment == 0 ? null : graceOnInterestPayment, graceOnInterestCharged == 0 ? null : graceOnInterestCharged,
                null, Money.of(fromApplicationCurrency(currency), ZERO), false, null, emptyList(), BigDecimal.valueOf(36_000L), null,
                DaysInMonthType.ACTUAL, DaysInYearType.ACTUAL, false, null, null, null, null, null, ZERO, null, NONE, null, ZERO,
                emptyList(), true, 0, false, holidayDetailDTO, false, false, false, null, false, false, null, false, DISBURSEMENT_DATE,
                disbursementDate, CUMULATIVE, LoanScheduleProcessingType.HORIZONTAL, null, false, null, null, null, false, null, false,
                null, null, null, false, null, null, null, false, false, null);
    }

    @Test
    void assembleFromModelDataKeepsDaysInYearCustomStrategy() {
        final LoanApplicationTerms terms = LoanApplicationTerms.assembleFrom(modelData(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY),
                MC);

        assertEquals(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY, terms.toLoanConfigurationDetails().getDaysInYearCustomStrategy());
    }

    @Test
    void assembleFromModelDataKeepsMissingDaysInYearCustomStrategy() {
        final LoanApplicationTerms terms = LoanApplicationTerms.assembleFrom(modelData(null), MC);

        assertNull(terms.toLoanConfigurationDetails().getDaysInYearCustomStrategy());
    }

    private static LoanRepaymentScheduleModelData modelData(final DaysInYearCustomStrategyType daysInYearCustomStrategy) {
        final CurrencyData currency = new CurrencyData("USD", "US Dollar", 2, null, "USD", "$");
        final LocalDate startDate = LocalDate.of(2024, 1, 1);
        return new LoanRepaymentScheduleModelData(startDate, currency, BigDecimal.valueOf(100), startDate, 6, 1, "MONTHS",
                BigDecimal.valueOf(7), false, DaysInMonthType.ACTUAL, DaysInYearType.ACTUAL, BigDecimal.ZERO, null, null, false,
                daysInYearCustomStrategy, InterestMethod.DECLINING_BALANCE, true, false, null, null, null);
    }

    @Test
    void flatLoan_equalInstallments_overlappingInterestChargingAndPaymentGrace_averagesAcrossRemainingPeriods() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 1, 1))));
        LoanApplicationTerms terms = flatEqualInstallmentsLoanTerms(2, 2);
        terms.updateTotalInterestDue(Money.of(fromApplicationCurrency(currency), new BigDecimal("2.00")));
        PaymentPeriodsInOneYearCalculator calculator = new DefaultPaymentPeriodsInOneYearCalculator();

        // Total flat interest = 100 * 12% * (4/12) = 4.00; 2 interest-free periods -> 2.00 spread over periods 3 and 4
        // (1.00 each)
        PrincipalInterest period3 = terms.calculateTotalInterestForPeriod(calculator, BigDecimal.ZERO, 3, MC, zero(), terms.getPrincipal(),
                LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1));

        assertThat(period3.interest().getAmount()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void flatLoan_equalInstallments_allPeriodsInterestFree_returnsZeroWithoutDivisionByZero() {
        LoanApplicationTerms terms = flatEqualInstallmentsLoanTerms(null, 4);
        PaymentPeriodsInOneYearCalculator calculator = new DefaultPaymentPeriodsInOneYearCalculator();

        PrincipalInterest period3 = terms.calculateTotalInterestForPeriod(calculator, BigDecimal.ZERO, 3, MC, zero(), terms.getPrincipal(),
                LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1));

        assertThat(period3.interest().getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void flatLoan_equalInstallments_interestChargingGraceWithPeriodsCompleted_doesNotDoubleSubtractGrace() {
        LoanApplicationTerms terms = flatEqualInstallmentsLoanTerms(null, 1);
        PaymentPeriodsInOneYearCalculator calculator = new DefaultPaymentPeriodsInOneYearCalculator();

        // Total flat interest = 100 * 12% * (4/12) = 4.00; 1 interest-free period -> totalInterestDue = 3.00
        // Simulate 2 periods completed (period 1 interest-free, period 2 paid 1.00) -> 2.00 left across periods 3 and 4
        terms.updateTotalInterestDue(Money.of(fromApplicationCurrency(currency), new BigDecimal("3.00")));
        terms.updateAccountedTillPeriod(2, zero(), Money.of(fromApplicationCurrency(currency), new BigDecimal("1.00")), 0);
        terms.updateExcludePeriodsForCalculation(1);

        PrincipalInterest period3 = terms.calculateTotalInterestForPeriod(calculator, BigDecimal.ZERO, 3, MC, zero(), terms.getPrincipal(),
                LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1));

        assertThat(period3.interest().getAmount()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    private LoanApplicationTerms flatEqualInstallmentsLoanTerms(Integer interestPaymentGrace, Integer interestChargingGrace) {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        Money principalAmount = Money.of(fromApplicationCurrency(currency), BigDecimal.valueOf(100));
        LocalDate disbursementDate = LocalDate.of(2024, 1, 1);
        LocalDate firstRepaymentDate = LocalDate.of(2024, 2, 1);
        return LoanApplicationTerms.assembleFrom(currency.toData(), 4, MONTHS, NUMBER_OF_REPAYMENTS, 1, MONTHS, null, null, null, INVALID,
                org.apache.fineract.portfolio.loanproduct.domain.AmortizationMethod.EQUAL_INSTALLMENTS, FLAT, BigDecimal.ONE, MONTHS,
                BigDecimal.valueOf(12), SAME_AS_REPAYMENT_PERIOD, false, principalAmount, disbursementDate, null, firstRepaymentDate, null,
                null, interestPaymentGrace, interestChargingGrace, null, Money.of(fromApplicationCurrency(currency), ZERO), false, null,
                emptyList(), BigDecimal.valueOf(36_000L), null, DaysInMonthType.ACTUAL, DaysInYearType.ACTUAL, false, null, null, null,
                null, null, ZERO, null, NONE, null, ZERO, emptyList(), true, 0, false, holidayDetailDTO, false, false, false, null, false,
                false, null, false, DISBURSEMENT_DATE, disbursementDate, CUMULATIVE, LoanScheduleProcessingType.HORIZONTAL, null, false,
                null, null, null, false, null, false, null, null, null, false, null, null, null, false, false, null);
    }

    private LoanScheduleModel generateFlatSchedule(LoanApplicationTerms terms) {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        CurrencyMapper currencyMapper = Mockito.mock(CurrencyMapper.class);
        Mockito.when(currencyMapper.map(Mockito.any())).thenReturn(currency.toData());
        CumulativeFlatInterestLoanScheduleGenerator generator = new CumulativeFlatInterestLoanScheduleGenerator(
                new DefaultScheduledDateGenerator(), new DefaultPaymentPeriodsInOneYearCalculator(),
                Mockito.mock(LoanTransactionRepository.class), currencyMapper);
        return generator.generate(MC, terms, Collections.emptySet(), holidayDetailDTO);
    }

    @Test
    void testCumulativeFlatScheduleGenerationWithOverlappingInterestGracePeriods() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 1, 1))));
        LoanApplicationTerms terms = flatEqualInstallmentsLoanTerms(2, 2);

        LoanScheduleModel schedule = generateFlatSchedule(terms);

        assertEquals(4, schedule.getPeriods().size() - 1);
        assertThat(schedule.getTotalInterestCharged()).isEqualByComparingTo(new BigDecimal("2.00"));
        assertThat(schedule.getPeriods().get(1).interestDue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(schedule.getPeriods().get(2).interestDue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(schedule.getPeriods().get(3).interestDue()).isEqualByComparingTo(new BigDecimal("1.00"));
        assertThat(schedule.getPeriods().get(4).interestDue()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void flatLoan_equalInstallments_partialOverlappingGrace_splitsInterestAcrossTrueRemainingPeriods() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 1, 1))));
        // 4 repayments, principal = 100, 1% monthly flat rate (12% annual) -> 1.00/period
        // graceOnInterestCharged = 1 (period 1 interest-free -> total interest due = 3.00)
        // graceOnInterestPayment = 2 (periods 1 and 2 have no interest payment; 3.00 split across periods 3 and 4 ->
        // 1.50 each)
        LoanApplicationTerms terms = flatEqualInstallmentsLoanTerms(2, 1);

        LoanScheduleModel schedule = generateFlatSchedule(terms);

        assertThat(schedule.getTotalInterestCharged()).isEqualByComparingTo(new BigDecimal("3.00"));
        assertThat(schedule.getPeriods().get(1).interestDue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(schedule.getPeriods().get(2).interestDue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(schedule.getPeriods().get(3).interestDue()).isEqualByComparingTo(new BigDecimal("1.50"));
        assertThat(schedule.getPeriods().get(4).interestDue()).isEqualByComparingTo(new BigDecimal("1.50"));
    }

    @Test
    void flatLoan_equalInstallments_rateChangeAfterInterestFreeGrace_dividesByRemainingPeriodsWithoutDoubleSubtracting() {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        Money principalAmount = Money.of(fromApplicationCurrency(currency), BigDecimal.valueOf(100));
        LoanApplicationTerms terms = LoanApplicationTerms.assembleFrom(currency.toData(), 6, MONTHS, 6, 1, MONTHS, null, null, null,
                INVALID, org.apache.fineract.portfolio.loanproduct.domain.AmortizationMethod.EQUAL_INSTALLMENTS, FLAT, BigDecimal.ONE,
                MONTHS, BigDecimal.valueOf(12), SAME_AS_REPAYMENT_PERIOD, false, principalAmount, LocalDate.of(2024, 1, 1), null,
                LocalDate.of(2024, 2, 1), null, null, null, 2, null, Money.of(fromApplicationCurrency(currency), ZERO), false, null,
                emptyList(), BigDecimal.valueOf(36_000L), null, DaysInMonthType.ACTUAL, DaysInYearType.ACTUAL, false, null, null, null,
                null, null, ZERO, null, NONE, null, ZERO, emptyList(), true, 0, false, holidayDetailDTO, false, false, false, null, false,
                false, null, false, DISBURSEMENT_DATE, LocalDate.of(2024, 1, 1), CUMULATIVE, LoanScheduleProcessingType.HORIZONTAL, null,
                false, null, null, null, false, null, false, null, null, null, false, null, null, null, false, false, null);
        // 6 repayments, 2 interest-free (periods 1 and 2), 3 periods elapsed (rate change at period 4)
        // Remaining 3.00 interest left across periods 4, 5, and 6 -> 1.00 each (develop previously divided by 6-3-2 =
        // 1)
        terms.updateTotalInterestDue(Money.of(fromApplicationCurrency(currency), new BigDecimal("4.00")));
        terms.updateAccountedTillPeriod(3, zero(), Money.of(fromApplicationCurrency(currency), new BigDecimal("1.00")), 0);
        terms.updateExcludePeriodsForCalculation(2);

        // On develop (double-subtracting interestChargingGrace=2), remaining periods is 6 - 3 - 2 = 1 -> 3.00
        // With the fix (no double subtraction), remaining periods is 6 - 3 = 3 -> 1.00
        PrincipalInterest period4 = terms.calculateTotalInterestForPeriod(new DefaultPaymentPeriodsInOneYearCalculator(), BigDecimal.ZERO,
                4, MC, zero(), terms.getPrincipal(), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1));

        assertThat(period4.interest().getAmount()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void flatLoan_equalInstallments_nonPositiveRemainingInterestPeriodsOnPayableInstallment_throwsException() {
        LoanApplicationTerms terms = flatEqualInstallmentsLoanTerms(4, null);
        PaymentPeriodsInOneYearCalculator calculator = new DefaultPaymentPeriodsInOneYearCalculator();

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> terms.calculateTotalInterestForPeriod(calculator,
                BigDecimal.ZERO, 5, MC, zero(), terms.getPrincipal(), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
    }
}
