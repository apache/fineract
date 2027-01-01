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
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.GetClientsLoanAccounts;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.test.api.FineractClientConfiguration;
import org.apache.fineract.test.factory.LoanProductsRequestFactory;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanBorrowerCycleStepDef extends AbstractStepDef {

    private static final String PRODUCT_ID = "borrowerCycleLoanProductId";

    private final FineractFeignClient fineractClient;
    private final FineractClientConfiguration fineractClientConfiguration;
    private final LoanProductsRequestFactory loanProductsRequestFactory;
    private final LoanRequestFactory loanRequestFactory;

    @When("Admin creates a loan product included in the borrower cycle with {int} EUR in arrears tolerance")
    public void createBorrowerCycleLoanProduct(final int inArrearsTolerance) {
        final PostLoanProductsRequest request = loanProductsRequestFactory.defaultLoanProductsRequestLP1InterestFlat() //
                .includeInBorrowerCycle(true) //
                .inArrearsTolerance(inArrearsTolerance);
        testContext().set(PRODUCT_ID, ok(() -> fineractClient.loanProducts().createLoanProduct(request)).getResourceId());
    }

    @When("Admin creates a new Loan with the borrower cycle product on {string} with {double} EUR principal")
    public void createLoan(final String submittedOnDate, final double principal) {
        final Long productId = testContext().get(PRODUCT_ID);
        final PostLoansRequest request = loanRequestFactory.defaultLoansRequest(clientId()) //
                .productId(productId) //
                .principal(BigDecimal.valueOf(principal)) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate);
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateLoanScheduleOrSubmitLoanApplication(request, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    @When("Created user closes the loan on {string}")
    public void createdUserClosesLoan(final String transactionDate) {
        final String username = testContext().get(TestContextKey.CREATED_SIMPLE_USER_USERNAME);
        final String password = testContext().get(TestContextKey.CREATED_SIMPLE_USER_PASSWORD);
        final FineractFeignClient userClient = fineractClientConfiguration.fineractFeignClientForUser(username, password);
        final PostLoansLoanIdTransactionsRequest request = new PostLoansLoanIdTransactionsRequest() //
                .transactionDate(transactionDate) //
                .dateFormat(LoanRequestFactory.DATE_FORMAT) //
                .locale(LoanRequestFactory.DEFAULT_LOCALE);
        ok(() -> userClient.loanTransactions().handleCommandsLoanTransaction(loanId(), request, Map.of("command", "close")));
    }

    @Then("The loan has loan cycle {int}")
    public void verifyLoanCycle(final int expectedLoanCycle) {
        final Long loanId = loanId();
        assertThat(ok(() -> fineractClient.clients().retrieveAllClientAccounts(clientId())).getLoanAccounts())
                .filteredOn(account -> loanId.equals(account.getId())) //
                .extracting(GetClientsLoanAccounts::getLoanCycle) //
                .containsExactly(expectedLoanCycle);
    }

    private Long clientId() {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        return clientResponse.getClientId();
    }

    private Long loanId() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return loanResponse.getLoanId();
    }
}
