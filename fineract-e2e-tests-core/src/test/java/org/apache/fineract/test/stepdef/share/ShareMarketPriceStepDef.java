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
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.GetAccountsTypeAccountIdResponse;
import org.apache.fineract.client.models.PostProductsMarketPricePeriods;
import org.apache.fineract.client.models.PostProductsTypeRequest;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.saving.SavingsAccountStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.assertj.core.groups.Tuple;

/** Steps for the market price periods of a share product and the price they give a share account. */
@RequiredArgsConstructor
public class ShareMarketPriceStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(SavingsAccountStepDef.DATE_FORMAT, Locale.ENGLISH);

    private final FineractFeignClient fineractClient;

    @And("Admin creates a EUR share product with unit price {int} and the following market prices:")
    public void createShareProductWithMarketPrices(int unitPrice, DataTable table) {
        Set<PostProductsMarketPricePeriods> marketPrices = table.asMaps().stream().map(row -> new PostProductsMarketPricePeriods()//
                .fromDate(row.get("From date"))//
                .shareValue(Integer.valueOf(row.get("Price")))//
                .dateFormat(SavingsAccountStepDef.DATE_FORMAT)//
                .locale("en")).collect(Collectors.toSet());
        PostProductsTypeRequest request = ShareAccountTransactionStepDef.shareProduct().unitPrice(unitPrice)
                .marketPricePeriods(marketPrices);
        Long productId = ok(() -> fineractClient.products().createShareProduct(SHARE, request)).getResourceId();
        testContext().set(TestContextKey.SHARE_PRODUCT_ID, productId);
    }

    @Then("Share account linked to the {string} EUR savings account shows a market price of {int}")
    public void verifyShownMarketPrice(String savingsAccountAlias, int marketPrice) {
        assertThat(shareAccount(savingsAccountAlias).getCurrentMarketPrice()).isEqualTo(marketPrice);
    }

    @Then("Share account linked to the {string} EUR savings account has the following share transactions:")
    public void verifyShareTransactions(String savingsAccountAlias, DataTable table) {
        List<Tuple> expected = table.asMaps().stream().map(row -> tuple(row.get("Date"), "purchasedSharesType." + row.get("Type"),
                Integer.valueOf(row.get("Shares")), Double.valueOf(row.get("Price")))).toList();
        assertThat(shareAccount(savingsAccountAlias).getPurchasedShares())
                .extracting(transaction -> DATE_FORMATTER.format(transaction.getPurchasedDate()),
                        transaction -> transaction.getType().getCode(), GetAccountsPurchasedShares::getNumberOfShares,
                        GetAccountsPurchasedShares::getPurchasedPrice)
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    private GetAccountsTypeAccountIdResponse shareAccount(String savingsAccountAlias) {
        Long shareAccountId = testContext().get(ShareAccountStepDef.shareAccountKey(savingsAccountAlias));
        return ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE));
    }
}
