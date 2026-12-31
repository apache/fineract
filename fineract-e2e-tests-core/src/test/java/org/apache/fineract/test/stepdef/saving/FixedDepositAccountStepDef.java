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
package org.apache.fineract.test.stepdef.saving;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.NoteData;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostFixedDepositAccountsAccountIdRequest;
import org.apache.fineract.client.models.PostFixedDepositAccountsAccountIdResponse;
import org.apache.fineract.client.models.PostFixedDepositAccountsRequest;
import org.apache.fineract.client.models.PostFixedDepositAccountsResponse;
import org.apache.fineract.client.models.PostFixedDepositProductsRequest;
import org.apache.fineract.client.models.PostFixedDepositProductsResponse;
import org.apache.fineract.test.factory.FixedDepositAccountRequestFactory;
import org.apache.fineract.test.factory.FixedDepositProductRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.springframework.beans.factory.annotation.Autowired;

public class FixedDepositAccountStepDef extends AbstractStepDef {

    @Autowired
    private FineractFeignClient fineractClient;

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String LOCALE_EN = "en";
    private static final Integer PAYMENT_TYPE_ID = 2;

    // Notes on a deposit account transaction are read back under the savings transaction resource
    private static final String SAVINGS_TRANSACTION_RESOURCE = "savingsTransactions";

    @And("Admin creates a EUR fixed deposit product")
    public void createFixedDepositProduct() {
        PostFixedDepositProductsRequest productRequest = FixedDepositProductRequestFactory.defaultFixedDepositProductRequest();
        PostFixedDepositProductsResponse productResponse = ok(
                () -> fineractClient.fixedDepositProduct().createFixedDepositProduct(productRequest));
        testContext().set(TestContextKey.FIXED_DEPOSIT_PRODUCT_CREATE_RESPONSE, productResponse);
    }

    @And("Client creates a new EUR fixed deposit account with {string} submitted on date")
    public void createFixedDepositAccount(String submittedOnDate) {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        PostFixedDepositProductsResponse productResponse = testContext().get(TestContextKey.FIXED_DEPOSIT_PRODUCT_CREATE_RESPONSE);

        PostFixedDepositAccountsRequest accountRequest = FixedDepositAccountRequestFactory.defaultFixedDepositAccountRequest()
                .clientId(clientResponse.getClientId()).productId(productResponse.getResourceId()).submittedOnDate(submittedOnDate);

        PostFixedDepositAccountsResponse accountResponse = ok(
                () -> fineractClient.fixedDepositAccount().createFixedDepositAccount(accountRequest));
        testContext().set(TestContextKey.FIXED_DEPOSIT_ACCOUNT_CREATE_RESPONSE, accountResponse);
    }

    @And("Approve EUR fixed deposit account on {string} date")
    public void approveFixedDepositAccount(String approvedOnDate) {
        PostFixedDepositAccountsAccountIdRequest approveRequest = FixedDepositAccountRequestFactory.defaultApproveRequest()
                .approvedOnDate(approvedOnDate);

        PostFixedDepositAccountsAccountIdResponse approveResponse = ok(() -> fineractClient.fixedDepositAccount()
                .handleCommandsFixedDepositAccount(fixedDepositAccountId(), approveRequest, "approve"));
        testContext().set(TestContextKey.FIXED_DEPOSIT_ACCOUNT_APPROVE_RESPONSE, approveResponse);
    }

    @And("Activate EUR fixed deposit account on {string} date")
    public void activateFixedDepositAccount(String activatedOnDate) {
        PostFixedDepositAccountsAccountIdRequest activateRequest = FixedDepositAccountRequestFactory.defaultActivateRequest()
                .activatedOnDate(activatedOnDate);

        PostFixedDepositAccountsAccountIdResponse activateResponse = ok(() -> fineractClient.fixedDepositAccount()
                .handleCommandsFixedDepositAccount(fixedDepositAccountId(), activateRequest, "activate"));
        testContext().set(TestContextKey.FIXED_DEPOSIT_ACCOUNT_ACTIVATE_RESPONSE, activateResponse);
    }

    /**
     * The fixed deposit transaction endpoint takes the request body as plain JSON, so the body is built here and the
     * new transaction id is read back out of the response.
     */
    @And("Client deposits {double} EUR to the fixed deposit account on {string} date with the note {string}")
    public void depositWithNote(double amount, String transactionDate, String note) {
        JsonObject body = new JsonObject();
        body.addProperty("locale", LOCALE_EN);
        body.addProperty("dateFormat", DATE_FORMAT);
        body.addProperty("transactionDate", transactionDate);
        body.addProperty("transactionAmount", amount);
        body.addProperty("paymentTypeId", PAYMENT_TYPE_ID);
        body.addProperty("note", note);

        String response = ok(
                () -> fineractClient.fixedDepositAccountTransactions().transaction(fixedDepositAccountId(), "deposit", body.toString()));
        long transactionId = JsonParser.parseString(response).getAsJsonObject().get("resourceId").getAsLong();
        testContext().set(TestContextKey.FIXED_DEPOSIT_ACCOUNT_TRANSACTION_ID, transactionId);
    }

    @Then("The last fixed deposit transaction has the note {string}")
    public void transactionHasNote(String expectedNote) {
        Long transactionId = testContext().get(TestContextKey.FIXED_DEPOSIT_ACCOUNT_TRANSACTION_ID);
        List<NoteData> notes = ok(() -> fineractClient.notes().retrieveNotesByResource(SAVINGS_TRANSACTION_RESOURCE, transactionId));

        assertThat(notes).hasSize(1);
        assertThat(notes.get(0).getNote()).isEqualTo(expectedNote);
    }

    private Long fixedDepositAccountId() {
        PostFixedDepositAccountsResponse accountResponse = testContext().get(TestContextKey.FIXED_DEPOSIT_ACCOUNT_CREATE_RESPONSE);
        return accountResponse.getSavingsId();
    }
}
