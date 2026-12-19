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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The configuration of a loan keeps the frequency its rate was entered in. The progressive engine reads it to charge a
 * rate entered per day as entered, so it must not be the repayment frequency.
 */
class LoanApplicationTermsConfigurationDetailsTest {

    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_EVEN);
    private static final CurrencyData CURRENCY = new CurrencyData("USD", "USD", 2, 1, "$", "USD");

    @ParameterizedTest
    @EnumSource(value = PeriodFrequencyType.class, names = { "DAYS", "WEEKS", "MONTHS", "YEARS", "WHOLE_TERM" })
    void configurationHoldsTheInterestFrequencyNotTheRepaymentFrequency(PeriodFrequencyType interestFrequency) {
        final LoanApplicationTerms terms = new LoanApplicationTerms.Builder().currency(CURRENCY)
                .principal(Money.of(CURRENCY, BigDecimal.valueOf(10_000), MC)).loanTermFrequency(4)
                .loanTermPeriodFrequencyType(PeriodFrequencyType.MONTHS).numberOfRepayments(4).repaymentEvery(1)
                .repaymentPeriodFrequencyType(PeriodFrequencyType.MONTHS).interestRatePerPeriod(new BigDecimal("0.1"))
                .interestRatePeriodFrequencyType(interestFrequency).annualNominalInterestRate(new BigDecimal("36.5"))
                .daysInMonthType(DaysInMonthType.ACTUAL).daysInYearType(DaysInYearType.ACTUAL)
                .interestMethod(InterestMethod.DECLINING_BALANCE).inArrearsTolerance(Money.zero(CURRENCY, MC)).mc(MC).build();

        final ILoanConfigurationDetails configuration = terms.toLoanConfigurationDetails();

        assertEquals(interestFrequency, configuration.getInterestPeriodFrequencyType());
        assertEquals(PeriodFrequencyType.MONTHS, configuration.getRepaymentPeriodFrequencyType());
        assertEquals(0, new BigDecimal("0.1").compareTo(configuration.getNominalInterestRatePerPeriod()));
        assertEquals(0, new BigDecimal("36.5").compareTo(configuration.getAnnualNominalInterestRate()));
    }

    /**
     * The model data carries an annual rate and no interest frequency. Its repayment frequency must not be taken for
     * one, or a loan repaid per day with an annual rate would be charged as a rate entered per day.
     */
    @ParameterizedTest
    @ValueSource(strings = { "DAYS", "WEEKS", "MONTHS", "YEARS" })
    void aRateOfTheModelDataIsAnAnnualRateWhateverTheRepaymentFrequency(String repaymentFrequencyType) {
        final LocalDate date = LocalDate.of(2024, 1, 1);
        final LoanRepaymentScheduleModelData modelData = new LoanRepaymentScheduleModelData(date, CURRENCY, BigDecimal.valueOf(10_000),
                date, 4, 1, repaymentFrequencyType, new BigDecimal("36.5"), false, DaysInMonthType.ACTUAL, DaysInYearType.ACTUAL, null,
                null, null, true, null, InterestMethod.DECLINING_BALANCE, false, false, null);

        final ILoanConfigurationDetails configuration = LoanApplicationTerms.assembleFrom(modelData, MC).toLoanConfigurationDetails();

        assertEquals(PeriodFrequencyType.YEARS, configuration.getInterestPeriodFrequencyType());
        assertEquals(PeriodFrequencyType.valueOf(repaymentFrequencyType), configuration.getRepaymentPeriodFrequencyType());
        assertEquals(0, new BigDecimal("36.5").compareTo(configuration.getNominalInterestRatePerPeriod()));
        assertEquals(0, new BigDecimal("36.5").compareTo(configuration.getAnnualNominalInterestRate()));
    }
}
