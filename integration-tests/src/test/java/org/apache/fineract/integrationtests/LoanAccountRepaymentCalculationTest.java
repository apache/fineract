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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class LoanAccountRepaymentCalculationTest extends FeignLoanTestBase {

    @ParameterizedTest(name = "down payment {0}, installment amount in multiples of {1}")
    @CsvSource({ "true, , 312.5 312.5 312.5 312.5", //
            "true, 1, 312.0 313.0 313.0 312.0", //
            "false, , 416.67 416.67 416.66", //
            "false, 1, 417.0 417.0 416.0" })
    public void loanAccountRepaymentScheduleCalculationTest(final Boolean enableDownPayment, final String installmentAmountInMultiplesOf,
            final String expectedInstallmentAmounts) {
        try {

            // Set business date
            LocalDate disbursementDate = LocalDate.of(2023, 3, 3);

            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                    new PutGlobalConfigurationsRequest().enabled(true));
            updateBusinessDate(disbursementDate.toString());

            // Loan ExternalId
            String loanExternalIdStr = UUID.randomUUID().toString();

            // down-payment configuration
            BigDecimal disbursedAmountPercentageForDownPayment = BigDecimal.valueOf(25);
            Boolean enableAutoRepaymentForDownPayment = false;

            final Long clientId = createClient();

            final GetLoanProductsProductIdResponse getLoanProductsProductResponse = createLoanProductWithEnableDownPaymentAndMultipleDisbursements(
                    enableDownPayment, enableDownPayment ? "25" : null, enableAutoRepaymentForDownPayment, installmentAmountInMultiplesOf);

            assertNotNull(getLoanProductsProductResponse);
            assertEquals(enableDownPayment, getLoanProductsProductResponse.getEnableDownPayment());
            if (enableDownPayment) {
                assertEquals(0, getLoanProductsProductResponse.getDisbursedAmountPercentageForDownPayment()
                        .compareTo(disbursedAmountPercentageForDownPayment));
                assertEquals(enableAutoRepaymentForDownPayment, getLoanProductsProductResponse.getEnableAutoRepaymentForDownPayment());
            }

            // create loan account with amount 1250
            final Long loanId = createLoanAccountMultipleRepaymentsDisbursement(clientId, getLoanProductsProductResponse.getId(), 1250.0,
                    loanExternalIdStr, LoanProductTestBuilder.DEFAULT_STRATEGY);

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);

            // verify down-payment details for Loan
            assertNotNull(loanDetails);
            assertEquals(enableDownPayment, loanDetails.getEnableDownPayment());
            if (enableDownPayment) {
                assertEquals(0,
                        loanDetails.getDisbursedAmountPercentageForDownPayment().compareTo(disbursedAmountPercentageForDownPayment));
                assertEquals(enableAutoRepaymentForDownPayment, loanDetails.getEnableAutoRepaymentForDownPayment());
            }

            verifySchedule(loanDetails, enableDownPayment, expectedInstallmentAmounts);

            // disbursement
            disburseLoan(loanId, "03 March 2023", 1250.0);

            verifySchedule(getLoanDetails(loanId), enableDownPayment, expectedInstallmentAmounts);

        } finally {
            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                    new PutGlobalConfigurationsRequest().enabled(false));
        }

    }

    /**
     * Checks the installments of the schedule. A down payment installment starts and ends on the disbursement date.
     * Each regular installment covers one month.
     */
    private void verifySchedule(GetLoansLoanIdResponse loanDetails, boolean downPayment, String expectedInstallmentAmounts) {
        assertNotNull(loanDetails.getRepaymentSchedule());
        final String[] amounts = expectedInstallmentAmounts.split(" ", -1);
        LocalDate fromDate = LocalDate.of(2023, 3, 3);
        LocalDate dueDate = downPayment ? fromDate : fromDate.plusMonths(1);
        for (int period = 1; period <= amounts.length; period++) {
            verifyPeriodDetails(loanDetails.getRepaymentSchedule().getPeriods().get(period), Double.parseDouble(amounts[period - 1]),
                    period, fromDate, dueDate, false);
            fromDate = dueDate;
            dueDate = dueDate.plusMonths(1);
        }
    }

    private void verifyPeriodDetails(GetLoansLoanIdRepaymentPeriod period, double expectedAmount, int expectedPeriodNumber,
            LocalDate expectedPeriodFromDate, LocalDate expectedPeriodDueDate, boolean isComplete) {
        assertEquals(expectedPeriodNumber, period.getPeriod());
        assertEquals(expectedPeriodFromDate, period.getFromDate());
        assertEquals(expectedPeriodDueDate, period.getDueDate());
        assertEquals(expectedAmount, Utils.getDoubleValue(period.getTotalInstallmentAmountForPeriod()));
        assertEquals(isComplete, period.getComplete());
    }

    private Long createLoanAccountMultipleRepaymentsDisbursement(final Long clientId, final Long loanProductId,
            final Double principalAmount, final String externalId, final String repaymentStrategy) {

        final PostLoansRequest application = LoanRequestBuilders.applyLoan(clientId, loanProductId, "03 March 2023", principalAmount, 3)//
                .externalId(externalId)//
                .transactionProcessingStrategyCode(repaymentStrategy);

        final Long loanId = loanHelper.applyForLoan(application).getLoanId();
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1250.0, "03 March 2023"));
        return loanId;
    }

    private GetLoanProductsProductIdResponse createLoanProductWithEnableDownPaymentAndMultipleDisbursements(Boolean enableDownPayment,
            String disbursedAmountPercentageForDownPayment, boolean enableAutoRepaymentForDownPayment,
            String installmentAmountInMultiplesOf) {
        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withPrincipal("1000").withRepaymentTypeAsMonth()
                .withRepaymentAfterEvery("1").withNumberOfRepayments("3").withRepaymentTypeAsMonth().withinterestRatePerPeriod("0")
                .withInterestRateFrequencyTypeAsMonths().withInterestTypeAsDecliningBalance().withAmortizationTypeAsEqualInstallments()
                .withInterestCalculationPeriodTypeAsRepaymentPeriod(true).withDaysInMonth("30").withDaysInYear("365")
                .withMoratorium("0", "0").withMultiDisburse().withDisallowExpectedDisbursements(true)
                .withEnableDownPayment(enableDownPayment, disbursedAmountPercentageForDownPayment, enableAutoRepaymentForDownPayment)
                .withInstallmentAmountInMultiplesOf(installmentAmountInMultiplesOf).buildRequest(null));
        return retrieveLoanProduct(loanProductId);
    }

}
