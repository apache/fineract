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
import static org.assertj.core.api.Assertions.tuple;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetAccountsTypeAccountIdResponse;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.client.models.PostGLAccountsRequest;
import org.apache.fineract.client.models.PostProductsTypeRequest;
import org.apache.fineract.test.data.AccountingRule;
import org.apache.fineract.test.data.GLAType;
import org.apache.fineract.test.data.GLAUsage;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.saving.SavingsAccountStepDef;
import org.apache.fineract.test.stepdef.share.ShareAccountCommandsApi.ShareCountRequest;
import org.apache.fineract.test.support.TestContextKey;
import org.assertj.core.groups.Tuple;

/**
 * Steps for the shares that are bought and redeemed after a share account is activated, and for the journal entries of
 * a share account. As in {@link ShareAccountStepDef}, a share account is found by the alias of its savings account.
 */
@RequiredArgsConstructor
public class ShareAccountTransactionStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final String LOCALE = "en";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(SavingsAccountStepDef.DATE_FORMAT, Locale.ENGLISH);

    private final FineractFeignClient fineractClient;

    private Map<String, Long> glAccounts;

    @And("Admin creates a EUR share product with cash based accounting")
    public void createCashBasedShareProduct() {
        glAccounts = Map.of("Share reference", createGLAccount(GLAType.ASSET), //
                "Share suspense", createGLAccount(GLAType.LIABILITY), //
                "Share equity", createGLAccount(GLAType.EQUITY), //
                "Fee income", createGLAccount(GLAType.INCOME));
        PostProductsTypeRequest request = shareProduct()//
                .accountingRule(AccountingRule.CASH_BASED.value)//
                .shareReferenceId(glAccounts.get("Share reference"))//
                .shareSuspenseId(glAccounts.get("Share suspense"))//
                .shareEquityId(glAccounts.get("Share equity"))//
                .incomeFromFeeAccountId(glAccounts.get("Fee income"));
        Long productId = ok(() -> fineractClient.products().createShareProduct(SHARE, request)).getResourceId();
        testContext().set(TestContextKey.SHARE_PRODUCT_ID, productId);
    }

    @When("Admin applies for {long} additional shares on the share account linked to the {string} EUR savings account on {string} date")
    public void applyForAdditionalShares(long shares, String savingsAccountAlias, String date) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        ok(() -> commands().applyAdditionalShares(shareAccountId, shareCount(shares, date)));
    }

    @When("Admin redeems {long} shares of the share account linked to the {string} EUR savings account on {string} date")
    public void redeemShares(long shares, String savingsAccountAlias, String date) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        ok(() -> commands().redeemShares(shareAccountId, shareCount(shares, date)));
    }

    @When("Admin closes the share account linked to the {string} EUR savings account on {string} date")
    public void closeShareAccount(String savingsAccountAlias, String date) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, closeRequest(date), "close"));
    }

    @Then("Share account linked to the {string} EUR savings account has {int} approved shares and {int} pending shares")
    public void verifyShareTotals(String savingsAccountAlias, int approvedShares, int pendingShares) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        GetAccountsTypeAccountIdResponse account = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE));
        assertThat(account.getSummary()).isNotNull();
        assertThat(account.getSummary().getTotalApprovedShares()).as("approved shares").isEqualTo(approvedShares);
        assertThat(account.getSummary().getTotalPendingForApprovalShares()).as("pending shares").isEqualTo(pendingShares);
    }

    /** The accounts belong to the product of the scenario, so every journal entry on them is compared. */
    @Then("The share product has only the following journal entries:")
    public void verifyShareJournalEntries(DataTable table) {
        List<JournalEntryTransactionItem> entries = glAccounts.values().stream()
                .flatMap(glAccountId -> ok(
                        () -> fineractClient.journalEntries().retrieveAllJournalEntries(Map.of("glAccountId", glAccountId, "limit", 100)))
                        .getPageItems().stream())
                .toList();
        List<Tuple> expected = table.asMaps().stream()
                .map(row -> tuple(row.get("Date"), glAccounts.get(row.get("Account")), row.get("Type"), Double.valueOf(row.get("Amount"))))
                .toList();
        assertThat(entries)
                .extracting(entry -> DATE_FORMATTER.format(entry.getTransactionDate()), JournalEntryTransactionItem::getGlAccountId,
                        entry -> entry.getEntryType().getValue(), JournalEntryTransactionItem::getAmount)
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    static PostProductsTypeRequest shareProduct() {
        String uniqueId = UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase(Locale.ROOT);
        return new PostProductsTypeRequest()//
                .name("Share-" + uniqueId)//
                .shortName(uniqueId)//
                .description("Share product")//
                .currencyCode("EUR")//
                .digitsAfterDecimal(2)//
                .inMultiplesOf(0)//
                .totalShares(10000)//
                .sharesIssued(10000)//
                .unitPrice(2)//
                .minimumShares(10)//
                .nominalShares(20)//
                .maximumShares(3000)//
                .allowDividendCalculationForInactiveClients(true)//
                .accountingRule(AccountingRule.NONE.value)//
                .locale(LOCALE);
    }

    static ShareCountRequest shareCount(long shares, String date) {
        return new ShareCountRequest(date, shares, SavingsAccountStepDef.DATE_FORMAT, LOCALE);
    }

    static PostAccountsTypeAccountIdRequest closeRequest(String date) {
        return new PostAccountsTypeAccountIdRequest().closedDate(date).dateFormat(SavingsAccountStepDef.DATE_FORMAT).locale(LOCALE);
    }

    static void assertRefused(CallFailedRuntimeException failure, String errorCode) {
        assertThat(failure.getStatus()).isEqualTo(400);
        assertThat(failure.getResponseBody()).contains("\"userMessageGlobalisationCode\":\"" + errorCode + "\"");
    }

    private ShareAccountCommandsApi commands() {
        return fineractClient.create(ShareAccountCommandsApi.class);
    }

    private Long shareAccountId(String savingsAccountAlias) {
        return testContext().get(ShareAccountStepDef.shareAccountKey(savingsAccountAlias));
    }

    private Long createGLAccount(GLAType type) {
        String code = UUID.randomUUID().toString();
        PostGLAccountsRequest request = new PostGLAccountsRequest().name(code).glCode(code).type(type.value).usage(GLAUsage.DETAIL.value)
                .manualEntriesAllowed(true);
        return ok(() -> fineractClient.generalLedgerAccount().createGLAccount(request, Map.of())).getResourceId();
    }
}
