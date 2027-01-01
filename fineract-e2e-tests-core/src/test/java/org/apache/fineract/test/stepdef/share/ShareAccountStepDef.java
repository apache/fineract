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
package org.apache.fineract.test.stepdef.share;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.GetAccountsTypeAccountIdResponse;
import org.apache.fineract.client.models.PostAccountsRequestedShares;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.client.models.PostSavingsAccountsResponse;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.saving.SavingsAccountStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class ShareAccountStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final String EUR = "EUR";
    private static final String LOCALE = "en";

    private final FineractFeignClient fineractClient;

    @When("Admin submits a share account application with {long} shares linked to the {string} EUR savings account on {string} date")
    public void submitShareAccountApplication(long shares, String savingsAccountAlias, String date) {
        PostSavingsAccountsResponse savingsAccount = testContext()
                .get(SavingsAccountStepDef.namedSavingsAccountCreateKey(EUR, savingsAccountAlias));
        Long productId = testContext().get(TestContextKey.SHARE_PRODUCT_ID);
        AccountRequest request = new AccountRequest()//
                .clientId(savingsAccount.getClientId())//
                .productId(productId)//
                .savingsAccountId(savingsAccount.getSavingsId())//
                .submittedDate(date)//
                .applicationDate(date)//
                .requestedShares(shares)//
                .dateFormat(SavingsAccountStepDef.DATE_FORMAT)//
                .locale(LOCALE);
        Long shareAccountId = ok(() -> fineractClient.shareAccount().createShareAccount(SHARE, request)).getResourceId();
        assertThat(shareAccountId).isNotNull();
        testContext().set(shareAccountKey(savingsAccountAlias), shareAccountId);
        testContext().set("makerCheckerReference.shareAccountId", String.valueOf(shareAccountId));
    }

    @When("Admin approves the share account linked to the {string} EUR savings account on {string} date")
    public void approveShareAccount(String savingsAccountAlias, String date) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId,
                new PostAccountsTypeAccountIdRequest().approvedDate(date).dateFormat(SavingsAccountStepDef.DATE_FORMAT).locale(LOCALE),
                "approve"));
    }

    @When("Admin activates the share account linked to the {string} EUR savings account on {string} date")
    public void activateShareAccount(String savingsAccountAlias, String date) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId,
                new PostAccountsTypeAccountIdRequest().activatedDate(date).dateFormat(SavingsAccountStepDef.DATE_FORMAT).locale(LOCALE),
                "activate"));
    }

    @When("Admin undoes approval of the share account linked to the {string} EUR savings account")
    public void undoApprovalShareAccount(String savingsAccountAlias) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, new PostAccountsTypeAccountIdRequest(),
                "undoapproval"));
    }

    @When("Admin rejects the share account linked to the {string} EUR savings account on {string} date")
    public void rejectShareAccount(String savingsAccountAlias, String date) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, new PostAccountsTypeAccountIdRequest(),
                "reject"));
    }

    @When("Admin approves the latest additional shares on the share account linked to the {string} EUR savings account")
    public void approveLatestAdditionalShares(String savingsAccountAlias) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        Long purchaseId = getLatestPurchaseId(shareAccountId);
        PostAccountsTypeAccountIdRequest request = new PostAccountsTypeAccountIdRequest()//
                .addRequestedSharesItem(new PostAccountsRequestedShares().id(purchaseId));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, request, "approveadditionalshares"));
    }

    @When("Admin rejects the latest additional shares on the share account linked to the {string} EUR savings account")
    public void rejectLatestAdditionalShares(String savingsAccountAlias) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        Long purchaseId = getLatestPurchaseId(shareAccountId);
        PostAccountsTypeAccountIdRequest request = new PostAccountsTypeAccountIdRequest()//
                .addRequestedSharesItem(new PostAccountsRequestedShares().id(purchaseId));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, request, "rejectadditionalshares"));
    }

    private Long getLatestPurchaseId(Long shareAccountId) {
        GetAccountsTypeAccountIdResponse account = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE));
        assertThat(account.getPurchasedShares()).isNotNull().isNotEmpty();
        return account.getPurchasedShares().stream()//
                .map(GetAccountsPurchasedShares::getId)//
                .max(Long::compareTo)//
                .orElseThrow();
    }

    @When("Admin remembers the share account linked to the {string} EUR savings account as {string}")
    public void rememberShareAccount(String savingsAccountAlias, String name) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
    }

    @Then("Share account linked to the {string} EUR savings account has status {string}")
    public void verifyShareAccountStatus(String savingsAccountAlias, String expectedStatus) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        GetAccountsTypeAccountIdResponse account = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE));
        assertThat(account.getStatus()).isNotNull();
        switch (expectedStatus) {
            case "Submitted and pending approval" -> assertThat(account.getStatus().getSubmittedAndPendingApproval()).isTrue();
            case "Approved" -> assertThat(account.getStatus().getApproved()).isTrue();
            case "Active" -> assertThat(account.getStatus().getActive()).isTrue();
            case "Closed" -> assertThat(account.getStatus().getClosed()).isTrue();
            case "Rejected" -> assertThat(account.getStatus().getRejected()).isTrue();
            default -> throw new IllegalArgumentException("Unexpected status: " + expectedStatus);
        }
    }

    @Then("Share account linked to the {string} EUR savings account has status {string} and {int} approved shares")
    public void verifyShareAccountStatusAndShares(String savingsAccountAlias, String expectedStatus, int expectedApprovedShares) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        GetAccountsTypeAccountIdResponse account = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE));
        verifyShareAccountStatus(savingsAccountAlias, expectedStatus);
        assertThat(account.getSummary()).isNotNull();
        assertThat(account.getSummary().getTotalApprovedShares()).isEqualTo(expectedApprovedShares);
    }

    static String shareAccountKey(String savingsAccountAlias) {
        return "SHARE_ACCOUNT_ID_" + savingsAccountAlias;
    }
}
