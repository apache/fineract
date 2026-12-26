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
package org.apache.fineract.portfolio.loanaccount.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.common.domain.DaysInMonthType;
import org.apache.fineract.portfolio.common.domain.DaysInYearType;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.InterestMethod;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The configuration the progressive engine reads is made from the loan. A rate entered per day is charged as entered
 * only when the configuration says the rate was entered per day, so the interest frequency of the loan, not its
 * repayment frequency, has to reach it.
 */
class LoanConfigurationDetailsMapperTest {

    @ParameterizedTest
    @EnumSource(value = PeriodFrequencyType.class, names = { "DAYS", "WEEKS", "MONTHS", "YEARS", "WHOLE_TERM" })
    void theConfigurationHoldsTheInterestFrequencyOfTheLoan(PeriodFrequencyType interestFrequency) {
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(detail.getInterestPeriodFrequencyType()).thenReturn(interestFrequency);
        when(detail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        when(detail.getNominalInterestRatePerPeriod()).thenReturn(new BigDecimal("0.1"));
        when(detail.getAnnualNominalInterestRate()).thenReturn(new BigDecimal("36.5"));
        when(detail.getDaysInYearType()).thenReturn(DaysInYearType.ACTUAL.getValue());
        when(detail.getDaysInMonthType()).thenReturn(DaysInMonthType.ACTUAL.getValue());
        when(detail.getInterestMethod()).thenReturn(InterestMethod.DECLINING_BALANCE);
        final Loan loan = mock(Loan.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, 1));

        final ILoanConfigurationDetails configuration = LoanConfigurationDetailsMapper.map(loan, null);

        assertEquals(interestFrequency, configuration.getInterestPeriodFrequencyType());
        assertEquals(PeriodFrequencyType.MONTHS, configuration.getRepaymentPeriodFrequencyType());
        assertEquals(0, new BigDecimal("0.1").compareTo(configuration.getNominalInterestRatePerPeriod()));
        assertEquals(0, new BigDecimal("36.5").compareTo(configuration.getAnnualNominalInterestRate()));
    }
}
