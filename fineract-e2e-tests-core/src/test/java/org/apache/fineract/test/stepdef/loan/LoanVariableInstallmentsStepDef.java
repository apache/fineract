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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoansLoanIdScheduleDeletedInstallment;
import org.apache.fineract.client.models.PostLoansLoanIdScheduleExceptions;
import org.apache.fineract.client.models.PostLoansLoanIdScheduleRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.test.data.LoanTermFrequencyType;
import org.apache.fineract.test.data.RepaymentFrequencyType;
import org.apache.fineract.test.factory.LoanProductsRequestFactory;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanVariableInstallmentsStepDef extends AbstractStepDef {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String LOCALE = "en";
    private static final int MINIMUM_GAP_IN_DAYS = 5;
    private static final int MAXIMUM_GAP_IN_DAYS = 90;

    private final FineractFeignClient fineractClient;
    private final LoanProductsRequestFactory loanProductsRequestFactory;
    private final LoanRequestFactory loanRequestFactory;

    @When("Admin creates a new Loan with variable installments on {string} with principal {string} and {int} monthly repayments")
    public void createLoanWithVariableInstallments(final String submittedOnDate, final String principal, final Integer repayments) {
        final Long productId = ok(
                () -> fineractClient.loanProducts().createLoanProduct(loanProductsRequestFactory.defaultLoanProductsRequestLP1()
                        .allowVariableInstallments(true).minimumGap(MINIMUM_GAP_IN_DAYS).maximumGap(MAXIMUM_GAP_IN_DAYS)))
                .getResourceId();

        final PostClientsResponse client = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(client.getClientId()).productId(productId)
                .submittedOnDate(submittedOnDate).expectedDisbursementDate(submittedOnDate).principal(new BigDecimal(principal))
                .loanTermFrequency(repayments).loanTermFrequencyType(LoanTermFrequencyType.MONTHS.value).numberOfRepayments(repayments)
                .repaymentEvery(1).repaymentFrequencyType(RepaymentFrequencyType.MONTHS.value);
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    @When("Admin removes the installment due on {string} with a loan schedule variation")
    public void removeInstallment(final String dueDate) {
        final PostLoansLoanIdScheduleRequest request = new PostLoansLoanIdScheduleRequest().dateFormat(DATE_FORMAT).locale(LOCALE)
                .exceptions(new PostLoansLoanIdScheduleExceptions()
                        .deletedinstallments(List.of(new PostLoansLoanIdScheduleDeletedInstallment().dueDate(dueDate))));
        ok(() -> fineractClient.loanRescheduling().handleCommandsLoanSchedule(loanId(), request, "addVariations"));
    }

    @Then("Admin fails to delete the loan schedule variations because the loan is not pending approval")
    public void deleteVariationsFails() {
        final CallFailedRuntimeException failure = fail(() -> fineractClient.loanRescheduling().handleCommandsLoanSchedule(loanId(),
                new PostLoansLoanIdScheduleRequest(), "deleteVariations"));
        assertThat(failure.getResponseBody()).contains("account.is.not.submitted.and.pending.state");
    }

    private Long loanId() {
        final PostLoansResponse loan = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return loan.getLoanId();
    }
}
