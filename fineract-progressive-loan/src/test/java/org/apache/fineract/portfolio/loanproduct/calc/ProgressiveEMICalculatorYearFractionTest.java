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
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.InterestCalculationPeriodMethod;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ProgressiveEMICalculatorYearFractionTest {

    private static final CurrencyData EUR = new CurrencyData("EUR", "EUR", 2, 1, "€", "EUR");
    private static final BigDecimal ONE_TWELFTH = new BigDecimal("0.0833333333333333333");
    private final ProgressiveEMICalculator emiCalculator = new ProgressiveEMICalculator(new DefaultScheduledDateGenerator());

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void monthlyThirty360YearFractionIsOneTwelfthEvenWhenThePeriodStartsOnThePreviousDueDate() {
        final ProgressiveLoanInterestScheduleModel model = monthlyThirty360Model();
        LocalDate cursor = LocalDate.of(2026, 1, 1);
        for (final RepaymentPeriod period : model.repaymentPeriods()) {
            assertThat(emiCalculator.calculateYearFraction(model, cursor, period.getDueDate())).isEqualByComparingTo(ONE_TWELFTH);
            cursor = period.getDueDate();
        }
        assertThat(emiCalculator.calculateYearFraction(model, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1)))
                .isEqualByComparingTo(ONE_TWELFTH);
    }

    private ProgressiveLoanInterestScheduleModel monthlyThirty360Model() {
        final ILoanConfigurationDetails detail = Mockito.mock(ILoanConfigurationDetails.class);
        Mockito.when(detail.getCurrencyData()).thenReturn(EUR);
        Mockito.when(detail.getInterestMethod()).thenReturn(InterestMethod.DECLINING_BALANCE);
        Mockito.when(detail.getInterestCalculationPeriodMethod()).thenReturn(InterestCalculationPeriodMethod.DAILY);
        Mockito.when(detail.isAllowPartialPeriodInterestCalculation()).thenReturn(false);
        Mockito.when(detail.getGraceOnPrincipalPayment()).thenReturn(0);
        Mockito.when(detail.getGraceOnInterestPayment()).thenReturn(0);
        Mockito.when(detail.isAllowFullTermForTranche()).thenReturn(false);
        Mockito.when(detail.isInterestRecognitionOnDisbursementDate()).thenReturn(false);
        Mockito.when(detail.getDaysInYearCustomStrategy()).thenReturn(null);
        Mockito.when(detail.getAnnualNominalInterestRate()).thenReturn(new BigDecimal("12"));
        Mockito.when(detail.getDaysInYearType()).thenReturn(DaysInYearType.DAYS_360.getValue());
        Mockito.when(detail.getDaysInMonthType()).thenReturn(DaysInMonthType.DAYS_30.getValue());
        Mockito.when(detail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        Mockito.when(detail.getRepayEvery()).thenReturn(1);

        final MathContext mc = MoneyHelper.getMathContext();
        final List<LoanScheduleModelRepaymentPeriod> periods = new ArrayList<>();
        LocalDate from = LocalDate.of(2026, 1, 1);
        for (int i = 0; i < 6; i++) {
            final LocalDate due = from.plusMonths(1);
            periods.add(LoanScheduleModelRepaymentPeriod.repayment(0, from, due, null, null, null, null, null, null, false, mc));
            from = due;
        }
        final ProgressiveLoanInterestScheduleModel model = emiCalculator.generatePeriodInterestScheduleModel(periods, detail, null, mc);
        emiCalculator.addDisbursement(model, LocalDate.of(2026, 1, 1),
                Money.of(new MonetaryCurrency("EUR", 2, 1), new BigDecimal("10000")));
        return model;
    }
}
