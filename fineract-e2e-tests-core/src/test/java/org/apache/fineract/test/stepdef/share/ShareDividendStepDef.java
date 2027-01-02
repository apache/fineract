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

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.SelfDividendApi;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetShareProductDividendDetailsPageItems;
import org.apache.fineract.client.models.GetShareProductDividendsPageItems;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.client.models.PostProductsTypeRequest;
import org.apache.fineract.client.models.PostSavingsAccountsResponse;
import org.apache.fineract.client.models.PostShareProductDividendsRequest;
import org.apache.fineract.test.data.AccountingRule;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.saving.SavingsAccountStepDef;
import org.apache.fineract.test.support.TestContextKey;

/**
 * Steps for share products, share accounts and their dividends. A share account is stored under the alias of the
 * savings account it is linked to, so the dividend data table names each share account by that alias.
 */
@RequiredArgsConstructor
public class ShareDividendStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final String EUR = "EUR";
    private static final String LOCALE = "en";
    private static final int ACCOUNTING_RULE_NONE = AccountingRule.NONE.value;
    private static final int PERIOD_FREQUENCY_DAYS = 0;

    private final FineractFeignClient fineractClient;

    @And("Admin creates a EUR share product")
    public void createEurShareProduct() {
        String uniqueId = UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase(Locale.ROOT);
        PostProductsTypeRequest request = new PostProductsTypeRequest()//
                .name("Share-" + uniqueId)//
                .shortName(uniqueId)//
                .description("Share product")//
                .currencyCode(EUR)//
                .digitsAfterDecimal(2)//
                .inMultiplesOf(0)//
                .totalShares(10000)//
                .sharesIssued(10000)//
                .unitPrice(2)//
                .minimumShares(10)//
                .nominalShares(20)//
                .maximumShares(3000)//
                .allowDividendCalculationForInactiveClients(true)//
                .accountingRule(ACCOUNTING_RULE_NONE)//
                .minimumActivePeriodForDividends(1)//
                .minimumactiveperiodFrequencyType(PERIOD_FREQUENCY_DAYS)//
                .lockinPeriodFrequency(1)//
                .lockinPeriodFrequencyType(PERIOD_FREQUENCY_DAYS)//
                .locale(LOCALE);
        Long productId = ok(() -> fineractClient.products().createShareProduct(SHARE, request)).getResourceId();
        testContext().set(TestContextKey.SHARE_PRODUCT_ID, productId);
    }

    @And("Admin creates an active share account with {long} shares linked to the {string} EUR savings account on {string} date")
    public void createActiveShareAccount(long shares, String savingsAccountAlias, String date) {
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
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId,
                new PostAccountsTypeAccountIdRequest().approvedDate(date).dateFormat(SavingsAccountStepDef.DATE_FORMAT).locale(LOCALE),
                "approve"));
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId,
                new PostAccountsTypeAccountIdRequest().activatedDate(date).dateFormat(SavingsAccountStepDef.DATE_FORMAT).locale(LOCALE),
                "activate"));
        testContext().set(shareAccountKey(savingsAccountAlias), shareAccountId);
    }

    @When("Admin creates and approves a share dividend of {string} for {string} to {string}")
    public void createAndApproveShareDividend(String amount, String startDate, String endDate) {
        Long productId = testContext().get(TestContextKey.SHARE_PRODUCT_ID);
        PostShareProductDividendsRequest request = new PostShareProductDividendsRequest()//
                .dividendAmount(new BigDecimal(amount))//
                .dividendPeriodStartDate(startDate)//
                .dividendPeriodEndDate(endDate)//
                .dateFormat(SavingsAccountStepDef.DATE_FORMAT)//
                .locale(LOCALE);
        Long dividendId = ok(() -> dividends().createShareDividend(productId, request)).getSubResourceId();
        ok(() -> dividends().updateShareDividend(productId, dividendId, "approve", "{}"));
        testContext().set(TestContextKey.SHARE_DIVIDEND_ID, dividendId);
    }

    @When("Admin creates a share dividend of {string} for {string} to {string}")
    public void createShareDividend(String amount, String startDate, String endDate) {
        Long productId = testContext().get(TestContextKey.SHARE_PRODUCT_ID);
        PostShareProductDividendsRequest request = new PostShareProductDividendsRequest()//
                .dividendAmount(new BigDecimal(amount))//
                .dividendPeriodStartDate(startDate)//
                .dividendPeriodEndDate(endDate)//
                .dateFormat(SavingsAccountStepDef.DATE_FORMAT)//
                .locale(LOCALE);
        Long dividendId = ok(() -> dividends().createShareDividend(productId, request)).getSubResourceId();
        testContext().set(TestContextKey.SHARE_DIVIDEND_ID, dividendId);
        testContext().set("makerCheckerReference.shareProductId", String.valueOf(productId));
        testContext().set("makerCheckerReference.shareDividendId", String.valueOf(dividendId));
    }

    @When("Admin deletes the pending share dividend")
    public void deletePendingShareDividend() {
        Long productId = testContext().get(TestContextKey.SHARE_PRODUCT_ID);
        Long dividendId = testContext().get(TestContextKey.SHARE_DIVIDEND_ID);
        ok(() -> dividends().deleteShareDividend(productId, dividendId));
    }

    @Then("The share dividend is no longer present")
    public void verifyShareDividendDeleted() {
        Long productId = testContext().get(TestContextKey.SHARE_PRODUCT_ID);
        Long dividendId = testContext().get(TestContextKey.SHARE_DIVIDEND_ID);
        List<GetShareProductDividendsPageItems> dividends = ok(() -> dividends().retrieveAllShareDividends(productId, Map.of()))
                .getPageItems();
        boolean exists = dividends.stream().anyMatch(d -> dividendId.equals(d.getId()));
        assertThat(exists).as("Dividend %s should be deleted", dividendId).isFalse();
    }

    @Then("Share dividend details have the following data:")
    public void shareDividendDetailsCheck(DataTable table) {
        Long productId = testContext().get(TestContextKey.SHARE_PRODUCT_ID);
        Long dividendId = testContext().get(TestContextKey.SHARE_DIVIDEND_ID);
        List<GetShareProductDividendDetailsPageItems> details = ok(
                () -> dividends().retrieveOneShareDividend(dividendId, productId, Map.of())).getPageItems();
        List<Map<String, String>> expectedRows = table.asMaps();
        assertThat(details).as("Details of dividend %s", dividendId).hasSize(expectedRows.size());
        for (Map<String, String> expected : expectedRows) {
            Long shareAccountId = testContext().get(shareAccountKey(expected.get("Savings account")));
            GetShareProductDividendDetailsPageItems detail = details.stream().filter(d -> shareAccountId.equals(d.getAccountData().getId()))
                    .findFirst().orElseThrow();
            assertThat(detail.getAmount()).as("Dividend amount of share account %s", shareAccountId)
                    .isEqualByComparingTo(expected.get("Amount"));
            assertThat(detail.getStatus().getValue()).as("Dividend status of share account %s", shareAccountId)
                    .isEqualTo(expected.get("Status"));
            assertThat(detail.getSavingsTransactionId() != null).as("Savings transaction of share account %s", shareAccountId)
                    .isEqualTo(Boolean.parseBoolean(expected.get("Savings transaction")));
        }
    }

    private SelfDividendApi dividends() {
        return fineractClient.create(SelfDividendApi.class);
    }

    private static String shareAccountKey(String savingsAccountAlias) {
        return "SHARE_ACCOUNT_ID_" + savingsAccountAlias;
    }
}
