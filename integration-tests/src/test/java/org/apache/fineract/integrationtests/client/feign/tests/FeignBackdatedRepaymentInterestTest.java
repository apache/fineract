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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.DaysInMonthType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.DaysInYearType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.InterestCalculationPeriodType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.InterestRecalculationCompoundingMethod;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.RecalculationCompoundingFrequencyType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.RecalculationRestFrequencyType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.RescheduleStrategyMethod;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.TransactionProcessingStrategyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class FeignBackdatedRepaymentInterestTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "22 November 2021";

    // FINERACT-1531: entering a repayment after its effective date must not split the next monthly interest period.
    @ParameterizedTest
    @MethodSource("postingDatesAndCompoundingMethods")
    void repaymentEffectiveOnDueDatePreservesNextInstallmentInterest(String postingDate, int compoundingMethod) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = disburseLoanWithRecalculation(compoundingMethod, InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD);
            updateBusinessDate("22 December 2021");
            addRepayment(loanId, repayment(8627.0, "22 December 2021"));
            updateBusinessDate("22 January 2022");
            addRepayment(loanId, repayment(8627.0, "22 January 2022"));
            updateBusinessDate(postingDate);
            addRepayment(loanId, repayment(8627.0, "22 February 2022"));

            var schedule = getLoanDetails(loanId).getRepaymentSchedule();
            var fourth = schedule.getPeriods().get(4);
            assertThat(fourth.getDueDate()).isEqualTo(LocalDate.of(2022, 3, 22));
            assertThat(fourth.getInterestDue()).isEqualByComparingTo("253.74");
            assertThat(fourth.getPrincipalDue()).isEqualByComparingTo("8373.26");
            assertThat(schedule.getTotalInterestCharged()).isEqualByComparingTo("1764.57");
        });
    }

    @Test
    void dailyInterestIsRoundedOnceForTheWholePeriod() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = disburseLoanWithRecalculation(InterestRecalculationCompoundingMethod.NONE, InterestCalculationPeriodType.DAILY);
            var original = getLoanDetails(loanId).getRepaymentSchedule().getPeriods();
            assertThat(original.get(2).getInterestDue()).isEqualByComparingTo("426.73");
            // Rounding the first 10 days and the remaining 21 separately would charge 137.66 + 289.08.
            updateBusinessDate("01 January 2022");
            addRepayment(loanId, repayment(original.get(1).getTotalDueForPeriod().doubleValue(), "22 December 2021"));
            var second = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().get(2);
            assertThat(second.getInterestDue()).isEqualByComparingTo(original.get(2).getInterestDue());
        });
    }

    private Long disburseLoanWithRecalculation(int compoundingMethod, int calculationPeriod) {
        Long clientId = createClient(DISBURSEMENT_DATE);
        var product = fourInstallmentsCumulativeWithInterestRecalculation()//
                .principal(50000.0).maxPrincipal(50000.0).numberOfRepayments(6).installmentAmountInMultiplesOf(1)//
                .interestCalculationPeriodType(calculationPeriod).interestRatePerPeriod(12.0)//
                .allowPartialPeriodInterestCalculation(calculationPeriod == InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD)//
                .daysInMonthType(DaysInMonthType.ACTUAL).daysInYearType(DaysInYearType.ACTUAL)//
                .rescheduleStrategyMethod(RescheduleStrategyMethod.RESCHEDULE_NEXT_REPAYMENTS)//
                .recalculationRestFrequencyType(RecalculationRestFrequencyType.DAILY).recalculationRestFrequencyInterval(1)//
                .transactionProcessingStrategyCode(TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY)
                .interestRecalculationCompoundingMethod(compoundingMethod);
        if (compoundingMethod != InterestRecalculationCompoundingMethod.NONE) {
            product.recalculationCompoundingFrequencyType(RecalculationCompoundingFrequencyType.SAME_AS_REPAYMENT_PERIOD);
        }
        Long productId = createLoanProduct(product);
        Long loanId = applyForLoan(LoanRequestBuilders.applyLoan(clientId, productId, DISBURSEMENT_DATE, 50000.0, 6)
                .interestCalculationPeriodType(calculationPeriod).interestRatePerPeriod(BigDecimal.valueOf(12)));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(50000.0, DISBURSEMENT_DATE));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(50000.0, DISBURSEMENT_DATE));
        return loanId;
    }

    private static Stream<Arguments> postingDatesAndCompoundingMethods() {
        return Stream
                .of(InterestRecalculationCompoundingMethod.NONE, InterestRecalculationCompoundingMethod.INTEREST,
                        InterestRecalculationCompoundingMethod.FEE)
                .flatMap(method -> Stream.of("22 February 2022", "16 March 2022", "17 March 2022").map(date -> Arguments.of(date, method)));
    }
}
