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
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.ClientCollateralCreateRequest;
import org.apache.fineract.client.models.ClientCollateralManagementData;
import org.apache.fineract.client.models.CollateralProductCreateRequest;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.PutLoansLoanIdCollateral;
import org.apache.fineract.client.models.PutLoansLoanIdRequest;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanCollateralStepDef extends AbstractStepDef {

    private static final String LOCALE = "en";

    private final FineractFeignClient fineractClient;

    @When("Admin adds a collateral with quantity {int} to the client")
    public void createClientCollateral(final int quantity) {
        final CollateralProductCreateRequest productRequest = new CollateralProductCreateRequest()//
                .name(Utils.randomStringGenerator("Collateral_", 10))//
                .currency("EUR")//
                .unitType("acre")//
                .quality("good")//
                .basePrice(new BigDecimal(1000))//
                .pctToBase(new BigDecimal(100))//
                .locale(LOCALE);
        final Long collateralProductId = ok(() -> fineractClient.collateralManagement().createCollateral1(productRequest)).getResourceId();

        final ClientCollateralCreateRequest clientCollateralRequest = new ClientCollateralCreateRequest()//
                .collateralId(collateralProductId)//
                .quantity(new BigDecimal(quantity))//
                .locale(LOCALE);
        final Long clientCollateralId = ok(
                () -> fineractClient.clientCollateralManagement().addClientCollateral(getClientId(), clientCollateralRequest))
                .getResourceId();
        testContext().set(TestContextKey.CLIENT_COLLATERAL_ID, clientCollateralId);
    }

    @When("Admin modifies the loan to pledge a collateral quantity of {int}")
    public void modifyLoanCollateralQuantity(final int quantity) {
        final GetLoansLoanIdResponse loan = retrieveLoanWithCollateral();
        final Long clientCollateralId = testContext().get(TestContextKey.CLIENT_COLLATERAL_ID);
        final PutLoansLoanIdRequest request = new PutLoansLoanIdRequest()//
                .productId(loan.getLoanProductId())//
                .clientId(getClientId())//
                .loanType("individual")//
                .collateral(List.of(new PutLoansLoanIdCollateral()//
                        .id(getLoanCollateralId(loan))//
                        .clientCollateralId(clientCollateralId)//
                        .quantity(new BigDecimal(quantity))))//
                .locale(LOCALE);

        ok(() -> fineractClient.loans().updateLoanApplication(loan.getId(), request, Map.of()));
    }

    @When("Admin deletes the collateral of the loan")
    public void deleteLoanCollateral() {
        final GetLoansLoanIdResponse loan = retrieveLoanWithCollateral();

        ok(() -> fineractClient.loanCollateralManagement().deleteLoanCollateral(loan.getId(), getLoanCollateralId(loan)));
    }

    @Then("Client has an available collateral quantity of {int}")
    public void checkClientCollateralQuantity(final int expectedQuantity) {
        final Long clientCollateralId = testContext().get(TestContextKey.CLIENT_COLLATERAL_ID);
        final ClientCollateralManagementData clientCollateral = ok(
                () -> fineractClient.clientCollateralManagement().getClientCollateralData(getClientId(), clientCollateralId));

        assertThat(clientCollateral.getQuantity()).as("Available quantity of client collateral %s", clientCollateralId)
                .isEqualByComparingTo(new BigDecimal(expectedQuantity));
    }

    private Long getClientId() {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        return clientResponse.getClientId();
    }

    private GetLoansLoanIdResponse retrieveLoanWithCollateral() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return ok(() -> fineractClient.loans().retrieveOneLoan(loanResponse.getLoanId(),
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "collateral")));
    }

    private static Long getLoanCollateralId(final GetLoansLoanIdResponse loan) {
        assertThat(loan.getCollateral()).as("Collateral of loan %s", loan.getId()).hasSize(1);
        return loan.getCollateral().getFirst().getId();
    }
}
