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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.PostProductsMarketPricePeriods;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignShareAccountHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Shares are sold at the latest market price of the product that has started. */
public class ShareAccountMarketPriceTest extends FeignSavingsTestBase {

    private static final String DATE = "01 January 2026";
    private static final String LATER_DATE = "10 January 2026";
    private static final long SHARES = 20L;

    private FeignShareAccountHelper shareAccountHelper;
    private Long clientId;
    private Long savingsProductId;

    @BeforeAll
    public void setupShareFixture() {
        shareAccountHelper = new FeignShareAccountHelper(FineractFeignClientHelper.getFineractFeignClient());
        clientId = createClient();
        savingsProductId = savingsProductHelper.createSavingsProduct(new PostSavingsProductsRequest()//
                .locale(SavingsTestData.LOCALE)//
                .name(Utils.uniqueRandomStringGenerator("SAVINGS_", 6))//
                .shortName(Utils.uniqueRandomStringGenerator("", 4))//
                .currencyCode("USD")//
                .digitsAfterDecimal(2)//
                .inMultiplesOf(0)//
                .nominalAnnualInterestRate(0.0)//
                .accountingRule(SavingsTestData.AccountingRule.NONE)//
                .interestCalculationDaysInYearType(SavingsTestData.InterestCalculationDaysInYearType.DAYS_365)//
                .interestCompoundingPeriodType(SavingsTestData.InterestCompoundingPeriodType.DAILY)//
                .interestCalculationType(SavingsTestData.InterestCalculationType.AVERAGE_DAILY_BALANCE)//
                .interestPostingPeriodType(SavingsTestData.InterestPostingPeriodType.DAILY)).getResourceId();
    }

    @Test
    public void purchaseIsChargedTheLatestStartedMarketPrice() {
        Long shareProductId = shareAccountHelper.createShareProduct(
                FeignShareAccountHelper.defaultShareProduct().unitPrice(10).marketPricePeriods(Set.of(marketPrice("02 January 2026", 20),
                        marketPrice("05 January 2026", 25), marketPrice(LATER_DATE, 30), marketPrice("11 January 2026", 40))));
        runAt(LATER_DATE, () -> {
            Long savingsAccountId = createApproveActivateSavings(clientId, savingsProductId, DATE);

            Long shareAccountId = shareAccountHelper.applyShareAccount(
                    shareApplication(shareProductId, savingsAccountId).submittedDate(LATER_DATE).applicationDate(LATER_DATE));

            assertEquals(0, latestPurchase(shareAccountId).getPurchasedPrice().compareTo(30.0));
        });
    }

    @Test
    public void closingRedeemsAtTheMarketPriceOfTheClosingDate() {
        Long shareProductId = shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct().unitPrice(10)
                .marketPricePeriods(Set.of(marketPrice("02 January 2026", 20), marketPrice(LATER_DATE, 30))));
        runAt(LATER_DATE, () -> {
            Long savingsAccountId = createApproveActivateSavings(clientId, savingsProductId, DATE);
            Long shareAccountId = shareAccountHelper.applyShareAccount(shareApplication(shareProductId, savingsAccountId));
            shareAccountHelper.approve(shareAccountId, DATE, "approved", SavingsTestData.DATETIME_PATTERN, "en");
            shareAccountHelper.activate(shareAccountId, DATE, SavingsTestData.DATETIME_PATTERN, "en");

            shareAccountHelper.close(shareAccountId, "09 January 2026", "closed", SavingsTestData.DATETIME_PATTERN, "en");

            GetAccountsPurchasedShares redemption = latestPurchase(shareAccountId);
            assertEquals("purchasedSharesType.redeemed", redemption.getType().getCode());
            assertEquals(0, redemption.getPurchasedPrice().compareTo(20.0));
            assertEquals(0, redemption.getAmount().compareTo(400.0));
        });
    }

    private GetAccountsPurchasedShares latestPurchase(Long shareAccountId) {
        return shareAccountHelper.getShareAccount(shareAccountId).getPurchasedShares().stream()
                .max((a, b) -> Long.compare(a.getId(), b.getId())).orElseThrow();
    }

    private AccountRequest shareApplication(Long shareProductId, Long savingsAccountId) {
        return new AccountRequest().clientId(clientId).productId(shareProductId).savingsAccountId(savingsAccountId).requestedShares(SHARES)
                .submittedDate(DATE).applicationDate(DATE).dateFormat(SavingsTestData.DATETIME_PATTERN).locale("en");
    }

    private static PostProductsMarketPricePeriods marketPrice(String fromDate, int shareValue) {
        return new PostProductsMarketPricePeriods().fromDate(fromDate).shareValue(shareValue).dateFormat(SavingsTestData.DATETIME_PATTERN)
                .locale("en");
    }
}
