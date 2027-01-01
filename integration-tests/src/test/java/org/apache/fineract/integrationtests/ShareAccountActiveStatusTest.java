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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignShareAccountHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** Shares can be redeemed, and a share account closed, only while the account is active. */
public class ShareAccountActiveStatusTest extends FeignSavingsTestBase {

    private static final String DATE = "01 January 2026";
    private static final String NOT_ACTIVE = "validation.msg.sharesaccount.is.not.in.active.state";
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
    public void accountThatIsNotActiveYetIsNeitherRedeemedNorClosed() {
        runAt(DATE, () -> {
            Long shareAccountId = applyForShares();
            assertNotActive(shareAccountId);

            approve(shareAccountId);
            assertNotActive(shareAccountId);
            assertApprovedShares(shareAccountId, 20);
        });
    }

    @Test
    public void closedAccountIsNeitherRedeemedNorClosedAgain() {
        runAt(DATE, () -> {
            Long shareAccountId = applyForShares();
            approve(shareAccountId);
            activate(shareAccountId);
            redeem(shareAccountId);
            assertApprovedShares(shareAccountId, 15);
            close(shareAccountId);

            assertNotActive(shareAccountId);
        });
    }

    private void assertNotActive(Long shareAccountId) {
        assertRefused(NOT_ACTIVE, () -> redeem(shareAccountId));
        assertRefused(NOT_ACTIVE, () -> close(shareAccountId));
    }

    private void redeem(Long shareAccountId) {
        shareAccountHelper.redeemShares(shareAccountId, 5L, DATE, SavingsTestData.DATETIME_PATTERN, "en");
    }

    private void close(Long shareAccountId) {
        shareAccountHelper.close(shareAccountId, DATE, null, SavingsTestData.DATETIME_PATTERN, "en");
    }

    private static void assertRefused(String errorCode, Executable call) {
        CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class, call);
        assertEquals(400, exception.getStatus());
        assertTrue(exception.getMessage().contains(errorCode), exception.getMessage());
    }

    private void assertApprovedShares(Long shareAccountId, int approved) {
        assertEquals(approved, shareAccountHelper.getShareAccount(shareAccountId).getSummary().getTotalApprovedShares());
    }

    private Long applyForShares() {
        Long shareProductId = shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct());
        Long savingsAccountId = createApproveActivateSavings(clientId, savingsProductId, DATE);
        return shareAccountHelper.applyShareAccount(shareApplication(shareProductId, savingsAccountId));
    }

    private AccountRequest shareApplication(Long shareProductId, Long savingsAccountId) {
        return new AccountRequest().clientId(clientId).productId(shareProductId).savingsAccountId(savingsAccountId).requestedShares(SHARES)
                .submittedDate(DATE).applicationDate(DATE).dateFormat(SavingsTestData.DATETIME_PATTERN).locale("en");
    }

    private void approve(Long shareAccountId) {
        shareAccountHelper.approve(shareAccountId, DATE, "approved", SavingsTestData.DATETIME_PATTERN, "en");
    }

    private void activate(Long shareAccountId) {
        shareAccountHelper.activate(shareAccountId, DATE, SavingsTestData.DATETIME_PATTERN, "en");
    }
}
