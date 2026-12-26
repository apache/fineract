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

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetAccountsTypeAccountIdResponse;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdResponse;
import org.apache.fineract.client.models.PostSavingsAccountsResponse;
import org.apache.fineract.test.helper.ParallelExecutionHelper;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.saving.SavingsAccountStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class ShareAccountStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final String EUR = "EUR";
    private static final String LOCALE = "en";
    private static final String NOT_ENOUGH_SHARES_ISSUED = "validation.msg.sharesaccount.shares.requested.can.not.be.approved.exceeding.totalshares.issuable";
    private static final String NOT_ENOUGH_SHARES_HELD = "validation.msg.sharesaccount.cannot.be.redeemed.due.to.insufficient.shares";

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
    }

    @When("Admin approves the share account linked to the {string} EUR savings account on {string} date")
    public void approveShareAccount(String savingsAccountAlias, String date) {
        approve(testContext().get(shareAccountKey(savingsAccountAlias)), date);
    }

    @When("Admin approves the share accounts linked to the {string} and {string} EUR savings accounts at the same time on {string} date, both succeed")
    public void approveShareAccountsAtTheSameTime(String firstAlias, String secondAlias, String date) {
        assertThat(failuresAtTheSameTime(shareAccountIds(firstAlias, secondAlias), id -> approve(id, date))).isEmpty();
    }

    @When("Admin approves the share accounts linked to the {string} and {string} EUR savings accounts at the same time on {string} date, only one succeeds")
    public void approveShareAccountsAtTheSameTimeOnlyOneSucceeds(String firstAlias, String secondAlias, String date) {
        assertOnlyFailure(failuresAtTheSameTime(shareAccountIds(firstAlias, secondAlias), id -> approve(id, date)),
                NOT_ENOUGH_SHARES_ISSUED);
    }

    @Then("Admin fails to approve the share account linked to the {string} EUR savings account on {string} date because not enough shares are left")
    public void approveShareAccountFails(String savingsAccountAlias, String date) {
        assertOnlyFailure(failuresAtTheSameTime(shareAccountIds(savingsAccountAlias), id -> approve(id, date)), NOT_ENOUGH_SHARES_ISSUED);
    }

    @When("Admin redeems {long} shares twice at the same time from the share account linked to the {string} EUR savings account on {string} date, only one succeeds")
    public void redeemSharesTwiceAtTheSameTime(long shares, String savingsAccountAlias, String date) {
        Map<String, Object> request = Map.of("requestedDate", date, "requestedShares", shares, "dateFormat",
                SavingsAccountStepDef.DATE_FORMAT, "locale", LOCALE);
        ShareRedemptionApi redemptionApi = fineractClient.create(ShareRedemptionApi.class);
        assertOnlyFailure(failuresAtTheSameTime(shareAccountIds(savingsAccountAlias, savingsAccountAlias),
                id -> ok(() -> redemptionApi.redeemShares(SHARE, id, request))), NOT_ENOUGH_SHARES_HELD);
    }

    private void approve(Long shareAccountId, String date) {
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

    @Then("Share account linked to the {string} EUR savings account has status {string}")
    public void verifyShareAccountStatus(String savingsAccountAlias, String expectedStatus) {
        Long shareAccountId = testContext().get(shareAccountKey(savingsAccountAlias));
        GetAccountsTypeAccountIdResponse account = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE));
        assertThat(account.getStatus()).isNotNull();
        switch (expectedStatus) {
            case "Submitted and pending approval" -> assertThat(account.getStatus().getSubmittedAndPendingApproval()).isTrue();
            case "Approved" -> assertThat(account.getStatus().getApproved()).isTrue();
            case "Active" -> assertThat(account.getStatus().getActive()).isTrue();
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

    @Then("Share accounts linked to the {string} and {string} EUR savings accounts have {int} approved shares in total")
    public void verifyTotalApprovedShares(String firstAlias, String secondAlias, int expectedApprovedShares) {
        assertThat(shareAccountIds(firstAlias, secondAlias).stream().mapToInt(this::approvedShares).sum())
                .isEqualTo(expectedApprovedShares);
    }

    @Then("Share account linked to the {string} EUR savings account has {int} approved shares")
    public void verifyApprovedShares(String savingsAccountAlias, int expectedApprovedShares) {
        assertThat(approvedShares(testContext().get(shareAccountKey(savingsAccountAlias)))).isEqualTo(expectedApprovedShares);
    }

    private int approvedShares(Long shareAccountId) {
        Integer shares = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE)).getSummary()
                .getTotalApprovedShares();
        return shares == null ? 0 : shares;
    }

    private List<Long> shareAccountIds(String... savingsAccountAliases) {
        return Stream.of(savingsAccountAliases).map(alias -> testContext().<Long>get(shareAccountKey(alias))).toList();
    }

    private List<CallFailedRuntimeException> failuresAtTheSameTime(List<Long> shareAccountIds, Consumer<Long> command) {
        // opens a connection for each request, so that no command waits for a TLS handshake while another one finishes
        ParallelExecutionHelper.runInParallel(shareAccountIds, this::approvedShares);
        Queue<CallFailedRuntimeException> failures = new ConcurrentLinkedQueue<>();
        ParallelExecutionHelper.runInParallel(shareAccountIds, id -> {
            try {
                command.accept(id);
            } catch (CallFailedRuntimeException e) {
                failures.add(e);
            }
        });
        return List.copyOf(failures);
    }

    private static void assertOnlyFailure(List<CallFailedRuntimeException> failures, String expectedCode) {
        assertThat(failures).as("refused requests").hasSize(1);
        assertThat(failures.get(0).getStatus()).isEqualTo(400);
        assertThat(failures.get(0).getMessage()).contains(expectedCode);
    }

    private static String shareAccountKey(String savingsAccountAlias) {
        return "SHARE_ACCOUNT_ID_" + savingsAccountAlias;
    }

    /**
     * The generated request model declares {@code requestedShares} as a list of transactions, but this command reads it
     * as a number of shares.
     */
    @Headers({ "Accept: application/json", "Content-Type: application/json" })
    interface ShareRedemptionApi {

        @RequestLine("POST /v1/accounts/{type}/{accountId}?command=redeemshares")
        PostAccountsTypeAccountIdResponse redeemShares(@Param("type") String type, @Param("accountId") Long accountId,
                Map<String, Object> request);
    }
}
