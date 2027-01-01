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
package org.apache.fineract.test.stepdef.interop;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.client.feign.FeignException;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.feign.util.FeignCalls;
import org.apache.fineract.client.models.InteropTransactionTypeData;
import org.apache.fineract.client.models.InteropTransferRequestData;
import org.apache.fineract.client.models.MoneyData;
import org.apache.fineract.client.models.PostSavingsAccountsResponse;
import org.apache.fineract.client.models.SavingsAccountData;
import org.apache.fineract.test.api.FineractClientConfiguration;
import org.apache.fineract.test.helper.ErrorResponse;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.springframework.beans.factory.annotation.Autowired;

public class InteropStepDef extends AbstractStepDef {

    private static final String PREPARE = "PREPARE";
    private static final String RELEASE = "RELEASE";
    private static final String COMMIT = "CREATE";
    private static final String PREPARED_TRANSFER = "preparedInteropTransfer";

    @Autowired
    private FineractFeignClient fineractClient;

    @Autowired
    private FineractClientConfiguration fineractClientConfiguration;

    @When("Created user prepares an interop transfer of {double} EUR from the savings account")
    public void createdUserPreparesTransfer(double amount) {
        InteropTransferRequestData request = payerTransferRequest(amount);
        ok(() -> createdUserClient().interOperation().performTransfer(request, PREPARE));
    }

    @Then("Created user cannot prepare an interop transfer of {double} EUR from the savings account and gets {int} with {string} error code")
    public void createdUserCannotPrepareTransfer(double amount, int expectedStatus, String expectedErrorCode) {
        InteropTransferRequestData request = payerTransferRequest(amount);
        CallFailedRuntimeException exception = FeignCalls
                .fail(() -> createdUserClient().interOperation().performTransfer(request, PREPARE));

        assertThat(exception.getStatus()).isEqualTo(expectedStatus);
        ErrorResponse errorResponse = ErrorResponse.fromFeignException((FeignException) exception.getCause());
        assertThat(errorResponse.getSingleError().getUserMessageGlobalisationCode()).isEqualTo(expectedErrorCode);
    }

    @When("Admin prepares an interop transfer of {double} EUR from the savings account")
    public void adminPreparesTransfer(double amount) {
        InteropTransferRequestData request = payerTransferRequest(amount);
        ok(() -> fineractClient.interOperation().performTransfer(request, PREPARE));
        testContext().set(PREPARED_TRANSFER, request);
    }

    @When("Admin releases the prepared interop transfer")
    public void adminReleasesTransfer() {
        InteropTransferRequestData request = testContext().get(PREPARED_TRANSFER);
        ok(() -> fineractClient.interOperation().performTransfer(request, RELEASE));
    }

    @When("Admin commits the prepared interop transfer")
    public void adminCommitsTransfer() {
        InteropTransferRequestData request = testContext().get(PREPARED_TRANSFER);
        ok(() -> fineractClient.interOperation().performTransfer(request, COMMIT));
    }

    @Then("Admin cannot commit the prepared interop transfer and gets {int} with {string} error code")
    public void adminCannotCommitTransfer(int expectedStatus, String expectedErrorCode) {
        InteropTransferRequestData request = testContext().get(PREPARED_TRANSFER);
        CallFailedRuntimeException exception = FeignCalls.fail(() -> fineractClient.interOperation().performTransfer(request, COMMIT));

        assertThat(exception.getStatus()).isEqualTo(expectedStatus);
        assertThat(exception.getMessage()).contains(expectedErrorCode);
    }

    private InteropTransferRequestData payerTransferRequest(double amount) {
        PostSavingsAccountsResponse savingsAccountResponse = testContext().get(TestContextKey.EUR_SAVINGS_ACCOUNT_CREATE_RESPONSE);
        long savingsAccountID = savingsAccountResponse.getSavingsId();
        SavingsAccountData savingsAccountData = ok(
                () -> fineractClient.savingsAccount().retrieveSavingsAccount(savingsAccountID, Map.of()));

        return new InteropTransferRequestData() //
                .transactionCode(UUID.randomUUID().toString()) //
                .transferCode(UUID.randomUUID().toString()) //
                .accountId(savingsAccountData.getExternalId()) //
                .transactionRole(InteropTransferRequestData.TransactionRoleEnum.PAYER) //
                .amount(new MoneyData().amount(BigDecimal.valueOf(amount)).currency("EUR")) //
                .transactionType(new InteropTransactionTypeData() //
                        .scenario(InteropTransactionTypeData.ScenarioEnum.PAYMENT) //
                        .initiator(InteropTransactionTypeData.InitiatorEnum.PAYER) //
                        .initiatorType(InteropTransactionTypeData.InitiatorTypeEnum.CONSUMER));
    }

    private FineractFeignClient createdUserClient() {
        String username = testContext().get(TestContextKey.CREATED_SIMPLE_USER_USERNAME);
        String password = testContext().get(TestContextKey.CREATED_SIMPLE_USER_PASSWORD);
        return fineractClientConfiguration.fineractFeignClientForUser(username, password);
    }
}
