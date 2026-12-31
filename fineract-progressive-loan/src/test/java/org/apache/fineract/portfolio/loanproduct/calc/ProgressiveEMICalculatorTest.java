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

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearCustomStrategyType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.MonthEndDueDateStrategy;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.reaging.LoanReAgeInterestHandlingType;
import org.apache.fineract.portfolio.loanaccount.exception.LoanTransactionProcessingException;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.DefaultScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanApplicationTerms;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModelRepaymentPeriod;
import org.apache.fineract.portfolio.loanaccount.service.ProgressiveLoanInterestScheduleModelParserServiceGsonImpl;
import org.apache.fineract.portfolio.loanproduct.calc.data.EmiAdjustment;
import org.apache.fineract.portfolio.loanproduct.calc.data.EqualAmortizationValues;
import org.apache.fineract.portfolio.loanproduct.calc.data.InterestPeriod;
import org.apache.fineract.portfolio.loanproduct.calc.data.LoanReAgeParameterData;
import org.apache.fineract.portfolio.loanproduct.calc.data.OutstandingDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.PeriodDueDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentScheduleInstallmentData;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@Slf4j
@ExtendWith(MockitoExtension.class)
class ProgressiveEMICalculatorTest {

    private static ProgressiveEMICalculator emiCalculator = new ProgressiveEMICalculator(new DefaultScheduledDateGenerator());

    private static MockedStatic<ThreadLocalContextUtil> threadLocalContextUtil;
    private static MockedStatic<MoneyHelper> moneyHelper;
    private static MathContext mc = new MathContext(12, RoundingMode.HALF_EVEN);
    private static ILoanConfigurationDetails loanProductRelatedDetail = Mockito.mock(ILoanConfigurationDetails.class);

    private static final CurrencyData currency = new CurrencyData("USD", "USD", 2, 1, "$", "USD");

    private static List<LoanRepaymentScheduleInstallment> periods;
    private final BigDecimal interestRate = BigDecimal.valueOf(0.094822);
    private final ProgressiveLoanInterestScheduleModelParserServiceGsonImpl interestScheduleModelService = new ProgressiveLoanInterestScheduleModelParserServiceGsonImpl();

    @BeforeAll
    public static void init() {
        periods = new ArrayList<>();
        LocalDate startDate = LocalDate.of(2024, 1, 1);
        periods.add(createPeriod(1, startDate, startDate.plusMonths(1)));
        periods.add(createPeriod(2, startDate.plusMonths(1), startDate.plusMonths(2)));
        periods.add(createPeriod(3, startDate.plusMonths(2), startDate.plusMonths(3)));
        periods.add(createPeriod(4, startDate.plusMonths(3), startDate.plusMonths(4)));
        periods.add(createPeriod(5, startDate.plusMonths(4), startDate.plusMonths(5)));
        periods.add(createPeriod(6, startDate.plusMonths(5), startDate.plusMonths(6)));

        // When
        threadLocalContextUtil = Mockito.mockStatic(ThreadLocalContextUtil.class);
        moneyHelper = Mockito.mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterAll
    public static void tearDown() {
        threadLocalContextUtil.close();
        moneyHelper.close();
    }

    @BeforeEach
    public void setupTestDefaults() {
        Mockito.when(loanProductRelatedDetail.isInterestRecognitionOnDisbursementDate()).thenReturn(false);
        Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy()).thenReturn(null);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.DECLINING_BALANCE);
        Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod()).thenReturn(InterestCalculationPeriodMethod.DAILY);
        Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(0);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);
    }

    private BigDecimal getRateFactorsByMonth(final DaysInYearType daysInYearType, final DaysInMonthType daysInMonthType,
            final BigDecimal interestRate, LoanRepaymentScheduleInstallment period) {
        final BigDecimal daysInPeriod = BigDecimal.valueOf(DateUtils.getDifferenceInDays(period.getFromDate(), period.getDueDate()));
        final BigDecimal daysInYear = BigDecimal.valueOf(daysInYearType.getNumberOfDays(period.getFromDate()));
        final BigDecimal daysInMonth = BigDecimal.valueOf(daysInMonthType.getNumberOfDays(period.getFromDate()));
        return emiCalculator.rateFactorByRepaymentEveryMonth(interestRate, BigDecimal.ONE, daysInMonth, daysInYear, daysInPeriod,
                daysInPeriod, mc);
    }

    @Test
    public void test_rateFactorByRepaymentEveryMonthMethod_DayInYear365_DaysInMonthActual() {
        // Given
        final DaysInYearType daysInYearType = DaysInYearType.DAYS_365;
        final DaysInMonthType daysInMonthType = DaysInMonthType.ACTUAL;
        final String[] expectedValues = new String[] { "0.008053375342", "0.007533802740", "0.008053375342", "0.007793589041",
                "0.008053375342", "0.007793589041" };

        // Then
        for (LoanRepaymentScheduleInstallment period : periods) {
            BigDecimal rateFactor = getRateFactorsByMonth(daysInYearType, daysInMonthType, interestRate, period);
            Assertions.assertEquals(expectedValues[period.getInstallmentNumber() - 1], rateFactor.toString());
        }
    }

    @Test
    public void test_rateFactorByRepaymentEveryMonthMethod_DayInYearActual_DaysInMonthActual() {
        // Given
        final DaysInYearType daysInYearType = DaysInYearType.ACTUAL;
        final DaysInMonthType daysInMonthType = DaysInMonthType.ACTUAL;

        final String[] expectedValues = new String[] { "0.008031371585", "0.007513218579", "0.008031371585", "0.007772295082",
                "0.008031371585", "0.007772295082" };

        // Then
        for (LoanRepaymentScheduleInstallment period : periods) {
            BigDecimal rateFactor = getRateFactorsByMonth(daysInYearType, daysInMonthType, interestRate, period);
            Assertions.assertEquals(expectedValues[period.getInstallmentNumber() - 1], rateFactor.toString());
        }
    }

    @Test
    public void test_fnValueFunction_RepayEvery1Month_DayInYear365_DaysInMonthActual() {
        // Given
        final DaysInYearType daysInYearType = DaysInYearType.DAYS_365;
        final DaysInMonthType daysInMonthType = DaysInMonthType.ACTUAL;

        final String[] expectedValues = new String[] { "1.00000000000", "2.00753380274", "3.02370122596", "4.04726671069", "5.07986086861",
                "6.11945121660" };

        final List<BigDecimal> fnValuesCalculated = new ArrayList<>();
        BigDecimal previousFnValue = BigDecimal.ZERO;
        for (LoanRepaymentScheduleInstallment period : periods) {
            BigDecimal rateFactorPlus1 = getRateFactorsByMonth(daysInYearType, daysInMonthType, interestRate, period).add(BigDecimal.ONE,
                    MoneyHelper.getMathContext());

            final BigDecimal currentFnValue = emiCalculator.fnValue(previousFnValue, rateFactorPlus1, mc);
            fnValuesCalculated.add(currentFnValue);

            previousFnValue = currentFnValue;
        }

        int idx = 0;
        for (BigDecimal fnValue : fnValuesCalculated) {
            Assertions.assertEquals(expectedValues[idx++], fnValue.toString());
        }
    }

    @Test
    public void test_generateInterestScheduleModel() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        final Integer installmentAmountInMultiplesOf = null;

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));

        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestScheduleModel = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        Assertions.assertTrue(interestScheduleModel != null);
        Assertions.assertTrue(interestScheduleModel.loanProductRelatedDetail() != null);
        Assertions.assertTrue(interestScheduleModel.installmentAmountInMultiplesOf() == null);
        Assertions.assertTrue(interestScheduleModel.repaymentPeriods() != null);
        Assertions.assertEquals(4, interestScheduleModel.repaymentPeriods().size());
        Assertions.assertEquals(121, interestScheduleModel.getLoanTermInDays());
    }

    @Test
    @Timeout(1) // seconds
    public void test_emi_calculator_performance() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 9, 1), LocalDate.of(2024, 10, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 10, 1), LocalDate.of(2024, 11, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 11, 1), LocalDate.of(2024, 12, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 12, 1), LocalDate.of(2025, 1, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        Assertions.assertEquals(interestSchedule.getLoanTermInDays(), 366);
        Assertions.assertEquals(interestSchedule.repaymentPeriods().size(), 12);

        List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        for (int i = 0; i < repaymentPeriods.size(); i++) {
            final RepaymentPeriod repaymentPeriod = repaymentPeriods.get(i);
            Assertions.assertTrue(0 < toDouble(repaymentPeriod.getDuePrincipal()));
            Assertions.assertTrue(0 < toDouble(repaymentPeriod.getDueInterest()));
            if (i == repaymentPeriods.size() - 1) {
                Assertions.assertEquals(0.0, toDouble(repaymentPeriod.getOutstandingLoanBalance()));
            } else {
                Assertions.assertEquals(8.65, toDouble(repaymentPeriod.getEmi()));
                Assertions.assertTrue(0 < toDouble(repaymentPeriod.getOutstandingLoanBalance()));
            }
        }
    }

    @Test
    public void test_emiAdjustment_newCalculatedEmiNotBetterThanOriginal() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(15.678);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
        checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
        checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
        checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
        checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
        checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
        checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);
    }

    @Test
    public void test_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.007901833333, 0.790183333301, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 1, 0, 17.13, 0.007901833333, 0.66106737664, 0.66, 16.47, 67.19);
        checkPeriod(interestSchedule, 2, 0, 17.13, 0.007901833333, 0.530924181643, 0.53, 16.60, 50.59);
        checkPeriod(interestSchedule, 3, 0, 17.13, 0.007901833333, 0.399753748317, 0.40, 16.73, 33.86);
        checkPeriod(interestSchedule, 4, 0, 17.13, 0.007901833333, 0.267556076655, 0.27, 16.86, 17.0);
        checkPeriod(interestSchedule, 5, 0, 17.13, 0.007901833333, 0.134331166661, 0.13, 17.00, 0.0);
    }

    @Test
    public void test_multi_disbursedAmt200_2ndOnDueDate_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.007901833333, 0.790183333301, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 1, 0, 17.13, 0.007901833333, 0.66106737664, 0.66, 16.47, 67.19);
        checkPeriod(interestSchedule, 2, 0, 17.13, 0.007901833333, 0.530924181643, 0.53, 16.60, 50.59);
        checkPeriod(interestSchedule, 3, 0, 17.13, 0.007901833333, 0.399753748317, 0.40, 16.73, 33.86);
        checkPeriod(interestSchedule, 4, 0, 17.13, 0.007901833333, 0.267556076655, 0.27, 16.86, 17.0);
        checkPeriod(interestSchedule, 5, 0, 17.13, 0.007901833333, 0.134331166661, 0.13, 17.00, 0.0);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 3, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.007901833333, 0.790183333301, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 1, 0, 17.13, 0.007901833333, 0.66106737664, 0.66, 16.47, 167.19);
        checkPeriod(interestSchedule, 2, 0, 42.63, 0.007901833333, 1.32110751494, 1.32, 41.31, 125.88);
        checkPeriod(interestSchedule, 3, 0, 42.63, 0.007901833333, 0.994682779959, 0.99, 41.64, 84.24);
        checkPeriod(interestSchedule, 4, 0, 42.63, 0.007901833333, 0.665650439972, 0.67, 41.96, 42.28);
        checkPeriod(interestSchedule, 5, 0, 42.61, 0.007901833333, 0.334089513318, 0.33, 42.28, 0.0);
    }

    @Test
    public void test_reschedule_interest_on0201_4per_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 14));

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        final BigDecimal interestRateNewValue = BigDecimal.valueOf(4.0);
        final LocalDate interestChangeDate = LocalDate.of(2024, 2, 2);
        emiCalculator.changeInterestRate(interestSchedule, interestChangeDate, interestRateNewValue);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 16.88, 0.003333333333, 0.278566666639, 0.28, 16.60, 66.97);
        checkPeriod(interestSchedule, 2, 0, 16.88, 0.003333333333, 0.223233333311, 0.22, 16.66, 50.31);
        checkPeriod(interestSchedule, 3, 0, 16.88, 0.003333333333, 0.167699999983, 0.17, 16.71, 33.60);
        checkPeriod(interestSchedule, 4, 0, 16.88, 0.003333333333, 0.111999999989, 0.11, 16.77, 16.83);
        checkPeriod(interestSchedule, 5, 0, 16.89, 0.003333333333, 0.0560999999943, 0.06, 16.83, 0.0);
    }

    @Test
    public void test_reschedule_interest_on0201_2nd_EMI_not_changeable_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 14));

        final ProgressiveLoanInterestScheduleModel interestModel = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestModel, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.payInterest(interestModel, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                toMoney(0.58));
        emiCalculator.payPrincipal(interestModel, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                toMoney(16.43));

        emiCalculator.payPrincipal(interestModel, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1),
                toMoney(16.90));

        final BigDecimal interestRateNewValue = BigDecimal.valueOf(4.0);
        final LocalDate interestChangeDate = LocalDate.of(2024, 2, 2);
        emiCalculator.changeInterestRate(interestModel, interestChangeDate, interestRateNewValue);

        checkPeriod(interestModel, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 66.67);
        checkPeriod(interestModel, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 66.67);
        checkPeriod(interestModel, 1, 0, 17.01, 0.003333333333, 0.222233333311, 0.0, 17.01, 66.56);
        checkPeriod(interestModel, 2, 0, 16.83, 0.003333333333, 0.221866666644, 0.44, 16.39, 50.17);
        checkPeriod(interestModel, 3, 0, 16.83, 0.003333333333, 0.167233333317, 0.17, 16.66, 33.51);
        checkPeriod(interestModel, 4, 0, 16.83, 0.003333333333, 0.111699999989, 0.11, 16.72, 16.79);
        checkPeriod(interestModel, 5, 0, 16.85, 0.003333333333, 0.0559666666611, 0.06, 16.79, 0.0);
    }

    @Test
    public void test_reschedule_interest_on0120_adjsLst_dsbAmt100_dayInYears360_daysInMonth30_rpEvery1M() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 14));

        final ProgressiveLoanInterestScheduleModel interestModel = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestModel, LocalDate.of(2024, 1, 1), disbursedAmount);

        emiCalculator.payPrincipal(interestModel, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 1, 15),
                toMoney(17.01));

        final BigDecimal interestRateNewValue = BigDecimal.valueOf(4.0);
        final LocalDate interestChangeDate = LocalDate.of(2024, 1, 20);
        emiCalculator.changeInterestRate(interestModel, interestChangeDate, interestRateNewValue);

        checkPeriod(interestModel, 0, 0, 16.80, 0.0, 0.0, 0.44, 16.36, 66.63);
        checkPeriod(interestModel, 0, 1, 16.80, 0.002634408602, 0.2634408602, 0.44, 16.36, 66.63);
        checkPeriod(interestModel, 0, 2, 16.80, 0.000752688172, 0.0624655913944, 0.44, 16.36, 66.63);
        checkPeriod(interestModel, 0, 3, 16.80, 0.001397849462, 0.116007526851, 0.44, 16.36, 66.63);
        checkPeriod(interestModel, 1, 0, 16.80, 0.003333333333, 0.222099999978, 0.22, 16.58, 50.05);
        checkPeriod(interestModel, 2, 0, 16.80, 0.003333333333, 0.166833333317, 0.17, 16.63, 33.42);
        checkPeriod(interestModel, 3, 0, 16.80, 0.003333333333, 0.111399999989, 0.11, 16.69, 16.73);
        checkPeriod(interestModel, 4, 0, 16.79, 0.003333333333, 0.055766666661, 0.06, 16.73, 0.0);
        checkPeriod(interestModel, 5, 0, 17.01, 0.003333333333, 0.0, 17.01, 0.0);
    }

    @Test
    public void test_reschedule_interest_on0215_4per_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 14));

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        final BigDecimal interestRateNewValue = BigDecimal.valueOf(4.0);
        final LocalDate interestChangeDate = LocalDate.of(2024, 2, 15);
        emiCalculator.changeInterestRate(interestSchedule, interestChangeDate, interestRateNewValue);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 16.90, 0.002614942529, 0.218530747114, 0.37, 16.53, 67.04);
        checkPeriod(interestSchedule, 1, 1, 16.90, 0.001839080460, 0.153691954042, 0.37, 16.53, 67.04);
        checkPeriod(interestSchedule, 2, 0, 16.90, 0.003333333333, 0.223466666644, 0.22, 16.68, 50.36);
        checkPeriod(interestSchedule, 3, 0, 16.90, 0.003333333333, 0.16786666665, 0.17, 16.73, 33.63);
        checkPeriod(interestSchedule, 4, 0, 16.90, 0.003333333333, 0.112099999989, 0.11, 16.79, 16.84);
        checkPeriod(interestSchedule, 5, 0, 16.90, 0.003333333333, 0.0561333333276, 0.06, 16.84, 0.0);
    }

    /**
     * This test case tests a period early and late repayment with balance correction
     */
    @Test
    public void test_balance_correction_on0215_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 15));

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        // schedule 1st period 1st day
        PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 1, 1));
        Assertions.assertEquals(17.01, toDouble(dueAmounts.getDuePrincipal()));
        Assertions.assertEquals(0.0, toDouble(dueAmounts.getDueInterest()));

        // schedule 2nd period last day
        dueAmounts = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 3, 1));
        Assertions.assertEquals(16.52, toDouble(dueAmounts.getDuePrincipal()));
        Assertions.assertEquals(0.49, toDouble(dueAmounts.getDueInterest()));

        // pay off a period with balance correction
        final LocalDate op1stCorrectionPeriodDueDate = LocalDate.of(2024, 3, 1);
        final LocalDate op1stCorrectionDate = LocalDate.of(2024, 2, 15);
        final Money op1stCorrectionAmount = toMoney(16.77);

        // get remaining balance and dues for a date
        final PeriodDueDetails repaymentDetails1st = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 2, 1),
                op1stCorrectionPeriodDueDate, op1stCorrectionDate);
        Assertions.assertEquals(16.77, toDouble(repaymentDetails1st.getDuePrincipal()));
        Assertions.assertEquals(0.24, toDouble(repaymentDetails1st.getDueInterest()));

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), op1stCorrectionPeriodDueDate, op1stCorrectionDate,
                op1stCorrectionAmount);
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), op1stCorrectionPeriodDueDate, op1stCorrectionDate,
                toMoney(0.24));

        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.002816091954, 0.235340804584, 0.24, 16.77, 66.80);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.003017241379, 0.201551724117, 0.24, 16.77, 66.80);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.389666666644, 0.59, 16.42, 50.38);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.293883333317, 0.29, 16.72, 33.66);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196349999989, 0.20, 16.81, 16.85);
        checkPeriod(interestSchedule, 5, 0, 16.95, 0.005833333333, 0.098291666661, 0.10, 16.85, 0.0);

        // totally pay off another period with balance correction
        final LocalDate op2ndCorrectionPeriodDueDate = LocalDate.of(2024, 4, 1);
        final LocalDate op2ndCorrectionDate = LocalDate.of(2024, 3, 1);
        final Money op2ndCorrectionAmount = toMoney(16.42);

        // get remaining balance and dues for a date
        final PeriodDueDetails repaymentDetails2st = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1),
                op2ndCorrectionPeriodDueDate, op2ndCorrectionDate);
        Assertions.assertEquals(16.81, toDouble(repaymentDetails2st.getDuePrincipal()));
        Assertions.assertEquals(0.20, toDouble(repaymentDetails2st.getDueInterest()));

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), op2ndCorrectionPeriodDueDate, op2ndCorrectionDate,
                op2ndCorrectionAmount);
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 3, 1), op2ndCorrectionPeriodDueDate, op2ndCorrectionDate,
                toMoney(0.49));

        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.002816091954, 0.235340804584, 0.24, 16.77, 50.38);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.003017241379, 0.201551724117, 0.24, 16.77, 50.38);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.293883333317, 0.49, 16.52, 50.28);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.293299999983, 0.29, 16.72, 33.56);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.195766666655, 0.20, 16.81, 16.75);
        checkPeriod(interestSchedule, 5, 0, 16.85, 0.005833333333, 0.0977083333278, 0.10, 16.75, 0.0);

        // check numbers on last period due date
        LocalDate periodDueDate = LocalDate.of(2024, 7, 1);
        LocalDate payDate = LocalDate.of(2024, 7, 1);
        final PeriodDueDetails repaymentDetails3rd = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 6, 1), periodDueDate,
                payDate);
        Assertions.assertEquals(16.75, toDouble(repaymentDetails3rd.getDuePrincipal()));
        Assertions.assertEquals(0.1, toDouble(repaymentDetails3rd.getDueInterest()));

        // check numbers after the last period due date
        periodDueDate = LocalDate.of(2024, 7, 1);
        payDate = LocalDate.of(2024, 7, 15);
        final PeriodDueDetails repaymentDetails4th = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 6, 1), periodDueDate,
                payDate);
        Assertions.assertEquals(16.75, toDouble(repaymentDetails4th.getDuePrincipal()));
        Assertions.assertEquals(0.1, toDouble(repaymentDetails4th.getDueInterest()));

        // balance update on the last period, check the right interest interval split
        emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 6, 10), Money.of(currency, BigDecimal.ZERO));
        final RepaymentPeriod lastRepaymentPeriod = interestSchedule.repaymentPeriods().get(interestSchedule.repaymentPeriods().size() - 1);
        Assertions.assertEquals(2, lastRepaymentPeriod.getInterestPeriods().size());
        Assertions.assertEquals(LocalDate.of(2024, 6, 1), lastRepaymentPeriod.getInterestPeriods().get(0).getFromDate());
        Assertions.assertEquals(LocalDate.of(2024, 6, 10), lastRepaymentPeriod.getInterestPeriods().get(0).getDueDate());
        Assertions.assertEquals(LocalDate.of(2024, 6, 10), lastRepaymentPeriod.getInterestPeriods().get(1).getFromDate());
        Assertions.assertEquals(LocalDate.of(2024, 7, 1), lastRepaymentPeriod.getInterestPeriods().get(1).getDueDate());
    }

    @Test
    public void test_payoff_on0215_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 15));

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        // partially pay off a period with balance correction
        final LocalDate op1stCorrectionPeriodDueDate = LocalDate.of(2024, 3, 1);
        final LocalDate op1stCorrectionDate = LocalDate.of(2024, 2, 15);
        final Money op1stCorrectionAmount = toMoney(15.0);

        // get remaining balance and dues for a date
        final PeriodDueDetails repaymentDetails1st = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 2, 1),
                op1stCorrectionPeriodDueDate, op1stCorrectionDate);
        Assertions.assertEquals(16.77, toDouble(repaymentDetails1st.getDuePrincipal()));
        Assertions.assertEquals(0.24, toDouble(repaymentDetails1st.getDueInterest()));

        // check getDueAmounts forcast
        PeriodDueDetails details = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 3, 1));
        Assertions.assertEquals(16.52, toDouble(details.getDuePrincipal()));
        Assertions.assertEquals(0.49, toDouble(details.getDueInterest()));

        // apply balance change and check again
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), op1stCorrectionDate,
                op1stCorrectionAmount);
        details = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 3, 1));
        Assertions.assertEquals(16.52, toDouble(details.getDuePrincipal()));
        Assertions.assertEquals(0.49, toDouble(details.getDueInterest()));

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 15),
                toMoney(1.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 15),
                toMoney(0.58));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 15),
                toMoney(16.77));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 15),
                toMoney(0.24));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 2, 15),
                toMoney(17.01));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1), LocalDate.of(2024, 2, 15),
                toMoney(17.01));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 2, 15),
                toMoney(17.01));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 2, 15),
                toMoney(15.77));

        // check periods in model

        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.002816091954, 0.235340804584, 0.24, 16.77, 0.0);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.003017241379, 0.0, 0.24, 16.77, 0.0);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 5, 0, 15.77, 0.005833333333, 0.0, 0.0, 15.77, 0.0);
    }

    @Test
    public void test_payoff_on0115_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 2, 15));

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        // get remaining balance and dues on due date
        PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 2, 1));
        Assertions.assertEquals(16.43, toDouble(dueAmounts.getDuePrincipal()));
        Assertions.assertEquals(0.58, toDouble(dueAmounts.getDueInterest()));

        // check numbers on payoff date
        dueAmounts = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 1, 15));
        Assertions.assertEquals(16.75, toDouble(dueAmounts.getDuePrincipal()));
        Assertions.assertEquals(0.26, toDouble(dueAmounts.getDueInterest()));

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 1, 15),
                toMoney(16.75));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 1, 15),
                toMoney(0.26));

        // check again numbers are zero
        // dueAmounts = emiCalculator.getdueAmounts(interestSchedule, LocalDate.of(2024, 2, 1),
        // LocalDate.of(2024, 2, 1));

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 1, 15),
                toMoney(17.01));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 1, 15),
                toMoney(17.01));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1), LocalDate.of(2024, 1, 15),
                toMoney(17.01));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 1, 15),
                toMoney(17.01));

        dueAmounts = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1),
                LocalDate.of(2024, 7, 1));
        Assertions.assertEquals(15.21, toDouble(dueAmounts.getDuePrincipal()));
        Assertions.assertEquals(0.5, toDouble(dueAmounts.getDueInterest()));

        // check periods in model
        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.26, 16.75, 15.21);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.002634408602, 0.2634408602, 0.26, 16.75, 15.21);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.003198924731, 0.0486556451585, 0.26, 16.75, 15.21);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.0887249999948, 0.0, 17.01, 15.21);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.0887249999949, 0.0, 17.01, 15.21);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.0887249999949, 0.0, 17.01, 15.21);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.0887249999949, 0.0, 17.01, 15.21);
        checkPeriod(interestSchedule, 5, 0, 15.71, 0.005833333333, 0.0887249999949, 0.5, 15.21, 0.0);

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 1, 15),
                toMoney(15.21));

        // check periods in model
        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.26, 16.75, 0.0);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.002634408602, 0.2634408602, 0.26, 16.75, 0.0);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.003198924731, 0.0, 0.26, 16.75, 0.0);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 0.0);
        checkPeriod(interestSchedule, 5, 0, 15.21, 0.005833333333, 0.0, 0.0, 15.21, 0.0);
    }

    @Test
    public void test_multiDisbursedAmt300InSamePeriod_dayInYears360_daysInMonth30_repayEvery1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        Money disbursedAmount = toMoney(100);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.007901833333, 0.790183333301, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 1, 0, 17.13, 0.007901833333, 0.66106737664, 0.66, 16.47, 67.19);
        checkPeriod(interestSchedule, 2, 0, 17.13, 0.007901833333, 0.530924181643, 0.53, 16.60, 50.59);
        checkPeriod(interestSchedule, 3, 0, 17.13, 0.007901833333, 0.399753748317, 0.40, 16.73, 33.86);
        checkPeriod(interestSchedule, 4, 0, 17.13, 0.007901833333, 0.267556076655, 0.27, 16.86, 17.0);
        checkPeriod(interestSchedule, 5, 0, 17.13, 0.007901833333, 0.134331166661, 0.13, 17.00, 0.0);

        disbursedAmount = toMoney(200.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 8), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 51.33, 0.0, 0.0, 2.01, 49.32, 250.68);
        checkPeriod(interestSchedule, 0, 1, 51.33, 0.001784284946, 0.178428494616, 2.01, 49.32, 250.68);
        checkPeriod(interestSchedule, 0, 2, 51.33, 0.006117548387, 1.8352645161, 2.01, 49.32, 250.68);
        checkPeriod(interestSchedule, 1, 0, 51.33, 0.007901833333, 1.98083157992, 1.98, 49.35, 201.33);
        checkPeriod(interestSchedule, 2, 0, 51.33, 0.007901833333, 1.59087610493, 1.59, 49.74, 151.59);
        checkPeriod(interestSchedule, 3, 0, 51.33, 0.007901833333, 1.19783891495, 1.2, 50.13, 101.46);
        checkPeriod(interestSchedule, 4, 0, 51.33, 0.007901833333, 0.801720009967, 0.80, 50.53, 50.93);
        checkPeriod(interestSchedule, 5, 0, 51.33, 0.007901833333, 0.40244037165, 0.40, 50.93, 0.0);
    }

    @Test
    public void test_multiDisbursedAmt200InDifferentPeriod_dayInYears360_daysInMonth30_repayEvery1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.007901833333, 0.790183333301, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 1, 0, 17.13, 0.007901833333, 0.66106737664, 0.66, 16.47, 67.19);
        checkPeriod(interestSchedule, 2, 0, 17.13, 0.007901833333, 0.530924181643, 0.53, 16.60, 50.59);
        checkPeriod(interestSchedule, 3, 0, 17.13, 0.007901833333, 0.399753748317, 0.40, 16.73, 33.86);
        checkPeriod(interestSchedule, 4, 0, 17.13, 0.007901833333, 0.267556076655, 0.27, 16.86, 17.0);
        checkPeriod(interestSchedule, 5, 0, 17.13, 0.007901833333, 0.134331166661, 0.13, 17.00, 0.0);

        disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 2, 15), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.007901833333, 0.790183333301, 0.79, 16.34, 83.66);
        checkPeriod(interestSchedule, 1, 0, 37.53, 0.003814678161, 0.31913597493, 1.07, 36.46, 147.20);
        checkPeriod(interestSchedule, 1, 1, 37.53, 0.004087155172, 0.75064691889, 1.07, 36.46, 147.20);
        checkPeriod(interestSchedule, 2, 0, 37.53, 0.007901833333, 1.16314986662, 1.16, 36.37, 110.83);
        checkPeriod(interestSchedule, 3, 0, 37.53, 0.007901833333, 0.875760188295, 0.88, 36.65, 74.18);
        checkPeriod(interestSchedule, 4, 0, 37.53, 0.007901833333, 0.586157996641, 0.59, 36.94, 37.24);
        checkPeriod(interestSchedule, 5, 0, 37.53, 0.007901833333, 0.294264273321, 0.29, 37.24, 0.0);
    }

    @Test
    public void test_multiDisbursedAmt150InSamePeriod_dayInYears360_daysInMonth30_repayEvery1Month_backdated_disbursement() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 5), disbursedAmount);

        disbursedAmount = toMoney(50.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 8), disbursedAmount);

        // add disbursement on same date
        disbursedAmount = toMoney(25.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 8), disbursedAmount);

        checkTotalInterestDue(interestSchedule, 4.64);

        checkPeriod(interestSchedule, 0, 0, 29.94, 0.001019591398, 0.00, 1.15, 28.79, 146.21);
        checkPeriod(interestSchedule, 0, 1, 29.94, 0.000764693548, 0.0764693548332, 1.15, 28.79, 146.21);
        checkPeriod(interestSchedule, 0, 2, 29.94, 0.006117548387, 1.07057096772, 1.15, 28.79, 146.21);
        checkPeriod(interestSchedule, 1, 0, 29.94, 0.007901833333, 1.15532705162, 1.16, 28.78, 117.43);
        checkPeriod(interestSchedule, 2, 0, 29.94, 0.007901833333, 0.927912288294, 0.93, 29.01, 88.42);
        checkPeriod(interestSchedule, 3, 0, 29.94, 0.007901833333, 0.698680103304, 0.70, 29.24, 59.18);
        checkPeriod(interestSchedule, 4, 0, 29.94, 0.007901833333, 0.467630496646, 0.47, 29.47, 29.71);
        checkPeriod(interestSchedule, 5, 0, 29.94, 0.007901833333, 0.234763468323, 0.23, 29.71, 0.0);
    }

    @Test
    public void test_disbursedAmt100_dayInYearsActual_daysInMonthActual_repayEvery1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 12, 12), LocalDate.of(2024, 1, 12)),
                periodData(LocalDate.of(2024, 1, 12), LocalDate.of(2024, 2, 12)),
                periodData(LocalDate.of(2024, 2, 12), LocalDate.of(2024, 3, 12)),
                periodData(LocalDate.of(2024, 3, 12), LocalDate.of(2024, 4, 12)),
                periodData(LocalDate.of(2024, 4, 12), LocalDate.of(2024, 5, 12)),
                periodData(LocalDate.of(2024, 5, 12), LocalDate.of(2024, 6, 12)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 12, 12), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.13, 0.0, 0.0, 0.80, 16.33, 83.67);
        checkPeriod(interestSchedule, 0, 1, 17.13, 0.008044857759, 0.8044857759, 0.80, 16.33, 83.67);
        checkPeriod(interestSchedule, 1, 0, 17.13, 0.008031371585, 0.671984860516, 0.67, 16.46, 67.21);
        checkPeriod(interestSchedule, 2, 0, 17.13, 0.007513218579, 0.504963420695, 0.50, 16.63, 50.58);
        checkPeriod(interestSchedule, 3, 0, 17.13, 0.008031371585, 0.40622677477, 0.41, 16.72, 33.86);
        checkPeriod(interestSchedule, 4, 0, 17.13, 0.007772295082, 0.263169911477, 0.26, 16.87, 16.99);
        checkPeriod(interestSchedule, 5, 0, 17.13, 0.008031371585, 0.136453003229, 0.14, 16.99, 0.0);
    }

    @Test
    public void test_multidisbursement_total_repay1st_dayInYears360_daysInMonth30_repayEvery1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(300.0));
        Assertions.assertEquals(6.15, toDouble(interestSchedule.getTotalDueInterest()));

        // pay back the whole loan on first day
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 1, 1),
                toMoney(51.03));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 1, 1),
                toMoney(51.03));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 1, 1),
                toMoney(51.03));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1), LocalDate.of(2024, 1, 1),
                toMoney(51.03));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 1, 1),
                toMoney(51.03));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 1, 1),
                toMoney(44.85));

        checkTotalInterestDue(interestSchedule, 0.0);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(200.0));
        checkTotalInterestDue(interestSchedule, 4.11);

        checkEmi(interestSchedule, 4, 85.04);
        checkEmi(interestSchedule, 5, 78.91);
    }

    @Test
    public void test_disbursedAmt1000_NoInterest_repayEvery1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));

        final BigDecimal interestRate = BigDecimal.ZERO;
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1000.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 250.0, 0.0, 0.0, 250.0, 750.0);
        checkPeriod(interestSchedule, 1, 0, 250.0, 0.0, 0.0, 250.0, 500.0);
        checkPeriod(interestSchedule, 2, 0, 250.0, 0.0, 0.0, 250.0, 250.0);
        checkPeriod(interestSchedule, 3, 0, 250.0, 0.0, 0.0, 250.0, 0.0);
    }

    /**
     * With 30-day months every semi-monthly period counts as 15 days whatever its actual length (16 days in January, 13
     * in February), so 24% a year gives the same 1% rate factor for each period and a regular annuity.
     */
    @Test
    public void test_disbursedAmt1000_dayInYears360_daysInMonth30_repayEverySemiMonthly() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 1, 15), LocalDate.of(2023, 1, 31)),
                periodData(LocalDate.of(2023, 1, 31), LocalDate.of(2023, 2, 15)),
                periodData(LocalDate.of(2023, 2, 15), LocalDate.of(2023, 2, 28)),
                periodData(LocalDate.of(2023, 2, 28), LocalDate.of(2023, 3, 15)));

        final BigDecimal interestRate = BigDecimal.valueOf(24);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.SEMI_MONTHLY);
        Mockito.when(loanProductRelatedDetail.getFirstRepaymentDayOfMonth()).thenReturn(15);
        Mockito.when(loanProductRelatedDetail.getSecondRepaymentDayOfMonth()).thenReturn(31);
        Mockito.when(loanProductRelatedDetail.semiMonthlyDueDays()).thenCallRealMethod();
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1000.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 1, 15), disbursedAmount);

        checkPeriod(interestSchedule, 0, 256.28, 10.0, 246.28, 753.72, false);
        checkPeriod(interestSchedule, 1, 256.28, 7.54, 248.74, 504.98, false);
        checkPeriod(interestSchedule, 2, 256.28, 5.05, 251.23, 253.75, false);
        checkPeriod(interestSchedule, 3, 256.29, 2.54, 253.75, 0.0, false);
    }

    /**
     * With interest calculated "same as repayment period" every semi-monthly period is charged 1/24 of the annual rate,
     * and the EMI is derived from that same rate, as monthly (1/12) and weekly (1/52) do. Without it the EMI would take
     * a 15/365 factor (0.986% instead of 1%) and rely on the EMI evening-out to make up the difference.
     */
    @Test
    public void test_disbursedAmt1000_dayInYears365_daysInMonth30_sameAsRepaymentPeriod_repayEverySemiMonthly() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 1, 15), LocalDate.of(2023, 1, 31)),
                periodData(LocalDate.of(2023, 1, 31), LocalDate.of(2023, 2, 15)),
                periodData(LocalDate.of(2023, 2, 15), LocalDate.of(2023, 2, 28)),
                periodData(LocalDate.of(2023, 2, 28), LocalDate.of(2023, 3, 15)));

        final BigDecimal interestRate = BigDecimal.valueOf(24);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.SEMI_MONTHLY);
        Mockito.when(loanProductRelatedDetail.getFirstRepaymentDayOfMonth()).thenReturn(15);
        Mockito.when(loanProductRelatedDetail.getSecondRepaymentDayOfMonth()).thenReturn(31);
        Mockito.doCallRealMethod().when(loanProductRelatedDetail).semiMonthlyDueDays();
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1000.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 1, 15), disbursedAmount);

        // The EMI rate factor of every period is the same 1% the interest is charged with. The first repayment period
        // opens with the zero-length interest period of the disbursement day.
        checkPeriod(interestSchedule, 0, 1, 256.28, 0.01, 10.0, 10.0, 246.28, 753.72);
        checkPeriod(interestSchedule, 1, 0, 256.28, 0.01, 7.5372, 7.54, 248.74, 504.98);
        checkPeriod(interestSchedule, 2, 0, 256.28, 0.01, 5.0498, 5.05, 251.23, 253.75);
        checkPeriod(interestSchedule, 3, 0, 256.29, 0.01, 2.5375, 2.54, 253.75, 0.0);
    }

    /**
     * With partial periods allowed, an interval is charged the share of the regular semi-monthly periods it covers.
     * Disbursed on 15 January with due days 1 and 16, the first period is one day out of the fifteen between the 1st
     * and the 16th, so it is charged 1/15 of 1/24 of the annual rate (0.67 on 1000 at 24%) instead of a full 10.00, and
     * the EMI is derived from the same prorated factor. The regular periods keep the 1/24 rate.
     */
    @Test
    public void test_disbursedAmt1000_sameAsRepaymentPeriod_partialPeriods_repayEverySemiMonthly_oneDayFirstPeriod() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 1, 15), LocalDate.of(2023, 1, 16)),
                periodData(LocalDate.of(2023, 1, 16), LocalDate.of(2023, 2, 1)),
                periodData(LocalDate.of(2023, 2, 1), LocalDate.of(2023, 2, 16)),
                periodData(LocalDate.of(2023, 2, 16), LocalDate.of(2023, 3, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(24);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
        Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.SEMI_MONTHLY);
        Mockito.when(loanProductRelatedDetail.getFirstRepaymentDayOfMonth()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getSecondRepaymentDayOfMonth()).thenReturn(16);
        Mockito.doCallRealMethod().when(loanProductRelatedDetail).semiMonthlyDueDays();
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 1, 15), toMoney(1000.0));

        checkPeriod(interestSchedule, 0, 253.91, 0.67, 253.24, 746.76, false);
        checkPeriod(interestSchedule, 1, 253.91, 7.47, 246.44, 500.32, false);
        checkPeriod(interestSchedule, 2, 253.91, 5.0, 248.91, 251.41, false);
        checkPeriod(interestSchedule, 3, 253.92, 2.51, 251.41, 0.0, false);
    }

    @Test
    public void test_disbursedAmt100_dayInYears364_daysInMonthActual_repayEvery1Week() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 8)),
                periodData(LocalDate.of(2024, 1, 8), LocalDate.of(2024, 1, 15)),
                periodData(LocalDate.of(2024, 1, 15), LocalDate.of(2024, 1, 22)),
                periodData(LocalDate.of(2024, 1, 22), LocalDate.of(2024, 1, 29)),
                periodData(LocalDate.of(2024, 1, 29), LocalDate.of(2024, 2, 5)),
                periodData(LocalDate.of(2024, 2, 5), LocalDate.of(2024, 2, 12)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_364.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.WEEKS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 16.77, 0.0, 0.0, 0.18, 16.59, 83.41);
        checkPeriod(interestSchedule, 0, 1, 16.77, 0.001823500000, 0.18235, 0.18, 16.59, 83.41);
        checkPeriod(interestSchedule, 1, 0, 16.77, 0.001823500000, 0.152098135, 0.15, 16.62, 66.79);
        checkPeriod(interestSchedule, 2, 0, 16.77, 0.001823500000, 0.121791565, 0.12, 16.65, 50.14);
        checkPeriod(interestSchedule, 3, 0, 16.77, 0.001823500000, 0.09143029, 0.09, 16.68, 33.46);
        checkPeriod(interestSchedule, 4, 0, 16.77, 0.001823500000, 0.06101431, 0.06, 16.71, 16.75);
        checkPeriod(interestSchedule, 5, 0, 16.78, 0.001823500000, 0.030543625, 0.03, 16.75, 0.0);
    }

    @Test
    public void test_disbursedAmt100_dayInYears364_daysInMonthActual_repayEvery2Week() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 15)),
                periodData(LocalDate.of(2024, 1, 15), LocalDate.of(2024, 1, 29)),
                periodData(LocalDate.of(2024, 1, 29), LocalDate.of(2024, 2, 12)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_364.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.WEEKS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(2);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 33.57, 0.0, 0.0, 0.36, 33.21, 66.79);
        checkPeriod(interestSchedule, 0, 1, 33.57, 0.003647000000, 0.3647, 0.36, 33.21, 66.79);
        checkPeriod(interestSchedule, 1, 0, 33.57, 0.003647000000, 0.24358313, 0.24, 33.33, 33.46);
        checkPeriod(interestSchedule, 2, 0, 33.58, 0.003647000000, 0.12202862, 0.12, 33.46, 0.0);
    }

    @Test
    public void test_disbursedAmt100_dayInYears360_daysInMonthDoesntMatter_repayEvery15Days() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 16)),
                periodData(LocalDate.of(2024, 1, 16), LocalDate.of(2024, 1, 31)),
                periodData(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 15)),
                periodData(LocalDate.of(2024, 2, 15), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 16)),
                periodData(LocalDate.of(2024, 3, 16), LocalDate.of(2024, 3, 31)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.DAYS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(15);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 16.90, 0.0, 0.0, 0.40, 16.50, 83.50);
        checkPeriod(interestSchedule, 0, 1, 16.90, 0.003950916667, 0.3950916667, 0.40, 16.50, 83.50);
        checkPeriod(interestSchedule, 1, 0, 16.90, 0.003950916667, 0.329901541694, 0.33, 16.57, 66.93);
        checkPeriod(interestSchedule, 2, 0, 16.90, 0.003950916667, 0.264434852522, 0.26, 16.64, 50.29);
        checkPeriod(interestSchedule, 3, 0, 16.90, 0.003950916667, 0.198691599183, 0.20, 16.70, 33.59);
        checkPeriod(interestSchedule, 4, 0, 16.90, 0.003950916667, 0.132711290845, 0.13, 16.77, 16.82);
        checkPeriod(interestSchedule, 5, 0, 16.89, 0.003950916667, 0.066454418339, 0.07, 16.82, 0.0);
    }

    @Test
    public void test_disbursedAmt1000_actual_actual_repayEvery1Month_verify_due_principal_amounts() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)),
                periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)),
                periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)),
                periodData(LocalDate.of(2024, 9, 1), LocalDate.of(2024, 10, 1)),
                periodData(LocalDate.of(2024, 10, 1), LocalDate.of(2024, 11, 1)),
                periodData(LocalDate.of(2024, 11, 1), LocalDate.of(2024, 12, 1)),
                periodData(LocalDate.of(2024, 12, 1), LocalDate.of(2025, 1, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(25);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1000.0);
        LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        for (int i = 0; i < 12; i++) {
            LocalDate fromDate = expectedRepaymentPeriods.get(i).getFromDate();
            LocalDate dueDate = expectedRepaymentPeriods.get(i).getDueDate();
            PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(interestSchedule, fromDate, dueDate, disbursementDate);
            Money duePrincipal = dueAmounts.getDuePrincipal();
            if (duePrincipal.isGreaterThanZero()) {
                emiCalculator.payPrincipal(interestSchedule, fromDate, dueDate, disbursementDate, duePrincipal);
            }
        }

        checkPeriod(interestSchedule, 0, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 1, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 2, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 3, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 4, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 5, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 6, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 7, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 8, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 9, 95.02, 0.0, 95.02, 0.0, true);
        checkPeriod(interestSchedule, 10, 49.8, 0.0, 49.8, 0.0, true);
        checkPeriod(interestSchedule, 11, 0.0, 0.0, 0.0, 0.0, true);
    }

    @Test
    public void test_dailyInterest_disbursedAmt1000_dayInYears360_daysInMonth30_repayIn1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestModel = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1000.0);
        emiCalculator.addDisbursement(interestModel, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestModel, 0, 0, 1005.83, 0.0, 0.0, 5.83, 1000.0, 0.0);
        checkPeriod(interestModel, 0, 1, 1005.83, 0.005833333333, 5.833333333, 5.83, 1000.0, 0.0);

        final LocalDate dueDate = LocalDate.of(2024, 2, 1);
        final LocalDate startDay = LocalDate.of(2024, 1, 1);

        checkDailyInterest(interestModel, dueDate, startDay, 1, 0.19, 0.19);
        checkDailyInterest(interestModel, dueDate, startDay, 2, 0.19, 0.38);
        checkDailyInterest(interestModel, dueDate, startDay, 3, 0.18, 0.56);
        checkDailyInterest(interestModel, dueDate, startDay, 4, 0.19, 0.75);
        checkDailyInterest(interestModel, dueDate, startDay, 5, 0.19, 0.94);
        checkDailyInterest(interestModel, dueDate, startDay, 6, 0.19, 1.13);
        checkDailyInterest(interestModel, dueDate, startDay, 7, 0.19, 1.32);
        checkDailyInterest(interestModel, dueDate, startDay, 8, 0.19, 1.51);
        checkDailyInterest(interestModel, dueDate, startDay, 9, 0.18, 1.69);
        checkDailyInterest(interestModel, dueDate, startDay, 10, 0.19, 1.88);
        checkDailyInterest(interestModel, dueDate, startDay, 11, 0.19, 2.07);
        checkDailyInterest(interestModel, dueDate, startDay, 12, 0.19, 2.26);
        checkDailyInterest(interestModel, dueDate, startDay, 13, 0.19, 2.45);
        checkDailyInterest(interestModel, dueDate, startDay, 14, 0.18, 2.63);
        checkDailyInterest(interestModel, dueDate, startDay, 15, 0.19, 2.82);
        checkDailyInterest(interestModel, dueDate, startDay, 16, 0.19, 3.01);
        checkDailyInterest(interestModel, dueDate, startDay, 17, 0.19, 3.20);
        checkDailyInterest(interestModel, dueDate, startDay, 18, 0.19, 3.39);
        checkDailyInterest(interestModel, dueDate, startDay, 19, 0.19, 3.58);
        checkDailyInterest(interestModel, dueDate, startDay, 20, 0.18, 3.76);
        checkDailyInterest(interestModel, dueDate, startDay, 21, 0.19, 3.95);
        checkDailyInterest(interestModel, dueDate, startDay, 22, 0.19, 4.14);
        checkDailyInterest(interestModel, dueDate, startDay, 23, 0.19, 4.33);
        checkDailyInterest(interestModel, dueDate, startDay, 24, 0.19, 4.52);
        checkDailyInterest(interestModel, dueDate, startDay, 25, 0.18, 4.7);
        checkDailyInterest(interestModel, dueDate, startDay, 26, 0.19, 4.89);
        checkDailyInterest(interestModel, dueDate, startDay, 27, 0.19, 5.08);
        checkDailyInterest(interestModel, dueDate, startDay, 28, 0.19, 5.27);
        checkDailyInterest(interestModel, dueDate, startDay, 29, 0.19, 5.46);
        checkDailyInterest(interestModel, dueDate, startDay, 30, 0.19, 5.65);
        checkDailyInterest(interestModel, dueDate, startDay, 31, 0.18, 5.83);
    }

    @Test
    public void test_dailyInterest_chargeback_disbursedAmt1000_dayInYears360_daysInMonth30_repayIn1Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

        final ProgressiveLoanInterestScheduleModel interestModel = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1000.0);
        emiCalculator.addDisbursement(interestModel, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestModel, 0, 0, 1005.83, 0.0, 0.0, 5.83, 1000.0, 0.0);
        checkPeriod(interestModel, 0, 1, 1005.83, 0.005833333333, 5.833333333, 5.83, 1000.0, 0.0);

        final LocalDate dueDate = LocalDate.of(2024, 2, 1);
        final LocalDate startDay = LocalDate.of(2024, 1, 1);

        emiCalculator.payInterest(interestModel, startDay, dueDate, startDay.plusDays(3), toMoney(0.56));
        emiCalculator.creditInterest(interestModel, startDay.plusDays(3), toMoney(0.0));
        emiCalculator.addBalanceCorrection(interestModel, startDay.plusDays(3), toMoney(0.0));

        checkDailyInterest(interestModel, dueDate, startDay, 1, 0.19, 0.19);
        checkDailyInterest(interestModel, dueDate, startDay, 2, 0.19, 0.38);
        checkDailyInterest(interestModel, dueDate, startDay, 3, 0.18, 0.56);
        checkDailyInterest(interestModel, dueDate, startDay, 4, 0.19, 0.75);
        checkDailyInterest(interestModel, dueDate, startDay, 5, 0.19, 0.94);
        checkDailyInterest(interestModel, dueDate, startDay, 6, 0.19, 1.13);
        checkDailyInterest(interestModel, dueDate, startDay, 7, 0.19, 1.32);
        checkDailyInterest(interestModel, dueDate, startDay, 8, 0.19, 1.51);
        checkDailyInterest(interestModel, dueDate, startDay, 9, 0.18, 1.69);
        checkDailyInterest(interestModel, dueDate, startDay, 10, 0.19, 1.88);
        checkDailyInterest(interestModel, dueDate, startDay, 11, 0.19, 2.07);
        checkDailyInterest(interestModel, dueDate, startDay, 12, 0.19, 2.26);
        checkDailyInterest(interestModel, dueDate, startDay, 13, 0.19, 2.45);
        checkDailyInterest(interestModel, dueDate, startDay, 14, 0.18, 2.63);
        checkDailyInterest(interestModel, dueDate, startDay, 15, 0.19, 2.82);
        checkDailyInterest(interestModel, dueDate, startDay, 16, 0.19, 3.01);
        checkDailyInterest(interestModel, dueDate, startDay, 17, 0.19, 3.20);
        checkDailyInterest(interestModel, dueDate, startDay, 18, 0.19, 3.39);
        checkDailyInterest(interestModel, dueDate, startDay, 19, 0.19, 3.58);
        checkDailyInterest(interestModel, dueDate, startDay, 20, 0.18, 3.76);
        checkDailyInterest(interestModel, dueDate, startDay, 21, 0.19, 3.95);
        checkDailyInterest(interestModel, dueDate, startDay, 22, 0.19, 4.14);
        checkDailyInterest(interestModel, dueDate, startDay, 23, 0.19, 4.33);
        checkDailyInterest(interestModel, dueDate, startDay, 24, 0.19, 4.52);
        checkDailyInterest(interestModel, dueDate, startDay, 25, 0.18, 4.7);
        checkDailyInterest(interestModel, dueDate, startDay, 26, 0.19, 4.89);
        checkDailyInterest(interestModel, dueDate, startDay, 27, 0.19, 5.08);
        checkDailyInterest(interestModel, dueDate, startDay, 28, 0.19, 5.27);
        checkDailyInterest(interestModel, dueDate, startDay, 29, 0.19, 5.46);
        checkDailyInterest(interestModel, dueDate, startDay, 30, 0.19, 5.65);
        checkDailyInterest(interestModel, dueDate, startDay, 31, 0.18, 5.83);
    }

    @Test
    public void test_dailyInterest_disbursedAmt2000_dayInYears360_daysInMonth30_repayIn2Month() {

        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestModel = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount1st = toMoney(1000.0);
        final Money disbursedAmount2nd = toMoney(1000.0);
        emiCalculator.addDisbursement(interestModel, LocalDate.of(2024, 1, 1), disbursedAmount1st);
        emiCalculator.addDisbursement(interestModel, LocalDate.of(2024, 1, 15), disbursedAmount2nd);

        checkPeriod(interestModel, 0, 0, 2009.03, 0.0, 0.0, 9.03, 2000.0, 0.0);
        checkPeriod(interestModel, 0, 1, 2009.03, 0.002634408602, 2.634408602, 9.03, 2000.0, 0.0);
        checkPeriod(interestModel, 0, 2, 2009.03, 0.003198924731, 6.397849462, 9.03, 2000.0, 0.0);

        final LocalDate dueDate = LocalDate.of(2024, 2, 1);
        final LocalDate startDay = LocalDate.of(2024, 1, 1);

        // 1st 1000 disbursement accruals
        // Total Interest: 5.83 (31 days), 2.63 (14 days)
        checkDailyInterest(interestModel, dueDate, startDay, 1, 0.19, 0.19);
        checkDailyInterest(interestModel, dueDate, startDay, 2, 0.19, 0.38);
        checkDailyInterest(interestModel, dueDate, startDay, 3, 0.18, 0.56);
        checkDailyInterest(interestModel, dueDate, startDay, 4, 0.19, 0.75);
        checkDailyInterest(interestModel, dueDate, startDay, 5, 0.19, 0.94);
        checkDailyInterest(interestModel, dueDate, startDay, 6, 0.19, 1.13);
        checkDailyInterest(interestModel, dueDate, startDay, 7, 0.19, 1.32);
        checkDailyInterest(interestModel, dueDate, startDay, 8, 0.19, 1.51);
        checkDailyInterest(interestModel, dueDate, startDay, 9, 0.18, 1.69);
        checkDailyInterest(interestModel, dueDate, startDay, 10, 0.19, 1.88);
        checkDailyInterest(interestModel, dueDate, startDay, 11, 0.19, 2.07);
        checkDailyInterest(interestModel, dueDate, startDay, 12, 0.19, 2.26);
        checkDailyInterest(interestModel, dueDate, startDay, 13, 0.19, 2.45);
        checkDailyInterest(interestModel, dueDate, startDay, 14, 0.18, 2.63);

        // 2nd 1000 disbursement accruals
        // Total Interest: 6.40 (17 days)
        checkDailyInterest(interestModel, dueDate, startDay, 15, 0.38, 3.01);
        checkDailyInterest(interestModel, dueDate, startDay, 16, 0.38, 3.39);
        checkDailyInterest(interestModel, dueDate, startDay, 17, 0.37, 3.76);
        checkDailyInterest(interestModel, dueDate, startDay, 18, 0.38, 4.14);
        checkDailyInterest(interestModel, dueDate, startDay, 19, 0.38, 4.52);
        checkDailyInterest(interestModel, dueDate, startDay, 20, 0.37, 4.89);
        checkDailyInterest(interestModel, dueDate, startDay, 21, 0.38, 5.27);
        checkDailyInterest(interestModel, dueDate, startDay, 22, 0.38, 5.65);
        checkDailyInterest(interestModel, dueDate, startDay, 23, 0.37, 6.02);
        checkDailyInterest(interestModel, dueDate, startDay, 24, 0.38, 6.4);
        checkDailyInterest(interestModel, dueDate, startDay, 25, 0.37, 6.77);
        checkDailyInterest(interestModel, dueDate, startDay, 26, 0.38, 7.15);
        checkDailyInterest(interestModel, dueDate, startDay, 27, 0.38, 7.53);
        checkDailyInterest(interestModel, dueDate, startDay, 28, 0.37, 7.90);
        checkDailyInterest(interestModel, dueDate, startDay, 29, 0.38, 8.28);
        checkDailyInterest(interestModel, dueDate, startDay, 30, 0.38, 8.66);
        checkDailyInterest(interestModel, dueDate, startDay, 31, 0.37, 9.03);
    }

    @Test
    public void test_singleInterestPauseAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 5), LocalDate.of(2024, 2, 10));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.000603448276, 0.0504301724109, 0.39, 16.62, 66.95);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.001206896552, 0.0, 0.39, 16.62, 66.95);
        checkPeriod(interestSchedule, 1, 2, 17.01, 0.004022988506, 0.336201149446, 0.39, 16.62, 66.95);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.390541666643, 0.39, 16.62, 50.33);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.29359166665, 0.29, 16.72, 33.61);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196058333322, 0.2, 16.81, 16.8);
        checkPeriod(interestSchedule, 5, 0, 16.9, 0.005833333333, 0.0979999999944, 0.1, 16.8, 0.0);
    }

    @Test
    public void test_interestPauseBetweenTwoPeriodsAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 10), LocalDate.of(2024, 3, 10));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.001609195402, 0.134480459762, 0.13, 16.88, 66.69);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.004224137931, 0.0, 0.13, 16.88, 66.69);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.001693548387, 0.0, 0.28, 16.73, 49.96);
        checkPeriod(interestSchedule, 2, 1, 17.01, 0.004139784946, 0.276082258049, 0.28, 16.73, 49.96);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.291433333317, 0.29, 16.72, 33.24);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.193899999989, 0.19, 16.82, 16.42);
        checkPeriod(interestSchedule, 5, 0, 16.52, 0.005833333333, 0.095783333328, 0.1, 16.42, 0.0);
    }

    @Test
    public void test_interestPauseFirstDayOfMonthAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 5));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.00564516129, 0.564516129, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.000188172043, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.000804597701, 0.0, 0.42, 16.59, 66.96);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.005028735632, 0.420150862055, 0.42, 16.59, 66.96);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.390599999978, 0.39, 16.62, 50.34);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.293649999983, 0.29, 16.72, 33.62);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196116666655, 0.2, 16.81, 16.81);
        checkPeriod(interestSchedule, 5, 0, 16.91, 0.005833333333, 0.0980583333276, 0.1, 16.81, 0.0);
    }

    @Test
    public void test_interestPauseLastDayOfMonthAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 1, 10), LocalDate.of(2024, 1, 31));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.17, 16.84, 83.16);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.001505376344, 0.1505376344, 0.17, 16.84, 83.16);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.004139784946, 0.0, 0.17, 16.84, 83.16);
        checkPeriod(interestSchedule, 0, 3, 17.01, 0.000188172043, 0.0188172043, 0.17, 16.84, 83.16);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.485099999971, 0.49, 16.52, 66.64);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.38873333331, 0.39, 16.62, 50.02);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.291783333317, 0.29, 16.72, 33.3);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.194249999989, 0.19, 16.82, 16.48);
        checkPeriod(interestSchedule, 5, 0, 16.58, 0.005833333333, 0.0961333333278, 0.1, 16.48, 0.0);
    }

    @Test
    public void test_interestPauseWholeMonthAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.00564516129, 0.564516129, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.000188172043, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005632183908, 0.0, 0.02, 16.99, 66.56);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.000201149425, 0.0168060344588, 0.02, 16.99, 66.56);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.388266666645, 0.39, 16.62, 49.94);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.29131666665, 0.29, 16.72, 33.22);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.193783333322, 0.19, 16.82, 16.4);
        checkPeriod(interestSchedule, 5, 0, 16.5, 0.005833333333, 0.0956666666613, 0.1, 16.4, 0.0);
    }

    @Test
    public void test_interestPauseTwoWholeMonthsAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 31));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.00564516129, 0.564516129, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.000188172043, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 66.54);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.00564516129, 0.0, 0.01, 17.0, 49.54);
        checkPeriod(interestSchedule, 2, 1, 17.01, 0.000188172043, 0.0125209677412, 0.01, 17.0, 49.54);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.288983333317, 0.29, 16.72, 32.82);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.191449999989, 0.19, 16.82, 16.0);
        checkPeriod(interestSchedule, 5, 0, 16.09, 0.005833333333, 0.0933333333279, 0.09, 16.0, 0.0);
    }

    @Test
    public void test_interestPauseAndExistedMultipleInterestPeriodsAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 2, 11), BigDecimal.valueOf(7.0));
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 2, 21), BigDecimal.valueOf(7.0));
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 5), LocalDate.of(2024, 2, 15));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.000603448276, 0.0504301724109, 0.3, 16.71, 66.86);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.001206896552, 0.0, 0.3, 16.71, 66.86);
        // interest period from 2024-02-10 to 2024-02-15
        checkPeriod(interestSchedule, 1, 2, 17.01, 0.001005747126, 0.0, 0.3, 16.71, 66.86);
        // interest period from 2024-02-15 to 2024-02-20
        checkPeriod(interestSchedule, 1, 3, 17.01, 0.001005747126, 0.0840502873475, 0.3, 16.71, 66.86);
        // interest period from 2024-02-20 to 2024-03-1
        checkPeriod(interestSchedule, 1, 4, 17.01, 0.002011494253, 0.168100574723, 0.3, 16.71, 66.86);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.390016666645, 0.39, 16.62, 50.24);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.29306666665, 0.29, 16.72, 33.52);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.195533333322, 0.2, 16.81, 16.71);
        checkPeriod(interestSchedule, 5, 0, 16.81, 0.005833333333, 0.0974749999944, 0.1, 16.71, 0.0);
    }

    @Test
    public void test_interestPauseBetweenRepaymentPeriodsAndExistedMultipleInterestPeriods_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 2, 6), BigDecimal.valueOf(7.0));
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 2, 21), BigDecimal.valueOf(7.0));
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 3, 6), BigDecimal.valueOf(7.0));
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 3, 21), BigDecimal.valueOf(7.0));
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 10), LocalDate.of(2024, 3, 10));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.000804597701, 0.0672402298812, 0.13, 16.88, 66.69);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.000804597701, 0.0672402298824, 0.13, 16.88, 66.69);
        checkPeriod(interestSchedule, 1, 2, 17.01, 0.002212643678, 0.0, 0.13, 16.88, 66.69);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.000752688172, 0.0, 0.28, 16.73, 49.96);
        // interest period from 2024-03-05 to 2024-03-10
        checkPeriod(interestSchedule, 2, 1, 17.01, 0.000940860215, 0.0, 0.28, 16.73, 49.96);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.291433333317, 0.29, 16.72, 33.24);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.193899999989, 0.19, 16.82, 16.42);
        checkPeriod(interestSchedule, 5, 0, 16.52, 0.005833333333, 0.095783333328, 0.1, 16.42, 0.0);
    }

    @Test
    public void test_interestPauseOnFirstDayOfMonthAndExistedMultipleInterestPeriods_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 2, 1), BigDecimal.valueOf(7.0));
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 2, 6), BigDecimal.valueOf(7.0));
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 5));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.00564516129, 0.564516129, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.000188172043, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.000804597701, 0.0, 0.42, 16.59, 66.96);
        checkPeriod(interestSchedule, 1, 1, 17.01, 0.005028735632, 0.420150862055, 0.42, 16.59, 66.96);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.390599999978, 0.39, 16.62, 50.34);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.293649999983, 0.29, 16.72, 33.62);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196116666655, 0.2, 16.81, 16.81);
        checkPeriod(interestSchedule, 5, 0, 16.91, 0.005833333333, 0.0980583333276, 0.1, 16.81, 0.0);
    }

    @Test
    public void test_interestPauseBorderedByPeriod_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.00564516129, 0.564516129, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.000188172043, 0.0, 0.56, 16.45, 83.55);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.0, 0.0, 17.01, 66.54);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.388149999977, 0.39, 16.62, 49.92);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.291199999983, 0.29, 16.72, 33.2);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.193666666656, 0.19, 16.82, 16.38);
        checkPeriod(interestSchedule, 5, 0, 16.48, 0.005833333333, 0.0955499999946, 0.1, 16.38, 0.0);
    }

    @Test
    public void test_interestPauseOnTheFirstAndThirdRepaymentPeriodAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        // zero interest for first repayment period
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 1, 2), LocalDate.of(2024, 2, 1));
        // zero interest for 3rd repayment period
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 3, 2), LocalDate.of(2024, 4, 1));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.00, 0.00, 17.01, 82.99); //
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.00, 0.00, 17.01, 82.99); //
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.484108333307, 0.48, 16.53, 66.46); //
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.00, 0.00, 17.01, 49.45); //
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.288458333317, 0.29, 16.72, 32.73); //
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.190924999989, 0.19, 16.82, 15.91); //
        checkPeriod(interestSchedule, 5, 0, 16.00, 0.005833333333, 0.0928083333279, 0.09, 15.91, 0.00); //
    }

    @Test
    public void test_interestPauseOnTheFirstDayOfFirstPeriodAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.applyInterestPause(interestSchedule, LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 10));
        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.41, 16.6, 83.4);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.001693548387, 0.0, 0.41, 16.6, 83.4);
        checkPeriod(interestSchedule, 0, 2, 17.01, 0.004139784946, 0.413978494600, 0.41, 16.6, 83.4);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.486499999972, 0.49, 16.52, 66.88); //
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.390133333310, 0.39, 16.62, 50.26); //
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.293183333317, 0.29, 16.72, 33.54); //
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.195649999989, 0.20, 16.81, 16.73); //
        checkPeriod(interestSchedule, 5, 0, 16.83, 0.005833333333, 0.0975916666611, 0.10, 16.73, 0.00); //
    }

    @Test
    public void test_reschedule_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        final LoanApplicationTerms loanApplicationTerms = Mockito.mock(LoanApplicationTerms.class);
        Mockito.when(loanApplicationTerms.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanApplicationTerms.getRepaymentEvery()).thenReturn(1);
        Mockito.when(loanApplicationTerms.getSeedDate()).thenReturn(LocalDate.of(2024, 1, 1));
        Mockito.when(loanApplicationTerms.getCalculatedRepaymentsStartingFromLocalDate()).thenReturn(LocalDate.of(2024, 1, 1));

        emiCalculator.changeDueDate(interestSchedule, loanApplicationTerms, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 1.17, 15.84, 84.16);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 1.1666666667, 1.17, 15.84, 84.16);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.490933333306, 0.49, 16.52, 67.64);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.394566666645, 0.39, 16.62, 51.02);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.29761666665, 0.30, 16.71, 34.31);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.200141666655, 0.20, 16.81, 17.50);
        checkPeriod(interestSchedule, 5, 0, 19.85, 0.005833333333, 2.34791666667, 2.35, 17.50, 0.0);
    }

    @Test
    public void test_two_reschedules_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        final LoanApplicationTerms loanApplicationTerms = Mockito.mock(LoanApplicationTerms.class);
        Mockito.when(loanApplicationTerms.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanApplicationTerms.getRepaymentEvery()).thenReturn(1);
        Mockito.when(loanApplicationTerms.getSeedDate()).thenReturn(LocalDate.of(2024, 1, 1));
        Mockito.when(loanApplicationTerms.getCalculatedRepaymentsStartingFromLocalDate()).thenReturn(LocalDate.of(2024, 1, 1));

        emiCalculator.changeDueDate(interestSchedule, loanApplicationTerms, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1));
        emiCalculator.changeDueDate(interestSchedule, loanApplicationTerms, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 1.17, 15.84, 84.16);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 1.1666666667, 1.17, 15.84, 84.16);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.490933333306, 0.49, 16.52, 67.64);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.789133333354, 0.79, 16.22, 51.42);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.299949999983, 0.30, 16.71, 34.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.202474999988, 0.20, 16.81, 17.90);
        checkPeriod(interestSchedule, 5, 0, 20.41, 0.005833333333, 2.506, 2.51, 17.90, 0.0);
    }

    @Test
    public void test_reschedule_partial_period_disbursedAmt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        LoanApplicationTerms loanApplicationTerms = Mockito.mock(LoanApplicationTerms.class);
        Mockito.when(loanApplicationTerms.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanApplicationTerms.getRepaymentEvery()).thenReturn(1);
        Mockito.when(loanApplicationTerms.getSeedDate()).thenReturn(LocalDate.of(2024, 1, 1));
        Mockito.when(loanApplicationTerms.getCalculatedRepaymentsStartingFromLocalDate()).thenReturn(LocalDate.of(2024, 1, 1));

        emiCalculator.changeDueDate(interestSchedule, loanApplicationTerms, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 15));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 1.20247944445, 1.20, 15.81, 67.76);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.395266666644, 0.40, 16.61, 51.15);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.298374999983, 0.3, 16.71, 34.44);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.200899999989, 0.20, 16.81, 17.63);
        checkPeriod(interestSchedule, 5, 0, 21.59, 0.005833333333, 3.96283222223, 3.96, 17.63, 0.0);
    }

    @Test
    public void test_actual_actual_repayment_schedule_across_multiple_years() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13)),
                periodData(LocalDate.of(2023, 12, 13), LocalDate.of(2024, 1, 13)),
                periodData(LocalDate.of(2024, 1, 13), LocalDate.of(2024, 2, 13)),
                periodData(LocalDate.of(2024, 2, 13), LocalDate.of(2024, 3, 13)),
                periodData(LocalDate.of(2024, 3, 13), LocalDate.of(2024, 4, 13)),
                periodData(LocalDate.of(2024, 4, 13), LocalDate.of(2024, 5, 13)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.99);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(5000.0);
        LocalDate disbursementDate = LocalDate.of(2023, 11, 13);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 857.71, 41.05, 816.66, 4183.34, false);
        checkPeriod(interestSchedule, 1, 857.71, 35.45, 822.26, 3361.08, false);
        checkPeriod(interestSchedule, 2, 857.71, 28.44, 829.27, 2531.81, false);
        checkPeriod(interestSchedule, 3, 857.71, 20.04, 837.67, 1694.14, false);
        checkPeriod(interestSchedule, 4, 857.71, 14.33, 843.38, 850.76, false);
        checkPeriod(interestSchedule, 5, 857.73, 6.97, 850.76, 0, false);

        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13), LocalDate.of(2023, 12, 10),
                Money.of(currency, BigDecimal.valueOf(820.76)));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13), LocalDate.of(2023, 12, 10),
                Money.of(currency, BigDecimal.valueOf(36.95)));

        checkPeriod(interestSchedule, 0, 857.71, 36.95, 820.76, 4179.24, true);
        checkPeriod(interestSchedule, 1, 857.71, 38.85, 818.86, 3360.38, false);
        checkPeriod(interestSchedule, 2, 857.71, 28.43, 829.28, 2531.1, false);
        checkPeriod(interestSchedule, 3, 857.71, 20.04, 837.67, 1693.43, false);
        checkPeriod(interestSchedule, 4, 857.71, 14.33, 843.38, 850.05, false);
        checkPeriod(interestSchedule, 5, 857.01, 6.96, 850.05, 0, false);
    }

    @Test
    public void test_actual_actual_repayment_schedule_across_multiple_years_overdue() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13)),
                periodData(LocalDate.of(2023, 12, 13), LocalDate.of(2024, 1, 13)),
                periodData(LocalDate.of(2024, 1, 13), LocalDate.of(2024, 2, 13)),
                periodData(LocalDate.of(2024, 2, 13), LocalDate.of(2024, 3, 13)),
                periodData(LocalDate.of(2024, 3, 13), LocalDate.of(2024, 4, 13)),
                periodData(LocalDate.of(2024, 4, 13), LocalDate.of(2024, 5, 13)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.99);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(5000.0);
        LocalDate disbursementDate = LocalDate.of(2023, 11, 13);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        for (int i = 0; i < 6; i++) {
            LocalDate fromDate = expectedRepaymentPeriods.get(i).getFromDate();
            LocalDate dueDate = expectedRepaymentPeriods.get(i).getDueDate();
            PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(interestSchedule, fromDate, dueDate, dueDate);
            Money duePrincipal = dueAmounts.getDuePrincipal();
            emiCalculator.addBalanceCorrection(interestSchedule, dueDate, duePrincipal);
        }

        checkPeriod(interestSchedule, 0, 857.71, 41.05, 816.66, 5000.0, false);
        checkPeriod(interestSchedule, 1, 857.71, 42.37, 815.34, 5000.0, false);
        checkPeriod(interestSchedule, 2, 857.71, 42.31, 815.4, 5000.0, false);
        checkPeriod(interestSchedule, 3, 857.71, 39.58, 818.13, 5000.0, false);
        checkPeriod(interestSchedule, 4, 857.71, 42.31, 815.4, 5000.0, false);
        checkPeriod(interestSchedule, 5, 960.01, 40.94, 919.07, 5000.0, false);
    }

    @Test
    public void test_repayment_actual_actual_repayment_schedule_across_multiple_years_overdue() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13)),
                periodData(LocalDate.of(2023, 12, 13), LocalDate.of(2024, 1, 13)),
                periodData(LocalDate.of(2024, 1, 13), LocalDate.of(2024, 2, 13)),
                periodData(LocalDate.of(2024, 2, 13), LocalDate.of(2024, 3, 13)),
                periodData(LocalDate.of(2024, 3, 13), LocalDate.of(2024, 4, 13)),
                periodData(LocalDate.of(2024, 4, 13), LocalDate.of(2024, 5, 13)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.99);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(5000.0);
        LocalDate disbursementDate = LocalDate.of(2023, 11, 13);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        emiCalculator.payInterest(interestSchedule, LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13), LocalDate.of(2023, 12, 10),
                Money.of(currency, BigDecimal.valueOf(36.95)));
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13), LocalDate.of(2023, 12, 10),
                Money.of(currency, BigDecimal.valueOf(820.76)));

        for (int i = 1; i < 6; i++) {
            LocalDate fromDate = expectedRepaymentPeriods.get(i).getFromDate();
            LocalDate dueDate = expectedRepaymentPeriods.get(i).getDueDate();
            PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(interestSchedule, fromDate, dueDate, dueDate);
            Money duePrincipal = dueAmounts.getDuePrincipal();
            emiCalculator.addBalanceCorrection(interestSchedule, dueDate, duePrincipal);
        }

        checkPeriod(interestSchedule, 0, 857.71, 36.95, 820.76, 4179.24, true);
        checkPeriod(interestSchedule, 1, 857.71, 38.85, 818.86, 4179.24, false);
        checkPeriod(interestSchedule, 2, 857.71, 35.36, 822.35, 4179.24, false);
        checkPeriod(interestSchedule, 3, 857.71, 33.08, 824.63, 4179.24, false);
        checkPeriod(interestSchedule, 4, 857.71, 35.36, 822.35, 4179.24, false);
        checkPeriod(interestSchedule, 5, 925.27, 34.22, 891.05, 4179.24, false);
    }

    @Test
    public void test_360_30_repayment_schedule_disbursement_month_end() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 10, 31), LocalDate.of(2023, 11, 30)),
                periodData(LocalDate.of(2023, 11, 30), LocalDate.of(2023, 12, 31)),
                periodData(LocalDate.of(2023, 12, 31), LocalDate.of(2024, 1, 31)),
                periodData(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 29)),
                periodData(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 31)),
                periodData(LocalDate.of(2024, 3, 31), LocalDate.of(2024, 4, 30)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.99);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(2450.0);
        LocalDate disbursementDate = LocalDate.of(2023, 10, 31);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 420.31, 20.40, 399.91, 2050.09, false);
        checkPeriod(interestSchedule, 1, 420.31, 17.07, 403.24, 1646.85, false);
        checkPeriod(interestSchedule, 2, 420.31, 13.71, 406.60, 1240.25, false);
        checkPeriod(interestSchedule, 3, 420.31, 10.33, 409.98, 830.27, false);
        checkPeriod(interestSchedule, 4, 420.31, 6.91, 413.40, 416.87, false);
        checkPeriod(interestSchedule, 5, 420.34, 3.47, 416.87, 0.00, false);
    }

    @Test
    public void test_360_30_repayment_schedule_disbursement_near_month_end() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 10, 30), LocalDate.of(2023, 11, 30)),
                periodData(LocalDate.of(2023, 11, 30), LocalDate.of(2023, 12, 30)),
                periodData(LocalDate.of(2023, 12, 30), LocalDate.of(2024, 1, 30)),
                periodData(LocalDate.of(2024, 1, 30), LocalDate.of(2024, 2, 29)),
                periodData(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 30)),
                periodData(LocalDate.of(2024, 3, 30), LocalDate.of(2024, 4, 30)));

        final BigDecimal interestRate = BigDecimal.valueOf(45.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(10000.0);
        LocalDate disbursementDate = LocalDate.of(2023, 10, 30);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 1892.12, 375.00, 1517.12, 8482.88, false);
        checkPeriod(interestSchedule, 1, 1892.12, 318.11, 1574.01, 6908.87, false);
        checkPeriod(interestSchedule, 2, 1892.12, 259.08, 1633.04, 5275.83, false);
        checkPeriod(interestSchedule, 3, 1892.12, 197.84, 1694.28, 3581.55, false);
        checkPeriod(interestSchedule, 4, 1892.12, 134.31, 1757.81, 1823.74, false);
        checkPeriod(interestSchedule, 5, 1892.13, 68.39, 1823.74, 0.00, false);
    }

    @Test
    public void test_360_30_repayment_schedule_disbursement_repay_every_2_months() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 10, 29), LocalDate.of(2023, 12, 29)),
                periodData(LocalDate.of(2023, 12, 29), LocalDate.of(2024, 2, 29)),
                periodData(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 4, 29)),
                periodData(LocalDate.of(2024, 4, 29), LocalDate.of(2024, 6, 29)),
                periodData(LocalDate.of(2024, 6, 29), LocalDate.of(2024, 8, 29)),
                periodData(LocalDate.of(2024, 8, 29), LocalDate.of(2024, 10, 29)));

        final BigDecimal interestRate = BigDecimal.valueOf(19.99);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(2);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(3333.0);
        LocalDate disbursementDate = LocalDate.of(2023, 10, 29);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 622.04, 111.04, 511.00, 2822.00, false);
        checkPeriod(interestSchedule, 1, 622.04, 94.02, 528.02, 2293.98, false);
        checkPeriod(interestSchedule, 2, 622.04, 76.43, 545.61, 1748.37, false);
        checkPeriod(interestSchedule, 3, 622.04, 58.25, 563.79, 1184.58, false);
        checkPeriod(interestSchedule, 4, 622.04, 39.47, 582.57, 602.01, false);
        checkPeriod(interestSchedule, 5, 622.07, 20.06, 602.01, 0.00, false);
    }

    @Test
    public void test_actual_actual_repayment_schedule_disbursement_month_end() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 10, 31), LocalDate.of(2023, 11, 30)),
                periodData(LocalDate.of(2023, 11, 30), LocalDate.of(2023, 12, 31)),
                periodData(LocalDate.of(2023, 12, 31), LocalDate.of(2024, 1, 31)),
                periodData(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 29)),
                periodData(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 31)),
                periodData(LocalDate.of(2024, 3, 31), LocalDate.of(2024, 4, 30)));

        final BigDecimal interestRate = BigDecimal.valueOf(45.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(245000.0);
        LocalDate disbursementDate = LocalDate.of(2023, 10, 31);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 46343.27, 9061.64, 37281.63, 207718.37, false);
        checkPeriod(interestSchedule, 1, 46343.27, 7938.83, 38404.44, 169313.93, false);
        checkPeriod(interestSchedule, 2, 46343.27, 6453.36, 39889.91, 129424.02, false);
        checkPeriod(interestSchedule, 3, 46343.27, 4614.71, 41728.56, 87695.46, false);
        checkPeriod(interestSchedule, 4, 46343.27, 3342.49, 43000.78, 44694.68, false);
        checkPeriod(interestSchedule, 5, 46343.25, 1648.57, 44694.68, 0.00, false);
    }

    @Test
    public void test_actual_actual_repayment_schedule_disbursement_near_month_end() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2021, 10, 30), LocalDate.of(2021, 11, 30)),
                periodData(LocalDate.of(2021, 11, 30), LocalDate.of(2021, 12, 30)),
                periodData(LocalDate.of(2021, 12, 30), LocalDate.of(2022, 1, 30)),
                periodData(LocalDate.of(2022, 1, 30), LocalDate.of(2022, 2, 28)),
                periodData(LocalDate.of(2022, 2, 28), LocalDate.of(2022, 3, 30)),
                periodData(LocalDate.of(2022, 3, 30), LocalDate.of(2022, 4, 30)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(1500.0);
        LocalDate disbursementDate = LocalDate.of(2021, 10, 30);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 256.95, 12.08, 244.87, 1255.13, false);
        checkPeriod(interestSchedule, 1, 256.95, 9.78, 247.17, 1007.96, false);
        checkPeriod(interestSchedule, 2, 256.95, 8.12, 248.83, 759.13, false);
        checkPeriod(interestSchedule, 3, 256.95, 5.72, 251.23, 507.90, false);
        checkPeriod(interestSchedule, 4, 256.95, 3.96, 252.99, 254.91, false);
        checkPeriod(interestSchedule, 5, 256.96, 2.05, 254.91, 0.00, false);
    }

    @Test
    public void test_actual_actual_repayment_schedule_disbursement_near_month_end_repay_every_2_months() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2022, 10, 29), LocalDate.of(2022, 12, 29)),
                periodData(LocalDate.of(2022, 12, 29), LocalDate.of(2023, 2, 28)),
                periodData(LocalDate.of(2023, 2, 28), LocalDate.of(2023, 4, 29)),
                periodData(LocalDate.of(2023, 4, 29), LocalDate.of(2023, 6, 29)),
                periodData(LocalDate.of(2023, 6, 29), LocalDate.of(2023, 8, 29)),
                periodData(LocalDate.of(2023, 8, 29), LocalDate.of(2023, 10, 29)));

        final BigDecimal interestRate = BigDecimal.valueOf(7);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(5000);
        LocalDate disbursementDate = LocalDate.of(2022, 10, 29);

        emiCalculator.addDisbursement(interestSchedule, disbursementDate, disbursedAmount);

        checkPeriod(interestSchedule, 0, 867.68, 58.49, 809.19, 4190.81, false);
        checkPeriod(interestSchedule, 1, 867.68, 49.03, 818.65, 3372.16, false);
        checkPeriod(interestSchedule, 2, 867.68, 38.80, 828.88, 2543.28, false);
        checkPeriod(interestSchedule, 3, 867.68, 29.75, 837.93, 1705.35, false);
        checkPeriod(interestSchedule, 4, 867.68, 19.95, 847.73, 857.62, false);
        checkPeriod(interestSchedule, 5, 867.65, 10.03, 857.62, 0.00, false);
    }

    @Test
    public void test_actual_actual_fraction_period_calculation_with_interestRecognitionFromDisbursementDate_false() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13)),
                periodData(LocalDate.of(2023, 12, 13), LocalDate.of(2024, 1, 13)),
                periodData(LocalDate.of(2024, 1, 13), LocalDate.of(2024, 2, 13)),
                periodData(LocalDate.of(2024, 2, 13), LocalDate.of(2024, 3, 13)),
                periodData(LocalDate.of(2024, 3, 13), LocalDate.of(2024, 4, 13)),
                periodData(LocalDate.of(2024, 4, 13), LocalDate.of(2024, 5, 13)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.99);

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 11, 13), Money.of(currency, BigDecimal.valueOf(5000), mc));
        checkPeriod(interestSchedule, 0, 857.71, 41.05, 816.66, 4183.34, false);
        checkPeriod(interestSchedule, 1, 857.71, 35.45, 822.26, 3361.08, false);
        checkPeriod(interestSchedule, 2, 857.71, 28.44, 829.27, 2531.81, false);
        checkPeriod(interestSchedule, 3, 857.71, 20.04, 837.67, 1694.14, false);
        checkPeriod(interestSchedule, 4, 857.71, 14.33, 843.38, 850.76, false);
        checkPeriod(interestSchedule, 5, 857.73, 6.97, 850.76, 0.00, false);
    }

    @Test
    public void test_actual_actual_fraction_period_calculation_with_interestRecognitionFromDisbursementDate_true() {
        MathContext mc = new MathContext(12, RoundingMode.HALF_UP);
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2023, 11, 13), LocalDate.of(2023, 12, 13)),
                periodData(LocalDate.of(2023, 12, 13), LocalDate.of(2024, 1, 13)),
                periodData(LocalDate.of(2024, 1, 13), LocalDate.of(2024, 2, 13)),
                periodData(LocalDate.of(2024, 2, 13), LocalDate.of(2024, 3, 13)),
                periodData(LocalDate.of(2024, 3, 13), LocalDate.of(2024, 4, 13)),
                periodData(LocalDate.of(2024, 4, 13), LocalDate.of(2024, 5, 13)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.99);

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.isInterestRecognitionOnDisbursementDate()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 11, 13), Money.of(currency, BigDecimal.valueOf(5000), mc));
        checkPeriod(interestSchedule, 0, 857.72, 41.05, 816.67, 4183.33, false);
        checkPeriod(interestSchedule, 1, 857.72, 35.46, 822.26, 3361.07, false);
        checkPeriod(interestSchedule, 2, 857.72, 28.44, 829.28, 2531.79, false);
        checkPeriod(interestSchedule, 3, 857.72, 20.04, 837.68, 1694.11, false);
        checkPeriod(interestSchedule, 4, 857.72, 14.33, 843.39, 850.72, false);
        checkPeriod(interestSchedule, 5, 857.69, 6.97, 850.72, 0.00, false);
    }

    @Nested
    class ChargeBackPrincipalAmt100DayInYears360DaysInMonth30RepayEvery1MonthTests {

        @Test
        public void test_S1_full_chargeback_on_due_date_before_maturity_date() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                    periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                    periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                    periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                    periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                    periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
            checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

            // repay 1st period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    toMoney(16.43));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    toMoney(0.58));
            // repay 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 1),
                    toMoney(16.52));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 1),
                    toMoney(0.49));

            // full chargeback on duedate
            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), toMoney(17.01));

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 84.06);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.490349999973, 0.49, 33.53, 50.53);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294758333316, 0.29, 16.72, 33.81);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197224999989, 0.2, 16.81, 17.00);
            checkPeriod(interestSchedule, 5, 0, 17.10, 0.005833333333, 0.0991666666611, 0.1, 17.00, 0.0);
        }

        @Test
        public void test_S2_S3_partial_and_full_chargeback_on_due_date_before_maturity_date() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                    periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                    periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                    periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                    periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                    periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
            checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

            // repay 1st period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    toMoney(16.43));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    toMoney(0.58));
            // repay 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 1),
                    toMoney(16.52));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 1),
                    toMoney(0.49));

            // partial chargeback
            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), toMoney(15.0));

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 82.05);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.478624999974, 0.48, 31.53, 50.52);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294699999983, 0.29, 16.72, 33.80);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197166666655, 0.2, 16.81, 16.99);
            checkPeriod(interestSchedule, 5, 0, 17.09, 0.005833333333, 0.0991083333276, 0.1, 16.99, 0.0);

            // full chargeback
            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 3, 1), toMoney(17.01));

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 99.06);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.577849999968, 0.58, 48.44, 50.62);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.295283333316, 0.3, 16.71, 33.91);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197808333322, 0.2, 16.81, 17.1);
            checkPeriod(interestSchedule, 5, 0, 17.20, 0.005833333333, 0.0997499999943, 0.1, 17.1, 0.0);
        }

        @Test
        public void test_S4_full_chargeback_in_middle_of_instalment_before_maturity_date() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                    periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                    periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                    periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                    periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                    periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
            checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

            // repay 1st period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    toMoney(16.43));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    toMoney(0.58));
            // repay 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 1),
                    toMoney(16.52));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 1),
                    toMoney(0.49));

            // full chargeback on duedate
            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 3, 15), toMoney(17.01));

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.002634408602, 0.176637096765, 0.45, 33.57, 50.49);
            checkPeriod(interestSchedule, 2, 1, 17.01, 0.003198924731, 0.268901612888, 0.45, 33.57, 50.49);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294524999983, 0.29, 16.72, 33.77);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196991666655, 0.2, 16.81, 16.96);
            checkPeriod(interestSchedule, 5, 0, 17.06, 0.005833333333, 0.0989333333277, 0.1, 16.96, 0.0);
        }
    }

    @Test
    public void test_chargeback_principalAndInterest_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        // chargeback
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(16.52));
        emiCalculator.creditInterest(interestSchedule, txnDate, toMoney(0.49));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 83.57);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.977491666638, 0.98, 33.04, 50.53);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294758333316, 0.29, 16.72, 33.81);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197224999989, 0.2, 16.81, 17.0);
        checkPeriod(interestSchedule, 5, 0, 17.10, 0.005833333333, 0.0991666666611, 0.1, 17.0, 0.0);
    }

    @Test
    public void test_chargeback_principalAndInterest_Amt100_dayInYears360_daysInMonth30_repayEvery1Month__() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        // chargeback
        txnDate = LocalDate.of(2024, 7, 1);
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(16.52));
        emiCalculator.creditInterest(interestSchedule, txnDate, toMoney(0.49));

        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.59, 33.42, 0.0);
    }

    @Test
    public void test_chargeback_less_principal_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        // chargeback
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(14.51));
        emiCalculator.creditInterest(interestSchedule, txnDate, toMoney(0.49));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 81.56);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.96576666664, 0.97, 31.04, 50.52);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294699999983, 0.29, 16.72, 33.80);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197166666655, 0.2, 16.81, 16.99);
        checkPeriod(interestSchedule, 5, 0, 17.09, 0.005833333333, 0.0991083333276, 0.1, 16.99, 0.0);
    }

    @Test
    public void test_chargeback_less_principal_and_no_chargeback_interest_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        // chargeback
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(15.0));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 82.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.478624999974, 0.48, 31.53, 50.52);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294699999983, 0.29, 16.72, 33.80);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197166666655, 0.2, 16.81, 16.99);
        checkPeriod(interestSchedule, 5, 0, 17.09, 0.005833333333, 0.0991083333276, 0.1, 16.99, 0.0);
    }

    @Test
    public void test_multi_chargeback_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        // chargeback 1st
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(15.0));
        // chargeback 2nd
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(16.52));
        emiCalculator.creditInterest(interestSchedule, txnDate, toMoney(0.49));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 98.57);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 1.06499166663, 1.06, 47.96, 50.61);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.295224999983, 0.30, 16.71, 33.90);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.197749999989, 0.20, 16.81, 17.09);
        checkPeriod(interestSchedule, 5, 0, 17.19, 0.005833333333, 0.0996916666611, 0.10, 17.09, 0.0);
    }

    @Nested
    class LeapYear366OnlyForPeriodWith29thOfFebruaryTest {

        /**
         * February is split and leap year
         */
        @Test
        public void test_leap_year_only_actual_for_loan_S1() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2023, 12, 12), LocalDate.of(2024, 1, 12)),
                    periodData(LocalDate.of(2024, 1, 12), LocalDate.of(2024, 2, 12)),
                    periodData(LocalDate.of(2024, 2, 12), LocalDate.of(2024, 3, 12)),
                    periodData(LocalDate.of(2024, 3, 12), LocalDate.of(2024, 4, 12)),
                    periodData(LocalDate.of(2024, 4, 12), LocalDate.of(2024, 5, 12)),
                    periodData(LocalDate.of(2024, 5, 12), LocalDate.of(2024, 6, 12)));

            final BigDecimal interestRate = BigDecimal.valueOf(9.482);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(10000.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 12, 12), disbursedAmount);

            checkPeriod(interestSchedule, 0, 1713.21, 80.53, 1632.68, 8367.32, false);
            checkPeriod(interestSchedule, 1, 1713.21, 67.38, 1645.83, 6721.49, false);
            checkPeriod(interestSchedule, 2, 1713.21, 50.50, 1662.71, 5058.78, false);
            checkPeriod(interestSchedule, 3, 1713.21, 40.74, 1672.47, 3386.31, false);
            checkPeriod(interestSchedule, 4, 1713.21, 26.39, 1686.82, 1699.49, false);
            checkPeriod(interestSchedule, 5, 1713.18, 13.69, 1699.49, 0.00, false);

        }

        /**
         * No february but leap year
         */
        @Test
        public void test_leap_year_only_actual_for_loan_S2() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2024, 7, 23), LocalDate.of(2024, 8, 23)),
                    periodData(LocalDate.of(2024, 8, 23), LocalDate.of(2024, 9, 23)),
                    periodData(LocalDate.of(2024, 9, 23), LocalDate.of(2024, 10, 23)),
                    periodData(LocalDate.of(2024, 10, 23), LocalDate.of(2024, 11, 23)));

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(15000.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 7, 23), disbursedAmount);

            checkPeriod(interestSchedule, 0, 3845.41, 152.88, 3692.53, 11307.47, false);
            checkPeriod(interestSchedule, 1, 3845.41, 115.24, 3730.17, 7577.30, false);
            checkPeriod(interestSchedule, 2, 3845.41, 74.74, 3770.67, 3806.63, false);
            checkPeriod(interestSchedule, 3, 3845.43, 38.80, 3806.63, 0.00, false);
        }

        /**
         * February in one period
         */
        @Test
        public void test_leap_year_only_actual_for_loan_S3() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2023, 10, 31), LocalDate.of(2023, 11, 30)),
                    periodData(LocalDate.of(2023, 11, 30), LocalDate.of(2023, 12, 31)),
                    periodData(LocalDate.of(2023, 12, 31), LocalDate.of(2024, 1, 31)),
                    periodData(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 29)),
                    periodData(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 31)),
                    periodData(LocalDate.of(2024, 3, 31), LocalDate.of(2024, 4, 30)));

            final BigDecimal interestRate = BigDecimal.valueOf(45.00);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(245000.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2023, 10, 31), disbursedAmount);

            checkPeriod(interestSchedule, 0, 46348.39, 9061.64, 37286.75, 207713.25, false);
            checkPeriod(interestSchedule, 1, 46348.39, 7938.63, 38409.76, 169303.49, false);
            checkPeriod(interestSchedule, 2, 46348.39, 6470.64, 39877.75, 129425.74, false);
            checkPeriod(interestSchedule, 3, 46348.39, 4614.77, 41733.62, 87692.12, false);
            checkPeriod(interestSchedule, 4, 46348.39, 3351.52, 42996.87, 44695.25, false);
            checkPeriod(interestSchedule, 5, 46348.36, 1653.11, 44695.25, 0.00, false);

        }

        /**
         * No Feb month - leap and non leap year split
         */
        @Test
        public void test_leap_year_only_actual_for_loan_S4() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2024, 10, 31), LocalDate.of(2024, 11, 30)),
                    periodData(LocalDate.of(2024, 11, 30), LocalDate.of(2024, 12, 31)),
                    periodData(LocalDate.of(2024, 12, 31), LocalDate.of(2025, 1, 31)),
                    periodData(LocalDate.of(2025, 1, 31), LocalDate.of(2025, 2, 28)),
                    periodData(LocalDate.of(2025, 2, 28), LocalDate.of(2025, 3, 31)),
                    periodData(LocalDate.of(2025, 3, 31), LocalDate.of(2025, 4, 30)));

            final BigDecimal interestRate = BigDecimal.valueOf(9.99);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(2450);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 10, 31), disbursedAmount);

            checkPeriod(interestSchedule, 0, 420.24, 20.12, 400.12, 2049.88, false);
            checkPeriod(interestSchedule, 1, 420.24, 17.39, 402.85, 1647.03, false);
            checkPeriod(interestSchedule, 2, 420.24, 13.97, 406.27, 1240.76, false);
            checkPeriod(interestSchedule, 3, 420.24, 9.51, 410.73, 830.03, false);
            checkPeriod(interestSchedule, 4, 420.24, 7.04, 413.20, 416.83, false);
            checkPeriod(interestSchedule, 5, 420.25, 3.42, 416.83, 0.00, false);
        }

        /**
         * no leap year
         */
        @Test
        public void test_leap_year_only_actual_for_loan_S5() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2022, 10, 29), LocalDate.of(2022, 12, 29)),
                    periodData(LocalDate.of(2022, 12, 29), LocalDate.of(2023, 2, 28)),
                    periodData(LocalDate.of(2023, 2, 28), LocalDate.of(2023, 4, 29)),
                    periodData(LocalDate.of(2023, 4, 29), LocalDate.of(2023, 6, 29)),
                    periodData(LocalDate.of(2023, 6, 29), LocalDate.of(2023, 8, 29)),
                    periodData(LocalDate.of(2023, 8, 29), LocalDate.of(2023, 10, 29)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.00);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(2);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(5000.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2022, 10, 29), disbursedAmount);

            checkPeriod(interestSchedule, 0, 867.68, 58.49, 809.19, 4190.81, false);
            checkPeriod(interestSchedule, 1, 867.68, 49.03, 818.65, 3372.16, false);
            checkPeriod(interestSchedule, 2, 867.68, 38.80, 828.88, 2543.28, false);
            checkPeriod(interestSchedule, 3, 867.68, 29.75, 837.93, 1705.35, false);
            checkPeriod(interestSchedule, 4, 867.68, 19.95, 847.73, 857.62, false);
            checkPeriod(interestSchedule, 5, 867.65, 10.03, 857.62, 0.00, false);
        }

        /**
         * Cross-year edge case: quarterly repayment period spans from non-leap year (2023) into leap year (2024) and
         * contains Feb 29. With FEB_29_PERIOD_ONLY strategy, this period should use 366 days (same as FULL_LEAP_YEAR)
         * because Feb 29 falls within the period.
         */
        @Test
        public void test_feb29_period_only_cross_year_quarterly_period_containing_feb29() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2023, 9, 1), LocalDate.of(2023, 12, 1)),
                    periodData(LocalDate.of(2023, 12, 1), LocalDate.of(2024, 3, 1)),
                    periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 6, 1)),
                    periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 9, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final Integer installmentAmountInMultiplesOf = null;

            // Schedule with FEB_29_PERIOD_ONLY
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel feb29Schedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);
            emiCalculator.addDisbursement(feb29Schedule, LocalDate.of(2023, 9, 1), toMoney(10000.0));

            // Schedule with FULL_LEAP_YEAR
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy()).thenReturn(DaysInYearCustomStrategyType.FULL_LEAP_YEAR);

            final ProgressiveLoanInterestScheduleModel fullLeapSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);
            emiCalculator.addDisbursement(fullLeapSchedule, LocalDate.of(2023, 9, 1), toMoney(10000.0));

            // Period 1 (Dec 1, 2023 → Mar 1, 2024) contains Feb 29, 2024.
            // Both strategies should use 366 days for this period, so interest should match.
            final RepaymentPeriod feb29Period1 = feb29Schedule.repaymentPeriods().get(1);
            final RepaymentPeriod fullLeapPeriod1 = fullLeapSchedule.repaymentPeriods().get(1);
            Assertions.assertEquals(toDouble(fullLeapPeriod1.getDueInterest()), toDouble(feb29Period1.getDueInterest()),
                    "Cross-year period containing Feb 29 should use 366 days for both strategies");

            // Period 2 (Mar 1, 2024 → Jun 1, 2024) does NOT contain Feb 29.
            // FEB_29_PERIOD_ONLY should use 365 days, FULL_LEAP_YEAR should use 366 days.
            final RepaymentPeriod feb29Period2 = feb29Schedule.repaymentPeriods().get(2);
            final RepaymentPeriod fullLeapPeriod2 = fullLeapSchedule.repaymentPeriods().get(2);
            Assertions.assertNotEquals(toDouble(fullLeapPeriod2.getDueInterest()), toDouble(feb29Period2.getDueInterest()),
                    "Period without Feb 29 should differ between strategies (365 vs 366 days)");
        }

        @Test
        public void test_leap_year_only_actual_no_effect_on_360_loan() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                    periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                    periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                    periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                    periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                    periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                    periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy())
                    .thenReturn(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
            checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
            checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
            checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
            checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
            checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);
        }
    }

    @Test
    public void test_s5_chargeback_in_period_Amt100_dayInYears360_daysInMonth30_repayEvery1Month() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.005833333333, 0.391124999979, 0.39, 16.62, 50.43);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.294174999983, 0.29, 16.72, 33.71);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196641666655, 0.2, 16.81, 16.90);
        checkPeriod(interestSchedule, 5, 0, 17.00, 0.005833333333, 0.0985833333276, 0.1, 16.9, 0.0);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        // chargeback
        txnDate = LocalDate.of(2024, 3, 15);
        emiCalculator.creditPrincipal(interestSchedule, txnDate, toMoney(16.52));
        emiCalculator.creditInterest(interestSchedule, txnDate, toMoney(0.49));

        PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1),
                txnDate);
        Assertions.assertEquals(33.09, toDouble(interestSchedule.repaymentPeriods().get(2).getDuePrincipal()));
        Assertions.assertEquals(33.35, toDouble(dueAmounts.getDuePrincipal()));
        Assertions.assertEquals(0.67, toDouble(dueAmounts.getDueInterest()));

        checkPeriod(interestSchedule, 0, 0, 17.01, 0.0, 0.0, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 0, 1, 17.01, 0.005833333333, 0.5833333333, 0.58, 16.43, 83.57);
        checkPeriod(interestSchedule, 1, 0, 17.01, 0.005833333333, 0.487491666639, 0.49, 16.52, 67.05);
        checkPeriod(interestSchedule, 2, 0, 17.01, 0.002634408602, 0.176637096765, 0.93, 33.09, 50.48);
        checkPeriod(interestSchedule, 2, 1, 17.01, 0.003198924731, 0.75733413977, 0.93, 33.09, 50.48);
        checkPeriod(interestSchedule, 3, 0, 17.01, 0.005833333333, 0.29446666665, 0.29, 16.72, 33.76);
        checkPeriod(interestSchedule, 4, 0, 17.01, 0.005833333333, 0.196933333322, 0.20, 16.81, 16.95);
        checkPeriod(interestSchedule, 5, 0, 17.05, 0.005833333333, 0.0988749999945, 0.10, 16.95, 0.0);
    }

    @Test
    public void test_interest_schedule_model_service_serialization() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = List.of(
                periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)),
                periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)),
                periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)),
                periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)),
                periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(7.0);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final ProgressiveLoanInterestScheduleModel interestScheduleExpected = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        final Money disbursedAmount = toMoney(100.0);
        ProgressiveLoanInterestScheduleModel interestScheduleActual = copyJson(interestScheduleExpected);
        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);
        emiCalculator.addDisbursement(interestScheduleExpected, LocalDate.of(2024, 1, 1), disbursedAmount);
        emiCalculator.addDisbursement(interestScheduleActual, LocalDate.of(2024, 1, 1), disbursedAmount);
        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);
        interestScheduleActual = copyJson(interestScheduleExpected);
        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);

        // repay 1st period
        LocalDate txnDate = LocalDate.of(2024, 2, 1);
        emiCalculator.payPrincipal(interestScheduleExpected, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestScheduleExpected, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));
        emiCalculator.payPrincipal(interestScheduleActual, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(16.43));
        emiCalculator.payInterest(interestScheduleActual, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.58));

        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);
        interestScheduleActual = copyJson(interestScheduleExpected);
        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);

        // repay 2nd period
        txnDate = LocalDate.of(2024, 3, 1);
        emiCalculator.payPrincipal(interestScheduleExpected, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestScheduleExpected, LocalDate.of(2024, 1, 1), txnDate, txnDate, toMoney(0.49));
        emiCalculator.payPrincipal(interestScheduleActual, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(16.52));
        emiCalculator.payInterest(interestScheduleActual, LocalDate.of(2024, 2, 1), txnDate, txnDate, toMoney(0.49));

        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);
        interestScheduleActual = copyJson(interestScheduleExpected);
        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);

        // chargeback
        txnDate = LocalDate.of(2024, 3, 15);
        emiCalculator.creditPrincipal(interestScheduleExpected, txnDate, toMoney(16.52));
        emiCalculator.creditInterest(interestScheduleExpected, txnDate, toMoney(0.49));
        emiCalculator.creditPrincipal(interestScheduleActual, txnDate, toMoney(16.52));
        emiCalculator.creditInterest(interestScheduleActual, txnDate, toMoney(0.49));

        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);
        interestScheduleActual = copyJson(interestScheduleExpected);
        verifyAllPeriods(interestScheduleExpected, interestScheduleActual);

        PeriodDueDetails dueAmountsExpected = emiCalculator.getDueAmounts(interestScheduleExpected, LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 4, 1), txnDate);
        PeriodDueDetails dueAmountsActual = emiCalculator.getDueAmounts(interestScheduleActual, LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 4, 1), txnDate);

        Assertions.assertEquals(toDouble(dueAmountsExpected.getDuePrincipal()), toDouble(dueAmountsActual.getDuePrincipal()));
        Assertions.assertEquals(toDouble(dueAmountsExpected.getDueInterest()), toDouble(dueAmountsActual.getDueInterest()));

    }

    @Nested
    public class InterestTypeFlatAndCalculationPeriodDaily {

        @BeforeEach
        public void setupTestDefaults() {
            Mockito.when(loanProductRelatedDetail.isInterestRecognitionOnDisbursementDate()).thenReturn(false);
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy()).thenReturn(null);
            Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.FLAT);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod()).thenReturn(InterestCalculationPeriodMethod.DAILY);
            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

        }

        @Test
        public void testFlatDaily_firstRepaymentPeriodWithoutPrevious_doesNotThrowOnDisbursement() {
            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                    .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

            Assertions.assertDoesNotThrow(() -> emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(700.0)));
        }

        @Test
        public void testFlatDaily_1_Month_Actual_Actual() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);

            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(700.0));
            checkPeriod(interestSchedule, 0, 181.94, 7.11, 174.83, 525.17, false); //
            checkPeriod(interestSchedule, 1, 181.94, 6.66, 175.28, 349.89, false); //
            checkPeriod(interestSchedule, 2, 181.94, 7.11, 174.83, 175.06, false); //
            checkPeriod(interestSchedule, 3, 181.95, 6.89, 175.06, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(300.0));
            checkPeriod(interestSchedule, 0, 259.92, 10.16, 249.76, 750.24, false); //
            checkPeriod(interestSchedule, 1, 259.92, 9.51, 250.41, 499.83, false); //
            checkPeriod(interestSchedule, 2, 259.92, 10.16, 249.76, 250.07, false); //
            checkPeriod(interestSchedule, 3, 259.91, 9.84, 250.07, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));
            checkPeriod(interestSchedule, 0, 519.84, 20.33, 499.51, 1500.49, false); //
            checkPeriod(interestSchedule, 1, 519.84, 19.02, 500.82, 999.67, false); //
            checkPeriod(interestSchedule, 2, 519.84, 20.33, 499.51, 500.16, false); //
            checkPeriod(interestSchedule, 3, 519.83, 19.67, 500.16, 0.00, false); //
        }

        @Test
        public void testFlatDaily_1_Month_360_30() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(750.0));
            checkPeriod(interestSchedule, 0, 195.00, 7.50, 187.50, 562.50, false); //
            checkPeriod(interestSchedule, 1, 195.00, 7.50, 187.50, 375.00, false); //
            checkPeriod(interestSchedule, 2, 195.00, 7.50, 187.50, 187.50, false); //
            checkPeriod(interestSchedule, 3, 195.00, 7.50, 187.50, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(250.0));
            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 750.00, false); //
            checkPeriod(interestSchedule, 1, 260.00, 10.00, 250.00, 500.00, false); //
            checkPeriod(interestSchedule, 2, 260.00, 10.00, 250.00, 250.00, false); //
            checkPeriod(interestSchedule, 3, 260.00, 10.00, 250.00, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusMonths(1).plusDays(5), toMoney(250.0));
            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 750.00, false); //
            checkPeriod(interestSchedule, 1, 345.69, 12.07, 333.62, 666.38, false); //
            checkPeriod(interestSchedule, 2, 345.69, 12.50, 333.19, 333.19, false); //
            checkPeriod(interestSchedule, 3, 345.69, 12.50, 333.19, 0.00, false); //
        }

        @Test
        public void testFlatDaily_1_week_Actual_Actual() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.WEEKS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(600.0));
            checkPeriod(interestSchedule, 0, 151.38, 1.38, 150.00, 450.00, false); //
            checkPeriod(interestSchedule, 1, 151.38, 1.38, 150.00, 300.00, false); //
            checkPeriod(interestSchedule, 2, 151.38, 1.38, 150.00, 150.00, false); //
            checkPeriod(interestSchedule, 3, 151.38, 1.38, 150.00, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(400.0));
            checkPeriod(interestSchedule, 0, 252.30, 2.30, 250.00, 750.00, false); //
            checkPeriod(interestSchedule, 1, 252.30, 2.30, 250.00, 500.00, false); //
            checkPeriod(interestSchedule, 2, 252.30, 2.30, 250.00, 250.00, false); //
            checkPeriod(interestSchedule, 3, 252.30, 2.30, 250.00, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusDays(3), toMoney(1000.0));
            checkPeriod(interestSchedule, 0, 504.34, 3.61, 500.73, 1499.27, false); //
            checkPeriod(interestSchedule, 1, 504.34, 4.59, 499.75, 999.52, false); //
            checkPeriod(interestSchedule, 2, 504.34, 4.59, 499.75, 499.77, false); //
            checkPeriod(interestSchedule, 3, 504.36, 4.59, 499.77, 0.00, false); //
        }

        @Test
        public void testFlatDaily_30_Days_Actual_Actual() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.DAYS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(30);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(400.0));
            checkPeriod(interestSchedule, 0, 103.93, 3.93, 100.00, 300.00, false); //
            checkPeriod(interestSchedule, 1, 103.93, 3.93, 100.00, 200.00, false); //
            checkPeriod(interestSchedule, 2, 103.93, 3.93, 100.00, 100.00, false); //
            checkPeriod(interestSchedule, 3, 103.93, 3.93, 100.00, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(600.0));
            checkPeriod(interestSchedule, 0, 259.84, 9.84, 250.00, 750.00, false); //
            checkPeriod(interestSchedule, 1, 259.84, 9.84, 250.00, 500.00, false); //
            checkPeriod(interestSchedule, 2, 259.84, 9.84, 250.00, 250.00, false); //
            checkPeriod(interestSchedule, 3, 259.84, 9.84, 250.00, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusDays(15), toMoney(500.0));
            checkPeriod(interestSchedule, 0, 389.14, 12.30, 376.84, 1123.16, false); //
            checkPeriod(interestSchedule, 1, 389.14, 14.75, 374.39, 748.77, false); //
            checkPeriod(interestSchedule, 2, 389.14, 14.75, 374.39, 374.38, false); //
            checkPeriod(interestSchedule, 3, 389.13, 14.75, 374.38, 0.00, false); //
        }
    }

    @Nested
    public class InterestTypeFlatAndCalculationPeriodSameAsRepaymentPeriod {

        @BeforeEach
        public void setupTestDefaults() {
            Mockito.when(loanProductRelatedDetail.isInterestRecognitionOnDisbursementDate()).thenReturn(false);
            Mockito.when(loanProductRelatedDetail.getDaysInYearCustomStrategy()).thenReturn(null);
            Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.FLAT);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                    .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

        }

        @Test
        void test_sameAsRepayment_days_repay_every_6_periods_5() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.2);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.DAYS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(5);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(6);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 202.00, 2.00, 200.00, 800.00, false); //
            checkPeriod(interestSchedule, 1, 202.00, 2.00, 200.00, 600.00, false); //
            checkPeriod(interestSchedule, 2, 202.00, 2.00, 200.00, 400.00, false); //
            checkPeriod(interestSchedule, 3, 202.00, 2.00, 200.00, 200.00, false); //
            checkPeriod(interestSchedule, 4, 202.00, 2.00, 200.00, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_week_repay_every_1_periods_10() {

            final BigDecimal interestRate = BigDecimal.valueOf(5.2);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = expectedRepaymentWeeks(disbursementDate, 10, 1);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_364.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.WEEKS);
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                    .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 101.00, 1.00, 100.00, 900.00, false); //
            checkPeriod(interestSchedule, 1, 101.00, 1.00, 100.00, 800.00, false); //
            checkPeriod(interestSchedule, 2, 101.00, 1.00, 100.00, 700.00, false); //
            checkPeriod(interestSchedule, 3, 101.00, 1.00, 100.00, 600.00, false); //
            checkPeriod(interestSchedule, 4, 101.00, 1.00, 100.00, 500.00, false); //
            checkPeriod(interestSchedule, 5, 101.00, 1.00, 100.00, 400.00, false); //
            checkPeriod(interestSchedule, 6, 101.00, 1.00, 100.00, 300.00, false); //
            checkPeriod(interestSchedule, 7, 101.00, 1.00, 100.00, 200.00, false); //
            checkPeriod(interestSchedule, 8, 101.00, 1.00, 100.00, 100.00, false); //
            checkPeriod(interestSchedule, 9, 101.00, 1.00, 100.00, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_month_repay_every_2_periods_8() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(2);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 145.00, 20.00, 125.00, 875.00, false); //
            checkPeriod(interestSchedule, 1, 145.00, 20.00, 125.00, 750.00, false); //
            checkPeriod(interestSchedule, 2, 145.00, 20.00, 125.00, 625.00, false); //
            checkPeriod(interestSchedule, 3, 145.00, 20.00, 125.00, 500.00, false); //
            checkPeriod(interestSchedule, 4, 145.00, 20.00, 125.00, 375.00, false); //
            checkPeriod(interestSchedule, 5, 145.00, 20.00, 125.00, 250.00, false); //
            checkPeriod(interestSchedule, 6, 145.00, 20.00, 125.00, 125.00, false); //
            checkPeriod(interestSchedule, 7, 145.00, 20.00, 125.00, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_month_repay_every_1_periods_3_second_disbursement_on_repayment_due_date_allow_partial() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);

            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 343.33, 10.00, 333.33, 333.34, false); //
            checkPeriod(interestSchedule, 2, 343.34, 10.00, 333.34, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusMonths(1), toMoney(250.0));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 916.67, false); //
            checkPeriod(interestSchedule, 1, 470.84, 12.50, 458.34, 458.33, false); //
            checkPeriod(interestSchedule, 2, 470.83, 12.50, 458.33, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_month_repay_every_1_periods_3_second_disbursement_on_repayment_due_date_disallow_partial() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);

            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 343.33, 10.00, 333.33, 333.34, false); //
            checkPeriod(interestSchedule, 2, 343.34, 10.00, 333.34, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusMonths(1), toMoney(250.0));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 916.67, false); //
            checkPeriod(interestSchedule, 1, 470.84, 12.50, 458.34, 458.33, false); //
            checkPeriod(interestSchedule, 2, 470.83, 12.50, 458.33, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_month_repay_every_1_periods_3() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);

            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 343.33, 10.00, 333.33, 333.34, false); //
            checkPeriod(interestSchedule, 2, 343.34, 10.00, 333.34, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusDays(4), toMoney(250.0));

            checkPeriod(interestSchedule, 0, 429.06, 12.18, 416.88, 833.12, false); //
            checkPeriod(interestSchedule, 1, 429.06, 12.50, 416.56, 416.56, false); //
            checkPeriod(interestSchedule, 2, 429.06, 12.50, 416.56, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusDays(4), toMoney(250.0));

            checkPeriod(interestSchedule, 0, 514.78, 14.35, 500.43, 999.57, false); //
            checkPeriod(interestSchedule, 1, 514.78, 15.00, 499.78, 499.79, false); //
            checkPeriod(interestSchedule, 2, 514.79, 15.00, 499.79, 0.00, false); //

        }

        @Test
        void test_sameAsRepayment_month_repay_every_1_periods_20() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(20);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 60.00, 10.00, 50.00, 950.00, false); //
            checkPeriod(interestSchedule, 1, 60.00, 10.00, 50.00, 900.00, false); //
            checkPeriod(interestSchedule, 2, 60.00, 10.00, 50.00, 850.00, false); //
            checkPeriod(interestSchedule, 3, 60.00, 10.00, 50.00, 800.00, false); //
            checkPeriod(interestSchedule, 4, 60.00, 10.00, 50.00, 750.00, false); //
            checkPeriod(interestSchedule, 5, 60.00, 10.00, 50.00, 700.00, false); //
            checkPeriod(interestSchedule, 6, 60.00, 10.00, 50.00, 650.00, false); //
            checkPeriod(interestSchedule, 7, 60.00, 10.00, 50.00, 600.00, false); //
            checkPeriod(interestSchedule, 8, 60.00, 10.00, 50.00, 550.00, false); //
            checkPeriod(interestSchedule, 9, 60.00, 10.00, 50.00, 500.00, false); //
            checkPeriod(interestSchedule, 10, 60.00, 10.00, 50.00, 450.00, false); //
            checkPeriod(interestSchedule, 11, 60.00, 10.00, 50.00, 400.00, false); //
            checkPeriod(interestSchedule, 12, 60.00, 10.00, 50.00, 350.00, false); //
            checkPeriod(interestSchedule, 13, 60.00, 10.00, 50.00, 300.00, false); //
            checkPeriod(interestSchedule, 14, 60.00, 10.00, 50.00, 250.00, false); //
            checkPeriod(interestSchedule, 15, 60.00, 10.00, 50.00, 200.00, false); //
            checkPeriod(interestSchedule, 16, 60.00, 10.00, 50.00, 150.00, false); //
            checkPeriod(interestSchedule, 17, 60.00, 10.00, 50.00, 100.00, false); //
            checkPeriod(interestSchedule, 18, 60.00, 10.00, 50.00, 50.00, false); //
            checkPeriod(interestSchedule, 19, 60.00, 10.00, 50.00, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_month_repay_every_1_periods_24() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(24);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(7500.0));
            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(2500.0));

            checkPeriod(interestSchedule, 0, 516.67, 100.00, 416.67, 9583.33, false); //
            checkPeriod(interestSchedule, 1, 516.67, 100.00, 416.67, 9166.66, false); //
            checkPeriod(interestSchedule, 2, 516.67, 100.00, 416.67, 8749.99, false); //
            checkPeriod(interestSchedule, 3, 516.67, 100.00, 416.67, 8333.32, false); //
            checkPeriod(interestSchedule, 4, 516.67, 100.00, 416.67, 7916.65, false); //
            checkPeriod(interestSchedule, 5, 516.67, 100.00, 416.67, 7499.98, false); //
            checkPeriod(interestSchedule, 6, 516.67, 100.00, 416.67, 7083.31, false); //
            checkPeriod(interestSchedule, 7, 516.67, 100.00, 416.67, 6666.64, false); //
            checkPeriod(interestSchedule, 8, 516.67, 100.00, 416.67, 6249.97, false); //
            checkPeriod(interestSchedule, 9, 516.67, 100.00, 416.67, 5833.30, false); //
            checkPeriod(interestSchedule, 10, 516.67, 100.00, 416.67, 5416.63, false); //
            checkPeriod(interestSchedule, 11, 516.67, 100.00, 416.67, 4999.96, false); //
            checkPeriod(interestSchedule, 12, 516.67, 100.00, 416.67, 4583.29, false); //
            checkPeriod(interestSchedule, 13, 516.67, 100.00, 416.67, 4166.62, false); //
            checkPeriod(interestSchedule, 14, 516.67, 100.00, 416.67, 3749.95, false); //
            checkPeriod(interestSchedule, 15, 516.67, 100.00, 416.67, 3333.28, false); //
            checkPeriod(interestSchedule, 16, 516.67, 100.00, 416.67, 2916.61, false); //
            checkPeriod(interestSchedule, 17, 516.67, 100.00, 416.67, 2499.94, false); //
            checkPeriod(interestSchedule, 18, 516.67, 100.00, 416.67, 2083.27, false); //
            checkPeriod(interestSchedule, 19, 516.67, 100.00, 416.67, 1666.60, false); //
            checkPeriod(interestSchedule, 20, 516.67, 100.00, 416.67, 1249.93, false); //
            checkPeriod(interestSchedule, 21, 516.67, 100.00, 416.67, 833.26, false); //
            checkPeriod(interestSchedule, 22, 516.67, 100.00, 416.67, 416.59, false); //
            checkPeriod(interestSchedule, 23, 516.59, 100.00, 416.59, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusMonths(3).plusDays(4), toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 516.67, 100.00, 416.67, 9583.33, false); //
            checkPeriod(interestSchedule, 1, 516.67, 100.00, 416.67, 9166.66, false); //
            checkPeriod(interestSchedule, 2, 516.67, 100.00, 416.67, 8749.99, false); //
            checkPeriod(interestSchedule, 3, 574.22, 108.67, 465.55, 9284.44, false); //
            checkPeriod(interestSchedule, 4, 574.22, 110.00, 464.22, 8820.22, false); //
            checkPeriod(interestSchedule, 5, 574.22, 110.00, 464.22, 8356.00, false); //
            checkPeriod(interestSchedule, 6, 574.22, 110.00, 464.22, 7891.78, false); //
            checkPeriod(interestSchedule, 7, 574.22, 110.00, 464.22, 7427.56, false); //
            checkPeriod(interestSchedule, 8, 574.22, 110.00, 464.22, 6963.34, false); //
            checkPeriod(interestSchedule, 9, 574.22, 110.00, 464.22, 6499.12, false); //
            checkPeriod(interestSchedule, 10, 574.22, 110.00, 464.22, 6034.90, false); //
            checkPeriod(interestSchedule, 11, 574.22, 110.00, 464.22, 5570.68, false); //
            checkPeriod(interestSchedule, 12, 574.22, 110.00, 464.22, 5106.46, false); //
            checkPeriod(interestSchedule, 13, 574.22, 110.00, 464.22, 4642.24, false); //
            checkPeriod(interestSchedule, 14, 574.22, 110.00, 464.22, 4178.02, false); //
            checkPeriod(interestSchedule, 15, 574.22, 110.00, 464.22, 3713.80, false); //
            checkPeriod(interestSchedule, 16, 574.22, 110.00, 464.22, 3249.58, false); //
            checkPeriod(interestSchedule, 17, 574.22, 110.00, 464.22, 2785.36, false); //
            checkPeriod(interestSchedule, 18, 574.22, 110.00, 464.22, 2321.14, false); //
            checkPeriod(interestSchedule, 19, 574.22, 110.00, 464.22, 1856.92, false); //
            checkPeriod(interestSchedule, 20, 574.22, 110.00, 464.22, 1392.70, false); //
            checkPeriod(interestSchedule, 21, 574.22, 110.00, 464.22, 928.48, false); //
            checkPeriod(interestSchedule, 22, 574.22, 110.00, 464.22, 464.26, false); //
            checkPeriod(interestSchedule, 23, 574.26, 110.00, 464.26, 0.00, false); //
        }

        @Test
        void test_sameAsRepayment_month_repay_every_1_periods_3__not_calculate_exact_days() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(false);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);

            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 343.33, 10.00, 333.33, 333.34, false); //
            checkPeriod(interestSchedule, 2, 343.34, 10.00, 333.34, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusDays(4), toMoney(250.0));
            checkPeriod(interestSchedule, 0, 429.17, 12.50, 416.67, 833.33, false); //
            checkPeriod(interestSchedule, 1, 429.17, 12.50, 416.67, 416.66, false); //
            checkPeriod(interestSchedule, 2, 429.16, 12.50, 416.66, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate.plusDays(17), toMoney(250.0));
            checkPeriod(interestSchedule, 0, 515.00, 15.00, 500.00, 1000.00, false); //
            checkPeriod(interestSchedule, 1, 515.00, 15.00, 500.00, 500.00, false); //
            checkPeriod(interestSchedule, 2, 515.00, 15.00, 500.00, 0.00, false); //

        }
    }

    @Nested
    public class DecliningBalanceSameAsRepaymentPeriod {

        @BeforeEach
        void beforeEach() {
            Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.DECLINING_BALANCE);
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                    .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        }

        @Test
        void test_3_of_1_month_period_multi_disbursement__exact_days() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 170.01, 5.00, 165.01, 334.99, false); //
            checkPeriod(interestSchedule, 1, 170.01, 3.35, 166.66, 168.33, false); //
            checkPeriod(interestSchedule, 2, 170.01, 1.68, 168.33, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));

            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 340.02, 6.70, 333.32, 336.66, false); //
            checkPeriod(interestSchedule, 2, 340.03, 3.37, 336.66, 0.00, false); //

            final LocalDate disbursementDate2 = LocalDate.of(2024, 7, 15);
            emiCalculator.addDisbursement(interestSchedule, disbursementDate2, toMoney(250.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 466.33, 8.07, 458.26, 461.72, false); //
            checkPeriod(interestSchedule, 2, 466.34, 4.62, 461.72, 0.00, false); //
        }

        @Test
        void test_3_of_1_month_period_multi_disbursement__exact_days__on_period_due_date() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 170.01, 5.00, 165.01, 334.99, false); //
            checkPeriod(interestSchedule, 1, 170.01, 3.35, 166.66, 168.33, false); //
            checkPeriod(interestSchedule, 2, 170.01, 1.68, 168.33, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 340.02, 6.70, 333.32, 336.66, false); //
            checkPeriod(interestSchedule, 2, 340.03, 3.37, 336.66, 0.00, false); //

            final LocalDate disbursementDate2 = LocalDate.of(2024, 7, 1);
            emiCalculator.addDisbursement(interestSchedule, disbursementDate2, toMoney(250.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 919.98, false); //
            checkPeriod(interestSchedule, 1, 466.90, 9.20, 457.70, 462.28, false); //
            checkPeriod(interestSchedule, 2, 466.90, 4.62, 462.28, 0.00, false); //
        }

        @Test
        void test_3_of_1_month_period_multi_disbursement__NOT_exact_days__different_days() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 170.01, 5.00, 165.01, 334.99, false); //
            checkPeriod(interestSchedule, 1, 170.01, 3.35, 166.66, 168.33, false); //
            checkPeriod(interestSchedule, 2, 170.01, 1.68, 168.33, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 340.02, 6.70, 333.32, 336.66, false); //
            checkPeriod(interestSchedule, 2, 340.03, 3.37, 336.66, 0.00, false); //

            final LocalDate disbursementDate2 = LocalDate.of(2024, 7, 1);
            final LocalDate disbursementDate3 = LocalDate.of(2024, 7, 15);
            final LocalDate disbursementDate4 = LocalDate.of(2024, 7, 23);
            emiCalculator.addDisbursement(interestSchedule, disbursementDate2, toMoney(50.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 719.98, false); //
            checkPeriod(interestSchedule, 1, 365.40, 7.20, 358.20, 361.78, false); //
            checkPeriod(interestSchedule, 2, 365.40, 3.62, 361.78, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate3, toMoney(50.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 769.98, false); //
            checkPeriod(interestSchedule, 1, 390.77, 7.70, 383.07, 386.91, false); //
            checkPeriod(interestSchedule, 2, 390.78, 3.87, 386.91, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate3, toMoney(50.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 819.98, false); //
            checkPeriod(interestSchedule, 1, 416.15, 8.20, 407.95, 412.03, false); //
            checkPeriod(interestSchedule, 2, 416.15, 4.12, 412.03, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate4, toMoney(50.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 869.98, false); //
            checkPeriod(interestSchedule, 1, 441.53, 8.70, 432.83, 437.15, false); //
            checkPeriod(interestSchedule, 2, 441.52, 4.37, 437.15, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate4, toMoney(50.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 919.98, false); //
            checkPeriod(interestSchedule, 1, 466.90, 9.20, 457.70, 462.28, false); //
            checkPeriod(interestSchedule, 2, 466.90, 4.62, 462.28, 0.00, false); //
        }

        @Test
        void test_3_of_1_month_period_multi_disbursement__NOT_exact_days() {

            final BigDecimal interestRate = BigDecimal.valueOf(12.0);
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(false);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 170.01, 5.00, 165.01, 334.99, false); //
            checkPeriod(interestSchedule, 1, 170.01, 3.35, 166.66, 168.33, false); //
            checkPeriod(interestSchedule, 2, 170.01, 1.68, 168.33, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(500.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 340.02, 6.70, 333.32, 336.66, false); //
            checkPeriod(interestSchedule, 2, 340.03, 3.37, 336.66, 0.00, false); //

            final LocalDate disbursementDate2 = LocalDate.of(2024, 7, 15);
            emiCalculator.addDisbursement(interestSchedule, disbursementDate2, toMoney(130.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 799.98, false); //
            checkPeriod(interestSchedule, 1, 406.00, 8.00, 398.00, 401.98, false); //
            checkPeriod(interestSchedule, 2, 406.00, 4.02, 401.98, 0.00, false); //

            emiCalculator.addDisbursement(interestSchedule, disbursementDate2, toMoney(120.0));
            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 919.98, false); //
            checkPeriod(interestSchedule, 1, 466.90, 9.20, 457.70, 462.28, false); //
            checkPeriod(interestSchedule, 2, 466.90, 4.62, 462.28, 0.00, false); //
        }
    }

    @Nested
    public class RescheduleInstallmentExtendRepaymentPeriod {

        @BeforeEach
        void beforeEach() {
            Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.DECLINING_BALANCE);
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod()).thenReturn(InterestCalculationPeriodMethod.DAILY);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(12.0));
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(3);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        }

        @Test
        public void testExtraTermsDecliningBalance() {
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000));

            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 340.02, 6.70, 333.32, 336.66, false); //
            checkPeriod(interestSchedule, 2, 340.03, 3.37, 336.66, 0.00, false); //

            // add extra repayment period 1
            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 7, 2), 1, List.of());

            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 227.81, 6.70, 221.11, 448.87, false); //
            checkPeriod(interestSchedule, 2, 227.81, 4.49, 223.32, 225.55, false); //
            checkPeriod(interestSchedule, 3, 227.81, 2.26, 225.55, 0.00, false); //

            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 8, 2), 2, List.of());

            checkPeriod(interestSchedule, 0, 340.02, 10.00, 330.02, 669.98, false); //
            checkPeriod(interestSchedule, 1, 227.81, 6.70, 221.11, 448.87, false); //
            checkPeriod(interestSchedule, 2, 115.04, 4.49, 110.55, 338.32, false); //
            checkPeriod(interestSchedule, 3, 115.04, 3.38, 111.66, 226.66, false); //
            checkPeriod(interestSchedule, 4, 115.04, 2.27, 112.77, 113.89, false); //
            checkPeriod(interestSchedule, 5, 115.03, 1.14, 113.89, 0.00, false); //

        }

        @Test
        public void testExtraTermsFlat() {
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.FLAT);
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                    .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000));

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 343.33, 10.00, 333.33, 333.34, false); //
            checkPeriod(interestSchedule, 2, 343.34, 10.00, 333.34, 0.00, false); //

            // add extra repayment period 1
            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 7, 2), 1, List.of());

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 232.22, 10.00, 222.22, 444.45, false); //
            checkPeriod(interestSchedule, 2, 232.22, 10.00, 222.22, 222.23, false); //
            checkPeriod(interestSchedule, 3, 232.23, 10.00, 222.23, 0.00, false); //

            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 8, 2), 2, List.of());

            checkPeriod(interestSchedule, 0, 343.33, 10.00, 333.33, 666.67, false); //
            checkPeriod(interestSchedule, 1, 232.22, 10.00, 222.22, 444.45, false); //
            checkPeriod(interestSchedule, 2, 121.11, 10.00, 111.11, 333.34, false); //
            checkPeriod(interestSchedule, 3, 121.11, 10.00, 111.11, 222.23, false); //
            checkPeriod(interestSchedule, 4, 121.11, 10.00, 111.11, 111.12, false); //
            checkPeriod(interestSchedule, 5, 121.12, 10.00, 111.12, 0.00, false); //

        }

        @Test
        public void testExtraTermsDecliningBalanceWithFullyRepaidPeriods() {
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);

            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000));

            checkPeriod(interestSchedule, 0, 256.28, 10.00, 246.28, 753.72, false); //
            checkPeriod(interestSchedule, 1, 256.28, 7.54, 248.74, 504.98, false); //
            checkPeriod(interestSchedule, 2, 256.28, 5.05, 251.23, 253.75, false); //
            checkPeriod(interestSchedule, 3, 256.29, 2.54, 253.75, 0.00, false); //

            // simulate merchant issued refund allocated on last installment ( fully repaid ) on first date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 9, 1), LocalDate.of(2024, 10, 1), LocalDate.of(2024, 6, 1),
                    Money.of(currency, BigDecimal.valueOf(256.29D)));

            // simulate early repayment on day 0
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 6, 1),
                    Money.of(currency, BigDecimal.valueOf(256.28D)));

            // verify 1st and 4th installments are fully repaid
            checkPeriod(interestSchedule, 0, 256.28, 0.00, 256.28, 487.43, true); //
            checkPeriod(interestSchedule, 1, 256.28, 9.74, 246.54, 240.89, false); //
            checkPeriod(interestSchedule, 2, 243.30, 2.41, 240.89, 0.00, false); //
            checkPeriod(interestSchedule, 3, 256.29, 0.00, 256.29, 0.00, true); //

            // add extra repayment period 1
            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 6, 15), 1, List.of());

            // verify 1st and 4th installments are not modified, additional principal paid are substract from last
            // period
            checkPeriod(interestSchedule, 0, 256.28, 0.00, 256.28, 487.43, true); //
            checkPeriod(interestSchedule, 1, 206.04, 9.74, 196.30, 291.13, false); //
            checkPeriod(interestSchedule, 2, 206.04, 2.91, 203.13, 88.00, false); //
            checkPeriod(interestSchedule, 3, 256.29, 0.00, 256.29, 88.00, true); //
            checkPeriod(interestSchedule, 4, 89.76, 1.76, 88.00, 0.00, false); //

            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 6, 15), 2, List.of());

            // verify 1st and 4th installments are not modified, additional principal paid are substract from last
            // periods
            checkPeriod(interestSchedule, 0, 256.28, 0.00, 256.28, 487.43, true); //
            checkPeriod(interestSchedule, 1, 126.91, 9.74, 117.17, 370.26, false); //
            checkPeriod(interestSchedule, 2, 126.91, 3.70, 123.21, 247.05, false); //
            checkPeriod(interestSchedule, 3, 256.29, 0.00, 256.29, 247.05, true); //
            checkPeriod(interestSchedule, 4, 126.91, 4.94, 121.97, 125.08, false); //
            checkPeriod(interestSchedule, 5, 126.33, 1.25, 125.08, 0.00, false); //
            checkPeriod(interestSchedule, 6, 0.00, 0.00, 0.00, 0.00, true); //
        }

        @Test
        public void testExtraTermsFlatWithFullyRepaidPeriods() {
            final LocalDate disbursementDate = LocalDate.of(2024, 6, 1);

            Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(4);
            Mockito.when(loanProductRelatedDetail.getInterestMethod()).thenReturn(InterestMethod.FLAT);
            Mockito.when(loanProductRelatedDetail.getInterestCalculationPeriodMethod())
                    .thenReturn(InterestCalculationPeriodMethod.SAME_AS_REPAYMENT_PERIOD);
            Mockito.when(loanProductRelatedDetail.isAllowPartialPeriodInterestCalculation()).thenReturn(true);

            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = generateExpectedRepaymentPeriods(disbursementDate);
            final Integer installmentAmountInMultiplesOf = null;

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000));

            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 750.00, false); //
            checkPeriod(interestSchedule, 1, 260.00, 10.00, 250.00, 500.00, false); //
            checkPeriod(interestSchedule, 2, 260.00, 10.00, 250.00, 250.00, false); //
            checkPeriod(interestSchedule, 3, 260.00, 10.00, 250.00, 0.00, false); //

            // simulate merchant issued refund allocated on last installment ( fully repaid ) on first date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 9, 1), LocalDate.of(2024, 10, 1), LocalDate.of(2024, 6, 1),
                    Money.of(currency, BigDecimal.valueOf(250.0D)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 9, 1), LocalDate.of(2024, 10, 1), LocalDate.of(2024, 6, 1),
                    Money.of(currency, BigDecimal.valueOf(10.0D)));

            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 500.00, false); //
            checkPeriod(interestSchedule, 1, 260.00, 10.00, 250.00, 250.00, false); //
            checkPeriod(interestSchedule, 2, 260.00, 10.00, 250.00, 0.00, false); //
            checkPeriod(interestSchedule, 3, 260.00, 10.00, 250.00, 0.00, true); //

            // simulate early repayment on day 0
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 6, 1),
                    Money.of(currency, BigDecimal.valueOf(250.0D)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 6, 1),
                    Money.of(currency, BigDecimal.valueOf(10.0D)));

            // verify 1st and 4th installments are fully repaid
            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 500.00, true); //
            checkPeriod(interestSchedule, 1, 260.00, 10.00, 250.00, 250.00, false); //
            checkPeriod(interestSchedule, 2, 260.00, 10.00, 250.00, 0.00, false); //
            checkPeriod(interestSchedule, 3, 260.00, 10.00, 250.00, 0.00, true); //

            // add extra repayment period 1
            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 6, 15), 1, List.of());

            // verify 1st and 4th installments are not modified, additional principal paid are substract from last
            // period
            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 500.00, true); //
            checkPeriod(interestSchedule, 1, 210.00, 10.00, 200.00, 300.00, false); //
            checkPeriod(interestSchedule, 2, 210.00, 10.00, 200.00, 100.00, false); //
            checkPeriod(interestSchedule, 3, 260.00, 10.00, 250.00, 100.00, true); //
            checkPeriod(interestSchedule, 4, 110.00, 10.00, 100.00, 0.00, false); //

            // add extra repayment period 2
            emiCalculator.addRepaymentPeriods(interestSchedule, LocalDate.of(2024, 6, 15), 2, List.of());

            // verify 1st and 4th installments are not modified, additional principal paid are substract from last
            // periods
            checkPeriod(interestSchedule, 0, 260.00, 10.00, 250.00, 500.00, true); //
            checkPeriod(interestSchedule, 1, 152.86, 10.00, 142.86, 357.14, false); //
            checkPeriod(interestSchedule, 2, 152.86, 10.00, 142.86, 214.28, false); //
            checkPeriod(interestSchedule, 3, 260.00, 10.00, 250.00, 214.28, true); //
            checkPeriod(interestSchedule, 4, 152.86, 10.00, 142.86, 71.42, false); //
            checkPeriod(interestSchedule, 5, 81.42, 10.00, 71.42, 0.00, false); //
            checkPeriod(interestSchedule, 6, 10.00, 10.00, 0.00, 0.00, false); //

        }

    }

    @Nested
    public class ReAgeWithInterestRecalculation {

        private static final BigDecimal INTEREST_RATE = BigDecimal.valueOf(24);

        /**
         * 1000 disbursed on the first date, 4 monthly installments, 24% a year, 30/360, interest recalculation with
         * daily rest and no repayment at all.
         */
        private ProgressiveLoanInterestScheduleModel generateSchedule(final LocalDate disbursementDate) {
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateEmptySchedule(disbursementDate);
            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(1000.0));

            checkPeriod(interestSchedule, 0, 262.62, 20.00, 242.62, 757.38, false);
            checkPeriod(interestSchedule, 1, 262.62, 15.15, 247.47, 509.91, false);
            checkPeriod(interestSchedule, 2, 262.62, 10.20, 252.42, 257.49, false);
            checkPeriod(interestSchedule, 3, 262.64, 5.15, 257.49, 0.0, false);
            return interestSchedule;
        }

        private ProgressiveLoanInterestScheduleModel generateEmptySchedule(final LocalDate disbursementDate) {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                expectedRepaymentPeriods.add(periodData(disbursementDate.plusMonths(i), disbursementDate.plusMonths(i + 1)));
            }

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(INTEREST_RATE);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isInterestRecalculationEnabled()).thenReturn(true);
            Mockito.when(loanProductRelatedDetail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);

            return emiCalculator.generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        }

        /**
         * Same terms the transaction processor builds for a re-age with the default interest handling.
         */
        private LoanApplicationTerms reAgeTerms(final ProgressiveLoanInterestScheduleModel interestSchedule, final LocalDate firstDueDate,
                final int numberOfInstallments) {
            return reAgeTerms(interestSchedule, firstDueDate, numberOfInstallments, Money.zero(currency));
        }

        /**
         * Same as above, for a re-age that also takes over principal the model does not hold.
         */
        private LoanApplicationTerms reAgeTerms(final ProgressiveLoanInterestScheduleModel interestSchedule, final LocalDate firstDueDate,
                final int numberOfInstallments, final Money principalNotInModel) {
            return new LoanApplicationTerms.Builder().currency(currency).repaymentsStartingFromDate(firstDueDate)
                    .principal(interestSchedule.getTotalOutstandingPrincipal().plus(principalNotInModel))
                    .loanTermFrequency(numberOfInstallments).loanTermPeriodFrequencyType(PeriodFrequencyType.MONTHS)
                    .numberOfRepayments(numberOfInstallments).repaymentEvery(1).repaymentPeriodFrequencyType(PeriodFrequencyType.MONTHS)
                    .interestRatePerPeriod(INTEREST_RATE).interestRatePeriodFrequencyType(PeriodFrequencyType.MONTHS)
                    .annualNominalInterestRate(INTEREST_RATE).daysInMonthType(DaysInMonthType.DAYS_30)
                    .daysInYearType(DaysInYearType.DAYS_360).inArrearsTolerance(Money.zero(currency, mc)).isDownPaymentEnabled(false)
                    .downPaymentPercentage(BigDecimal.ZERO).seedDate(firstDueDate).interestRecognitionOnDisbursementDate(false)
                    .daysInYearCustomStrategy(null).interestMethod(InterestMethod.DECLINING_BALANCE)
                    .allowPartialPeriodInterestCalculation(true).monthEndDueDateStrategy(MonthEndDueDateStrategy.LAST_DAY_OF_MONTH).mc(mc)
                    .build();
        }

        private void checkZeroedPeriod(final ProgressiveLoanInterestScheduleModel interestSchedule, final int repaymentIdx,
                final LocalDate fromDate, final LocalDate dueDate) {
            final RepaymentPeriod repaymentPeriod = interestSchedule.repaymentPeriods().get(repaymentIdx);
            checkPeriodDates(repaymentPeriod, fromDate, dueDate);
            Assertions.assertEquals(0.0, toDouble(repaymentPeriod.getEmi()));
            Assertions.assertEquals(0.0, toDouble(repaymentPeriod.getDueInterest()));
            Assertions.assertEquals(0.0, toDouble(repaymentPeriod.getDuePrincipal()));
            Assertions.assertEquals(1000.0, toDouble(repaymentPeriod.getOutstandingLoanBalance()));
        }

        private void checkReAgedPeriod(final ProgressiveLoanInterestScheduleModel interestSchedule, final int repaymentIdx,
                final LocalDate fromDate, final LocalDate dueDate, final double emi, final double interest, final double principal,
                final double balance) {
            final RepaymentPeriod repaymentPeriod = interestSchedule.repaymentPeriods().get(repaymentIdx);
            checkPeriodDates(repaymentPeriod, fromDate, dueDate);
            Assertions.assertEquals(emi, toDouble(repaymentPeriod.getEmi()));
            Assertions.assertEquals(interest, toDouble(repaymentPeriod.getDueInterest()));
            Assertions.assertEquals(principal, toDouble(repaymentPeriod.getDuePrincipal()));
            Assertions.assertEquals(balance, toDouble(repaymentPeriod.getOutstandingLoanBalance()));
        }

        @Test
        public void test_reAge_beforeMaturity_reAgedPeriodsStartFromFullOutstandingBalance() {
            // Given: matures on 15 May 2023, re-aged on 20 March 2023 into 3 monthly installments from 15 April 2023
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule(LocalDate.of(2023, 1, 15));
            final LocalDate transactionDate = LocalDate.of(2023, 3, 20);
            final LocalDate firstDueDate = LocalDate.of(2023, 4, 15);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);

            // When
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2023, 3, 15), firstDueDate, transactionDate,
                    reAgeTerms(interestSchedule, firstDueDate, 3), notInModel(0.0, 0.0), mc);

            // Then: the overdue interest (2 x 20.00) and the interest of the holder (15-20 March) move to the first
            // re-aged period, the balance entering the re-aged periods is the full 1000
            Assertions.assertEquals(6, interestSchedule.repaymentPeriods().size());
            checkZeroedPeriod(interestSchedule, 0, LocalDate.of(2023, 1, 15), LocalDate.of(2023, 2, 15));
            checkZeroedPeriod(interestSchedule, 1, LocalDate.of(2023, 2, 15), LocalDate.of(2023, 3, 15));
            checkZeroedPeriod(interestSchedule, 2, LocalDate.of(2023, 3, 15), transactionDate);
            Assertions.assertTrue(interestSchedule.repaymentPeriods().get(2).isReAgedEarlyRepaymentHolder());
            checkReAgedPeriod(interestSchedule, 3, transactionDate, firstDueDate, 360.35, 60.00, 300.35, 699.65);
            checkReAgedPeriod(interestSchedule, 4, firstDueDate, LocalDate.of(2023, 5, 15), 360.35, 13.99, 346.36, 353.29);
            checkReAgedPeriod(interestSchedule, 5, LocalDate.of(2023, 5, 15), LocalDate.of(2023, 6, 15), 360.36, 7.07, 353.29, 0.0);
        }

        @Test
        public void test_reAge_afterMaturity_reAgedPeriodsStartFromFullOutstandingBalance() {
            // Given: matured on 15 January 2023, re-aged on 20 March 2023 into 3 monthly installments from 15 April
            // 2023
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule(LocalDate.of(2022, 9, 15));
            final LocalDate maturityDate = LocalDate.of(2023, 1, 15);
            final LocalDate transactionDate = LocalDate.of(2023, 3, 20);
            final LocalDate firstDueDate = LocalDate.of(2023, 4, 15);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
            // the overdue recalculation is clamped to the maturity date, the aggregated correction sits there
            Assertions.assertEquals(maturityDate, interestSchedule.lastOverdueBalanceChange());

            // When
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2023, 3, 15), firstDueDate, transactionDate,
                    reAgeTerms(interestSchedule, firstDueDate, 3), notInModel(0.0, 0.0), mc);

            // Then: no holder period exists after maturity, the first re-aged period runs from the maturity date and
            // carries the overdue interest (4 x 20.00) plus its own (3 months on 1000), the rest amortise the full
            // 1000 with an equal EMI
            Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
            checkZeroedPeriod(interestSchedule, 0, LocalDate.of(2022, 9, 15), LocalDate.of(2022, 10, 15));
            checkZeroedPeriod(interestSchedule, 1, LocalDate.of(2022, 10, 15), LocalDate.of(2022, 11, 15));
            checkZeroedPeriod(interestSchedule, 2, LocalDate.of(2022, 11, 15), LocalDate.of(2022, 12, 15));
            checkZeroedPeriod(interestSchedule, 3, LocalDate.of(2022, 12, 15), maturityDate);
            Assertions.assertTrue(interestSchedule.repaymentPeriods().stream().noneMatch(RepaymentPeriod::isReAgedEarlyRepaymentHolder));
            checkReAgedPeriod(interestSchedule, 4, maturityDate, firstDueDate, 387.55, 140.00, 247.55, 752.45);
            checkReAgedPeriod(interestSchedule, 5, firstDueDate, LocalDate.of(2023, 5, 15), 387.55, 15.05, 372.50, 379.95);
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2023, 5, 15), LocalDate.of(2023, 6, 15), 387.55, 7.60, 379.95, 0.0);
            Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
        }

        @Test
        public void test_reAge_afterMaturity_principalNotInModelIsAmortizedByReAgedPeriods() {
            // Given: the after maturity case above, with 100 principal outstanding on an additional installment only
            // (a chargeback posted after maturity), which the model does not hold
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule(LocalDate.of(2022, 9, 15));
            final LocalDate maturityDate = LocalDate.of(2023, 1, 15);
            final LocalDate transactionDate = LocalDate.of(2023, 3, 20);
            final LocalDate firstDueDate = LocalDate.of(2023, 4, 15);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);

            // When
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2023, 3, 15), firstDueDate, transactionDate,
                    reAgeTerms(interestSchedule, firstDueDate, 3), notInModel(100.0, 0.0), mc);

            // Then: the closed periods are not touched, the re-aged periods amortize 1100 with an equal EMI and the
            // first one carries the interest of the 100 from the re-age date on (2% a month for 26 days: 1.73) on top
            // of the 140.00 of the case without it
            Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
            checkZeroedPeriod(interestSchedule, 0, LocalDate.of(2022, 9, 15), LocalDate.of(2022, 10, 15));
            checkZeroedPeriod(interestSchedule, 1, LocalDate.of(2022, 10, 15), LocalDate.of(2022, 11, 15));
            checkZeroedPeriod(interestSchedule, 2, LocalDate.of(2022, 11, 15), LocalDate.of(2022, 12, 15));
            checkZeroedPeriod(interestSchedule, 3, LocalDate.of(2022, 12, 15), maturityDate);
            checkReAgedPeriod(interestSchedule, 4, maturityDate, firstDueDate, 422.13, 141.73, 280.40, 819.60);
            checkReAgedPeriod(interestSchedule, 5, firstDueDate, LocalDate.of(2023, 5, 15), 422.13, 16.39, 405.74, 413.86);
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2023, 5, 15), LocalDate.of(2023, 6, 15), 422.14, 8.28, 413.86, 0.0);
            Assertions.assertEquals(1100.0, toDouble(interestSchedule.repaymentPeriods().stream().skip(4)
                    .map(RepaymentPeriod::getDuePrincipal).reduce(Money.zero(currency), Money::plus)));
        }

        /**
         * Mirrors the integration case: 600 over 6 months at 9.99% (30/360, no partial period interest), 200 repaid
         * early into the last installments, re-aged after maturity. The overdue principal stops bearing interest after
         * maturity, so the first re-aged period carries the interest moved down from the closed periods.
         */
        private ProgressiveLoanInterestScheduleModel reAgeAfterMaturityWithLastInstallmentsRepaidEarly(final double principalNotInModel) {
            return reAgeAfterMaturityWithLastInstallmentsRepaidEarly(principalNotInModel, 0.0);
        }

        private ProgressiveLoanInterestScheduleModel reAgeAfterMaturityWithLastInstallmentsRepaidEarly(final double principalNotInModel,
                final double interestNotInModel) {
            final LocalDate disbursementDate = LocalDate.of(2026, 4, 14);
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                expectedRepaymentPeriods.add(periodData(disbursementDate.plusMonths(i), disbursementDate.plusMonths(i + 1)));
            }
            final BigDecimal interestRate = BigDecimal.valueOf(9.99);
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.isInterestRecalculationEnabled()).thenReturn(true);
            Mockito.when(loanProductRelatedDetail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                    .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
            emiCalculator.addDisbursement(interestSchedule, disbursementDate, toMoney(600.0));

            final LocalDate repaymentDate = LocalDate.of(2026, 4, 20);
            final RepaymentPeriod lastPeriod = interestSchedule.repaymentPeriods().get(5);
            final Money lastPeriodPrincipal = lastPeriod.getDuePrincipal();
            emiCalculator.payPrincipal(interestSchedule, lastPeriod.getFromDate(), lastPeriod.getDueDate(), repaymentDate,
                    lastPeriodPrincipal);
            final RepaymentPeriod fifthPeriod = interestSchedule.repaymentPeriods().get(4);
            emiCalculator.payPrincipal(interestSchedule, fifthPeriod.getFromDate(), fifthPeriod.getDueDate(), repaymentDate,
                    toMoney(200.0).minus(lastPeriodPrincipal));

            final LocalDate transactionDate = LocalDate.of(2026, 10, 22);
            final LocalDate firstDueDate = LocalDate.of(2026, 11, 22);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
            final LoanApplicationTerms terms = new LoanApplicationTerms.Builder().currency(currency)
                    .repaymentsStartingFromDate(firstDueDate).principal(interestSchedule.getTotalOutstandingPrincipal())
                    .loanTermFrequency(3).loanTermPeriodFrequencyType(PeriodFrequencyType.MONTHS).numberOfRepayments(3).repaymentEvery(1)
                    .repaymentPeriodFrequencyType(PeriodFrequencyType.MONTHS).interestRatePerPeriod(interestRate)
                    .interestRatePeriodFrequencyType(PeriodFrequencyType.MONTHS).annualNominalInterestRate(interestRate)
                    .daysInMonthType(DaysInMonthType.DAYS_30).daysInYearType(DaysInYearType.DAYS_360)
                    .inArrearsTolerance(Money.zero(currency, mc)).isDownPaymentEnabled(false).downPaymentPercentage(BigDecimal.ZERO)
                    .seedDate(firstDueDate).interestRecognitionOnDisbursementDate(false).daysInYearCustomStrategy(null)
                    .interestMethod(InterestMethod.DECLINING_BALANCE).allowPartialPeriodInterestCalculation(false)
                    .monthEndDueDateStrategy(MonthEndDueDateStrategy.LAST_DAY_OF_MONTH).mc(mc).build();
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, transactionDate, firstDueDate, transactionDate, terms,
                    notInModel(principalNotInModel, interestNotInModel), mc);
            return interestSchedule;
        }

        @Test
        public void test_reAge_afterMaturity_lastInstallmentsRepaidEarly_principalNotInModelIsAmortizedByReAgedPeriods() {
            // Given / When: re-aged without and with 50 principal (a chargeback posted after maturity) that only an
            // additional installment holds
            final ProgressiveLoanInterestScheduleModel withoutIt = reAgeAfterMaturityWithLastInstallmentsRepaidEarly(0.0);
            final ProgressiveLoanInterestScheduleModel interestSchedule = reAgeAfterMaturityWithLastInstallmentsRepaidEarly(50.0);

            // Then: without it the re-aged periods amortize 400 and the first carries the moved down interest
            checkReAgedPeriod(withoutIt, 6, LocalDate.of(2026, 10, 14), LocalDate.of(2026, 11, 22), 140.20, 20.60, 119.60, 0.0);
            checkReAgedPeriod(withoutIt, 7, LocalDate.of(2026, 11, 22), LocalDate.of(2026, 12, 22), 140.20, 0.0, 140.20, 0.0);
            checkReAgedPeriod(withoutIt, 8, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 22), 140.20, 0.0, 140.20, 0.0);
            // with it they amortize 450 with an equal EMI, and the first one also carries the interest of the 50 from
            // the re-age date on (31 of its 39 days: 0.42), the moved down interest is not lost
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2026, 10, 14), LocalDate.of(2026, 11, 22), 157.01, 21.02, 135.99, 0.0);
            checkReAgedPeriod(interestSchedule, 7, LocalDate.of(2026, 11, 22), LocalDate.of(2026, 12, 22), 157.01, 0.0, 157.01, 0.0);
            checkReAgedPeriod(interestSchedule, 8, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 22), 157.00, 0.0, 157.00, 0.0);
            for (int i = 0; i < 6; i++) {
                Assertions.assertEquals(toDouble(withoutIt.repaymentPeriods().get(i).getDuePrincipal()),
                        toDouble(interestSchedule.repaymentPeriods().get(i).getDuePrincipal()));
                Assertions.assertEquals(toDouble(withoutIt.repaymentPeriods().get(i).getDueInterest()),
                        toDouble(interestSchedule.repaymentPeriods().get(i).getDueInterest()));
            }
        }

        @Test
        public void test_reAge_afterMaturity_interestNotInModelIsAmortizedByReAgedPeriods() {
            // Given: the after maturity case above, with 5 interest outstanding on an additional installment only (the
            // interest part of a chargeback posted after maturity), which the model does not hold
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule(LocalDate.of(2022, 9, 15));
            final LocalDate maturityDate = LocalDate.of(2023, 1, 15);
            final LocalDate transactionDate = LocalDate.of(2023, 3, 20);
            final LocalDate firstDueDate = LocalDate.of(2023, 4, 15);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);

            // When
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2023, 3, 15), firstDueDate, transactionDate,
                    reAgeTerms(interestSchedule, firstDueDate, 3), notInModel(0.0, 5.0), mc);

            // Then: the first re-aged period carries the 5 on top of the 140.00 of the case without it and the EMI is
            // adjusted, so the re-aged periods still amortize the 1000
            Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
            checkZeroedPeriod(interestSchedule, 3, LocalDate.of(2022, 12, 15), maturityDate);
            checkReAgedPeriod(interestSchedule, 4, maturityDate, firstDueDate, 389.25, 145.00, 244.25, 755.75);
            checkReAgedPeriod(interestSchedule, 5, firstDueDate, LocalDate.of(2023, 5, 15), 389.25, 15.12, 374.13, 381.62);
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2023, 5, 15), LocalDate.of(2023, 6, 15), 389.25, 7.63, 381.62, 0.0);
            Assertions.assertEquals(1000.0, toDouble(interestSchedule.repaymentPeriods().stream().skip(4)
                    .map(RepaymentPeriod::getDuePrincipal).reduce(Money.zero(currency), Money::plus)));
        }

        @Test
        public void test_reAge_afterMaturity_lastInstallmentsRepaidEarly_principalAndInterestNotInModelAreAmortizedByReAgedPeriods() {
            // Given / When: re-aged with 45 principal and 5 interest (a chargeback posted after maturity) that only an
            // additional installment holds
            final ProgressiveLoanInterestScheduleModel interestSchedule = reAgeAfterMaturityWithLastInstallmentsRepaidEarly(45.0, 5.0);

            // Then: the re-aged periods amortize 445 with an equal EMI, the first one carries the 5 on top of the moved
            // down interest (20.60) and the interest of the 45 from the re-age date on (0.38)
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2026, 10, 14), LocalDate.of(2026, 11, 22), 156.99, 25.98, 131.01, 0.0);
            checkReAgedPeriod(interestSchedule, 7, LocalDate.of(2026, 11, 22), LocalDate.of(2026, 12, 22), 156.99, 0.0, 156.99, 0.0);
            checkReAgedPeriod(interestSchedule, 8, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 22), 157.00, 0.0, 157.00, 0.0);
            Assertions.assertEquals(445.0, toDouble(interestSchedule.repaymentPeriods().stream().skip(6)
                    .map(RepaymentPeriod::getDuePrincipal).reduce(Money.zero(currency), Money::plus)));
        }

        /**
         * Matured on 15 January 2023 and paid off on 10 March 2023, so the model holds no principal at all.
         */
        private ProgressiveLoanInterestScheduleModel generatePaidOffAfterMaturitySchedule() {
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule(LocalDate.of(2022, 9, 15));
            final LocalDate payOffDate = LocalDate.of(2023, 3, 10);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, payOffDate, false);
            for (final RepaymentPeriod rp : interestSchedule.repaymentPeriods()) {
                final PeriodDueDetails due = emiCalculator.getDueAmounts(interestSchedule, rp.getFromDate(), rp.getDueDate(), payOffDate);
                emiCalculator.payInterest(interestSchedule, rp.getFromDate(), rp.getDueDate(), payOffDate,
                        due.getDueInterest().minus(rp.getPaidInterest()));
                emiCalculator.payPrincipal(interestSchedule, rp.getFromDate(), rp.getDueDate(), payOffDate,
                        due.getDuePrincipal().minus(rp.getPaidPrincipal()));
            }
            Assertions.assertEquals(0.0, toDouble(interestSchedule.getTotalOutstandingPrincipal()));
            return interestSchedule;
        }

        @Test
        public void test_reAge_afterMaturity_paidOffModel_interestNotInModelFallsDueOnFirstReAgedPeriod() {
            // Given: paid off after maturity, then 5 interest outstanding on an additional installment only (the
            // interest part of a chargeback posted after maturity), so the model holds nothing at all
            final ProgressiveLoanInterestScheduleModel interestSchedule = generatePaidOffAfterMaturitySchedule();
            final LocalDate maturityDate = LocalDate.of(2023, 1, 15);
            final LocalDate transactionDate = LocalDate.of(2023, 3, 20);
            final LocalDate firstDueDate = LocalDate.of(2023, 4, 15);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);

            // When: with no principal at all the re-aged EMIs are zero and cannot amortize the interest
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2023, 3, 15), firstDueDate, transactionDate,
                    reAgeTerms(interestSchedule, firstDueDate, 3), notInModel(0.0, 5.0), mc);

            // Then: the 5 falls due on the first re-aged period
            checkReAgedPeriod(interestSchedule, 4, maturityDate, firstDueDate, 0.0, 5.0, 0.0, 0.0);
            checkReAgedPeriod(interestSchedule, 5, firstDueDate, LocalDate.of(2023, 5, 15), 0.0, 0.0, 0.0, 0.0);
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2023, 5, 15), LocalDate.of(2023, 6, 15), 0.0, 0.0, 0.0, 0.0);
        }

        @Test
        public void test_reAge_afterMaturity_paidOffModel_principalNotInModelIsAmortizedByReAgedPeriods() {
            // Given: paid off after maturity, then 10 principal outstanding on an additional installment only (part of
            // a credit balance refund that the overpayment no longer covers), so the model holds no principal at all
            final ProgressiveLoanInterestScheduleModel interestSchedule = generatePaidOffAfterMaturitySchedule();
            final LocalDate maturityDate = LocalDate.of(2023, 1, 15);
            final LocalDate transactionDate = LocalDate.of(2023, 3, 20);
            final LocalDate firstDueDate = LocalDate.of(2023, 4, 15);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);

            // When: with no principal in the model the re-aged periods are sized for the principal not in it
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2023, 3, 15), firstDueDate, transactionDate,
                    reAgeTerms(interestSchedule, firstDueDate, 3, toMoney(10.0)), notInModel(10.0, 0.0), mc);

            // Then: the re-aged periods amortize the 10 with interest from the re-age date on (2% a month for 26 days)
            checkReAgedPeriod(interestSchedule, 4, maturityDate, firstDueDate, 3.46, 0.17, 3.29, 6.71);
            checkReAgedPeriod(interestSchedule, 5, firstDueDate, LocalDate.of(2023, 5, 15), 3.46, 0.13, 3.33, 3.38);
            checkReAgedPeriod(interestSchedule, 6, LocalDate.of(2023, 5, 15), LocalDate.of(2023, 6, 15), 3.45, 0.07, 3.38, 0.0);
        }

        /**
         * 600 disbursed on 1 March 2026, 4 monthly installments, 24% a year, 30/360: 145.57 principal and 12.00
         * interest fall due on 1 April 2026.
         */
        private ProgressiveLoanInterestScheduleModel generateScheduleOf600() {
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateEmptySchedule(LocalDate.of(2026, 3, 1));
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 3, 1), toMoney(600.0));
            checkPeriod(interestSchedule, 0, 157.57, 12.00, 145.57, 454.43, false);
            return interestSchedule;
        }

        private void payPrincipal(final ProgressiveLoanInterestScheduleModel interestSchedule, final int repaymentIdx,
                final LocalDate transactionDate, final double amount) {
            final RepaymentPeriod period = interestSchedule.repaymentPeriods().get(repaymentIdx);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
            emiCalculator.payPrincipal(interestSchedule, period.getFromDate(), period.getDueDate(), transactionDate, toMoney(amount));
        }

        private void payInterest(final ProgressiveLoanInterestScheduleModel interestSchedule, final int repaymentIdx,
                final LocalDate transactionDate, final double amount) {
            final RepaymentPeriod period = interestSchedule.repaymentPeriods().get(repaymentIdx);
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
            emiCalculator.payInterest(interestSchedule, period.getFromDate(), period.getDueDate(), transactionDate, toMoney(amount));
        }

        private void reAmortize(final ProgressiveLoanInterestScheduleModel interestSchedule, final LocalDate transactionDate) {
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
            emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(interestSchedule, transactionDate);
        }

        private void reAge(final ProgressiveLoanInterestScheduleModel interestSchedule, final LocalDate transactionDate,
                final LocalDate firstDueDate) {
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
            emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, firstDueDate.minusMonths(1), firstDueDate,
                    transactionDate, reAgeTerms(interestSchedule, firstDueDate, 3), notInModel(0.0, 0.0), mc);
        }

        /**
         * The balance that bears interest from the given date on.
         */
        private void checkInterestBearingBalanceFrom(final ProgressiveLoanInterestScheduleModel interestSchedule, final LocalDate fromDate,
                final double balance) {
            final InterestPeriod interestPeriod = interestSchedule.repaymentPeriods().stream()
                    .flatMap(rp -> rp.getInterestPeriods().stream()).filter(ip -> ip.getFromDate().isEqual(fromDate) && ip.getLength() > 0)
                    .findFirst().orElseThrow();
            Assertions.assertEquals(balance, toDouble(interestPeriod.getOutstandingLoanBalance()));
        }

        private void checkPayoff(final ProgressiveLoanInterestScheduleModel interestSchedule, final LocalDate date, final double principal,
                final double interest) {
            emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, date, false);
            final OutstandingDetails payoff = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, date);
            Assertions.assertEquals(principal, toDouble(payoff.getOutstandingPrincipal()));
            Assertions.assertEquals(interest, toDouble(payoff.getOutstandingInterest()));
        }

        @Test
        public void test_latePartialRepayment_payoffWithoutReAmortizationOrReAge() {
            // The reference for the cases below: 12.00 for March, 4.40 on 600 till 12 April, 6.33 on 500 till 1 May and
            // 0.65 on 500 till 3 May
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
            payPrincipal(interestSchedule, 0, LocalDate.of(2026, 4, 12), 100.0);

            checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 500.0, 23.38);
        }

        @Test
        public void test_reAmortizationAndReAge_noOverdueRecalculation_latePartialRepayment() {
            final LocalDate transactionDate = LocalDate.of(2026, 4, 12);
            for (final boolean reAge : List.of(false, true)) {
                // as for a non performing loan: the overdue amounts are never recalculated
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                final RepaymentPeriod firstPeriod = interestSchedule.repaymentPeriods().getFirst();
                emiCalculator.payPrincipal(interestSchedule, firstPeriod.getFromDate(), firstPeriod.getDueDate(), transactionDate,
                        toMoney(100.0));

                if (reAge) {
                    emiCalculator.updateModelRepaymentPeriodsDuringReAge(interestSchedule, LocalDate.of(2026, 4, 1),
                            LocalDate.of(2026, 5, 1), transactionDate, reAgeTerms(interestSchedule, LocalDate.of(2026, 5, 1), 3),
                            notInModel(0.0, 0.0), mc);
                } else {
                    emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(interestSchedule, transactionDate);
                }

                // without recalculation the late repayment counts from the due date of its installment
                checkInterestBearingBalanceFrom(interestSchedule, LocalDate.of(2026, 4, 1), 500.0);
                Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
            }
        }

        @Test
        public void test_reAmortization_latePartialRepaymentOnSameDate_reducesInterestBearingBalance() {
            final LocalDate transactionDate = LocalDate.of(2026, 4, 12);
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
            payPrincipal(interestSchedule, 0, transactionDate, 100.0);

            reAmortize(interestSchedule, transactionDate);

            checkInterestBearingBalanceFrom(interestSchedule, LocalDate.of(2026, 4, 1), 600.0);
            checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 500.0);
            Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
            checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 500.0, 23.38);
        }

        @Test
        public void test_reAge_latePartialRepaymentOnSameDate_reducesInterestBearingBalance() {
            final LocalDate transactionDate = LocalDate.of(2026, 4, 12);
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
            payPrincipal(interestSchedule, 0, transactionDate, 100.0);

            reAge(interestSchedule, transactionDate, LocalDate.of(2026, 5, 1));

            checkInterestBearingBalanceFrom(interestSchedule, LocalDate.of(2026, 4, 1), 600.0);
            checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 500.0);
            Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
            checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 500.0, 23.38);
        }

        @Test
        public void test_reAmortizationAndReAge_twoOverdueInstallments_repaymentOnSameDate() {
            final LocalDate transactionDate = LocalDate.of(2026, 5, 12);
            for (final boolean reAge : List.of(false, true)) {
                // 200 repaid: the first installment in full, 42.43 of the principal of the second one
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                payPrincipal(interestSchedule, 0, transactionDate, 145.57);
                payInterest(interestSchedule, 0, transactionDate, 12.0);
                payPrincipal(interestSchedule, 1, transactionDate, 42.43);

                if (reAge) {
                    reAge(interestSchedule, transactionDate, LocalDate.of(2026, 6, 1));
                } else {
                    reAmortize(interestSchedule, transactionDate);
                }

                // 12.00 for April, 4.26 on 600 till 12 May, 3.46 on 412 till 25 May
                checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 412.0);
                // the re-age closes the period on 12 May, so its interest is rounded in two parts
                checkPayoff(interestSchedule, LocalDate.of(2026, 5, 25), 412.0, reAge ? 19.72 : 19.71);
            }
        }

        @Test
        public void test_reAmortizationAndReAge_onDueDate_latePartialRepaymentOnSameDate() {
            final LocalDate transactionDate = LocalDate.of(2026, 5, 1);
            for (final boolean reAge : List.of(false, true)) {
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                payPrincipal(interestSchedule, 0, transactionDate, 100.0);

                if (reAge) {
                    reAge(interestSchedule, transactionDate, LocalDate.of(2026, 6, 1));
                } else {
                    reAmortize(interestSchedule, transactionDate);
                }

                // 12.00 for March, 12.00 for April, 0.65 on 500 till 3 May
                checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 500.0);
                checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 500.0, 24.65);
            }
        }

        @Test
        public void test_reAmortizationAndReAge_onDueDate_partialRepaymentOfInstallmentDueOnThatDate() {
            final LocalDate transactionDate = LocalDate.of(2026, 4, 1);
            for (final boolean reAge : List.of(false, true)) {
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                payPrincipal(interestSchedule, 0, transactionDate, 100.0);

                if (reAge) {
                    reAge(interestSchedule, transactionDate, LocalDate.of(2026, 5, 1));
                } else {
                    reAmortize(interestSchedule, transactionDate);
                }

                // 12.00 for March, 10.00 on 500 for April, 0.65 on 500 till 3 May
                checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 500.0);
                checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 500.0, 22.65);
            }
        }

        @Test
        public void test_reAge_afterMaturity_latePartialRepaymentReducesInterestBearingBalance() {
            final LocalDate maturityDate = LocalDate.of(2026, 7, 1);
            final LocalDate transactionDate = LocalDate.of(2026, 7, 20);
            // 100 repaid on the first installment, or on the one due on the maturity date
            for (final int repaidPeriodIdx : List.of(0, 3)) {
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                payPrincipal(interestSchedule, repaidPeriodIdx, transactionDate, 100.0);

                reAge(interestSchedule, transactionDate, LocalDate.of(2026, 8, 1));

                // The model holds no date after maturity, so the repayment counts from the maturity date on: 4 x 12.00
                // moved from the closed periods and 10.00 on 500 for July
                checkInterestBearingBalanceFrom(interestSchedule, maturityDate, 500.0);
                Assertions.assertEquals(58.0, toDouble(interestSchedule.repaymentPeriods().get(4).getDueInterest()));
                Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
            }
        }

        @Test
        public void test_reAmortizationAndReAge_chargebackOnSameDate_bearsInterest() {
            final LocalDate transactionDate = LocalDate.of(2026, 4, 12);
            for (final boolean reAge : List.of(false, true)) {
                // 100 repaid in time, 50 of it charged back on the date of the re-amortization or re-age
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                payPrincipal(interestSchedule, 0, LocalDate.of(2026, 4, 1), 100.0);
                emiCalculator.recalculateModelOverdueAmountsTillDate(interestSchedule, transactionDate, false);
                emiCalculator.creditPrincipal(interestSchedule, transactionDate, toMoney(50.0));

                if (reAge) {
                    reAge(interestSchedule, transactionDate, LocalDate.of(2026, 5, 1));
                } else {
                    reAmortize(interestSchedule, transactionDate);
                }

                // 12.00 for March, 3.67 on 500 till 12 April, 6.97 on 550 till 1 May, 0.71 on 550 till 3 May
                checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 550.0);
                // the re-age closes the period on 12 April, so its interest is rounded in two parts
                checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 550.0, reAge ? 23.35 : 23.34);
            }
        }

        @Test
        public void test_reAmortizationAndReAge_onDueDate_chargebackOnSameDate_bearsInterestOnce() {
            final LocalDate transactionDate = LocalDate.of(2026, 4, 1);
            for (final boolean reAge : List.of(false, true)) {
                final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleOf600();
                payPrincipal(interestSchedule, 0, transactionDate, 100.0);
                emiCalculator.creditPrincipal(interestSchedule, transactionDate, toMoney(50.0));

                if (reAge) {
                    reAge(interestSchedule, transactionDate, LocalDate.of(2026, 5, 1));
                } else {
                    reAmortize(interestSchedule, transactionDate);
                }

                // 12.00 for March, 11.00 on 550 for April, 0.71 on 550 till 3 May
                checkInterestBearingBalanceFrom(interestSchedule, transactionDate, 550.0);
                checkPayoff(interestSchedule, LocalDate.of(2026, 5, 3), 550.0, 23.71);
            }
        }
    }

    @Nested
    public class ReAgeEqualAmortization {

        private ProgressiveLoanInterestScheduleModel generateSchedule() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);
            return interestSchedule;
        }

        @Test
        public void test_chargeBackOn2ndRP_ReAgeingOn1stRPsDueDate_EQUAL_AMORTIZATION_FULL_INTEREST() {
            ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule();

            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), Money.of(currency, BigDecimal.valueOf(17.43)));

            // No repayment no interest recalculation
            LocalDate reAgingStartDate = LocalDate.of(2024, 2, 1);
            LocalDate transactionDate = LocalDate.of(2024, 2, 1);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_chargeBackOn2ndRP_ReAgeingOn2stRPsDueDate_EQUAL_AMORTIZATION_FULL_INTEREST() {
            ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule();

            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), Money.of(currency, BigDecimal.valueOf(17.43)));

            // No repayment no interest recalculation
            LocalDate reAgingStartDate = LocalDate.of(2024, 3, 1);
            LocalDate transactionDate = LocalDate.of(2024, 3, 1);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_chargeBackOn2ndRP_ReAgeingDuring2stRP_EQUAL_AMORTIZATION_FULL_INTEREST() {
            ProgressiveLoanInterestScheduleModel interestSchedule = generateSchedule();

            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), Money.of(currency, BigDecimal.valueOf(17.43)));

            // No repayment no interest recalculation
            LocalDate reAgingStartDate = LocalDate.of(2024, 2, 10);
            LocalDate transactionDate = LocalDate.of(2024, 2, 10);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionInMiddleOfPeriod_EQUAL_AMORTIZATION_FULL_INTEREST_noTransactionTilDate_noInterestRecalc() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);

            // No repayment no interest recalculation
            LocalDate reAgingStartDate = LocalDate.of(2024, 4, 20);
            LocalDate transactionDate = LocalDate.of(2024, 4, 15);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionInMiddleOfPeriod_EQUAL_AMORTIZATION_FULL_INTEREST() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            // repay EMI on first period due date - next installment for 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));

            // repay 20 for last installment on first period due date -- ie MIR
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(2.57)));

            emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 4, 1),
                    emiCalculator
                            .getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 1))
                            .getDuePrincipal());

            emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 4, 15),
                    emiCalculator
                            .getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 1))
                            .getDuePrincipal().negated());

            LocalDate reAgingStartDate = LocalDate.of(2024, 4, 20);
            LocalDate transactionDate = LocalDate.of(2024, 4, 15);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_chargeback_transactionInMiddleOfPeriod_EQUAL_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.43)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(0.58)));

            // chargeback
            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 3, 15), Money.of(currency, BigDecimal.valueOf(16.43)));
            emiCalculator.creditInterest(interestSchedule, LocalDate.of(2024, 3, 15), Money.of(currency, BigDecimal.valueOf(0.58)));

            LocalDate transactionDate = LocalDate.of(2024, 3, 15);
            LocalDate reAgingStartDate = LocalDate.of(2024, 4, 1);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, transactionDate);

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_chargebackPartial_transactionInMiddleOfPeriod_EQUAL_EQUAL_AMORTIZATION_FULL_INTEREST() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(7.0);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.43)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(0.58)));

            // chargeback
            emiCalculator.creditPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), Money.of(currency, BigDecimal.valueOf(9.42)));
            emiCalculator.creditInterest(interestSchedule, LocalDate.of(2024, 2, 1), Money.of(currency, BigDecimal.valueOf(0.58)));

            LocalDate transactionDate = LocalDate.of(2024, 3, 15);
            LocalDate reAgingStartDate = LocalDate.of(2024, 4, 1);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionInMiddleOfPeriod_EQUAL_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            // repay EMI on first period due date - next installment for 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));

            // repay 20 for last installment on first period due date -- ie MIR
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(2.57)));

            emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 4, 1),
                    emiCalculator
                            .getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 1))
                            .getDuePrincipal());

            emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 4, 15),
                    emiCalculator
                            .getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 1))
                            .getDuePrincipal().negated());

            LocalDate transactionDate = LocalDate.of(2024, 4, 15);
            LocalDate reAgingStartDate = LocalDate.of(2024, 4, 20);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, transactionDate);

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionInMiddleOfPeriod_stringOnNextDueDate_EQUAL_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            // repay EMI on first period due date - next installment for 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));

            // repay 20 for last installment on first period due date -- ie MIR
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(2.57)));

            emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 4, 1),
                    emiCalculator
                            .getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 1))
                            .getDuePrincipal());

            emiCalculator.addBalanceCorrection(interestSchedule, LocalDate.of(2024, 4, 15),
                    emiCalculator
                            .getDueAmounts(interestSchedule, LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 1))
                            .getDuePrincipal().negated());

            LocalDate transactionDate = LocalDate.of(2024, 4, 15);
            LocalDate reAgingStartDate = LocalDate.of(2024, 5, 1);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, transactionDate);

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionOnMaturityDate_stringAfterMaturityDate_EQUAL_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            // repay EMI on first period due date - next installment for 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));

            // repay 20 for last installment on first period due date -- ie MIR
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(2.57)));

            LocalDate transactionDate = LocalDate.of(2024, 7, 1);
            LocalDate reAgingStartDate = LocalDate.of(2024, 7, 15);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, transactionDate);

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionAfterMaturityDate_EQUAL_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleWithLastInstallmentsRepaidEarly();

            LocalDate transactionDate = LocalDate.of(2024, 7, 10);
            LocalDate reAgingStartDate = LocalDate.of(2024, 7, 15);

            OutstandingDetails outstandingAmountsTillDate = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, transactionDate);

            LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST);

            // Update the existing model with re-aged periods
            emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

            OutstandingDetails outstandingAmountsTillDateAfterReage = emiCalculator.getOutstandingAmountsTillDate(interestSchedule,
                    interestSchedule.getMaturityDate());

            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingInterest().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingInterest().getAmount());
            Assertions.assertEquals(outstandingAmountsTillDate.getOutstandingPrincipal().getAmount(),
                    outstandingAmountsTillDateAfterReage.getOutstandingPrincipal().getAmount());

        }

        @Test
        public void test_transactionAfterMaturityDate_principalNotInModel_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            // Given: 10 principal outstanding on an additional installment only (a chargeback posted after maturity),
            // which the model does not hold
            final Money principalNotInModel = toMoney(10.0);

            // When
            final ProgressiveLoanInterestScheduleModel withoutIt = reAgeAfterMaturity(notInModel(0.0, 0.0));
            final ProgressiveLoanInterestScheduleModel interestSchedule = reAgeAfterMaturity(
                    new OutstandingDetails(principalNotInModel, Money.zero(currency)));

            // Then: the closed periods and the interest are the same as without it, the 6 re-aged periods amortize
            // the 10 on top of the principal of the model in equal parts
            Assertions.assertEquals(withoutIt.repaymentPeriods().size(), interestSchedule.repaymentPeriods().size());
            for (int i = 0; i < interestSchedule.repaymentPeriods().size(); i++) {
                final RepaymentPeriod expected = withoutIt.repaymentPeriods().get(i);
                final RepaymentPeriod actual = interestSchedule.repaymentPeriods().get(i);
                Assertions.assertEquals(toDouble(expected.getDueInterest()), toDouble(actual.getDueInterest()));
                if (actual.isReAged()) {
                    Assertions.assertEquals(toDouble(expected.getDuePrincipal()) + 10.0 / 6, toDouble(actual.getDuePrincipal()), 0.02);
                } else {
                    Assertions.assertEquals(toDouble(expected.getDuePrincipal()), toDouble(actual.getDuePrincipal()));
                }
            }
            Assertions.assertEquals(6, interestSchedule.repaymentPeriods().stream().filter(RepaymentPeriod::isReAged).count());
            Assertions.assertEquals(toDouble(sumOfReAgedDuePrincipal(withoutIt)) + 10.0,
                    toDouble(sumOfReAgedDuePrincipal(interestSchedule)), 0.001);
            Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
        }

        private Money sumOfReAgedDuePrincipal(final ProgressiveLoanInterestScheduleModel interestSchedule) {
            return interestSchedule.repaymentPeriods().stream().filter(RepaymentPeriod::isReAged).map(RepaymentPeriod::getDuePrincipal)
                    .reduce(Money.zero(currency), Money::plus);
        }

        @Test
        public void test_transactionAfterMaturityDate_interestNotInModel_EQUAL_AMORTIZATION_PAYABLE_INTEREST() {
            // Given: 10 principal and 3 interest outstanding on an additional installment only (a chargeback posted
            // after maturity), which the model does not hold

            // When
            final ProgressiveLoanInterestScheduleModel withoutIt = reAgeAfterMaturity(notInModel(10.0, 0.0));
            final ProgressiveLoanInterestScheduleModel interestSchedule = reAgeAfterMaturity(notInModel(10.0, 3.0));

            // Then: the principal is the same as without the interest, the 6 re-aged periods charge the 3 on top of
            // the interest of the model in equal parts, as credited interest
            Assertions.assertEquals(withoutIt.repaymentPeriods().size(), interestSchedule.repaymentPeriods().size());
            for (int i = 0; i < interestSchedule.repaymentPeriods().size(); i++) {
                final RepaymentPeriod expected = withoutIt.repaymentPeriods().get(i);
                final RepaymentPeriod actual = interestSchedule.repaymentPeriods().get(i);
                Assertions.assertEquals(toDouble(expected.getDuePrincipal()), toDouble(actual.getDuePrincipal()));
                if (actual.isReAged()) {
                    Assertions.assertEquals(toDouble(expected.getDueInterest()) + 0.5, toDouble(actual.getDueInterest()), 0.001);
                    // credited, so it is not accrued again
                    Assertions.assertEquals(0.5, toDouble(actual.getCreditedInterest()), 0.001);
                } else {
                    Assertions.assertEquals(toDouble(expected.getDueInterest()), toDouble(actual.getDueInterest()));
                }
            }
            Assertions.assertEquals(0.0, toDouble(interestSchedule.getLastRepaymentPeriod().getOutstandingLoanBalance()));
        }

        private ProgressiveLoanInterestScheduleModel reAgeAfterMaturity(final OutstandingDetails amountsNotInModel) {
            final ProgressiveLoanInterestScheduleModel interestSchedule = generateScheduleWithLastInstallmentsRepaidEarly();
            final LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1,
                    LocalDate.of(2024, 7, 15), 6, LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST);
            emiCalculator.reAgeEqualAmortization(interestSchedule, LocalDate.of(2024, 7, 10), reageParameter, Money.zero(currency),
                    new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), amountsNotInModel);
            return interestSchedule;
        }

        /**
         * 100 disbursed over 6 months, the first EMI paid on its due date and 37.43 paid on the same day, allocated to
         * the second installment and then to the last ones.
         */
        private ProgressiveLoanInterestScheduleModel generateScheduleWithLastInstallmentsRepaidEarly() {
            final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
            expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

            final BigDecimal interestRate = BigDecimal.valueOf(15.678);
            final Integer installmentAmountInMultiplesOf = null;

            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

            final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                    expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

            final Money disbursedAmount = toMoney(100.0);
            emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount);

            checkPeriod(interestSchedule, 0, 0, 17.43, 0.0, 0.0, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 0, 1, 17.43, 0.013315561644, 1.3315561644, 1.33, 16.1, 83.9);
            checkPeriod(interestSchedule, 1, 0, 17.43, 0.012456493151, 1.04509977537, 1.05, 16.38, 67.52);
            checkPeriod(interestSchedule, 2, 0, 17.43, 0.013315561644, 0.899066722202, 0.90, 16.53, 50.99);
            checkPeriod(interestSchedule, 3, 0, 17.43, 0.012886027397, 0.657058536972, 0.66, 16.77, 34.22);
            checkPeriod(interestSchedule, 4, 0, 17.43, 0.013315561644, 0.455658519458, 0.46, 16.97, 17.25);
            checkPeriod(interestSchedule, 5, 0, 17.47, 0.012886027397, 0.222283972598, 0.22, 17.25, 0.0);

            // repay EMI on first period due date
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(16.1)));
            emiCalculator.payInterest(interestSchedule, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(1.33)));

            // repay EMI on first period due date - next installment for 2nd period
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));

            // repay 20 for last installment on first period due date -- ie MIR
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(17.43)));
            emiCalculator.payPrincipal(interestSchedule, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 2, 1),
                    Money.of(currency, BigDecimal.valueOf(2.57)));

            return interestSchedule;
        }
    }

    @Nested
    public class EqualAmortizationValue {

        @Test
        public void test_AmortizationTotalIsLessThanInstallmentNumber() {
            EqualAmortizationValues actual = emiCalculator.calculateEqualAmortizationValues(Money.of(currency, BigDecimal.valueOf(0.04)), 6,
                    null, MonetaryCurrency.fromCurrencyData(currency));
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(0).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(1).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(2).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(3).doubleValue());
            Assertions.assertEquals(0.0, actual.calculateValueBigDecimal(4).doubleValue());
            Assertions.assertEquals(0.0, actual.calculateValueBigDecimal(5).doubleValue());

        }

        @Test
        public void test_AmortizationIsJustBiggerThanInstallmentNumber() {
            EqualAmortizationValues actual = emiCalculator.calculateEqualAmortizationValues(Money.of(currency, BigDecimal.valueOf(0.07)), 6,
                    null, MonetaryCurrency.fromCurrencyData(currency));
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(0).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(1).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(2).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(3).doubleValue());
            Assertions.assertEquals(0.01, actual.calculateValueBigDecimal(4).doubleValue());
            Assertions.assertEquals(0.02, actual.calculateValueBigDecimal(5).doubleValue());

        }

        @Test
        public void test_AmortizationNonEdgeCase() {
            EqualAmortizationValues actual = emiCalculator.calculateEqualAmortizationValues(Money.of(currency, BigDecimal.valueOf(0.59)), 6,
                    null, MonetaryCurrency.fromCurrencyData(currency));
            Assertions.assertEquals(0.1, actual.calculateValueBigDecimal(0).doubleValue());
            Assertions.assertEquals(0.1, actual.calculateValueBigDecimal(1).doubleValue());
            Assertions.assertEquals(0.1, actual.calculateValueBigDecimal(2).doubleValue());
            Assertions.assertEquals(0.1, actual.calculateValueBigDecimal(3).doubleValue());
            Assertions.assertEquals(0.1, actual.calculateValueBigDecimal(4).doubleValue());
            Assertions.assertEquals(0.09, actual.calculateValueBigDecimal(5).doubleValue());

        }
    }

    /**
     * The interest schedule model is generated without down payment and additional installments, so an installment of
     * either kind can never be resolved to a repayment period. Reaching getDueAmounts with such an installment is a
     * programming error and has to surface as a domain error naming the offending period, not as a bare
     * NoSuchElementException escaping to the API as an internal server error.
     */
    @Test
    public void test_getDueAmounts_periodStraddlingModelPeriodBoundary_throwsDomainException() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(7.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

        threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 4, 15));

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        // An additional installment left over from an earlier maturity date spans 2024-02-15 to 2024-04-15. No model
        // period starts on or before 2024-02-15 while also ending on or after 2024-04-15, so neither the exact match
        // nor the encompassing-period fallback of findRepaymentPeriodByFromAndDueDate can resolve it.
        final LocalDate periodFromDate = LocalDate.of(2024, 2, 15);
        final LocalDate periodDueDate = LocalDate.of(2024, 4, 15);

        final LoanTransactionProcessingException exception = Assertions.assertThrows(LoanTransactionProcessingException.class,
                () -> emiCalculator.getDueAmounts(interestSchedule, periodFromDate, periodDueDate, periodDueDate));

        Assertions.assertTrue(exception.getMessage().contains(periodFromDate.toString()), exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains(periodDueDate.toString()), exception.getMessage());
    }

    /**
     * Guards the invariant the payment allocation relies on: down payment and additional installments are filtered out
     * of the interest schedule model, hence they have no repayment period to be paid against.
     */
    @Test
    public void test_generateInstallmentInterestScheduleModel_excludesDownPaymentAndAdditionalInstallments() {
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);

        final LocalDate disbursementDate = LocalDate.of(2024, 1, 1);
        final List<RepaymentScheduleInstallmentData> installments = List.of(
                RepaymentScheduleInstallmentData.of(disbursementDate, disbursementDate, true, false, BigDecimal.ZERO, BigDecimal.ZERO),
                RepaymentScheduleInstallmentData.of(disbursementDate, disbursementDate.plusMonths(1), false, false, BigDecimal.ZERO,
                        BigDecimal.ZERO),
                RepaymentScheduleInstallmentData.of(disbursementDate.plusMonths(1), disbursementDate.plusMonths(2), false, false,
                        BigDecimal.ZERO, BigDecimal.ZERO),
                RepaymentScheduleInstallmentData.of(disbursementDate.plusMonths(2), disbursementDate.plusMonths(2).plusDays(15), false,
                        true, BigDecimal.ZERO, BigDecimal.ZERO));

        final ProgressiveLoanInterestScheduleModel model = emiCalculator.generateInstallmentInterestScheduleModel(installments,
                loanProductRelatedDetail, null, mc);

        Assertions.assertEquals(2, model.repaymentPeriods().size());
        Assertions.assertEquals(disbursementDate, model.repaymentPeriods().getFirst().getFromDate());
        Assertions.assertEquals(disbursementDate.plusMonths(2), model.getMaturityDate());
    }

    // utilities
    @SuppressWarnings("DirectInvocationOnMock") // Each test keeps its schedule settings on this mock
    private List<LoanScheduleModelRepaymentPeriod> generateExpectedRepaymentPeriods(LocalDate disbursementDate) {
        return switch (loanProductRelatedDetail.getRepaymentPeriodFrequencyType()) {
            case MONTHS -> expectedRepaymentsMonthly(disbursementDate, loanProductRelatedDetail.getNumberOfRepayments(),
                    loanProductRelatedDetail.getRepayEvery());
            case WEEKS -> expectedRepaymentWeeks(disbursementDate, loanProductRelatedDetail.getNumberOfRepayments(),
                    loanProductRelatedDetail.getRepayEvery());
            case DAYS -> expectedRepaymentDays(disbursementDate, loanProductRelatedDetail.getNumberOfRepayments(),
                    loanProductRelatedDetail.getRepayEvery());
            default -> throw new UnsupportedOperationException();
        };
    }

    List<LoanScheduleModelRepaymentPeriod> expectedRepaymentDays(final LocalDate disbursementDate, final int periods, final int length) {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>(periods);
        IntStream.range(0, periods).forEach(i -> expectedRepaymentPeriods
                .add(periodData(disbursementDate.plusDays((long) i * length), disbursementDate.plusDays((long) (i + 1) * length))));
        return expectedRepaymentPeriods;
    }

    List<LoanScheduleModelRepaymentPeriod> expectedRepaymentsMonthly(final LocalDate disbursementDate, final int periods,
            final int length) {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>(periods);
        IntStream.range(0, periods).forEach(i -> expectedRepaymentPeriods
                .add(periodData(disbursementDate.plusMonths((long) i * length), disbursementDate.plusMonths((long) (i + 1) * length))));
        return expectedRepaymentPeriods;
    }

    List<LoanScheduleModelRepaymentPeriod> expectedRepaymentWeeks(final LocalDate disbursementDate, final int periods, final int length) {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>(periods);
        IntStream.range(0, periods).forEach(i -> expectedRepaymentPeriods
                .add(periodData(disbursementDate.plusWeeks((long) i * length), disbursementDate.plusWeeks((long) (i + 1) * length))));
        return expectedRepaymentPeriods;
    }

    private static LoanScheduleModelRepaymentPeriod periodData(LocalDate fromDate, LocalDate dueDate) {
        return LoanScheduleModelRepaymentPeriod.repayment(0, fromDate, dueDate, null, null, null, null, null, null, false, mc);
    }

    @NonNull
    private static LoanRepaymentScheduleInstallment createPeriod(int periodId, LocalDate start, LocalDate end) {
        LoanRepaymentScheduleInstallment period = Mockito.mock(LoanRepaymentScheduleInstallment.class);
        Mockito.when(period.getInstallmentNumber()).thenReturn(periodId);
        Mockito.when(period.getFromDate()).thenReturn(start);
        Mockito.when(period.getDueDate()).thenReturn(end);

        return period;
    }

    private static void checkDailyInterest(final ProgressiveLoanInterestScheduleModel interestModel, final LocalDate repaymentPeriodDueDate,
            final LocalDate interestStartDay, final int dayOffset, final double dailyInterest, final double interest) {
        Money previousInterest = emiCalculator.getPeriodInterestTillDate(interestModel, interestStartDay, repaymentPeriodDueDate,
                interestStartDay.plusDays(dayOffset - 1), true, true);
        Money currentInterest = emiCalculator.getPeriodInterestTillDate(interestModel, interestStartDay, repaymentPeriodDueDate,
                interestStartDay.plusDays(dayOffset), true, true);
        Assertions.assertEquals(dailyInterest, toDouble(currentInterest.minus(previousInterest)));
        Assertions.assertEquals(interest, toDouble(currentInterest));
    }

    private static void checkEmi(final ProgressiveLoanInterestScheduleModel interestScheduleModel, final int repaymentIdx,
            final double emiValue) {
        Assertions.assertEquals(emiValue, toDouble(interestScheduleModel.repaymentPeriods().get(repaymentIdx).getEmi()));
    }

    private static void checkTotalInterestDue(final ProgressiveLoanInterestScheduleModel interestScheduleModel,
            final double totalInterestDue) {
        Assertions.assertEquals(totalInterestDue, toDouble(interestScheduleModel.getTotalDueInterest()));
    }

    private static void checkTotalInterest(final ProgressiveLoanInterestScheduleModel interestScheduleModel, final double totalInterestDue,
            final double totalInterestPaid) {
        Assertions.assertEquals(totalInterestDue, toDouble(interestScheduleModel.getTotalDueInterest()), 0.001,
                "Total interest due after the rate change");
        Assertions.assertEquals(totalInterestPaid, toDouble(interestScheduleModel.getTotalPaidInterest()), 0.001,
                "Total interest already paid after the rate change");
    }

    private static double sumMoney(final double... amounts) {
        BigDecimal total = BigDecimal.ZERO;
        for (final double amount : amounts) {
            total = total.add(new BigDecimal(Double.toString(amount)));
        }
        return total.setScale(2, RoundingMode.HALF_EVEN).doubleValue();
    }

    private static void checkPeriod(final ProgressiveLoanInterestScheduleModel interestScheduleModel, final int repaymentIdx,
            final int interestIdx, final double emiValue, final double rateFactor, final double interestDue, final double principalDue,
            final double remaingBalance) {
        checkPeriod(interestScheduleModel, repaymentIdx, interestIdx, emiValue, rateFactor, interestDue, interestDue, principalDue,
                remaingBalance);
    }

    private static void checkPeriod(final ProgressiveLoanInterestScheduleModel interestScheduleModel, final int repaymentIdx,
            final double emiValue, final double interestDueCumulated, final double principalDue, final double remainingBalance,
            final boolean fullyRepaid) {
        final RepaymentPeriod repaymentPeriod = interestScheduleModel.repaymentPeriods().get(repaymentIdx);

        Assertions.assertEquals(emiValue, toDouble(repaymentPeriod.getEmi()));
        Assertions.assertEquals(interestDueCumulated, toDouble(repaymentPeriod.getDueInterest()));
        Assertions.assertEquals(principalDue, toDouble(repaymentPeriod.getDuePrincipal()));
        Assertions.assertEquals(remainingBalance, toDouble(repaymentPeriod.getOutstandingLoanBalance()));
        Assertions.assertEquals(fullyRepaid, repaymentPeriod.isFullyPaid());
    }

    private static void checkPeriod(final ProgressiveLoanInterestScheduleModel interestScheduleModel, final int repaymentIdx,
            final LocalDate fromDate, final LocalDate dueDate, final double emiValue, final double interestDueCumulated,
            final double principalDue, final double remainingBalance, final boolean fullyRepaid) {
        final RepaymentPeriod repaymentPeriod = interestScheduleModel.repaymentPeriods().get(repaymentIdx);

        Assertions.assertEquals(fromDate, repaymentPeriod.getFromDate());
        Assertions.assertEquals(dueDate, repaymentPeriod.getDueDate());
        Assertions.assertEquals(emiValue, toDouble(repaymentPeriod.getEmi()));
        Assertions.assertEquals(interestDueCumulated, toDouble(repaymentPeriod.getDueInterest()));
        Assertions.assertEquals(principalDue, toDouble(repaymentPeriod.getDuePrincipal()));
        Assertions.assertEquals(remainingBalance, toDouble(repaymentPeriod.getOutstandingLoanBalance()));
        Assertions.assertEquals(fullyRepaid, repaymentPeriod.isFullyPaid());
    }

    private static void checkPeriod(final ProgressiveLoanInterestScheduleModel interestScheduleModel, final int repaymentIdx,
            final int interestIdx, final double emiValue, final double rateFactor, final double interestDue,
            final double interestDueCumulated, final double principalDue, final double remaingBalance) {
        Assertions.assertTrue(repaymentIdx < interestScheduleModel.repaymentPeriods().size(),
                repaymentIdx + "th repaymentPeriod is not found.");
        final RepaymentPeriod repaymentPeriod = interestScheduleModel.repaymentPeriods().get(repaymentIdx);
        Assertions.assertTrue(interestIdx < repaymentPeriod.getInterestPeriods().size(),
                repaymentIdx + "th repaymentPeriod's " + interestIdx + "th interest period is not found.");
        final InterestPeriod interestPeriod = repaymentPeriod.getInterestPeriods().get(interestIdx);

        Assertions.assertAll("Check period", () -> Assertions.assertEquals(emiValue, toDouble(repaymentPeriod.getEmi())),
                () -> Assertions.assertEquals(rateFactor, toDouble(applyMathContext(interestPeriod.getRateFactor()))),
                () -> Assertions.assertEquals(interestDue, toDouble(interestPeriod.getCalculatedDueInterest())),
                () -> Assertions.assertEquals(interestDueCumulated, toDouble(repaymentPeriod.getDueInterest())),
                () -> Assertions.assertEquals(principalDue, toDouble(repaymentPeriod.getDuePrincipal())),
                () -> Assertions.assertEquals(remaingBalance, toDouble(repaymentPeriod.getOutstandingLoanBalance())));
    }

    private static double toDouble(final Money value) {
        return value == null ? 0.0 : toDouble(value.getAmount());
    }

    private static double toDouble(final BigDecimal value) {
        return value == null ? 0.0 : value.doubleValue();
    }

    private static BigDecimal applyMathContext(final BigDecimal value) {
        return value.setScale(MoneyHelper.getMathContext().getPrecision(), MoneyHelper.getRoundingMode());
    }

    private static Money toMoney(final double value) {
        return Money.of(currency, BigDecimal.valueOf(value));
    }

    /**
     * Outstanding principal and interest that the model does not hold, for example a chargeback posted after maturity.
     */
    private static OutstandingDetails notInModel(final double principal, final double interest) {
        return new OutstandingDetails(toMoney(principal), toMoney(interest));
    }

    private static void verifyAllPeriods(final ProgressiveLoanInterestScheduleModel expectedModel,
            final ProgressiveLoanInterestScheduleModel actualModel) {
        for (int repInd = 0; repInd < expectedModel.repaymentPeriods().size(); repInd++) {
            RepaymentPeriod repaymentPeriod = expectedModel.repaymentPeriods().get(repInd);
            for (int interestPeriodIndex = 0; interestPeriodIndex < repaymentPeriod.getInterestPeriods().size(); interestPeriodIndex++) {
                final InterestPeriod interestPeriod = repaymentPeriod.getInterestPeriods().get(interestPeriodIndex);
                checkPeriod(actualModel, repInd, interestPeriodIndex, toDouble(repaymentPeriod.getEmi()),
                        toDouble(applyMathContext(interestPeriod.getRateFactor())), toDouble(interestPeriod.getCalculatedDueInterest()),
                        toDouble(repaymentPeriod.getDueInterest()), toDouble(repaymentPeriod.getDuePrincipal()),
                        toDouble(repaymentPeriod.getOutstandingLoanBalance()));
            }
        }
    }

    private ProgressiveLoanInterestScheduleModel copyJson(ProgressiveLoanInterestScheduleModel toCopy) {
        String json = interestScheduleModelService.toJson(toCopy);
        return interestScheduleModelService.fromJson(json, toCopy.loanProductRelatedDetail(), toCopy.mc(),
                toCopy.installmentAmountInMultiplesOf());
    }

    @Test
    public void test_principalGraceForProgressiveSchedule() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(7.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(2);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        checkPeriod(interestSchedule, 0, 0.58, 0.58, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 1, 0.58, 0.58, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 2, 25.37, 0.58, 24.79, 75.21, false);
        checkPeriod(interestSchedule, 3, 25.37, 0.44, 24.93, 50.28, false);
        checkPeriod(interestSchedule, 4, 25.37, 0.29, 25.08, 25.20, false);
        checkPeriod(interestSchedule, 5, 25.35, 0.15, 25.20, 0.0, false);
    }

    /**
     * Progressive declining-balance loan with N = 8 repayments and graceOnPrincipalPayment = N-2 = 6.
     *
     * <p>
     * Installments 1..6 are interest-only and the principal is amortized across the final two installments (7 and 8).
     * EMI equalization runs on those amortizing installments only, so the last two EMIs stay aligned.
     */
    @Test
    public void test_principalGrace_nMinus2_deferralWorks() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        // Installments 1..6 (index 0..5) are interest-only: 100 * 30% / 12 = 2.50 each, balance stays at 100.
        for (int idx = 0; idx <= 5; idx++) {
            checkPeriod(interestSchedule, idx, 2.5, 2.5, 0.0, 100.0, false);
        }

        // Principal is deferred out of the grace periods and repaid over the final two installments.
        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        Assertions.assertEquals(0.0, toDouble(repaymentPeriods.get(0).getDuePrincipal()));
        Assertions.assertTrue(toDouble(repaymentPeriods.get(6).getDuePrincipal()) > 0.0,
                "Installment 7 should carry principal when grace = N-2");
        Assertions.assertTrue(toDouble(repaymentPeriods.get(7).getDuePrincipal()) > 0.0,
                "Installment 8 should carry principal when grace = N-2");
        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must be scheduled");

        // Evening-out is given only the amortizing installments, so grace periods are not uncountable and do not
        // move the gate. The last two EMIs are the pair that gets equalized.
        final List<RepaymentPeriod> amortizingPeriods = repaymentPeriods.stream().filter(rp -> !rp.isPrincipalPaymentGrace()).toList();
        final EmiAdjustment emiAdjustment = emiCalculator.getEmiAdjustment(amortizingPeriods);
        Assertions.assertEquals(0, emiAdjustment.uncountablePeriods(),
                "Grace periods are left out of the evening-out list, so they are not uncountable");
        Assertions.assertEquals(2, amortizingPeriods.size(), "Grace = N-2 leaves two amortizing installments");
        Assertions.assertEquals(toDouble(repaymentPeriods.get(6).getEmi()), toDouble(repaymentPeriods.get(7).getEmi()), 0.05,
                "Last two EMIs should equalize when evening-out sees only the amortizing installments");
    }

    /**
     * Progressive declining-balance loan with N = 8 repayments and graceOnPrincipalPayment = N-1 = 7 produces a balloon
     * (bullet) schedule.
     *
     * <p>
     * Installments 1..7 are interest-only (principal 0, balance stays at 100) and installment 8 carries the full
     * principal.
     */
    @Test
    public void test_principalGrace_nMinus1_shouldProduceBulletLoan() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(7);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        // Installments 1..7 (index 0..6) must be interest-only: 100 * 30% / 12 = 2.50 each, balance stays at 100.
        checkPeriod(interestSchedule, 0, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 1, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 2, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 3, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 4, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 5, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 6, 2.5, 2.5, 0.0, 100.0, false);

        // Installment 8 (index 7) must carry the full principal as a single balloon payment.
        checkPeriod(interestSchedule, 7, 102.5, 2.5, 100.0, 0.0, false);

        // A lone amortizing period has nothing to equalize against, so the adjustment gate stays closed.
        Assertions.assertFalse(emiCalculator.getEmiAdjustment(interestSchedule.repaymentPeriods()).shouldBeAdjusted(),
                "Bullet schedules must not re-equalize the balloon back onto grace periods");
    }

    /**
     * Generic guard for the grace = N-1 bullet boundary using a longer term (N = 12, graceOnPrincipalPayment = 11).
     *
     * <p>
     * Installments 1..11 must be interest-only (100 * 30% / 12 = 2.50 each, balance stays at 100) and the final
     * installment (12) must carry the full principal as a single balloon payment. This protects the boundary fix
     * independently of the specific N = 8 reproduction.
     */
    @Test
    public void test_principalGrace_nMinus1_longerTerm_shouldProduceBulletLoan() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        LocalDate cursor = LocalDate.of(2024, 1, 1);
        for (int i = 0; i < 12; i++) {
            final LocalDate next = cursor.plusMonths(1);
            expectedRepaymentPeriods.add(periodData(cursor, next));
            cursor = next;
        }

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(12);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(11);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        // Installments 1..11 (index 0..10) must be interest-only.
        for (int idx = 0; idx <= 10; idx++) {
            checkPeriod(interestSchedule, idx, 2.5, 2.5, 0.0, 100.0, false);
        }

        // Installment 12 (index 11) must carry the full principal as a single balloon payment.
        checkPeriod(interestSchedule, 11, 102.5, 2.5, 100.0, 0.0, false);
    }

    /**
     * An existing N-1 balloon must stay a balloon after a mid-grace interest-rate change. The related suffix (p6/p7/p8)
     * is shorter than graceOnPrincipalPayment, so suffix-scoped marking would have flagged the balloon period itself.
     */
    @Test
    public void test_principalGrace_nMinus1_interestRateChangeDuringGrace_staysBullet() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceBulletSchedule();

        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 7, 1), BigDecimal.valueOf(24));

        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        for (int idx = 0; idx <= 6; idx++) {
            Assertions.assertTrue(repaymentPeriods.get(idx).isPrincipalPaymentGrace(),
                    "Period " + idx + " is in the loan grace window and must stay flagged");
            Assertions.assertEquals(0.0, toDouble(repaymentPeriods.get(idx).getDuePrincipal()), 0.01,
                    "Period " + idx + " must stay interest-only after the rate change");
            Assertions.assertEquals(100.0, toDouble(repaymentPeriods.get(idx).getOutstandingLoanBalance()), 0.01);
        }
        Assertions.assertFalse(repaymentPeriods.get(7).isPrincipalPaymentGrace(),
                "The balloon period must not be marked grace just because the suffix is shorter than the grace count");
        Assertions.assertEquals(100.0, toDouble(repaymentPeriods.get(7).getDuePrincipal()), 0.01,
                "The last installment must still carry the full principal");
        Assertions.assertEquals(0.0, toDouble(repaymentPeriods.get(7).getOutstandingLoanBalance()), 0.01);

        // Periods fully before the 30 June effective date keep the original 30% interest-only EMI.
        checkPeriod(interestSchedule, 0, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 1, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 2, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 3, 2.5, 2.5, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 4, 2.5, 2.5, 0.0, 100.0, false);
        // Periods fully after the change accrue at 24%: 100 * 0.24 / 12 = 2.00.
        checkPeriod(interestSchedule, 6, 2.0, 2.0, 0.0, 100.0, false);
        checkPeriod(interestSchedule, 7, 102.0, 2.0, 100.0, 0.0, false);

        Assertions.assertFalse(emiCalculator.getEmiAdjustment(repaymentPeriods).shouldBeAdjusted(),
                "A lone amortizing balloon period must not re-equalize onto grace periods");
        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must still be scheduled");
    }

    /**
     * Bullet loan, actual days over a 360-day year, rescheduled from 20% to 15% on 1 May 2026.
     *
     * <p>
     * Grace covers every repayment except the last, so each of those installments is interest only and the outstanding
     * principal stays 100,000. Interest due on a row must be the interest that row accrued:
     * {@code 100,000 × rate × actual days ÷ 360}, rounded half-even to the cent. The rate is still applied from the day
     * before the submitted date, so the repayment due 1 May covers 29 days at 20% and 30 April at 15%. The balloon
     * bills only its own accrual plus the 100,000 principal. Carrying unpaid interest onto the balloon fails this test.
     */
    @Test
    public void test_principalGrace_bullet_interestRateChange_billsPeriodAccrual() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = bulletSchedule();
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2026, 5, 1), BigDecimal.valueOf(15));

        double principal = 100_000.0;
        checkPeriod(interestSchedule, 0, accrued(principal, 0.20, 31), accrued(principal, 0.20, 31), 0.0, principal, false);
        checkPeriod(interestSchedule, 1, accrued(principal, 0.20, 28), accrued(principal, 0.20, 28), 0.0, principal, false);
        checkPeriod(interestSchedule, 2, accrued(principal, 0.20, 31), accrued(principal, 0.20, 31), 0.0, principal, false);
        // Submitted 1 May is still effective 30 April: 29 days at 20% and 1 day at 15%.
        final double aprilInterest = roundMoney(unroundedAccrual(principal, 0.20, 29) + unroundedAccrual(principal, 0.15, 1));
        checkPeriod(interestSchedule, 3, aprilInterest, aprilInterest, 0.0, principal, false);

        // 31, 30, 31, 31, 30, 31, 30, 31 days from 1 May through the 1 Jan balloon.
        final int[] daysAfterChange = { 31, 30, 31, 31, 30, 31, 30, 31 };
        for (int offset = 0; offset < daysAfterChange.length; offset++) {
            final int periodIdx = 4 + offset;
            final double interest = accrued(principal, 0.15, daysAfterChange[offset]);
            final RepaymentPeriod period = interestSchedule.repaymentPeriods().get(periodIdx);
            Assertions.assertEquals(interest, toDouble(period.getDueInterest()), 0.001, "Period due " + period.getDueDate()
                    + " must bill its accrual. The current cap leaves part of that interest unrecognized.");
            final boolean balloon = periodIdx == 11;
            checkPeriod(interestSchedule, periodIdx, balloon ? roundMoney(principal + interest) : interest, interest,
                    balloon ? principal : 0.0, balloon ? 0.0 : principal, false);
            Assertions.assertEquals(0.0, toDouble(interestSchedule.repaymentPeriods().get(periodIdx).getUnrecognizedInterest()), 0.001,
                    "Period " + periodIdx + " must bill its accrual, leaving nothing unrecognized");
        }
        double totalDue = sumMoney(accrued(principal, 0.20, 31), accrued(principal, 0.20, 28), accrued(principal, 0.20, 31), aprilInterest);
        for (final int days : daysAfterChange) {
            totalDue = sumMoney(totalDue, accrued(principal, 0.15, days));
        }
        checkTotalInterest(interestSchedule, totalDue, 0.0);
    }

    private static double accrued(final double principal, final double annualRate, final int days) {
        return roundMoney(unroundedAccrual(principal, annualRate, days));
    }

    private static double unroundedAccrual(final double principal, final double annualRate, final int days) {
        return principal * annualRate * days / 360.0;
    }

    private static double roundMoney(final double amount) {
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_EVEN).doubleValue();
    }

    /**
     * The paid floor on a grace row has to hold when that row's interest is already paid and a later rate change would
     * otherwise drop the installment below the amount collected.
     *
     * <p>
     * May (due 1 June) is paid in full at 20%. The rate then changes to 15% with effect 15 May, so that row is partly
     * at the old rate and partly at the new one and its accrual falls below what was paid. The installment stays at the
     * amount paid, the payment stays on that row, principal due stays 0, and every later grace row still bills only its
     * own 15% accrual.
     */
    @Test
    public void test_principalGrace_bullet_interestRateChange_paidGraceRow_keepsInstallmentAtAmountPaid() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = bulletSchedule();
        final double principal = 100_000.0;
        final RepaymentPeriod mayPeriod = interestSchedule.repaymentPeriods().get(4);
        final double mayInterestPaid = accrued(principal, 0.20, 31);
        Assertions.assertEquals(mayInterestPaid, toDouble(mayPeriod.getDueInterest()), 0.001);
        emiCalculator.payInterest(interestSchedule, mayPeriod.getFromDate(), mayPeriod.getDueDate(), LocalDate.of(2026, 5, 10),
                toMoney(mayInterestPaid));

        // Submitted 16 May is effective 15 May, inside the period due 1 June.
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2026, 5, 16), BigDecimal.valueOf(15));

        checkPeriod(interestSchedule, 0, accrued(principal, 0.20, 31), accrued(principal, 0.20, 31), 0.0, principal, false);
        checkPeriod(interestSchedule, 1, accrued(principal, 0.20, 28), accrued(principal, 0.20, 28), 0.0, principal, false);
        checkPeriod(interestSchedule, 2, accrued(principal, 0.20, 31), accrued(principal, 0.20, 31), 0.0, principal, false);
        checkPeriod(interestSchedule, 3, accrued(principal, 0.20, 30), accrued(principal, 0.20, 30), 0.0, principal, false);

        final RepaymentPeriod paidMay = interestSchedule.repaymentPeriods().get(4);
        Assertions.assertTrue(paidMay.isPrincipalPaymentGrace(), "The paid May row must stay principal grace");
        Assertions.assertEquals(mayInterestPaid, toDouble(paidMay.getEmi()), 0.001,
                "A rate cut must not drop the installment below interest already paid");
        Assertions.assertEquals(mayInterestPaid, toDouble(paidMay.getDueInterest()), 0.001);
        Assertions.assertEquals(mayInterestPaid, toDouble(paidMay.getPaidInterest()), 0.001, "The May payment must stay on May");
        Assertions.assertEquals(0.0, toDouble(paidMay.getDuePrincipal()), 0.001, "The paid grace row must not pick up principal");
        Assertions.assertEquals(principal, toDouble(paidMay.getOutstandingLoanBalance()), 0.01);
        Assertions.assertEquals(0.0, toDouble(paidMay.getUnrecognizedInterest()), 0.001);
        Assertions.assertTrue(paidMay.isFullyPaid());

        // 30, 31, 31, 30, 31, 30, 31 days from 1 June through the 1 January balloon, all at 15%.
        final int[] daysAfterMay = { 30, 31, 31, 30, 31, 30, 31 };
        for (int offset = 0; offset < daysAfterMay.length; offset++) {
            final int periodIdx = 5 + offset;
            final double interest = accrued(principal, 0.15, daysAfterMay[offset]);
            final RepaymentPeriod period = interestSchedule.repaymentPeriods().get(periodIdx);
            final boolean balloon = periodIdx == 11;
            checkPeriod(interestSchedule, periodIdx, balloon ? roundMoney(principal + interest) : interest, interest,
                    balloon ? principal : 0.0, balloon ? 0.0 : principal, false);
            Assertions.assertEquals(0.0, toDouble(period.getPaidInterest()), 0.001,
                    "Period " + periodIdx + " must not receive May's payment");
            Assertions.assertEquals(0.0, toDouble(period.getUnrecognizedInterest()), 0.001,
                    "Period " + periodIdx + " must bill its own accrual");
        }
        // May stays at the interest already collected, which is higher than the rewritten accrual.
        double totalDue = sumMoney(accrued(principal, 0.20, 31), accrued(principal, 0.20, 28), accrued(principal, 0.20, 31),
                accrued(principal, 0.20, 30), mayInterestPaid);
        for (final int days : daysAfterMay) {
            totalDue = sumMoney(totalDue, accrued(principal, 0.15, days));
        }
        checkTotalInterest(interestSchedule, totalDue, mayInterestPaid);
    }

    /**
     * Till-rest-frequency prepay parks outstanding interest on an already closed grace row. One hundred of January's
     * interest is still unpaid, so that is the leftover stored on the row due 1 June. The paid floor has to subtract
     * it: the installment becomes the amount paid minus that leftover, which is below both the amount paid and the
     * floor that ignores the leftover.
     */
    @Test
    public void test_principalGrace_bullet_interestRateChange_futureUnrecognizedInterest_lowersPaidFloor() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = bulletSchedule();
        final double principal = 100_000.0;
        final double leftover = 100.0;
        payPeriodInterest(interestSchedule, 0, roundMoney(accrued(principal, 0.20, 31) - leftover));
        payPeriodInterest(interestSchedule, 1, accrued(principal, 0.20, 28));
        payPeriodInterest(interestSchedule, 2, accrued(principal, 0.20, 31));
        payPeriodInterest(interestSchedule, 3, accrued(principal, 0.20, 30));
        final RepaymentPeriod mayPeriod = interestSchedule.repaymentPeriods().get(4);
        final double mayInterestPaid = accrued(principal, 0.20, 31);
        // An in-period prepay under "calculate till rest frequency" is applied as of the installment due date.
        payPeriodInterest(interestSchedule, 4, mayInterestPaid);
        Assertions.assertTrue(mayPeriod.isFullyPaid(), "The row due 1 June is closed before the prepay measures leftover interest");

        final OutstandingDetails outstandingTillDue = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, mayPeriod.getDueDate());
        Assertions.assertEquals(leftover, toDouble(outstandingTillDue.getOutstandingInterest()), 0.001);
        mayPeriod.setFutureUnrecognizedInterest(outstandingTillDue.getOutstandingInterest());
        final Money futureUnrecognizedInterest = mayPeriod.getFutureUnrecognizedInterest();

        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2026, 5, 16), BigDecimal.valueOf(15));

        final RepaymentPeriod paidMay = interestSchedule.repaymentPeriods().get(4);
        final Money paidFloor = paidFloor(paidMay, futureUnrecognizedInterest);
        final Money expectedEmi = paidMay.getCalculatedDueInterest().isGreaterThan(paidFloor) ? paidMay.getCalculatedDueInterest()
                : paidFloor;
        Assertions.assertEquals(toDouble(expectedEmi), toDouble(paidMay.getEmi()), 0.001);
        Assertions.assertEquals(roundMoney(mayInterestPaid - leftover), toDouble(paidMay.getEmi()), 0.001,
                "The installment must fall by the leftover. Ignoring it would leave the bill at the amount paid");
        Assertions.assertTrue(paidMay.isPrincipalPaymentGrace());
        Assertions.assertEquals(0.0, toDouble(paidMay.getDuePrincipal()), 0.001, "The leftover must not become principal due");
        Assertions.assertEquals(principal, toDouble(interestSchedule.repaymentPeriods().get(11).getDuePrincipal()), 0.01,
                "The balloon must still carry the full principal");
        final double scheduledPrincipal = interestSchedule.repaymentPeriods().stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal()))
                .sum();
        Assertions.assertEquals(principal, scheduledPrincipal, 0.01, "Principal must not be created or dropped");
        // January still bills its full accrual. The unpaid 100 is that row's outstanding interest, not a second charge
        // on May. May stays at the amount collected.
        final double januaryDue = accrued(principal, 0.20, 31);
        final int[] daysAfterMay = { 30, 31, 31, 30, 31, 30, 31 };
        double totalDue = sumMoney(januaryDue, accrued(principal, 0.20, 28), accrued(principal, 0.20, 31), accrued(principal, 0.20, 30),
                mayInterestPaid);
        for (final int days : daysAfterMay) {
            totalDue = sumMoney(totalDue, accrued(principal, 0.15, days));
        }
        final double totalPaid = sumMoney(roundMoney(januaryDue - leftover), accrued(principal, 0.20, 28), accrued(principal, 0.20, 31),
                accrued(principal, 0.20, 30), mayInterestPaid);
        checkTotalInterest(interestSchedule, totalDue, totalPaid);
    }

    /**
     * The same prepay with every earlier grace row still unpaid stores all of that outstanding interest on the closed
     * row. The leftover is larger than what was paid, so the floor drops to zero. The installment is this period's own
     * accrual, and the leftover stays beside it, so it does not become principal and the balloon keeps the 100,000.
     * Interest due on the row still includes the leftover, because calculated interest already does. That inclusion is
     * unchanged here.
     */
    @Test
    public void test_principalGrace_bullet_interestRateChange_futureUnrecognizedInterest_doesNotBecomePrincipal() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = bulletSchedule();
        final double principal = 100_000.0;
        final RepaymentPeriod mayPeriod = interestSchedule.repaymentPeriods().get(4);
        final double mayInterestPaid = accrued(principal, 0.20, 31);
        payPeriodInterest(interestSchedule, 4, mayInterestPaid);
        Assertions.assertTrue(mayPeriod.isFullyPaid());

        final OutstandingDetails outstandingTillDue = emiCalculator.getOutstandingAmountsTillDate(interestSchedule, mayPeriod.getDueDate());
        Assertions.assertEquals(6_666.67, toDouble(outstandingTillDue.getOutstandingInterest()), 0.001);
        mayPeriod.setFutureUnrecognizedInterest(outstandingTillDue.getOutstandingInterest());
        final Money futureUnrecognizedInterest = mayPeriod.getFutureUnrecognizedInterest();

        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2026, 5, 16), BigDecimal.valueOf(15));

        final RepaymentPeriod paidMay = interestSchedule.repaymentPeriods().get(4);
        final Money paidFloor = paidFloor(paidMay, futureUnrecognizedInterest);
        Assertions.assertTrue(paidFloor.isZero(), "The leftover is larger than the amount paid, so the floor is zero");
        // 1 May through 14 May stay at 20%; 15 May through 31 May are at 15%.
        final double mayAccrual = roundMoney(unroundedAccrual(principal, 0.20, 14) + unroundedAccrual(principal, 0.15, 17));
        Assertions.assertEquals(mayAccrual, toDouble(paidMay.getEmi()), 0.001,
                "The leftover stays beside the installment, so the installment is this period's own accrual");
        final double earlierInterest = sumMoney(accrued(principal, 0.20, 31), accrued(principal, 0.20, 28), accrued(principal, 0.20, 31),
                accrued(principal, 0.20, 30));
        final double mayDueInterest = sumMoney(mayAccrual, earlierInterest);
        // Known existing behaviour, not the charge this change intends: calculated interest already includes the
        // leftover, so this row's interest due includes January–April interest that those rows also bill.
        Assertions.assertEquals(mayDueInterest, toDouble(paidMay.getDueInterest()), 0.001,
                "Calculated interest still includes the leftover, so interest due on this row includes it too");
        Assertions.assertEquals(0.0, toDouble(paidMay.getUnrecognizedInterest()), 0.001,
                "The leftover is inside interest due, so it must not also spill onto the next repayment");
        Assertions.assertTrue(paidMay.isPrincipalPaymentGrace());
        Assertions.assertEquals(0.0, toDouble(paidMay.getDuePrincipal()), 0.001,
                "Future unrecognized interest must not be billed as principal on a grace row");
        Assertions.assertEquals(principal, toDouble(interestSchedule.repaymentPeriods().get(11).getDuePrincipal()), 0.01);
        final double scheduledPrincipal = interestSchedule.repaymentPeriods().stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal()))
                .sum();
        Assertions.assertEquals(principal, scheduledPrincipal, 0.01, "The balloon must not lose principal to the grace row");
        Assertions.assertEquals(mayInterestPaid, toDouble(interestSchedule.getTotalPaidInterest()), 0.001,
                "Cash collected is only the May payment");
    }

    private void payPeriodInterest(final ProgressiveLoanInterestScheduleModel interestSchedule, final int periodIndex,
            final double interest) {
        final RepaymentPeriod period = interestSchedule.repaymentPeriods().get(periodIndex);
        emiCalculator.payInterest(interestSchedule, period.getFromDate(), period.getDueDate(), period.getDueDate(), toMoney(interest));
    }

    private Money paidFloor(final RepaymentPeriod period, final Money futureUnrecognizedInterest) {
        final Money raw = period.getTotalPaidAmount().minus(period.getTotalCreditedAmount(), mc).minus(futureUnrecognizedInterest, mc);
        return raw.isLessThanZero() ? raw.zero() : raw;
    }

    private ProgressiveLoanInterestScheduleModel bulletSchedule() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        LocalDate cursor = LocalDate.of(2026, 1, 1);
        for (int i = 0; i < 12; i++) {
            final LocalDate next = cursor.plusMonths(1);
            expectedRepaymentPeriods.add(periodData(cursor, next));
            cursor = next;
        }
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(20.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(12);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(11);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);
        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 1), toMoney(100_000.0));
        return interestSchedule;
    }

    /**
     * Rate change whose related suffix is only the balloon installment (due 1 September). The last period must keep
     * amortizing; it must not be re-marked interest-only from min(grace, suffixSize).
     */
    @Test
    public void test_principalGrace_nMinus1_interestRateChangeOnBalloonPeriod_staysBullet() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceBulletSchedule();

        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 9, 1), BigDecimal.valueOf(24));

        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        for (int idx = 0; idx <= 6; idx++) {
            Assertions.assertTrue(repaymentPeriods.get(idx).isPrincipalPaymentGrace());
            checkPeriod(interestSchedule, idx, 2.5, 2.5, 0.0, 100.0, false);
        }
        Assertions.assertFalse(repaymentPeriods.get(7).isPrincipalPaymentGrace(),
                "The balloon period is outside the loan grace window and must keep amortizing");
        Assertions.assertEquals(100.0, toDouble(repaymentPeriods.get(7).getDuePrincipal()), 0.01);
        Assertions.assertEquals(0.0, toDouble(repaymentPeriods.get(7).getOutstandingLoanBalance()), 0.01);
        Assertions.assertTrue(toDouble(repaymentPeriods.get(7).getDueInterest()) > 0.0);
        Assertions.assertFalse(emiCalculator.getEmiAdjustment(repaymentPeriods).shouldBeAdjusted());
        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must still be scheduled");
    }

    /**
     * Mid-loan recalculation re-stamps principalPaymentGrace on the loan's grace window, not the related suffix. A
     * later disbursement must keep periods 1..grace flagged and must not mark suffix periods as interest-only.
     */
    @Test
    public void test_principalGrace_midLoanRecalc_marksLoanGraceWindowNotSuffix() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(3);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        final List<RepaymentPeriod> afterFirst = interestSchedule.repaymentPeriods();
        Assertions.assertTrue(afterFirst.get(0).isPrincipalPaymentGrace());
        Assertions.assertTrue(afterFirst.get(1).isPrincipalPaymentGrace());
        Assertions.assertTrue(afterFirst.get(2).isPrincipalPaymentGrace());
        Assertions.assertFalse(afterFirst.get(3).isPrincipalPaymentGrace());

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 4, 15), toMoney(50.0));

        final List<RepaymentPeriod> afterSecond = interestSchedule.repaymentPeriods();
        Assertions.assertTrue(afterSecond.get(0).isPrincipalPaymentGrace(),
                "Period 0 is in the loan grace window and must stay flagged after a mid-loan recalc");
        Assertions.assertTrue(afterSecond.get(1).isPrincipalPaymentGrace(),
                "Period 1 is in the loan grace window and must stay flagged after a mid-loan recalc");
        Assertions.assertTrue(afterSecond.get(2).isPrincipalPaymentGrace(),
                "Period 2 is in the loan grace window and must stay flagged after a mid-loan recalc");
        for (int idx = 3; idx <= 7; idx++) {
            Assertions.assertFalse(afterSecond.get(idx).isPrincipalPaymentGrace(),
                    "Period " + idx + " is outside the loan grace window and must not be marked from the suffix");
            Assertions.assertTrue(toDouble(afterSecond.get(idx).getDuePrincipal()) > 0.0,
                    "Period " + idx + " must keep amortizing after the second disbursement");
        }
    }

    /**
     * Recalculation whose related suffix is no longer than graceOnPrincipalPayment must not re-mark that suffix as
     * interest-only. N=8, grace=3, rate change on 1 July 2024 yields suffix p6/p7/p8; those periods must stay equal
     * installments and keep amortizing.
     */
    @Test
    public void test_principalGrace_interestRateChangeOnSuffixInsideGraceCount_doesNotBalloonTail() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceScheduleForReAmortProbe();

        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 7, 1), BigDecimal.valueOf(24));

        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        Assertions.assertTrue(repaymentPeriods.get(0).isPrincipalPaymentGrace());
        Assertions.assertTrue(repaymentPeriods.get(1).isPrincipalPaymentGrace());
        Assertions.assertTrue(repaymentPeriods.get(2).isPrincipalPaymentGrace());
        for (int idx = 3; idx <= 7; idx++) {
            Assertions.assertFalse(repaymentPeriods.get(idx).isPrincipalPaymentGrace(),
                    "Period " + idx + " is outside the loan grace window and must keep amortizing");
        }

        final double p6Emi = toDouble(repaymentPeriods.get(5).getEmi());
        Assertions.assertEquals(p6Emi, toDouble(repaymentPeriods.get(6).getEmi()), 0.05,
                "p7 EMI must stay aligned with p6 after the rate change");
        Assertions.assertEquals(p6Emi, toDouble(repaymentPeriods.get(7).getEmi()), 0.05,
                "p8 EMI must stay aligned with p6 after the rate change");
        Assertions.assertTrue(toDouble(repaymentPeriods.get(5).getDuePrincipal()) > 0.0, "p6 must keep amortizing principal");
        Assertions.assertTrue(toDouble(repaymentPeriods.get(6).getDuePrincipal()) > 0.0, "p7 must keep amortizing principal");
        Assertions.assertTrue(toDouble(repaymentPeriods.get(7).getDuePrincipal()) > 0.0, "p8 must keep amortizing principal");
        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must still be scheduled");
    }

    /**
     * Re-amortization overrides principal grace: flags are lifted and the remaining periods are equalized again.
     */
    @Test
    public void test_principalGrace_reAmortization_liftsFlagAndEqualizesEmi() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceScheduleForReAmortProbe();
        final List<RepaymentPeriod> before = interestSchedule.repaymentPeriods();
        Assertions.assertTrue(before.get(0).isPrincipalPaymentGrace());
        Assertions.assertTrue(before.get(1).isPrincipalPaymentGrace());
        Assertions.assertTrue(before.get(2).isPrincipalPaymentGrace());

        emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(interestSchedule, LocalDate.of(2024, 2, 15));

        assertPrincipalGraceLiftedAndFutureEmisEqualized(interestSchedule);
    }

    /**
     * Equal-interest-split re-amortization also lifts principal grace so equalization is not skipped.
     */
    @Test
    public void test_principalGrace_reAmortizationEqualInterestSplit_liftsFlagAndEqualizesEmi() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceScheduleForReAmortProbe();

        emiCalculator.updateModelRepaymentPeriodsDuringReAmortizationWithEqualInterestSplit(interestSchedule, LocalDate.of(2024, 2, 15));

        assertPrincipalGraceLiftedAndFutureEmisEqualized(interestSchedule);
    }

    /**
     * After re-amortization puts principal onto a former grace period, a later mid-loan recalc must not restamp
     * principalPaymentGrace on that period. The flag means interest-only, so it has to follow the money.
     *
     * <p>
     * Probe: N=8, grace=3, disburse 100 on 1 January, re-amortize on 15 February, change the rate on 1 April. Period 2
     * (due 1 March) sits before the rate-change slice, so the current engine flags it as grace while it still carries
     * principal.
     */
    @Test
    public void test_principalGrace_reAmortThenRateChange_flagFollowsZeroPrincipal() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceScheduleForReAmortProbe();

        emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(interestSchedule, LocalDate.of(2024, 2, 15));
        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 4, 1), BigDecimal.valueOf(24));

        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        final RepaymentPeriod period2 = repaymentPeriods.get(1);
        Assertions.assertTrue(toDouble(period2.getDuePrincipal()) > 0.0,
                "Period 2 must still carry principal after re-amortization; this test does not rewrite old money");
        Assertions.assertFalse(period2.isPrincipalPaymentGrace(),
                "Period 2 has principal, so it must not keep the principalPaymentGrace sticker");

        for (int idx = 0; idx < repaymentPeriods.size(); idx++) {
            final RepaymentPeriod period = repaymentPeriods.get(idx);
            if (period.isPrincipalPaymentGrace()) {
                Assertions.assertEquals(0.0, toDouble(period.getDuePrincipal()), 0.01,
                        "Period " + idx + " is flagged principalPaymentGrace but still has principal");
            }
        }
        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must still be scheduled");
    }

    /**
     * Re-amortization keeps precedence over principal grace through a later recalculation.
     *
     * <p>
     * N=8, 30% p.a., graceOnPrincipalPayment=3, disburse 100 on 1 January 2024, re-amortize on 15 February 2024, then
     * change the rate on 1 April 2024 (effective 31 March). The next recalculation must not stamp principalPaymentGrace
     * back on from the product grace setting. Periods still open after the re-amortization date keep principal, and
     * installments due after the rate change stay equal.
     */
    @Test
    public void test_principalGrace_reAmortizationThenRateChange_keepsGraceLifted() {
        final ProgressiveLoanInterestScheduleModel interestSchedule = generatePrincipalGraceScheduleForReAmortProbe();
        final LocalDate reAmortizationDate = LocalDate.of(2024, 2, 15);

        emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(interestSchedule, reAmortizationDate);
        assertPrincipalGraceLiftedAndFutureEmisEqualized(interestSchedule);

        emiCalculator.changeInterestRate(interestSchedule, LocalDate.of(2024, 4, 1), BigDecimal.valueOf(24));

        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        final String schedule = formatPrincipalGraceProbe(repaymentPeriods);

        Assertions.assertTrue(repaymentPeriods.stream().noneMatch(RepaymentPeriod::isPrincipalPaymentGrace),
                "A later rate change must not restore principalPaymentGrace after re-amortization\n" + schedule);
        for (final RepaymentPeriod period : repaymentPeriods) {
            if (!period.getDueDate().isAfter(reAmortizationDate)) {
                continue;
            }
            Assertions.assertTrue(toDouble(period.getDuePrincipal()) > 0.0,
                    "Period due " + period.getDueDate() + " was re-amortized and must keep principal\n" + schedule);
        }

        final List<RepaymentPeriod> periodsAfterRateChange = repaymentPeriods.stream()
                .filter(period -> period.getDueDate().isAfter(LocalDate.of(2024, 3, 31))).toList();
        Assertions.assertFalse(periodsAfterRateChange.isEmpty(), schedule);
        final double emiAfterRateChange = toDouble(periodsAfterRateChange.getFirst().getEmi());
        for (final RepaymentPeriod period : periodsAfterRateChange) {
            Assertions.assertEquals(emiAfterRateChange, toDouble(period.getEmi()), 0.05,
                    "Installments due after the rate change should stay equal once grace stays lifted\n" + schedule);
        }

        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(period -> toDouble(period.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must still be scheduled\n" + schedule);
    }

    private ProgressiveLoanInterestScheduleModel generatePrincipalGraceBulletSchedule() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(7);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));
        return interestSchedule;
    }

    private ProgressiveLoanInterestScheduleModel generatePrincipalGraceScheduleForReAmortProbe() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(3);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));
        return interestSchedule;
    }

    private static void assertPrincipalGraceLiftedAndFutureEmisEqualized(final ProgressiveLoanInterestScheduleModel interestSchedule) {
        final LocalDate transactionDate = LocalDate.of(2024, 2, 15);
        final List<RepaymentPeriod> repaymentPeriods = interestSchedule.repaymentPeriods();
        Assertions.assertTrue(repaymentPeriods.stream().noneMatch(RepaymentPeriod::isPrincipalPaymentGrace),
                "Re-amortization must lift principalPaymentGrace so equalization is not skipped");

        final List<RepaymentPeriod> futurePeriods = repaymentPeriods.stream().filter(rp -> rp.getDueDate().isAfter(transactionDate))
                .toList();
        Assertions.assertFalse(futurePeriods.isEmpty());
        final double firstFutureEmi = toDouble(futurePeriods.getFirst().getEmi());
        for (final RepaymentPeriod futurePeriod : futurePeriods) {
            Assertions.assertEquals(firstFutureEmi, toDouble(futurePeriod.getEmi()), 0.05,
                    "Re-amortized remaining periods should be equal-installment after grace flags are lifted");
        }
        final double totalPrincipal = repaymentPeriods.stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
        Assertions.assertEquals(100.0, totalPrincipal, 0.01, "All principal must still be scheduled");
    }

    private static String formatPrincipalGraceProbe(final List<RepaymentPeriod> repaymentPeriods) {
        final StringBuilder schedule = new StringBuilder();
        for (int idx = 0; idx < repaymentPeriods.size(); idx++) {
            final RepaymentPeriod period = repaymentPeriods.get(idx);
            if (idx > 0) {
                schedule.append('\n');
            }
            schedule.append("p").append(idx + 1).append(" due=").append(period.getDueDate()).append(" grace=")
                    .append(period.isPrincipalPaymentGrace()).append(" emi=").append(toDouble(period.getEmi())).append(" principal=")
                    .append(toDouble(period.getDuePrincipal()));
        }
        return schedule.toString();
    }

    /**
     * Overpaid installments must not make evening-out easier. Six of eight installments are overpaid, and the last two
     * differ by 0.02. Half of all eight is 4, and 0.02 is too small to clear that bar. Half of the two that were not
     * overpaid is 1, which the current gate uses, so this fails until overpayments stop lowering the bar.
     */
    @Test
    public void test_shouldBeAdjusted_overpaidPeriodsDoNotLowerTheGate() {
        final List<RepaymentPeriod> periods = generateEightPeriodSchedule(0).repaymentPeriods();
        setLastTwoEmis(periods, 10.00, 10.02);
        overpay(periods, 6);

        final EmiAdjustment adjustment = emiCalculator.getEmiAdjustment(periods);
        Assertions.assertEquals(6, adjustment.uncountablePeriods(), "Overpaid installments stay out of the split");
        Assertions.assertFalse(adjustment.shouldBeAdjusted(),
                "A 0.02 gap across eight installments must not be evened out just because six were overpaid");
    }

    /**
     * Overpaid installments must not switch evening-out off. Seven of eight are overpaid, so the current gate sees one
     * payment left and refuses to even out. The last two still differ by 1.00, which is enough when all eight count.
     */
    @Test
    public void test_shouldBeAdjusted_manyOverpaymentsDoNotCloseTheGate() {
        final List<RepaymentPeriod> periods = generateEightPeriodSchedule(0).repaymentPeriods();
        setLastTwoEmis(periods, 10.00, 11.00);
        overpay(periods, 7);

        final EmiAdjustment adjustment = emiCalculator.getEmiAdjustment(periods);
        Assertions.assertEquals(7, adjustment.uncountablePeriods(), "Overpaid installments stay out of the split");
        Assertions.assertTrue(adjustment.shouldBeAdjusted(),
                "Evening-out must still be considered when overpayments leave fewer than two payments");
    }

    /**
     * Grace installments are left out of the evening-out list. They do not lower the gate and they are not uncountable.
     * Six of eight are grace, and the last two differ by 0.02: too small across all eight, large enough across the two
     * amortizing payments.
     */
    @Test
    public void test_shouldBeAdjusted_gracePeriodsAreExcludedBeforeTheGate() {
        final List<RepaymentPeriod> periods = generateEightPeriodSchedule(6).repaymentPeriods();
        setLastTwoEmis(periods, 10.00, 10.02);

        final EmiAdjustment fullSchedule = emiCalculator.getEmiAdjustment(periods);
        Assertions.assertEquals(0, fullSchedule.uncountablePeriods(), "Grace installments are not uncountable");
        Assertions.assertFalse(fullSchedule.shouldBeAdjusted(),
                "A 0.02 gap across all eight installments must not be evened out; grace does not lower the gate");

        final List<RepaymentPeriod> amortizingPeriods = periods.stream().filter(rp -> !rp.isPrincipalPaymentGrace()).toList();
        final EmiAdjustment amortizing = emiCalculator.getEmiAdjustment(amortizingPeriods);
        Assertions.assertEquals(0, amortizing.uncountablePeriods());
        Assertions.assertTrue(amortizing.shouldBeAdjusted(),
                "A 0.02 gap must still be evened out across the two payments that are not grace");
    }

    private ProgressiveLoanInterestScheduleModel generateEightPeriodSchedule(final int graceOnPrincipalPayment) {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 8, 1), LocalDate.of(2024, 9, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(30.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(8);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(graceOnPrincipalPayment);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(0);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));
        return interestSchedule;
    }

    private static void setLastTwoEmis(final List<RepaymentPeriod> periods, final double penultimateEmi, final double lastEmi) {
        final RepaymentPeriod penultimate = periods.get(periods.size() - 2);
        final RepaymentPeriod last = periods.get(periods.size() - 1);
        penultimate.setEmi(toMoney(penultimateEmi));
        penultimate.setOriginalEmi(toMoney(penultimateEmi));
        last.setEmi(toMoney(lastEmi));
        last.setOriginalEmi(toMoney(lastEmi));
    }

    private static void overpay(final List<RepaymentPeriod> periods, final int count) {
        for (int idx = 0; idx < count; idx++) {
            periods.get(idx).addPaidPrincipalAmount(toMoney(20.0));
        }
    }

    /**
     * Principal grace and interest-payment grace together. The first two rows defer their interest and must not bill it
     * as principal. The third row is still principal grace, so it bills that deferred interest once and still takes no
     * principal.
     */
    @Test
    public void test_principalGraceAndInterestGrace_interestGraceRowsHaveNoPrincipalDue() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(7.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(3);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(2);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));

        for (int idx = 0; idx < 2; idx++) {
            final RepaymentPeriod period = interestSchedule.repaymentPeriods().get(idx);
            Assertions.assertTrue(period.isInterestPaymentGrace(), "Period " + idx + " is inside interest-payment grace");
            Assertions.assertTrue(period.isPrincipalPaymentGrace(), "Period " + idx + " is inside principal grace");
            Assertions.assertEquals(0.0, toDouble(period.getEmi()), 0.001,
                    "Period " + idx + " defers its interest, so the installment is 0");
            Assertions.assertEquals(0.0, toDouble(period.getDueInterest()), 0.001);
            Assertions.assertEquals(0.0, toDouble(period.getDuePrincipal()), 0.001,
                    "Deferred interest must not be billed as principal on an interest-grace row");
            Assertions.assertEquals(100.0, toDouble(period.getOutstandingLoanBalance()), 0.01);
        }

        final RepaymentPeriod firstRowAfterInterestGrace = interestSchedule.repaymentPeriods().get(2);
        Assertions.assertFalse(firstRowAfterInterestGrace.isInterestPaymentGrace());
        Assertions.assertTrue(firstRowAfterInterestGrace.isPrincipalPaymentGrace());
        Assertions.assertEquals(0.0, toDouble(firstRowAfterInterestGrace.getDuePrincipal()), 0.001,
                "The row after interest grace is still principal grace");
        Assertions.assertEquals(0.0, toDouble(firstRowAfterInterestGrace.getUnrecognizedInterest()), 0.001,
                "The deferred interest is billed on this row, not pushed on again");
        final double ownAccrual = firstRowAfterInterestGrace.getInterestPeriods().stream().map(InterestPeriod::getCalculatedDueInterest)
                .reduce(BigDecimal.ZERO, BigDecimal::add).doubleValue();
        Assertions.assertTrue(toDouble(firstRowAfterInterestGrace.getDueInterest()) > ownAccrual,
                "This row bills the interest deferred from the interest-grace rows as well as its own accrual");
        Assertions.assertEquals(toDouble(firstRowAfterInterestGrace.getCalculatedDueInterest()),
                toDouble(firstRowAfterInterestGrace.getDueInterest()), 0.001);

        final double scheduledPrincipal = interestSchedule.repaymentPeriods().stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal()))
                .sum();
        Assertions.assertEquals(100.0, scheduledPrincipal, 0.01, "Principal grace must not create or drop principal");
    }

    @Test
    public void test_interestGraceForProgressiveSchedule() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(7.0));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.getGraceOnPrincipalPayment()).thenReturn(0);
        Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(2);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), toMoney(100.0));
        checkPeriod(interestSchedule, 0, 17.01, 0.0, 17.01, 82.99, false);
        checkPeriod(interestSchedule, 1, 17.01, 0.0, 17.01, 65.98, false);
        checkPeriod(interestSchedule, 2, 17.01, 1.44, 15.57, 50.41, false);
        checkPeriod(interestSchedule, 3, 17.01, 0.29, 16.72, 33.69, false);
        checkPeriod(interestSchedule, 4, 17.01, 0.20, 16.81, 16.88, false);
        checkPeriod(interestSchedule, 5, 16.98, 0.10, 16.88, 0.0, false);
    }

    @Test
    public void test_fullTermTranche_disbursedAmt200_2ndOnDueDate_dayInYears360_daysInMonth30_repayEvery1Month() {
        // Create 7 periods (6 original + 1 extension for second tranche)
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();

        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        final Integer installmentAmountInMultiplesOf = null;

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        // Enable full term tranche feature
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator.generatePeriodInterestScheduleModel(
                expectedRepaymentPeriods, loanProductRelatedDetail, installmentAmountInMultiplesOf, mc);

        // First disbursement: 100 on Jan 1 -> should set EMI ~17.13 on periods 0-5
        final Money disbursedAmount1 = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 1, 1), disbursedAmount1);

        // Check EMI after first disbursement - periods 0-5 should have ~17.13
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(0).getEmi()), 0.01,
                "Period 0 EMI after first disbursement");
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(1).getEmi()), 0.01,
                "Period 1 EMI after first disbursement");
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(2).getEmi()), 0.01,
                "Period 2 EMI after first disbursement");
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(3).getEmi()), 0.01,
                "Period 3 EMI after first disbursement");
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(4).getEmi()), 0.01,
                "Period 4 EMI after first disbursement");
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(5).getEmi()), 0.01,
                "Period 5 EMI after first disbursement");
        Assertions.assertEquals(0.0, toDouble(interestSchedule.repaymentPeriods().get(6).getEmi()), 0.01,
                "Period 6 EMI after first disbursement (should be 0)");

        // Second disbursement: 100 on Feb 1 -> should ADD EMI ~17.13 to periods 1-6
        final Money disbursedAmount2 = toMoney(100.0);
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2024, 2, 1), disbursedAmount2);

        // Verify EMI values:
        // Period 0: EMI = 17.13 (only first tranche)
        // Periods 1-5: EMI = 34.26 (both tranches)
        // Period 6: EMI = 17.13 (only second tranche)
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(0).getEmi()), 0.01,
                "Period 0 EMI (single tranche)");
        Assertions.assertEquals(34.26, toDouble(interestSchedule.repaymentPeriods().get(1).getEmi()), 0.01, "Period 1 EMI (aggregated)");
        Assertions.assertEquals(34.26, toDouble(interestSchedule.repaymentPeriods().get(2).getEmi()), 0.01, "Period 2 EMI (aggregated)");
        Assertions.assertEquals(34.26, toDouble(interestSchedule.repaymentPeriods().get(3).getEmi()), 0.01, "Period 3 EMI (aggregated)");
        Assertions.assertEquals(34.26, toDouble(interestSchedule.repaymentPeriods().get(4).getEmi()), 0.01, "Period 4 EMI (aggregated)");
        Assertions.assertEquals(34.26, toDouble(interestSchedule.repaymentPeriods().get(5).getEmi()), 0.01, "Period 5 EMI (aggregated)");
        Assertions.assertEquals(17.13, toDouble(interestSchedule.repaymentPeriods().get(6).getEmi()), 0.01,
                "Period 6 EMI (single tranche)");
    }

    /**
     * Several installment snapshots can resolve to the same model period. Principal and interest must be accumulated
     * independently, and amounts from different periods must remain separate. The model intentionally starts with zero
     * EMI amounts: the nonzero paid amounts then trigger alignment without introducing disbursement and interest
     * calculation into this focused regression test. This fixture does not represent a complete loan lifecycle.
     */
    @Test
    public void test_shouldAccumulatePaidAmountsByPeriod() {
        // Arrange: one calendar period per month.
        RepaymentScheduleInstallmentData jan = installmentJan(BigDecimal.ZERO, BigDecimal.ZERO);
        RepaymentScheduleInstallmentData feb = installmentFeb(BigDecimal.ZERO, BigDecimal.ZERO);
        RepaymentScheduleInstallmentData mar = installmentMar(BigDecimal.ZERO, BigDecimal.ZERO);
        List<RepaymentScheduleInstallmentData> installments = List.of(jan, feb, mar);

        // January: paid principal = 85.00; paid interest = 8.00.
        RepaymentScheduleInstallmentData jan1 = installmentJan(new BigDecimal("20.00"), new BigDecimal("2.00"));
        RepaymentScheduleInstallmentData jan2 = installmentJan(new BigDecimal("50.00"), new BigDecimal("5.00"));
        RepaymentScheduleInstallmentData jan3 = installmentJan(new BigDecimal("15.00"), new BigDecimal("1.00"));

        // February: paid principal = 70.00; paid interest = 7.00.
        RepaymentScheduleInstallmentData feb1 = installmentFeb(new BigDecimal("30.00"), new BigDecimal("3.00"));
        RepaymentScheduleInstallmentData feb2 = installmentFeb(new BigDecimal("25.00"), new BigDecimal("2.50"));
        RepaymentScheduleInstallmentData feb3 = installmentFeb(new BigDecimal("15.00"), new BigDecimal("1.50"));

        // March: paid principal = 100.00; paid interest = 10.00.
        RepaymentScheduleInstallmentData mar1 = installmentMar(new BigDecimal("45.00"), new BigDecimal("4.50"));
        RepaymentScheduleInstallmentData mar2 = installmentMar(new BigDecimal("35.00"), new BigDecimal("3.50"));
        RepaymentScheduleInstallmentData mar3 = installmentMar(new BigDecimal("20.00"), new BigDecimal("2.00"));
        List<RepaymentScheduleInstallmentData> payments = List.of(jan1, jan2, jan3, feb1, feb2, feb3, mar1, mar2, mar3);

        // Reuse the calculator, currency, math context and loan product configured by this test class.
        ProgressiveLoanInterestScheduleModel scheduleModel = emiCalculator.generateInstallmentInterestScheduleModel(installments,
                loanProductRelatedDetail, null, mc);
        LocalDate tillDate = LocalDate.of(2000, 1, 3);

        // Act
        emiCalculator.alignPeriodsWithPaidAmounts(scheduleModel, payments, tillDate);

        // Assert
        List<RepaymentPeriod> repaymentPeriods = List.copyOf(scheduleModel.repaymentPeriods());
        Assertions.assertEquals(3, repaymentPeriods.size(), "The calendar must contain one period per month");

        // January
        Assertions.assertEquals(0, new BigDecimal("85.00").compareTo(repaymentPeriods.get(0).getPaidPrincipal().getAmount()),
                "January paid principal");
        Assertions.assertEquals(0, new BigDecimal("8.00").compareTo(repaymentPeriods.get(0).getPaidInterest().getAmount()),
                "January paid interest");
        // February
        Assertions.assertEquals(0, new BigDecimal("70.00").compareTo(repaymentPeriods.get(1).getPaidPrincipal().getAmount()),
                "February paid principal");
        Assertions.assertEquals(0, new BigDecimal("7.00").compareTo(repaymentPeriods.get(1).getPaidInterest().getAmount()),
                "February paid interest");
        // March
        Assertions.assertEquals(0, new BigDecimal("100.00").compareTo(repaymentPeriods.get(2).getPaidPrincipal().getAmount()),
                "March paid principal");
        Assertions.assertEquals(0, new BigDecimal("10.00").compareTo(repaymentPeriods.get(2).getPaidInterest().getAmount()),
                "March paid interest");
    }

    private static RepaymentScheduleInstallmentData installmentJan(BigDecimal principal, BigDecimal interest) {
        return RepaymentScheduleInstallmentData.of(LocalDate.of(2000, 1, 1), LocalDate.of(2000, 2, 1), false, false, principal, interest);
    }

    private static RepaymentScheduleInstallmentData installmentFeb(BigDecimal principal, BigDecimal interest) {
        return RepaymentScheduleInstallmentData.of(LocalDate.of(2000, 2, 1), LocalDate.of(2000, 3, 1), false, false, principal, interest);
    }

    private static RepaymentScheduleInstallmentData installmentMar(BigDecimal principal, BigDecimal interest) {
        return RepaymentScheduleInstallmentData.of(LocalDate.of(2000, 3, 1), LocalDate.of(2000, 4, 1), false, false, principal, interest);
    }

    @Test
    public void test_disbursementAfterLastPeriodFullyPaid_zeroInterest_keepsPeriodsAbovePaidAmounts() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        final LocalDate firstFromDate = LocalDate.of(2025, 11, 5);
        final LocalDate firstDueDate = LocalDate.of(2025, 11, 21);
        final LocalDate secondDueDate = LocalDate.of(2025, 12, 7);
        final LocalDate thirdDueDate = LocalDate.of(2025, 12, 23);
        expectedRepaymentPeriods.add(periodData(firstFromDate, firstDueDate));
        expectedRepaymentPeriods.add(periodData(firstDueDate, secondDueDate));
        expectedRepaymentPeriods.add(periodData(secondDueDate, thirdDueDate));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.ZERO);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.DAYS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(16);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        // Two tranches, disbursed on the same day, leave 70.15 to amortize: 23.38 / 23.38 / 23.39
        emiCalculator.addDisbursement(interestSchedule, firstFromDate, toMoney(70.15));

        Assertions.assertEquals(23.38, toDouble(interestSchedule.repaymentPeriods().get(0).getEmi()), 0.001);
        Assertions.assertEquals(23.38, toDouble(interestSchedule.repaymentPeriods().get(1).getEmi()), 0.001);
        Assertions.assertEquals(23.39, toDouble(interestSchedule.repaymentPeriods().get(2).getEmi()), 0.001);

        // A refund allocated to the last installment pays it in full and part of the previous one. Loans without
        // interest recalculation report their payments only on the installments, so this is all the model can know.
        final List<RepaymentScheduleInstallmentData> installments = List.of(//
                RepaymentScheduleInstallmentData.of(firstFromDate, firstDueDate, false, false, BigDecimal.ZERO, BigDecimal.ZERO), //
                RepaymentScheduleInstallmentData.of(firstDueDate, secondDueDate, false, false, BigDecimal.valueOf(9.52), BigDecimal.ZERO), //
                RepaymentScheduleInstallmentData.of(secondDueDate, thirdDueDate, false, false, BigDecimal.valueOf(23.39), BigDecimal.ZERO));

        // Nothing is out of line yet, so the model has to be left untouched
        emiCalculator.alignPeriodsWithPaidAmounts(interestSchedule, installments, firstFromDate);
        Assertions.assertEquals(0.0, toDouble(interestSchedule.repaymentPeriods().get(2).getPaidPrincipal()), 0.001,
                "An aligning which corrects nothing must not take over the paid amounts");
        Assertions.assertEquals(23.38, toDouble(interestSchedule.repaymentPeriods().get(0).getEmi()), 0.001,
                "An aligning which corrects nothing must not change the EMI amounts");
        Assertions.assertEquals(23.38, toDouble(interestSchedule.repaymentPeriods().get(1).getEmi()), 0.001,
                "An aligning which corrects nothing must not change the EMI amounts");
        Assertions.assertEquals(23.39, toDouble(interestSchedule.repaymentPeriods().get(2).getEmi()), 0.001,
                "An aligning which corrects nothing must not change the EMI amounts");

        // Amortizing 70.16 over 3 periods rounds the EMI up to 23.39, so a cent has to be taken off somewhere. It must
        // not be taken off the last period, which has 23.39 paid on it already.
        final LocalDate secondDisbursementDate = LocalDate.of(2025, 11, 10);
        emiCalculator.addDisbursement(interestSchedule, secondDisbursementDate, toMoney(0.01));
        emiCalculator.alignPeriodsWithPaidAmounts(interestSchedule, installments, secondDisbursementDate);

        // The EMI is the amount which ends up on the installment, so that is what must not fall below the paid amount.
        // getDuePrincipal() would not show a violation, it is floored at the paid principal by definition.
        for (RepaymentPeriod repaymentPeriod : interestSchedule.repaymentPeriods()) {
            Assertions.assertTrue(!repaymentPeriod.getEmi().isLessThan(repaymentPeriod.getTotalPaidAmount()),
                    "Period %s has a smaller EMI (%s) than what has been paid on it (%s)".formatted(repaymentPeriod.getDueDate(),
                            repaymentPeriod.getEmi(), repaymentPeriod.getTotalPaidAmount()));
        }
        Assertions.assertEquals(23.39, toDouble(interestSchedule.repaymentPeriods().get(0).getEmi()), 0.001, "Period 1 EMI");
        Assertions.assertEquals(23.38, toDouble(interestSchedule.repaymentPeriods().get(1).getEmi()), 0.001,
                "The cent has to be taken off the period which still has room for it");
        Assertions.assertEquals(23.39, toDouble(interestSchedule.repaymentPeriods().get(2).getEmi()), 0.001,
                "The fully paid last period must keep its EMI");
        Assertions.assertEquals(70.16, toDouble(interestSchedule.getTotalDuePrincipal()), 0.001,
                "The amortized principal must stay equal to the disbursed amount");
    }

    @Test
    public void getPeriodInterestTillDateThrowsLoanTransactionProcessingExceptionForAdditionalInstallment() {
        // given
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(12));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(false);

        LocalDate start = LocalDate.of(2024, 1, 1);
        // Normal installment 1: Jan 1 - Feb 1
        RepaymentScheduleInstallmentData normal1 = RepaymentScheduleInstallmentData.of(start, start.plusMonths(1), false, false,
                BigDecimal.ZERO, BigDecimal.ZERO);
        // "Additional" installment left over from a prior re-age: Feb 1 - Feb 15 (never gets a RepaymentPeriod)
        RepaymentScheduleInstallmentData additional = RepaymentScheduleInstallmentData.of(start.plusMonths(1),
                start.plusMonths(1).plusDays(14), false, true, BigDecimal.ZERO, BigDecimal.ZERO);
        // Normal installment 2 continues after the additional stub: Feb 15 - Mar 15
        RepaymentScheduleInstallmentData normal2 = RepaymentScheduleInstallmentData.of(start.plusMonths(1).plusDays(14),
                start.plusMonths(2).plusDays(14), false, false, BigDecimal.ZERO, BigDecimal.ZERO);

        List<RepaymentScheduleInstallmentData> installments = List.of(normal1, additional, normal2);

        // No mocking of the calculator itself -- this builds the real model the same way production code does,
        // which filters out isAdditional() installments when constructing repaymentPeriods.
        ProgressiveLoanInterestScheduleModel model = emiCalculator.generateInstallmentInterestScheduleModel(installments,
                loanProductRelatedDetail, null, mc);

        // then
        // Additional installments are excluded from repaymentPeriods(), so resolving
        // their raw dates through the interest schedule model has no matching period.
        Assertions.assertThrows(LoanTransactionProcessingException.class,
                () -> emiCalculator.getPeriodInterestTillDate(model, additional.getFromDate(), additional.getDueDate(),
                        additional.getDueDate(), true, false),
                "Expected LoanTransactionProcessingException when getPeriodInterestTillDate is "
                        + "called with an 'additional' installment's dates");
    }

    @Test
    public void test_getDueAmounts_reAgedFixedInterestModel_futurePeriodKeepsItsDues() throws Exception {
        // given: the persisted interest schedule model of a loan that was re-aged with
        // EQUAL_AMORTIZATION_PAYABLE_INTEREST (rate frozen to zero, interest carried as fixedInterest per re-aged
        // period) and then received an additional disbursement. Reduced from the persisted model of a live
        // reproduction of the MIR-after-re-age infinite allocation loop: opener, re-age holder, one mid
        // re-aged period and the last re-aged period, which carries the remainder-cent EMI adjustment
        // (emi 45.42 vs originalEmi 45.41).
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(9.99));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);

        // Inlined as a text block: JSON cannot carry the ASF license header, so it must not live in a
        // standalone resource file. Kept verbatim so the production Gson parser rebuilds the exact state.
        final String json = """
                {"repaymentPeriods":[{"fromDate":"2026-04-21","dueDate":"2026-05-21","interestPeriods":[{"fromDate":"2026-04-21",
                "dueDate":"2026-04-21","rateFactor":0.0,"rateFactorTillPeriodDueDate":0.008325,"creditedPrincipal":0.0,"creditedInterest":0.0,
                "disbursementAmount":300.0,"balanceCorrectionAmount":0.0,"outstandingLoanBalance":0.0,"capitalizedIncomePrincipal":0.0,
                "isPaused":false},{"fromDate":"2026-04-21","dueDate":"2026-05-21","rateFactor":0.008325,"rateFactorTillPeriodDueDate":0.008325,
                "creditedPrincipal":0.0,"creditedInterest":0.0,"disbursementAmount":0.0,"balanceCorrectionAmount":99.17,"outstandingLoanBalance":300.0,
                "capitalizedIncomePrincipal":0.0,"isPaused":false}],"emi":0.0,"originalEmi":101.67,"paidPrincipal":0.0,"paidInterest":0.0,
                "futureUnrecognizedInterest":0.0,"isInterestMovedUpward":false,"interestPaymentGrace":false,"totalDisbursedAmount":300.0,
                "creditedPrincipalMovedDueReAge":0.0,"creditedInterestMovedDueReAge":0.0,"isInterestMovedDownward":true,"reAged":false,
                "reAgedEarlyRepaymentHolder":false,"fixedInterest":0.0},{"fromDate":"2026-05-21","dueDate":"2026-06-10","interestPeriods":[{"fromDate":"2026-05-21",
                "dueDate":"2026-06-10","rateFactor":0.008325,"rateFactorTillPeriodDueDate":0.005370967741935484,"creditedPrincipal":0.0,
                "creditedInterest":0.0,"disbursementAmount":150.0,"balanceCorrectionAmount":-99.17,"outstandingLoanBalance":399.17,
                "capitalizedIncomePrincipal":0.0,"isPaused":false},{"fromDate":"2026-06-10","dueDate":"2026-06-10","rateFactor":0.0,
                "rateFactorTillPeriodDueDate":0.0,"creditedPrincipal":0.0,"creditedInterest":0.0,"disbursementAmount":0.0,"balanceCorrectionAmount":0.0,
                "outstandingLoanBalance":450.0,"capitalizedIncomePrincipal":0.0,"isPaused":false}],"emi":0.0,"originalEmi":101.67,
                "paidPrincipal":0.0,"paidInterest":0.0,"futureUnrecognizedInterest":0.0,"isInterestMovedUpward":false,"interestPaymentGrace":false,
                "totalDisbursedAmount":300.0,"creditedPrincipalMovedDueReAge":0.0,"creditedInterestMovedDueReAge":0.0,"isInterestMovedDownward":true,
                "reAged":true,"reAgedEarlyRepaymentHolder":true,"fixedInterest":0.0},{"fromDate":"2026-06-10","dueDate":"2026-07-10",
                "interestPeriods":[{"fromDate":"2026-06-10","dueDate":"2026-07-10","rateFactor":0.0,"rateFactorTillPeriodDueDate":0.0,
                "creditedPrincipal":0.0,"creditedInterest":0.0,"disbursementAmount":0.0,"balanceCorrectionAmount":0.0,"outstandingLoanBalance":450.0,
                "capitalizedIncomePrincipal":0.0,"isPaused":false}],"emi":45.41,"originalEmi":45.41,"paidPrincipal":0.0,"paidInterest":0.0,
                "futureUnrecognizedInterest":0.0,"isInterestMovedUpward":false,"interestPaymentGrace":false,"totalDisbursedAmount":450.0,
                "totalCapitalizedIncomeAmount":0.0,"creditedInterestMovedDueReAge":0.0,"isInterestMovedDownward":false,"reAged":true,
                "reAgedEarlyRepaymentHolder":false,"fixedInterest":0.41},{"fromDate":"2026-07-10","dueDate":"2026-08-10","interestPeriods":[{"fromDate":"2026-07-10",
                "dueDate":"2026-08-10","rateFactor":0.0,"rateFactorTillPeriodDueDate":0.0,"creditedPrincipal":0.0,"creditedInterest":0.0,
                "disbursementAmount":0.0,"balanceCorrectionAmount":0.0,"outstandingLoanBalance":405.0,"capitalizedIncomePrincipal":0.0,
                "isPaused":false}],"emi":45.42,"originalEmi":45.41,"paidPrincipal":0.0,"paidInterest":0.0,"futureUnrecognizedInterest":0.0,
                "isInterestMovedUpward":false,"interestPaymentGrace":false,"totalDisbursedAmount":450.0,"totalCapitalizedIncomeAmount":0.0,
                "creditedInterestMovedDueReAge":0.0,"isInterestMovedDownward":false,"reAged":true,"reAgedEarlyRepaymentHolder":false,
                "fixedInterest":0.42}],"interestRates":[{"effectiveFrom":"2026-06-10","interestRate":0}],"modifiers":{"COPY":false,
                "EMI_RECALCULATION":true,"INTEREST_PAUSE_FOR_EMI_CALCULATION":false,"INTEREST_RECALCULATION_ENABLED":true},"lastOverdueBalanceChange":"2026-06-10",
                "overdueCorrections":[{"correctionDate":"2026-05-21","amount":99.17,"affectedRpDueDate":"2026-05-21"},{"correctionDate":"2026-06-10",
                "amount":-99.17,"affectedRpDueDate":"2026-06-21"}]}\
                """;
        final ProgressiveLoanInterestScheduleModel model = interestScheduleModelService.fromJson(json, loanProductRelatedDetail, mc, null);
        Assertions.assertNotNull(model);
        Assertions.assertEquals(4, model.repaymentPeriods().size());

        // when: a MERCHANT_ISSUED_REFUND with LAST_INSTALLMENT allocation targets the last re-aged period
        // (2026-07-10 - 2026-08-10) while the business date is 2026-06-10
        final PeriodDueDetails dueAmounts = emiCalculator.getDueAmounts(model, LocalDate.of(2026, 7, 10), LocalDate.of(2026, 8, 10),
                LocalDate.of(2026, 6, 10));

        log.info("reAged last period dueAmounts: emi={} duePrincipal={} dueInterest={}", dueAmounts.getEmi(), dueAmounts.getDuePrincipal(),
                dueAmounts.getDueInterest());

        // then: the re-aged period must keep its contractual dues (EMI 45.42 = 45.00 principal + 0.42 fixed
        // interest). Returning zero dues here starves the horizontal allocation loop: the installment is added to
        // the skip list with zero payable amounts, keeps being re-selected and the LoopGuard aborts the transaction.
        Assertions.assertTrue(dueAmounts.getDuePrincipal().isGreaterThanZero(),
                "duePrincipal of a future re-aged period must not collapse to zero on early payment");
        Assertions.assertEquals(BigDecimal.valueOf(45.00).setScale(2), dueAmounts.getDuePrincipal().getAmount().setScale(2));
        Assertions.assertEquals(BigDecimal.valueOf(0.42).setScale(2), dueAmounts.getDueInterest().getAmount().setScale(2));
    }

    @Test
    public void test_fullTermTranche_31stAnchor_lateMidPeriod2ndDisburse_extendsWithoutDuplicateOrInvertedDates() {
        // Month-end shortened first due (31 Jan → 28 Feb) must not duplicate or invert periods on late tranche.
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 31), toMoney(100.0));
        // Late mid-period 2nd disbursement in Mar period (index 1)
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 3, 15), toMoney(100.0));

        Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), 17.13, 0.79, 16.34, 83.66, false);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), 34.21, 1.07, 33.14, 150.52, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30), 34.21, 1.19, 33.02, 117.50, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31), 34.21, 0.93, 33.28, 84.22, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30), 34.21, 0.67, 33.54, 50.68, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31), 34.21, 0.40, 33.81, 16.87, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 7, 31), LocalDate.of(2026, 8, 31), 17.00, 0.13, 16.87, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_29thAnchor_afterFeb28_extendsWithoutDuplicate() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 29), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 29)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 4, 29)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 29), LocalDate.of(2026, 5, 29)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 29), LocalDate.of(2026, 6, 29)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 29), LocalDate.of(2026, 7, 29)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 29), toMoney(100.0));
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 3, 10), toMoney(100.0));

        Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 29), LocalDate.of(2026, 2, 28), 17.13, 0.79, 16.34, 83.66, false);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 29), 34.22, 1.18, 33.04, 150.62, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 3, 29), LocalDate.of(2026, 4, 29), 34.22, 1.19, 33.03, 117.59, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 4, 29), LocalDate.of(2026, 5, 29), 34.22, 0.93, 33.29, 84.30, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 5, 29), LocalDate.of(2026, 6, 29), 34.22, 0.67, 33.55, 50.75, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 6, 29), LocalDate.of(2026, 7, 29), 34.22, 0.40, 33.82, 16.93, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 7, 29), LocalDate.of(2026, 8, 29), 17.06, 0.13, 16.93, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_30thAnchor_afterFeb28_extendsWithoutDuplicate() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 30), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 30), LocalDate.of(2026, 4, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 30), LocalDate.of(2026, 6, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 30)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 30), toMoney(100.0));
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 3, 10), toMoney(100.0));

        Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 30), LocalDate.of(2026, 2, 28), 17.13, 0.79, 16.34, 83.66, false);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 30), 34.22, 1.19, 33.03, 150.63, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 3, 30), LocalDate.of(2026, 4, 30), 34.22, 1.19, 33.03, 117.60, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 30), 34.22, 0.93, 33.29, 84.31, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 5, 30), LocalDate.of(2026, 6, 30), 34.22, 0.67, 33.55, 50.76, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 30), 34.22, 0.40, 33.82, 16.94, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 7, 30), LocalDate.of(2026, 8, 30), 17.07, 0.13, 16.94, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_31stAnchor_extraAfterFeb28_restores31stDue() {
        // Extras via generateAdditionalRepaymentPeriodDueDates(seed.plusMonths): Feb 28 → Mar 31, not Mar 28.
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28)));

        final BigDecimal interestRate = BigDecimal.ZERO;
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 8, 31), toMoney(300.0));
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 10, 10), toMoney(300.0));

        Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 30), 50.00, 0.00, 50.00, 250.00, false);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 31), 100.00, 0.00, 100.00, 450.00, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 30), 100.00, 0.00, 100.00, 350.00, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 31), 100.00, 0.00, 100.00, 250.00, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 31), 100.00, 0.00, 100.00, 150.00, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28), 100.00, 0.00, 100.00, 50.00, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31), 50.00, 0.00, 50.00, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_repaymentsStartingFromDate_28FebPattern_mergesNotDuplicates() {
        // Submitted/disbursed 31 Jan but first repayment 28 Feb → subsequent dues on 28th (RSFD seed).
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 28), LocalDate.of(2026, 4, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 28), LocalDate.of(2026, 5, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 28), LocalDate.of(2026, 6, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 28), LocalDate.of(2026, 7, 28)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 31), toMoney(100.0));
        // Mid-period after Mar 28 (firstOverlapIndex=2) → full term needs 6 periods from there → size 8
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 4, 10), toMoney(100.0));

        Assertions.assertEquals(8, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), 17.13, 0.79, 16.34, 83.66, false);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 28), 17.13, 0.66, 16.47, 67.19, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 3, 28), LocalDate.of(2026, 4, 28), 34.20, 0.99, 33.21, 133.98, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 4, 28), LocalDate.of(2026, 5, 28), 34.20, 1.06, 33.14, 100.84, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 5, 28), LocalDate.of(2026, 6, 28), 34.20, 0.80, 33.40, 67.44, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 6, 28), LocalDate.of(2026, 7, 28), 34.20, 0.53, 33.67, 33.77, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 7, 28), LocalDate.of(2026, 8, 28), 17.07, 0.27, 16.80, 16.97, false);
        checkPeriod(interestSchedule, 7, LocalDate.of(2026, 8, 28), LocalDate.of(2026, 9, 28), 17.10, 0.13, 16.97, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_submitted15th_firstRepayment31st_lateTrancheKeeps31stPattern() {
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 15), toMoney(100.0));
        // Mid Mar period (index 2) → append 2 extras beyond Jun 30
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 3, 15), toMoney(100.0));

        Assertions.assertEquals(8, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 31), 17.08, 0.41, 16.67, 83.33, false);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), 17.08, 0.66, 16.42, 66.91, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), 34.16, 1.03, 33.13, 133.78, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30), 34.16, 1.06, 33.10, 100.68, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31), 34.16, 0.82, 33.34, 67.34, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30), 34.14, 0.53, 33.61, 33.73, false);
        // Extras from 31st seed (not getStartDate 15th): Jun 30 → Jul 31 → Aug 31
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31), 17.08, 0.28, 16.80, 16.93, false);
        checkPeriod(interestSchedule, 7, LocalDate.of(2026, 7, 31), LocalDate.of(2026, 8, 31), 17.06, 0.13, 16.93, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_afterReAge_31stTo28th_mergesIntoReAgedPeriods() {
        // Original schedule on 31st pattern; re-age onto 28th; late full-term tranche must merge by position.
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 31), toMoney(100.0));

        final LocalDate reAgingStartDate = LocalDate.of(2026, 2, 28);
        final LocalDate transactionDate = LocalDate.of(2026, 2, 28);
        final LoanReAgeParameterData reAgeParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);
        emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reAgeParameter, Money.zero(currency),
                new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

        // Late mid-period 2nd disbursement on re-aged 28th schedule
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 4, 5), toMoney(100.0));

        Assertions.assertEquals(9, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), 0.00, 0.00, 0.00, 100.00, true);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 2, 28), 17.13, 0.46, 16.67, 83.33, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 28), 17.13, 0.46, 16.67, 66.66, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 3, 28), LocalDate.of(2026, 4, 28), 34.23, 0.46, 33.77, 132.89, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 4, 28), LocalDate.of(2026, 5, 28), 34.23, 0.46, 33.77, 99.12, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 5, 28), LocalDate.of(2026, 6, 28), 34.23, 0.46, 33.77, 65.35, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 6, 28), LocalDate.of(2026, 7, 28), 34.23, 0.48, 33.75, 31.60, false);
        checkPeriod(interestSchedule, 7, LocalDate.of(2026, 7, 28), LocalDate.of(2026, 8, 28), 17.10, 0.00, 17.10, 14.50, false);
        checkPeriod(interestSchedule, 8, LocalDate.of(2026, 8, 28), LocalDate.of(2026, 9, 28), 14.50, 0.00, 14.50, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_afterReAge_15thTo31st_mergesInto31stDuePattern() {
        // Original schedule on 15th pattern; re-age onto 31st; late full-term tranche must merge by position.
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 15)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 15), LocalDate.of(2026, 3, 15)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 15), LocalDate.of(2026, 4, 15)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 15), LocalDate.of(2026, 5, 15)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 15), LocalDate.of(2026, 6, 15)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 15), LocalDate.of(2026, 7, 15)));

        final BigDecimal interestRate = BigDecimal.valueOf(9.4822);
        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(interestRate);
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(6);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 15), toMoney(100.0));

        final LocalDate reAgingStartDate = LocalDate.of(2026, 1, 31);
        final LocalDate transactionDate = LocalDate.of(2026, 1, 31);
        final LoanReAgeParameterData reageParameter = LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgingStartDate, 6,
                LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST);
        emiCalculator.reAgeEqualAmortization(interestSchedule, transactionDate, reageParameter, Money.zero(currency),
                new EqualAmortizationValues(Money.zero(currency), 6, Money.zero(currency), Money.zero(currency)), notInModel(0.0, 0.0));

        Assertions.assertEquals(7, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 31), 0.00, 0.00, 0.00, 100.00, true);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 31), 17.13, 0.46, 16.67, 83.33, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), 17.13, 0.46, 16.67, 66.66, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), 17.13, 0.46, 16.67, 49.99, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30), 17.13, 0.46, 16.67, 33.32, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31), 17.13, 0.46, 16.67, 16.65, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30), 17.13, 0.48, 16.65, 0.00, false);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 3, 10), toMoney(100.0));

        Assertions.assertEquals(9, interestSchedule.repaymentPeriods().size());
        checkPeriod(interestSchedule, 0, LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 31), 0.00, 0.00, 0.00, 100.00, true);
        checkPeriod(interestSchedule, 1, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 31), 17.13, 0.46, 16.67, 83.33, false);
        checkPeriod(interestSchedule, 2, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), 17.13, 0.46, 16.67, 66.66, false);
        checkPeriod(interestSchedule, 3, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), 34.23, 0.46, 33.77, 132.89, false);
        checkPeriod(interestSchedule, 4, LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30), 34.23, 0.46, 33.77, 99.12, false);
        checkPeriod(interestSchedule, 5, LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31), 34.23, 0.46, 33.77, 65.35, false);
        checkPeriod(interestSchedule, 6, LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30), 34.23, 0.48, 33.75, 31.60, false);
        // Extras restore 31st seed after Jun 30
        checkPeriod(interestSchedule, 7, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31), 17.10, 0.00, 17.10, 14.50, false);
        checkPeriod(interestSchedule, 8, LocalDate.of(2026, 7, 31), LocalDate.of(2026, 8, 31), 14.50, 0.00, 14.50, 0.00, false);
    }

    @Test
    public void test_fullTermTranche_firstRepayment31st_lastPeriodFrom30th_extrasKeep31stDueDay() {
        // Last period starts on a month-end-shortened 30th: extras must still fall on the 31st (not seeded from Jun
        // 30).
        final List<LoanScheduleModelRepaymentPeriod> expectedRepaymentPeriods = new ArrayList<>();
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30)));
        expectedRepaymentPeriods.add(periodData(LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31)));

        Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(9.4822));
        Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
        Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
        Mockito.when(loanProductRelatedDetail.getNumberOfRepayments()).thenReturn(7);
        Mockito.when(loanProductRelatedDetail.isAllowFullTermForTranche()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel interestSchedule = emiCalculator
                .generatePeriodInterestScheduleModel(expectedRepaymentPeriods, loanProductRelatedDetail, null, mc);

        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 1, 15), toMoney(100.0));
        // Mid Apr period (index 3) → full term needs 7 periods from there → 3 extras beyond Jul 31
        emiCalculator.addDisbursement(interestSchedule, LocalDate.of(2026, 4, 10), toMoney(100.0));

        final List<RepaymentPeriod> periods = interestSchedule.repaymentPeriods();
        Assertions.assertEquals(10, periods.size());
        checkPeriodDates(periods.get(7), LocalDate.of(2026, 7, 31), LocalDate.of(2026, 8, 31));
        checkPeriodDates(periods.get(8), LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 30));
        checkPeriodDates(periods.get(9), LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 31));
        Assertions.assertEquals(0.0, toDouble(periods.getLast().getOutstandingLoanBalance()));
    }

    private static void checkPeriodDates(final RepaymentPeriod repaymentPeriod, final LocalDate fromDate, final LocalDate dueDate) {
        Assertions.assertEquals(fromDate, repaymentPeriod.getFromDate());
        Assertions.assertEquals(dueDate, repaymentPeriod.getDueDate());
    }

    /**
     * Late interest on the last installment that is not fully paid, when the installments after it were prepaid.
     * <p>
     * Two rules must hold while nothing is paid. The principal due of the schedule is equal to the disbursed amount,
     * because interest must not become principal. The interest due of the schedule does not decrease.
     * <p>
     * Each test makes a 1000.00 loan (6 monthly installments, 35.99%, 360/30), pays installment 1 on its due date and
     * prepays the last installments. Then it recalculates the overdue amounts for every third day, as the close of
     * business does, and examines the two rules in the schedule.
     */
    @Nested
    public class LateInterestOnPrepaidLastInstallment {

        private static final double DISBURSED = 1000.0;
        // principal sum of six installments, each rounded to cents
        private static final double PRINCIPAL_TOLERANCE = 0.05;
        private static final double INTEREST_TOLERANCE = 0.02;

        private final LocalDate[] fromDates = { LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 4, 1), LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1) };
        private final LocalDate[] dueDates = { LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1),
                LocalDate.of(2024, 5, 1), LocalDate.of(2024, 6, 1), LocalDate.of(2024, 7, 1) };
        private final LocalDate prepaymentDate = LocalDate.of(2024, 2, 10);

        private ProgressiveLoanInterestScheduleModel createModel(final int graceOnInterestPayment) {
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(35.99));
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.getGraceOnInterestPayment()).thenReturn(graceOnInterestPayment);
            Mockito.when(loanProductRelatedDetail.isInterestRecalculationEnabled()).thenReturn(true);
            Mockito.when(loanProductRelatedDetail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
            threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2024, 8, 1));

            final List<LoanScheduleModelRepaymentPeriod> periods = new ArrayList<>();
            for (int i = 0; i < fromDates.length; i++) {
                periods.add(periodData(fromDates[i], dueDates[i]));
            }
            final ProgressiveLoanInterestScheduleModel model = emiCalculator.generatePeriodInterestScheduleModel(periods,
                    loanProductRelatedDetail, null, mc);
            emiCalculator.addDisbursement(model, fromDates[0], toMoney(DISBURSED));
            return model;
        }

        private PeriodDueDetails due(final ProgressiveLoanInterestScheduleModel model, final int index, final LocalDate targetDate) {
            return emiCalculator.getDueAmounts(model, fromDates[index], dueDates[index], targetDate);
        }

        private void payInstallmentOnDueDate(final ProgressiveLoanInterestScheduleModel model, final int index) {
            final PeriodDueDetails dueAmounts = due(model, index, dueDates[index]);
            emiCalculator.payInterest(model, fromDates[index], dueDates[index], dueDates[index], dueAmounts.getDueInterest());
            emiCalculator.payPrincipal(model, fromDates[index], dueDates[index], dueDates[index], dueAmounts.getDuePrincipal());
        }

        /**
         * Prepays the principal of an installment on the prepayment date, but leaves {@code keep} unpaid.
         */
        private void prepay(final ProgressiveLoanInterestScheduleModel model, final int index, final double keep) {
            final BigDecimal amount = due(model, index, dueDates[index]).getDuePrincipal().getAmount().subtract(BigDecimal.valueOf(keep));
            if (amount.signum() > 0) {
                emiCalculator.payPrincipal(model, fromDates[index], dueDates[index], prepaymentDate, Money.of(currency, amount));
            }
        }

        /**
         * Loan with installment 1 paid, installments 5 and 6 prepaid, {@code leftOnInstallment4} unpaid on installment
         * 4.
         */
        private ProgressiveLoanInterestScheduleModel prepaidTail(final double leftOnInstallment4) {
            final ProgressiveLoanInterestScheduleModel model = createModel(0);
            payInstallmentOnDueDate(model, 0);
            prepay(model, 5, 0.0);
            prepay(model, 4, 0.0);
            prepay(model, 3, leftOnInstallment4);
            return model;
        }

        private void assertRulesUntil(final ProgressiveLoanInterestScheduleModel model, final LocalDate fromDay, final LocalDate toDay,
                final boolean principalEqualsDisbursed) {
            double previousInterest = 0.0;
            for (LocalDate day = fromDay; !day.isAfter(toDay); day = day.plusDays(3)) {
                emiCalculator.recalculateModelOverdueAmountsTillDate(model, day, false);
                // The mocks keep each call in memory, and the recalculation makes a very large number of calls
                Mockito.clearInvocations(loanProductRelatedDetail);
                moneyHelper.clearInvocations();
                threadLocalContextUtil.clearInvocations();
                final double principal = toDouble(model.getTotalDuePrincipal());
                final double interest = totalDueInterest(model);
                if (principalEqualsDisbursed) {
                    Assertions.assertEquals(DISBURSED, principal, PRINCIPAL_TOLERANCE,
                            "Principal due of the schedule must equal the disbursed amount on " + day + " (interest became principal)");
                }
                Assertions.assertTrue(interest >= previousInterest - INTEREST_TOLERANCE,
                        "Interest due went down from " + previousInterest + " to " + interest + " on " + day + " while nothing was paid");
                previousInterest = interest;
            }
        }

        private double totalDueInterest(final ProgressiveLoanInterestScheduleModel model) {
            return toDouble(model.getTotalDueInterest());
        }

        private void payOutstanding(final ProgressiveLoanInterestScheduleModel model, final int index, final LocalDate paymentDate,
                final boolean principalFirst, final boolean payInterest) {
            final RepaymentPeriod period = model.repaymentPeriods().get(index);
            final Money principal = period.getOutstandingPrincipal();
            if (principalFirst) {
                emiCalculator.payPrincipal(model, fromDates[index], dueDates[index], paymentDate, principal);
            }
            if (payInterest) {
                emiCalculator.payInterest(model, fromDates[index], dueDates[index], paymentDate, period.getOutstandingInterest());
            }
            if (!principalFirst) {
                emiCalculator.payPrincipal(model, fromDates[index], dueDates[index], paymentDate, principal);
            }
        }

        /**
         * A late payment pays the overdue installments, with or without their interest. It must not remove late
         * interest from the schedule, and the unpaid late interest must stay interest until maturity.
         */
        @ParameterizedTest
        @CsvSource({ "0.05, 5, true, false", "1.0, 32, false, false", "20.0, 32, false, true", "20.0, 45, true, false",
                "40.0, 45, false, true", "80.0, 20, true, true" })
        public void latePaymentAfterPrepayment_lateInterestStaysInterest(final double leftOnInstallment4, final int daysLate,
                final boolean principalFirst, final boolean payInterest) {
            final ProgressiveLoanInterestScheduleModel model = prepaidTail(leftOnInstallment4);
            payOutstanding(model, 1, dueDates[1], principalFirst, true);
            final LocalDate paymentDate = dueDates[2].plusDays(daysLate);
            assertRulesUntil(model, dueDates[2], paymentDate, true);
            final double interestBefore = totalDueInterest(model);
            payOutstanding(model, 2, paymentDate, principalFirst, payInterest);
            if (!paymentDate.isBefore(dueDates[3])) {
                payOutstanding(model, 3, paymentDate, principalFirst, payInterest);
            }
            final double interestAfter = totalDueInterest(model);
            Assertions.assertTrue(interestAfter >= interestBefore - INTEREST_TOLERANCE,
                    "The payment changed the interest due from " + interestBefore + " to " + interestAfter);
            assertRulesUntil(model, paymentDate, LocalDate.of(2024, 7, 31), true);
        }

        @Test
        public void control_loanWithoutPrepaymentKeepsBothRules() {
            final ProgressiveLoanInterestScheduleModel model = createModel(0);
            payInstallmentOnDueDate(model, 0);

            assertRulesUntil(model, dueDates[1], LocalDate.of(2024, 7, 31), true);
        }

        @Test
        public void partialEarlyRepaymentOfLastInstallment_lateInterestStaysInterest() {
            final ProgressiveLoanInterestScheduleModel model = createModel(0);
            payInstallmentOnDueDate(model, 0);
            prepay(model, 4, 0.0);
            final double halfOfLast = toDouble(due(model, 5, dueDates[5]).getDuePrincipal()) / 2.0;
            prepay(model, 5, halfOfLast);

            assertRulesUntil(model, dueDates[1], LocalDate.of(2024, 7, 31), true);
        }

        @Test
        public void creditedAmountOnPrepaidInstallment_lateInterestNeverGoesDown() {
            final ProgressiveLoanInterestScheduleModel model = prepaidTail(0.05);
            // a chargeback on the prepaid installment: credited principal is added to the installment's EMI
            emiCalculator.creditPrincipal(model, LocalDate.of(2024, 4, 10), toMoney(20.0));

            assertRulesUntil(model, LocalDate.of(2024, 4, 11), LocalDate.of(2024, 7, 31), false);
        }

        @Test
        public void interestPaymentGrace_terminatesAndAmountsStayNonNegative() {
            final ProgressiveLoanInterestScheduleModel model = createModel(1);
            prepay(model, 5, 0.0);
            prepay(model, 4, 0.0);
            prepay(model, 3, 0.05);

            assertRulesUntil(model, dueDates[1], LocalDate.of(2024, 7, 31), false);
        }

        @Test
        public void everyRoomSize_recursionTerminatesAndRulesHold() {
            for (final double left : new double[] { 0.0, 0.01, 0.5, 10.0, 80.0 }) {
                assertRulesUntil(prepaidTail(left), dueDates[2], LocalDate.of(2024, 6, 30), true);
            }
        }
    }

    /**
     * A chargeback opens a prepaid installment again after a late payment. The late interest is already on the
     * installment that was paid late, so the opened installment must contain only the interest of the credited amount.
     * <p>
     * The loan: 950.00 on 10 January 2026, 5 monthly installments, 9.99%, 360/30. A refund of 490.37 on 8 February
     * prepays installments 5 and 4 and a part of installment 3. One late payment pays the rest.
     */
    @Nested
    public class ChargebackAfterLatePayment {

        private static final double INTEREST_TOLERANCE = 0.02;
        private static final double CHARGEBACK = 201.27;

        private final LocalDate disbursementDate = LocalDate.of(2026, 1, 10);
        private final LocalDate maturityDate = LocalDate.of(2026, 6, 10);

        private LocalDate fromDate(final int index) {
            return disbursementDate.plusMonths(index);
        }

        private LocalDate dueDate(final int index) {
            return disbursementDate.plusMonths(index + 1);
        }

        private ProgressiveLoanInterestScheduleModel createModelWithRefund() {
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(9.99));
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isInterestRecalculationEnabled()).thenReturn(true);
            Mockito.when(loanProductRelatedDetail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
            threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2026, 8, 1));

            final List<LoanScheduleModelRepaymentPeriod> periods = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                periods.add(periodData(fromDate(i), dueDate(i)));
            }
            final ProgressiveLoanInterestScheduleModel model = emiCalculator.generatePeriodInterestScheduleModel(periods,
                    loanProductRelatedDetail, null, mc);
            emiCalculator.addDisbursement(model, disbursementDate, toMoney(950.0));

            final LocalDate refundDate = LocalDate.of(2026, 2, 8);
            BigDecimal remaining = BigDecimal.valueOf(490.37);
            for (int i = 4; i >= 2; i--) {
                final BigDecimal amount = emiCalculator.getDueAmounts(model, fromDate(i), dueDate(i), refundDate).getDuePrincipal()
                        .getAmount().min(remaining);
                emiCalculator.payPrincipal(model, fromDate(i), dueDate(i), refundDate, Money.of(currency, amount));
                remaining = remaining.subtract(amount);
            }
            return model;
        }

        private void payInstallment(final ProgressiveLoanInterestScheduleModel model, final int index, final LocalDate paymentDate) {
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, paymentDate, false);
            final RepaymentPeriod period = model.repaymentPeriods().get(index);
            final Money principal = period.getOutstandingPrincipal();
            emiCalculator.payInterest(model, fromDate(index), dueDate(index), paymentDate, period.getOutstandingInterest());
            emiCalculator.payPrincipal(model, fromDate(index), dueDate(index), paymentDate, principal);
        }

        private double interestAtMaturity(final ProgressiveLoanInterestScheduleModel model, final LocalDate chargebackDate) {
            emiCalculator.creditPrincipal(model, chargebackDate, toMoney(CHARGEBACK));
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, maturityDate, false);
            Assertions.assertEquals(950.0 + CHARGEBACK, toDouble(model.getTotalDuePrincipal()), 0.001);
            return toDouble(model.getTotalDueInterest());
        }

        @ParameterizedTest
        @CsvSource({ "2026-04-27, 2026-04-28", "2026-04-27, 2026-05-20", "2026-05-15, 2026-05-20", "2026-05-15, 2026-06-01" })
        public void lateInterestIsNotBilledAgain(final LocalDate paymentDate, final LocalDate chargebackDate) {
            // each installment paid on its due date: the chargeback adds only its own interest
            final ProgressiveLoanInterestScheduleModel onTime = createModelWithRefund();
            for (int i = 0; i < 3; i++) {
                payInstallment(onTime, i, dueDate(i));
            }
            final double onTimeInterest = toDouble(onTime.getTotalDueInterest());
            final double chargebackInterest = interestAtMaturity(onTime, chargebackDate) - onTimeInterest;

            final ProgressiveLoanInterestScheduleModel late = createModelWithRefund();
            for (int i = 0; i < 3; i++) {
                payInstallment(late, i, paymentDate);
            }
            final double lateInterest = toDouble(late.getTotalDueInterest());
            Assertions.assertTrue(lateInterest > onTimeInterest + 1.0, "The late payment must contain late interest");

            Assertions.assertEquals(lateInterest + chargebackInterest, interestAtMaturity(late, chargebackDate), INTEREST_TOLERANCE);
        }

        /**
         * Pays the installments 1 to 3 and leaves {@code unpaidPrincipal} of installment 3 open.
         */
        private ProgressiveLoanInterestScheduleModel createPaidModel(final LocalDate paymentDate, final double unpaidPrincipal) {
            final ProgressiveLoanInterestScheduleModel model = createModelWithRefund();
            for (int i = 0; i < 2; i++) {
                payInstallment(model, i, paymentDate == null ? dueDate(i) : paymentDate);
            }
            final LocalDate lastPaymentDate = paymentDate == null ? dueDate(2) : paymentDate;
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, lastPaymentDate, false);
            final RepaymentPeriod period = model.repaymentPeriods().get(2);
            final Money principal = period.getOutstandingPrincipal().minus(toMoney(unpaidPrincipal));
            emiCalculator.payInterest(model, fromDate(2), dueDate(2), lastPaymentDate, period.getOutstandingInterest());
            emiCalculator.payPrincipal(model, fromDate(2), dueDate(2), lastPaymentDate, principal);
            return model;
        }

        private double interestOfChargebacks(final ProgressiveLoanInterestScheduleModel model, final LocalDate... chargebackDates) {
            final double interestBefore = toDouble(model.getTotalDueInterest());
            for (final LocalDate chargebackDate : chargebackDates) {
                emiCalculator.recalculateModelOverdueAmountsTillDate(model, chargebackDate, false);
                emiCalculator.creditPrincipal(model, chargebackDate, toMoney(50.0));
            }
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, maturityDate, false);
            Assertions.assertEquals(950.0 + 50.0 * chargebackDates.length, toDouble(model.getTotalDuePrincipal()), 0.001);
            return toDouble(model.getTotalDueInterest()) - interestBefore;
        }

        @ParameterizedTest
        @CsvSource({ "2026-04-27, 2026-04-28, 2026-05-04", "2026-04-27, 2026-04-28, 2026-05-20", "2026-05-15, 2026-05-18, 2026-06-01" })
        public void secondChargebackDoesNotBillLateInterestAgain(final LocalDate paymentDate, final LocalDate firstDate,
                final LocalDate secondDate) {
            final double expected = interestOfChargebacks(createPaidModel(null, 0.0), firstDate, secondDate);

            Assertions.assertEquals(expected, interestOfChargebacks(createPaidModel(paymentDate, 0.0), firstDate, secondDate),
                    INTEREST_TOLERANCE);
        }

        @ParameterizedTest
        @CsvSource({ "2026-04-27, 2026-04-28", "2026-04-27, 2026-05-20", "2026-05-15, 2026-05-20" })
        public void lateInterestIsNotBilledAgainWhenPrincipalIsStillUnpaid(final LocalDate paymentDate, final LocalDate chargebackDate) {
            final double unpaidPrincipal = 1.0;
            final double expected = interestOfChargebacks(createPaidModel(null, unpaidPrincipal), chargebackDate);

            Assertions.assertEquals(expected, interestOfChargebacks(createPaidModel(paymentDate, unpaidPrincipal), chargebackDate),
                    INTEREST_TOLERANCE);
        }

        /**
         * Installment 3 is not paid when the chargeback opens installment 4. The late interest must be on one
         * installment only, and it must not depend on a recalculation before the chargeback.
         */
        @ParameterizedTest
        @CsvSource({ "2026-04-28", "2026-05-20" })
        public void unpaidLateInterestMovesToTheOpenedInstallment(final LocalDate chargebackDate) {
            final ProgressiveLoanInterestScheduleModel expected = createModelWithRefund();
            final ProgressiveLoanInterestScheduleModel recalculated = createModelWithRefund();
            for (int i = 0; i < 2; i++) {
                payInstallment(expected, i, dueDate(i));
                payInstallment(recalculated, i, dueDate(i));
            }
            emiCalculator.recalculateModelOverdueAmountsTillDate(recalculated, chargebackDate, false);
            Assertions.assertTrue(recalculated.repaymentPeriods().get(2).getFutureUnrecognizedInterest().isGreaterThanZero());

            final double expectedInterest = interestAtMaturity(expected, chargebackDate);
            Assertions.assertEquals(expectedInterest, interestAtMaturity(recalculated, chargebackDate), INTEREST_TOLERANCE);
            for (int i = 0; i < 5; i++) {
                Assertions.assertEquals(toDouble(expected.repaymentPeriods().get(i).getDueInterest()),
                        toDouble(recalculated.repaymentPeriods().get(i).getDueInterest()), INTEREST_TOLERANCE, "Installment " + (i + 1));
            }
        }

        @Test
        public void openedInstallmentContainsTheInterestOfTheChargebackImmediately() {
            final ProgressiveLoanInterestScheduleModel model = createModelWithRefund();
            for (int i = 0; i < 3; i++) {
                payInstallment(model, i, LocalDate.of(2026, 4, 27));
            }
            emiCalculator.creditPrincipal(model, LocalDate.of(2026, 4, 28), toMoney(CHARGEBACK));

            final RepaymentPeriod openedPeriod = model.repaymentPeriods().get(3);
            Assertions.assertEquals(0.67, toDouble(openedPeriod.getDueInterest()));
            Assertions.assertEquals(396.04, toDouble(openedPeriod.getDuePrincipal()));
        }
    }

    /**
     * A re-amortization while the current installment is already prepaid. The overdue principal that moves to the later
     * installments must have interest also after the re-amortization date.
     * <p>
     * The loan: 1000.00 on 10 January 2026, 9.99%, 365/actual. A payment on 5 February prepays some installments.
     */
    @Nested
    public class ReAmortizationWithPrepaidCurrentInstallment {

        private static final double INTEREST_TOLERANCE = 0.02;

        private final LocalDate disbursementDate = LocalDate.of(2026, 1, 10);
        private final LocalDate prepaymentDate = LocalDate.of(2026, 2, 5);

        private LocalDate dueDate(final int installmentNumber) {
            return disbursementDate.plusMonths(installmentNumber);
        }

        private ProgressiveLoanInterestScheduleModel createModel(final int numberOfInstallments) {
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(9.99));
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isInterestRecalculationEnabled()).thenReturn(true);
            Mockito.when(loanProductRelatedDetail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
            threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2026, 8, 1));

            final List<LoanScheduleModelRepaymentPeriod> periods = new ArrayList<>();
            for (int i = 1; i <= numberOfInstallments; i++) {
                periods.add(periodData(dueDate(i - 1), dueDate(i)));
            }
            final ProgressiveLoanInterestScheduleModel model = emiCalculator.generatePeriodInterestScheduleModel(periods,
                    loanProductRelatedDetail, null, mc);
            emiCalculator.addDisbursement(model, disbursementDate, toMoney(1000.0));
            return model;
        }

        /**
         * Prepays the principal of the installments from {@code last} down to {@code first}, and returns the paid
         * amount.
         */
        private double prepay(final ProgressiveLoanInterestScheduleModel model, final int first, final int last, final double maximum) {
            BigDecimal remaining = BigDecimal.valueOf(maximum);
            for (int i = last; i >= first; i--) {
                final BigDecimal amount = emiCalculator.getDueAmounts(model, dueDate(i - 1), dueDate(i), prepaymentDate).getDuePrincipal()
                        .getAmount().min(remaining);
                emiCalculator.payPrincipal(model, dueDate(i - 1), dueDate(i), prepaymentDate, Money.of(currency, amount));
                remaining = remaining.subtract(amount);
            }
            return maximum - remaining.doubleValue();
        }

        private double interest(final double balance, final LocalDate from, final LocalDate to) {
            return balance * 0.0999 / 365 * ChronoUnit.DAYS.between(from, to);
        }

        private void assertInterestAtMaturity(final ProgressiveLoanInterestScheduleModel model, final double expected) {
            final LocalDate maturityDate = model.getMaturityDate();
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, maturityDate, false);
            Assertions.assertEquals(1000.0, toDouble(model.getTotalDuePrincipal()), 0.001);
            Assertions.assertEquals(expected, toDouble(model.getTotalDueInterest()), INTEREST_TOLERANCE);
        }

        @ParameterizedTest
        @CsvSource({ "2026-05-11, 0.0", "2026-05-11, 50.0", "2026-05-20, 0.0", "2026-05-20, 50.0" })
        public void refundPrepaidTheLastInstallments(final LocalDate reAmortizationDate, final double paidOnReAmortizationDate) {
            final LocalDate repaymentDate = LocalDate.of(2026, 4, 15);
            final ProgressiveLoanInterestScheduleModel model = createModel(5);
            prepay(model, 3, 5, 589.0);
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, repaymentDate, false);
            emiCalculator.payPrincipal(model, dueDate(0), dueDate(1), repaymentDate, toMoney(75.0));

            emiCalculator.recalculateModelOverdueAmountsTillDate(model, reAmortizationDate, false);
            emiCalculator.payPrincipal(model, dueDate(0), dueDate(1), reAmortizationDate, toMoney(paidOnReAmortizationDate));
            emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(model, reAmortizationDate);

            final double expected = interest(1000.0, disbursementDate, prepaymentDate) + interest(411.0, prepaymentDate, repaymentDate)
                    + interest(336.0, repaymentDate, reAmortizationDate)
                    + interest(336.0 - paidOnReAmortizationDate, reAmortizationDate, dueDate(5));
            // the amount must be correct immediately, and not only after the next recalculation
            Assertions.assertEquals(expected, toDouble(model.getTotalDueInterest()), INTEREST_TOLERANCE);
            assertInterestAtMaturity(model, expected);
        }

        @ParameterizedTest
        @CsvSource({ "2026-04-11", "2026-04-20", "2026-05-10" })
        public void onlyTheCurrentInstallmentIsPrepaid(final LocalDate reAmortizationDate) {
            final ProgressiveLoanInterestScheduleModel model = createModel(6);
            final double prepaid = prepay(model, 4, 4, 1000.0);

            emiCalculator.recalculateModelOverdueAmountsTillDate(model, reAmortizationDate, false);
            emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(model, reAmortizationDate);

            assertInterestAtMaturity(model,
                    interest(1000.0, disbursementDate, prepaymentDate) + interest(1000.0 - prepaid, prepaymentDate, dueDate(6)));
        }

        private void assertPrincipalOfSchedule(final ProgressiveLoanInterestScheduleModel model, final double expectedOnLastInstallment) {
            final double duePrincipal = model.repaymentPeriods().stream().mapToDouble(rp -> toDouble(rp.getDuePrincipal())).sum();
            Assertions.assertEquals(1000.0, duePrincipal, 0.001);
            Assertions.assertEquals(expectedOnLastInstallment, toDouble(model.getLastRepaymentPeriod().getOutstandingPrincipal()), 0.001);
        }

        /**
         * No installment is unpaid after the overdue principal moves, so the last installment must get this principal.
         */
        @ParameterizedTest
        @CsvSource({ "2026-03-16", "2026-04-10", "2026-05-20" })
        public void allLaterInstallmentsArePrepaid(final LocalDate reAmortizationDate) {
            final ProgressiveLoanInterestScheduleModel model = createModel(5);
            prepay(model, 2, 5, 650.0);

            emiCalculator.recalculateModelOverdueAmountsTillDate(model, reAmortizationDate, false);
            emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(model, reAmortizationDate);

            assertPrincipalOfSchedule(model, 350.0);
            assertInterestAtMaturity(model,
                    interest(1000.0, disbursementDate, prepaymentDate) + interest(350.0, prepaymentDate, dueDate(5)));
            assertPrincipalOfSchedule(model, 350.0);
        }

        /**
         * The principal is fully paid, but the interest is not. The last installment must get the unpaid interest.
         */
        @Test
        public void onlyInterestIsUnpaid() {
            final LocalDate secondRefundDate = LocalDate.of(2026, 3, 9);
            final LocalDate reAmortizationDate = LocalDate.of(2026, 3, 20);
            final ProgressiveLoanInterestScheduleModel model = createModel(5);
            prepay(model, 4, 5, 333.0);
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, secondRefundDate, false);
            for (int i = 5; i >= 1; i--) {
                final Money unpaidPrincipal = emiCalculator.getDueAmounts(model, dueDate(i - 1), dueDate(i), secondRefundDate)
                        .getDuePrincipal().minus(model.repaymentPeriods().get(i - 1).getPaidPrincipal());
                emiCalculator.payPrincipal(model, dueDate(i - 1), dueDate(i), secondRefundDate, unpaidPrincipal);
            }
            Assertions.assertEquals(1000.0, toDouble(model.getTotalPaidPrincipal()), 0.001);

            emiCalculator.recalculateModelOverdueAmountsTillDate(model, reAmortizationDate, false);
            emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(model, reAmortizationDate);

            assertPrincipalOfSchedule(model, 0.0);
            assertInterestAtMaturity(model,
                    interest(1000.0, disbursementDate, prepaymentDate) + interest(667.0, prepaymentDate, secondRefundDate));
        }

        /**
         * A part of the late interest is already paid. The overdue installment must be complete after the
         * re-amortization, and a second re-amortization must not change the interest.
         */
        @Test
        public void lateInterestIsPartlyPaidAndTheLoanIsReAmortizedTwoTimes() {
            final LocalDate repaymentDate = LocalDate.of(2026, 3, 20);
            final ProgressiveLoanInterestScheduleModel model = createModel(5);
            prepay(model, 2, 5, 650.0);
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, repaymentDate, false);
            double paidPrincipal = 0.0;
            for (int i = 1; i <= 2; i++) {
                final Money dueInterest = emiCalculator.getDueAmounts(model, dueDate(i - 1), dueDate(i), repaymentDate).getDueInterest();
                emiCalculator.payInterest(model, dueDate(i - 1), dueDate(i), repaymentDate, dueInterest);
                if (i == 1) {
                    final Money duePrincipal = emiCalculator.getDueAmounts(model, dueDate(0), dueDate(1), repaymentDate).getDuePrincipal();
                    emiCalculator.payPrincipal(model, dueDate(0), dueDate(1), repaymentDate, duePrincipal);
                    paidPrincipal = toDouble(duePrincipal);
                }
            }
            final double expected = interest(1000.0, disbursementDate, prepaymentDate) + interest(350.0, prepaymentDate, repaymentDate)
                    + interest(350.0 - paidPrincipal, repaymentDate, dueDate(5));

            for (LocalDate reAmortizationDate : List.of(LocalDate.of(2026, 3, 30), LocalDate.of(2026, 4, 13))) {
                emiCalculator.recalculateModelOverdueAmountsTillDate(model, reAmortizationDate, false);
                emiCalculator.updateModelRepaymentPeriodsDuringReAmortization(model, reAmortizationDate);
                Assertions.assertTrue(model.repaymentPeriods().get(1).isFullyPaid());
                assertPrincipalOfSchedule(model, 350.0 - paidPrincipal);
            }
            assertInterestAtMaturity(model, expected);
        }
    }

    /**
     * An early payment pays interest on installment 3 that belongs to installment 2, because installment 2 is already
     * complete. A chargeback then opens installment 2 again. The interest must be billed one time.
     * <p>
     * The loan: 1000.00 on 10 January 2026, 9.99%, 365/actual, 6 monthly installments. A refund on 23 January and two
     * early repayments pay installments 1, 2 and 6 and a part of installment 5.
     */
    @Nested
    public class ChargebackAfterEarlyPayment {

        private static final double INTEREST_TOLERANCE = 0.03;

        private final LocalDate disbursementDate = LocalDate.of(2026, 1, 10);
        private final LocalDate maturityDate = LocalDate.of(2026, 7, 10);

        private ProgressiveLoanInterestScheduleModel model;
        private double principalBalance;
        private double expectedInterest;
        private LocalDate balanceDate;

        private LocalDate dueDate(final int installmentNumber) {
            return disbursementDate.plusMonths(installmentNumber);
        }

        private void changeBalance(final LocalDate date, final double change) {
            expectedInterest += principalBalance * 0.0999 / 365 * ChronoUnit.DAYS.between(balanceDate, date);
            principalBalance += change;
            balanceDate = date;
        }

        private void createModel() {
            Mockito.when(loanProductRelatedDetail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.valueOf(9.99));
            Mockito.when(loanProductRelatedDetail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_365.getValue());
            Mockito.when(loanProductRelatedDetail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
            Mockito.when(loanProductRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
            Mockito.when(loanProductRelatedDetail.getRepayEvery()).thenReturn(1);
            Mockito.when(loanProductRelatedDetail.getCurrencyData()).thenReturn(currency);
            Mockito.when(loanProductRelatedDetail.isInterestRecalculationEnabled()).thenReturn(true);
            Mockito.when(loanProductRelatedDetail.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
            threadLocalContextUtil.when(ThreadLocalContextUtil::getBusinessDate).thenReturn(LocalDate.of(2026, 9, 1));

            final List<LoanScheduleModelRepaymentPeriod> periods = new ArrayList<>();
            for (int i = 1; i <= 6; i++) {
                periods.add(periodData(dueDate(i - 1), dueDate(i)));
            }
            model = emiCalculator.generatePeriodInterestScheduleModel(periods, loanProductRelatedDetail, null, mc);
            emiCalculator.addDisbursement(model, disbursementDate, toMoney(1000.0));
            principalBalance = 1000.0;
            expectedInterest = 0.0;
            balanceDate = disbursementDate;
        }

        private double payPrincipal(final int installmentNumber, final LocalDate date, final double maximum) {
            final Money due = emiCalculator.getDueAmounts(model, dueDate(installmentNumber - 1), dueDate(installmentNumber), date)
                    .getDuePrincipal();
            final Money outstanding = due.minus(model.repaymentPeriods().get(installmentNumber - 1).getPaidPrincipal());
            final Money amount = MathUtil.min(outstanding, toMoney(maximum), false);
            emiCalculator.payPrincipal(model, dueDate(installmentNumber - 1), dueDate(installmentNumber), date, amount);
            changeBalance(date, -toDouble(amount));
            return maximum - toDouble(amount);
        }

        /**
         * Pays the interest first, and then the principal. Returns the amount that is left.
         */
        private double payInstallment(final int installmentNumber, final LocalDate date, final double maximum) {
            final Money interest = emiCalculator.getDueAmounts(model, dueDate(installmentNumber - 1), dueDate(installmentNumber), date)
                    .getDueInterest().minus(model.repaymentPeriods().get(installmentNumber - 1).getPaidInterest());
            final Money paidInterest = MathUtil.min(interest, toMoney(maximum), false);
            emiCalculator.payInterest(model, dueDate(installmentNumber - 1), dueDate(installmentNumber), date, paidInterest);
            return payPrincipal(installmentNumber, date, maximum - toDouble(paidInterest));
        }

        private void createPrepaidModel(final double lastPayment, final LocalDate lastPaymentDate) {
            createModel();
            double left = payPrincipal(6, LocalDate.of(2026, 1, 23), 357.0);
            payPrincipal(5, LocalDate.of(2026, 1, 23), left);
            payInstallment(1, LocalDate.of(2026, 1, 24), 1000.0);
            payInstallment(2, LocalDate.of(2026, 1, 25), 1000.0);
            left = lastPayment;
            for (int i = 3; i <= 5 && left > 0.0; i++) {
                left = payInstallment(i, lastPaymentDate, left);
            }
        }

        private void chargeback(final LocalDate date, final double amount) {
            emiCalculator.creditPrincipal(model, date, toMoney(amount));
            changeBalance(date, amount);
        }

        private void assertInterestAtMaturity() {
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, maturityDate, false);
            changeBalance(maturityDate, 0.0);
            Assertions.assertEquals(principalBalance, toDouble(model.getTotalDuePrincipal()) - toDouble(model.getTotalPaidPrincipal()),
                    0.001);
            Assertions.assertEquals(expectedInterest, toDouble(model.getTotalDueInterest()), INTEREST_TOLERANCE);
        }

        @ParameterizedTest
        @CsvSource({ "2026-03-08, 254.0, 2026-03-09", "2026-03-08, 254.0, 2026-03-10", "2026-03-08, 254.0, 2026-03-25",
                "2026-03-01, 254.0, 2026-03-02", "2026-03-08, 100.0, 2026-03-09", "2026-03-08, 1.5, 2026-03-09",
                "2026-03-20, 254.0, 2026-03-21", "2026-03-20, 254.0, 2026-04-20" })
        public void interestOfTheCompletedInstallmentIsNotBilledAgain(final LocalDate paymentDate, final double payment,
                final LocalDate chargebackDate) {
            createPrepaidModel(payment, paymentDate);
            chargeback(chargebackDate, 186.0);
            assertInterestAtMaturity();
        }

        @ParameterizedTest
        @CsvSource({ "2026-03-09, 2026-03-09", "2026-03-09, 2026-03-10", "2026-03-09, 2026-03-25", "2026-03-25, 2026-04-20" })
        public void twoChargebacksDoNotBillTheInterestAgain(final LocalDate firstDate, final LocalDate secondDate) {
            createPrepaidModel(254.0, LocalDate.of(2026, 3, 8));
            chargeback(firstDate, 100.0);
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, secondDate, false);
            chargeback(secondDate, 86.0);
            assertInterestAtMaturity();
        }

        /**
         * The accrual contains the due interest of the past installments and the interest of the current installment up
         * to the date.
         */
        private void assertAccruedInterest(final LocalDate date) {
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, date, false);
            changeBalance(date, 0.0);
            double accruedInterest = 0.0;
            for (final RepaymentPeriod period : model.repaymentPeriods()) {
                if (period.getDueDate().isBefore(date)) {
                    accruedInterest += toDouble(period.getDueInterest());
                } else if (period.getFromDate().isBefore(date)) {
                    accruedInterest += toDouble(
                            emiCalculator.getPeriodInterestTillDate(model, period.getFromDate(), period.getDueDate(), date, false, true));
                }
            }
            Assertions.assertEquals(expectedInterest, accruedInterest, INTEREST_TOLERANCE, "accrued interest on " + date);
        }

        @ParameterizedTest
        @CsvSource({ "2026-03-08, 254.0, 2026-03-09", "2026-03-08, 254.0, 2026-03-10", "2026-03-08, 100.0, 2026-03-09",
                "2026-03-20, 254.0, 2026-03-21", "2026-03-20, 254.0, 2026-04-20" })
        public void accrualContainsTheInterestThatIsPaidOnALaterInstallment(final LocalDate paymentDate, final double payment,
                final LocalDate chargebackDate) {
            createPrepaidModel(payment, paymentDate);
            chargeback(chargebackDate, 186.0);
            for (LocalDate date = chargebackDate; !date.isAfter(maturityDate); date = date.plusDays(1)) {
                assertAccruedInterest(date);
            }
        }

        /**
         * An early end of the loan removes the later installments. The interest that is already paid there returns to
         * the current installment.
         */
        @ParameterizedTest
        @CsvSource({ "2026-03-08, 254.0, 2026-03-09, 2", "2026-03-08, 100.0, 2026-03-09, 2", "2026-03-20, 254.0, 2026-03-21, 3" })
        public void removedLaterInstallmentsReturnTheirInterest(final LocalDate paymentDate, final double payment,
                final LocalDate chargebackDate, final int currentInstallment) {
            createPrepaidModel(payment, paymentDate);
            chargeback(chargebackDate, 186.0);
            model.removeRepaymentPeriodsAfter(model.repaymentPeriods().get(currentInstallment - 1));
            Assertions.assertEquals(currentInstallment, model.repaymentPeriods().size());
            assertAccruedInterest(chargebackDate);
        }

        /**
         * The re-age removes the later installments. The interest that is already paid there stays paid.
         */
        @ParameterizedTest
        @CsvSource({ "2026-03-08, 254.0, 2026-03-09, 2026-03-09", "2026-03-08, 254.0, 2026-03-09, 2026-03-10",
                "2026-03-08, 254.0, 2026-03-09, 2026-03-25", "2026-03-20, 254.0, 2026-03-21, 2026-04-02" })
        public void reAgeAfterTheChargebackKeepsTheInterest(final LocalDate paymentDate, final double payment,
                final LocalDate chargebackDate, final LocalDate reAgeDate) {
            createPrepaidModel(payment, paymentDate);
            chargeback(chargebackDate, 186.0);
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, reAgeDate, false);
            changeBalance(reAgeDate, 0.0);

            final EqualAmortizationValues noCharges = new EqualAmortizationValues(toMoney(0.0), 3, toMoney(0.0), toMoney(0.0));
            emiCalculator.reAgeEqualAmortization(model, reAgeDate,
                    LoanReAgeParameterData.of(PeriodFrequencyType.MONTHS, 1, reAgeDate.plusMonths(1), 3,
                            LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_PAYABLE_INTEREST),
                    toMoney(0.0), noCharges, new OutstandingDetails(toMoney(0.0), toMoney(0.0)));

            Assertions.assertEquals(principalBalance, toDouble(model.getTotalDuePrincipal()) - toDouble(model.getTotalPaidPrincipal()),
                    0.001);
            Assertions.assertEquals(expectedInterest, toDouble(model.getTotalDueInterest()), INTEREST_TOLERANCE);
        }

        @ParameterizedTest
        @CsvSource({ "2026-03-10", "2026-04-15" })
        public void theOpenedInstallmentCanBePaidAgain(final LocalDate repaymentDate) {
            createPrepaidModel(254.0, LocalDate.of(2026, 3, 8));
            chargeback(LocalDate.of(2026, 3, 9), 186.0);
            emiCalculator.recalculateModelOverdueAmountsTillDate(model, repaymentDate, false);
            payInstallment(2, repaymentDate, 1000.0);
            assertInterestAtMaturity();
        }
    }
}
