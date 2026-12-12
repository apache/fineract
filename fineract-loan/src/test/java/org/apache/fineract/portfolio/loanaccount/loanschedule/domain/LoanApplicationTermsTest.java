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
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.data.HolidayDetailDTO;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod;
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
    void cumulativeSchedule_yearlyTermWithMonthlyRepayments_usesRepaymentFrequencyForIdealDisbursementDate() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 15))));

        // 1-year loan (loanTermPeriodFrequencyType = YEARS) repaid monthly (repaymentPeriodFrequencyType = MONTHS)
        // Disbursed 2026-01-15, first repayment 2026-02-01, interestChargedFromSameAsDisbursalDate = false
        // Ideal disbursement date must step back 1 MONTH (to 2026-01-01 -> 30/360 = 1.00 interest),
        // NOT 1 YEAR (to 2025-02-01 -> 12.00 interest).
        LoanApplicationTerms terms = yearlyTermMonthlyRepaymentDecliningTerms(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 1), null,
                false);

        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        CurrencyMapper currencyMapper = Mockito.mock(CurrencyMapper.class);
        Mockito.when(currencyMapper.map(Mockito.any())).thenReturn(currency.toData());

        CumulativeDecliningBalanceInterestLoanScheduleGenerator generator = new CumulativeDecliningBalanceInterestLoanScheduleGenerator(
                new DefaultScheduledDateGenerator(), new DefaultPaymentPeriodsInOneYearCalculator(),
                Mockito.mock(LoanTransactionRepository.class), currencyMapper);

        LoanScheduleModel schedule = generator.generate(MC, terms, Collections.emptySet(), holidayDetailDTO);

        assertThat(schedule.getPeriods().get(1).interestDue()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void cumulativeSchedule_yearlyTermWithMonthlyRepayments_withInterestChargedFromDateInFirstPeriod() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));

        // 1-year loan (YEARS) repaid monthly (MONTHS), disbursed 2026-01-01, first repayment 2026-02-01,
        // with interestChargedFromDate = 2026-01-16. calculateInterestStartDateForPeriod moves the start date
        // to 2026-01-16, so period 1 interest (0.52) is simply accrued from 2026-01-16 to 2026-02-01 (0 grace days).
        LoanApplicationTerms terms = yearlyTermMonthlyRepaymentDecliningTerms(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 1, 16), true);

        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        CurrencyMapper currencyMapper = Mockito.mock(CurrencyMapper.class);
        Mockito.when(currencyMapper.map(Mockito.any())).thenReturn(currency.toData());

        CumulativeDecliningBalanceInterestLoanScheduleGenerator generator = new CumulativeDecliningBalanceInterestLoanScheduleGenerator(
                new DefaultScheduledDateGenerator(), new DefaultPaymentPeriodsInOneYearCalculator(),
                Mockito.mock(LoanTransactionRepository.class), currencyMapper);

        LoanScheduleModel schedule = generator.generate(MC, terms, Collections.emptySet(), holidayDetailDTO);

        assertThat(schedule.getPeriods().get(1).interestDue()).isEqualByComparingTo(new BigDecimal("0.52"));
        assertThat(schedule.getPeriods().get(2).interestDue()).isEqualByComparingTo(new BigDecimal("0.92"));
    }

    private LoanApplicationTerms yearlyTermMonthlyRepaymentDecliningTerms(LocalDate disbursementDate, LocalDate firstRepaymentDate,
            LocalDate interestChargedFromDate, boolean interestChargedFromSameAsDisbursalDate) {
        HolidayDetailDTO holidayDetailDTO = new HolidayDetailDTO(false, emptyList(),
                new WorkingDays("FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR,SA,SU", MOVE_TO_NEXT_WORKING_DAY.getValue(), false, false),
                false, false);
        Money principalAmount = Money.of(fromApplicationCurrency(currency), BigDecimal.valueOf(100));
        return LoanApplicationTerms.assembleFrom(currency.toData(), 1, PeriodFrequencyType.YEARS, 12, 1, MONTHS, null, null, null, INVALID,
                org.apache.fineract.portfolio.loanproduct.domain.AmortizationMethod.EQUAL_PRINCIPAL, InterestMethod.DECLINING_BALANCE,
                BigDecimal.ONE, MONTHS, BigDecimal.valueOf(12), InterestCalculationPeriodMethod.DAILY, false, principalAmount,
                disbursementDate, null, firstRepaymentDate, null, null, null, null, interestChargedFromDate,
                Money.of(fromApplicationCurrency(currency), ZERO), false, null, emptyList(), BigDecimal.valueOf(36_000L), null,
                DaysInMonthType.DAYS_30, DaysInYearType.DAYS_360, false, null, null, null, null, null, ZERO, null, NONE, null, ZERO,
                emptyList(), interestChargedFromSameAsDisbursalDate, 0, false, holidayDetailDTO, false, false, false, null, false, false,
                null, false, DISBURSEMENT_DATE, disbursementDate, CUMULATIVE, LoanScheduleProcessingType.HORIZONTAL, null, false, null,
                null, null, false, null, false, null, null, null, false, null, null, null, false, false, null);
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
}
