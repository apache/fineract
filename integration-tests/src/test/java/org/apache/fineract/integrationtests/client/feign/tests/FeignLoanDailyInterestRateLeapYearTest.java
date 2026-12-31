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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 0.1% a day with ACTUAL days in year: every installment is charged the outstanding principal * 0.1% * its days, in a
 * leap year, across a year end and in a non leap year. January 2024 on 10,000 is 310.00, not 36.5% / 366 * 31 = 309.15.
 */
public class FeignLoanDailyInterestRateLeapYearTest extends FeignLoanTestBase {

    private static final double PRINCIPAL = 10000.0;
    private static final double DAILY_RATE = 0.1;
    private static final int PER_DAY = 0;

    @ParameterizedTest
    @ValueSource(strings = { "01 January 2024", "15 December 2023", "01 January 2025" })
    void cumulativeLoanChargesTheRateEnteredPerDay(String startDate) {
        assertScheduleInterest(fourInstallmentsCumulative(), startDate);
    }

    /** 12% for 3 installments of 30 days is 4% for 30 days: 400.00 on 10,000, not 398.91 as with 366 days. */
    @Test
    void cumulativeLoanWithDailyRepaymentsChargesTheWholeTermRateAsEntered() {
        final String startDate = "01 January 2024";
        runAt(startDate, () -> {
            final Long clientId = createClient(startDate);
            final Long productId = createLoanProduct(fourInstallmentsCumulative()//
                    .principal(PRINCIPAL)//
                    .maxPrincipal(PRINCIPAL)//
                    .numberOfRepayments(3)//
                    .repaymentEvery(30)//
                    .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS_L)//
                    .interestRatePerPeriod(12.0)//
                    .interestRateFrequencyType(LoanTestData.InterestRateFrequencyType.WHOLE_TERM)//
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)//
                    .daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL)//
                    .daysInYearType(LoanTestData.DaysInYearType.ACTUAL));
            final Long loanId = applyForLoan(LoanRequestBuilders.applyCumulativeLoan(clientId, productId, startDate, PRINCIPAL, 3, 12.0)//
                    .loanTermFrequency(90)//
                    .loanTermFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS)//
                    .repaymentEvery(30)//
                    .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.DAYS));
            approveLoan(loanId, LoanRequestBuilders.approveLoan(PRINCIPAL, startDate));
            disburseLoan(loanId, LoanRequestBuilders.disburseLoan(PRINCIPAL, startDate));

            final BigDecimal firstInterest = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().get(1).getInterestOriginalDue();
            assertEquals(0, new BigDecimal("400.00").compareTo(firstInterest),
                    () -> "interest of the first installment was " + firstInterest);
        });
    }

    private void assertScheduleInterest(PostLoanProductsRequest product, String startDate) {
        runAt(startDate, () -> {
            final Long clientId = createClient(startDate);
            final Long productId = createLoanProduct(product//
                    .principal(PRINCIPAL)//
                    .maxPrincipal(PRINCIPAL)//
                    .interestRatePerPeriod(DAILY_RATE)//
                    .interestRateFrequencyType(PER_DAY)//
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY)//
                    .daysInMonthType(LoanTestData.DaysInMonthType.ACTUAL)//
                    .daysInYearType(LoanTestData.DaysInYearType.ACTUAL));

            final PostLoansRequest application = LoanRequestBuilders.applyCumulativeLoan(clientId, productId, startDate, PRINCIPAL, 4,
                    DAILY_RATE);
            final Long loanId = applyForLoan(application);
            approveLoan(loanId, LoanRequestBuilders.approveLoan(PRINCIPAL, startDate));
            disburseLoan(loanId, LoanRequestBuilders.disburseLoan(PRINCIPAL, startDate));

            // period 0 is the disbursement
            final var periods = getLoanDetails(loanId).getRepaymentSchedule().getPeriods();
            BigDecimal outstanding = BigDecimal.valueOf(PRINCIPAL);
            for (var period : periods.subList(1, periods.size())) {
                final long days = ChronoUnit.DAYS.between(period.getFromDate(), period.getDueDate());
                final BigDecimal expected = outstanding.multiply(new BigDecimal("0.001")).multiply(BigDecimal.valueOf(days)).setScale(2,
                        RoundingMode.HALF_EVEN);
                final BigDecimal interest = period.getInterestOriginalDue();
                assertEquals(0, expected.compareTo(interest),
                        () -> "interest of the installment due " + period.getDueDate() + " was " + interest + ", expected " + expected);
                outstanding = outstanding.subtract(period.getPrincipalDue());
            }
        });
    }
}
