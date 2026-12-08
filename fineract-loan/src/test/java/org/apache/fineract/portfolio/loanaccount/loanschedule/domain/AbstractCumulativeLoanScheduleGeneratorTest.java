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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.monetary.mapper.CurrencyMapper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

class AbstractCumulativeLoanScheduleGeneratorTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, 0);
    private static final LocalDate FROM_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 1, 31);

    private static MockedStatic<MoneyHelper> moneyHelperMock;

    private final AbstractCumulativeLoanScheduleGenerator generator = new CumulativeFlatInterestLoanScheduleGenerator(
            mock(ScheduledDateGenerator.class), mock(PaymentPeriodsInOneYearCalculator.class), mock(LoanTransactionRepository.class),
            mock(CurrencyMapper.class));

    @BeforeAll
    static void setUpStatics() {
        moneyHelperMock = mockStatic(MoneyHelper.class);
        moneyHelperMock.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelperMock.when(MoneyHelper::getMathContext).thenReturn(new MathContext(MoneyHelper.PRECISION, RoundingMode.HALF_EVEN));
    }

    @AfterAll
    static void tearDownStatics() {
        moneyHelperMock.close();
    }

    // 30-day period. 102.15 for 1 day is exactly 3.405, but 102.15 / 30 in double gives 3.4050000000000002, which
    // rounds to 3.41 instead of 3.40. 104.85 gives 3.4949999999999997 instead of 3.495, so 3.49 instead of 3.50.
    // 3.00 for 10 days is 1.00 either way.
    @ParameterizedTest
    @CsvSource({ "102.15, 1, 3.40", "104.85, 1, 3.50", "3.00, 10, 1.00" })
    void periodInterestTillDateRoundsTheExactProratedInterest(final String interestCharged, final int daysAccrued, final String expected) {
        final LoanRepaymentScheduleInstallment installment = installment(new BigDecimal(interestCharged));

        final Money interest = generator.getPeriodInterestTillDate(installment, FROM_DATE.plusDays(daysAccrued));

        assertThat(interest.getAmount()).isEqualByComparingTo(expected);
    }

    private static LoanRepaymentScheduleInstallment installment(final BigDecimal interestCharged) {
        final LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        when(loanProductRelatedDetail.getCurrency()).thenReturn(USD);
        final Loan loan = mock(Loan.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loan.getInterestChargedFromDate()).thenReturn(FROM_DATE);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getLoan()).thenReturn(loan);
        when(installment.getFromDate()).thenReturn(FROM_DATE);
        when(installment.getDueDate()).thenReturn(DUE_DATE);
        when(installment.getInterestCharged()).thenReturn(interestCharged);
        return installment;
    }
}
