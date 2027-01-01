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
package org.apache.fineract.test.stepdef.loan;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoansLoanIdChargesRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.test.data.ChargeCalculationType;
import org.apache.fineract.test.data.ChargePaymentMode;
import org.apache.fineract.test.data.ChargeProductAppliesTo;
import org.apache.fineract.test.data.ChargeTimeType;
import org.apache.fineract.test.factory.LoanProductsRequestFactory;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanOverduePenaltyStepDef extends AbstractStepDef {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String LOCALE = "en";

    private final FineractFeignClient fineractClient;
    private final LoanProductsRequestFactory loanProductsRequestFactory;
    private final LoanRequestFactory loanRequestFactory;

    @When("Admin creates a new zero interest Loan on {string} with principal {string} and an overdue penalty of {double} EUR on the product")
    public void createLoanWithOverduePenalty(final String submittedOnDate, final String principal, final Double penaltyAmount) {
        final Long chargeId = ok(() -> fineractClient.charges().createCharge(overduePenalty(penaltyAmount))).getResourceId();
        final Long productId = ok(() -> fineractClient.loanProducts()
                .createLoanProduct(loanProductsRequestFactory.defaultLoanProductsRequestLP2WithoutDownPayment(chargeId))).getResourceId();

        final PostClientsResponse client = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final PostLoansRequest loansRequest = loanRequestFactory.defaultProgressiveLoansRequest(client.getClientId()).productId(productId)
                .submittedOnDate(submittedOnDate).expectedDisbursementDate(submittedOnDate).principal(new BigDecimal(principal))
                .interestRatePerPeriod(BigDecimal.ZERO);
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    @When("Admin deactivates the overdue charges of the loan from {string}")
    public void deactivateOverdueCharges(final String fromDueDate) {
        final PostLoansResponse loan = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdChargesRequest request = new PostLoansLoanIdChargesRequest().dueDate(fromDueDate).dateFormat(DATE_FORMAT)
                .locale(LOCALE);
        ok(() -> fineractClient.loanCharges().createOrPayLoanCharge(loan.getLoanId(), request, Map.of("command", "deactivateOverdue")));
    }

    private static ChargeCreateRequest overduePenalty(final Double amount) {
        return new ChargeCreateRequest().name(Utils.randomStringGenerator("OVERDUE_PENALTY_", 8))
                .chargeAppliesTo(ChargeProductAppliesTo.LOAN.value).chargeTimeType(ChargeTimeType.OVERDUE_FEES.value)
                .chargeCalculationType(ChargeCalculationType.FLAT.value).chargePaymentMode(ChargePaymentMode.REGULAR.value).amount(amount)
                .active(true).penalty(true).currencyCode("EUR").locale(LOCALE);
    }
}
