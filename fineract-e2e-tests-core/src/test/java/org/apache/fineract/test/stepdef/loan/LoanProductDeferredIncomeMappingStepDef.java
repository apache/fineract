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

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.test.data.accounttype.AccountTypeResolver;
import org.apache.fineract.test.data.accounttype.DefaultAccountType;
import org.apache.fineract.test.factory.LoanProductsRequestFactory;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

/**
 * Steps for deferred income GL mapping on a loan product. The product id is stored under the same key used by the
 * charge amortization loan steps, so those loan steps can run against the product created here.
 */
@RequiredArgsConstructor
public class LoanProductDeferredIncomeMappingStepDef extends AbstractStepDef {

    static final String PRODUCT_ID = "chargeAmortizationLoanProductId";
    private static final String LOCALE_EN = "en";

    private final FineractFeignClient fineractClient;
    private final LoanProductsRequestFactory loanProductsRequestFactory;
    private final LoanRequestFactory loanRequestFactory;
    private final AccountTypeResolver accountTypeResolver;

    @When("Admin creates a capitalized income loan product with deferred income mapped to {string}")
    public void createCapitalizedIncomeProduct(final String accountType) {
        createProduct(capitalizedIncomeRequest(accountType));
    }

    @When("Admin creates a buy down fee loan product with deferred income mapped to {string}")
    public void createBuyDownFeeProduct(final String accountType) {
        createProduct(buyDownFeeRequest(accountType));
    }

    @Then("Creating a capitalized income loan product with deferred income mapped to {string} results an error:")
    public void createCapitalizedIncomeProductFails(final String accountType, final DataTable table) {
        assertFailure(fail(() -> fineractClient.loanProducts().createLoanProduct(capitalizedIncomeRequest(accountType))),
                table.asMaps().getFirst());
    }

    @When("Admin updates the created loan product deferred income mapping to {string}")
    public void updateDeferredIncomeMapping(final String accountType) {
        ok(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(),
                new PutLoanProductsProductIdRequest().locale(LOCALE_EN).deferredIncomeLiabilityAccountId(accountId(accountType))));
    }

    @Then("Updating the created loan product deferred income mapping to {string} results an error:")
    public void updateDeferredIncomeMappingFails(final String accountType, final DataTable table) {
        assertFailure(
                fail(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(),
                        new PutLoanProductsProductIdRequest().locale(LOCALE_EN).deferredIncomeLiabilityAccountId(accountId(accountType)))),
                table.asMaps().getFirst());
    }

    @When("Admin updates the created loan product description without changing the deferred income mapping")
    public void updateDescriptionOnly() {
        ok(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(),
                new PutLoanProductsProductIdRequest().locale(LOCALE_EN).description("deferred income mapping unchanged")));
    }

    @Then("The created loan product deferred income mapping is {string}")
    public void verifyDeferredIncomeMapping(final String accountName) {
        final GetLoanProductsProductIdResponse product = ok(() -> fineractClient.loanProducts().retrieveOneLoanProduct(createdProductId()));
        assertThat(product.getAccountingMappings()).as("accounting mappings").isNotNull();
        assertThat(product.getAccountingMappings().getDeferredIncomeLiabilityAccount()).as("deferred income mapping").isNotNull();
        assertThat(product.getAccountingMappings().getDeferredIncomeLiabilityAccount().getName()).isEqualTo(accountName);
    }

    @When("Admin creates a progressive loan on the created loan product on {string} with principal {string}")
    public void createLoanOnCreatedProduct(final String submittedOnDate, final String principal) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final PostLoansRequest loansRequest = loanRequestFactory.defaultProgressiveLoansRequest(clientResponse.getClientId())
                .productId(createdProductId()).submittedOnDate(submittedOnDate).expectedDisbursementDate(submittedOnDate)
                .principal(new BigDecimal(principal));
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    private void createProduct(final PostLoanProductsRequest request) {
        final Long productId = ok(() -> fineractClient.loanProducts().createLoanProduct(request)).getResourceId();
        testContext().set(PRODUCT_ID, productId);
        testContext().set(LoanProductChargeAmortizationStepDef.CUMULATIVE_PRODUCT, false);
    }

    private PostLoanProductsRequest capitalizedIncomeRequest(final String accountType) {
        return loanProductsRequestFactory.defaultLoanProductsRequestLP2EmiCapitalizedIncome()
                .deferredIncomeLiabilityAccountId(accountId(accountType))
                .chargeOffReasonToExpenseAccountMappings(loanProductsRequestFactory.defaultChargeOffReasonToExpenseAccountMappings());
    }

    private PostLoanProductsRequest buyDownFeeRequest(final String accountType) {
        return loanProductsRequestFactory.defaultLoanProductsRequestLP2EmiDeferredIncome()
                .deferredIncomeLiabilityAccountId(accountId(accountType))
                .chargeOffReasonToExpenseAccountMappings(loanProductsRequestFactory.defaultChargeOffReasonToExpenseAccountMappings());
    }

    private Long accountId(final String accountType) {
        return switch (accountType) {
            case "ASSET" -> accountTypeResolver.resolve(DefaultAccountType.DEFERRED_INCOME_ASSET);
            case "LIABILITY" -> accountTypeResolver.resolve(DefaultAccountType.DEFERRED_CAPITALIZED_INCOME);
            case "INCOME" -> accountTypeResolver.resolve(DefaultAccountType.FEE_INCOME);
            case "EXPENSE" -> accountTypeResolver.resolve(DefaultAccountType.WRITTEN_OFF);
            default -> throw new IllegalArgumentException("Unsupported deferred income account type: " + accountType);
        };
    }

    private Long createdProductId() {
        final Long productId = testContext().get(PRODUCT_ID);
        assertThat(productId).as("a loan product must be created first in this scenario").isNotNull();
        return productId;
    }

    private static void assertFailure(final CallFailedRuntimeException failure, final Map<String, String> data) {
        final int expectedHttpCode = Integer.parseInt(data.get("httpCode"));
        final String expectedErrorMessage = data.get("errorMessage").trim();
        assertThat(failure.getStatus()).as("HTTP status code, response: " + failure.getMessage()).isEqualTo(expectedHttpCode);
        assertThat(failure.getMessage()).as("Error message should contain: " + expectedErrorMessage).contains(expectedErrorMessage);
    }
}
