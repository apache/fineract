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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.client.models.PutLoanProductsProductIdResponse;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class FixedLengthLoanProductIntegrationTest extends FeignLoanTestBase {

    @Test
    public void testCreateReadUpdateReadLoanProductWithFixedLength() {
        PostLoanProductsRequest loanProductsRequest = fixedLengthLoanProduct(4);
        Long loanProductId = createLoanProduct(loanProductsRequest);
        Assertions.assertNotNull(loanProductId);

        GetLoanProductsProductIdResponse getLoanProductsProductIdResponse = retrieveLoanProduct(loanProductId);
        Assertions.assertEquals(4, getLoanProductsProductIdResponse.getFixedLength());

        PutLoanProductsProductIdRequest updateRequest = new PutLoanProductsProductIdRequest().fixedLength(5).locale(LoanTestData.LOCALE);
        PutLoanProductsProductIdResponse putLoanProductsProductIdResponse = updateLoanProduct(loanProductId, updateRequest);
        Assertions.assertNotNull(putLoanProductsProductIdResponse.getResourceId());

        getLoanProductsProductIdResponse = retrieveLoanProduct(loanProductId);
        Assertions.assertEquals(5, getLoanProductsProductIdResponse.getFixedLength());

        FeignRawHttpHelper.put("/loanproducts/" + loanProductId, """
                {
                    "fixedLength": null,
                    "locale": "en"
                }
                """);

        getLoanProductsProductIdResponse = retrieveLoanProduct(loanProductId);
        Assertions.assertNull(getLoanProductsProductIdResponse.getFixedLength());
    }

    @Test
    public void testLoanApplicationFixedLengthIsInheritedFromProductOrOverridden() {
        runAt("01 January 2023", () -> {
            Long clientId = createClient();

            Long loanProductId = createLoanProduct(fixedLengthLoanProduct(4));
            Assertions.assertNotNull(loanProductId);

            PostLoansRequest inheritedRequest = applyLoanRequest(clientId, loanProductId, "01 January 2023", 1000.0, 4)
                    .transactionProcessingStrategyCode(LoanProductTestBuilder.ADVANCED_PAYMENT_ALLOCATION_STRATEGY);
            Long inheritedLoanId = applyForLoan(inheritedRequest);
            Assertions.assertEquals(4, getLoanDetails(inheritedLoanId).getFixedLength());

            PostLoansRequest overriddenRequest = applyLoanRequest(clientId, loanProductId, "01 January 2023", 1000.0, 4).fixedLength(5)
                    .repaymentEvery(1).repaymentFrequencyType(2).loanTermFrequencyType(2).loanTermFrequency(4)
                    .transactionProcessingStrategyCode(LoanProductTestBuilder.ADVANCED_PAYMENT_ALLOCATION_STRATEGY);
            Long overriddenLoanId = applyForLoan(overriddenRequest);
            Assertions.assertEquals(5, getLoanDetails(overriddenLoanId).getFixedLength());
        });
    }

    @Test
    public void testTwoReschedulesMoveTheFinalDueDateByTheRescheduledDays() {
        runAt("01 January 2024", () -> {
            Long clientId = createClient();
            // fixed length is only allowed on interest free products
            Long loanProductId = createLoanProduct(
                    create4IProgressive().numberOfRepayments(3).interestRatePerPeriod(0.0).minInterestRatePerPeriod(0.0).fixedLength(3));
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductId, "01 January 2024", 300.0, 0.0, 3, null);
            disburseLoan(loanId, BigDecimal.valueOf(300.0), "01 January 2024");
            Assertions.assertEquals(List.of(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 1)),
                    dueDates(loanId));

            createAndApproveReschedule(loanId, "01 January 2024", "01 February 2024", "10 February 2024");
            Assertions.assertEquals(List.of(LocalDate.of(2024, 2, 10), LocalDate.of(2024, 3, 10), LocalDate.of(2024, 4, 10)),
                    dueDates(loanId));

            createAndApproveReschedule(loanId, "01 January 2024", "10 March 2024", "15 March 2024");
            Assertions.assertEquals(List.of(LocalDate.of(2024, 2, 10), LocalDate.of(2024, 3, 15), LocalDate.of(2024, 4, 15)),
                    dueDates(loanId));
        });
    }

    private List<LocalDate> dueDates(Long loanId) {
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream().filter(period -> period.getPeriod() != null)
                .map(GetLoansLoanIdRepaymentPeriod::getDueDate).toList();
    }

    private PostLoanProductsRequest fixedLengthLoanProduct(Integer fixedLength) {
        return createOnePeriod30DaysLongNoInterestPeriodicAccrualProductWithAdvancedPaymentAllocation() //
                .numberOfRepayments(4).repaymentEvery(1) //
                .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.MONTHS.longValue()) //
                .loanScheduleType("PROGRESSIVE") //
                .transactionProcessingStrategyCode(AdvancedPaymentScheduleTransactionProcessor.ADVANCED_PAYMENT_ALLOCATION_STRATEGY) //
                .loanScheduleProcessingType("HORIZONTAL") //
                .interestRatePerPeriod(0.0).fixedLength(fixedLength);
    }
}
