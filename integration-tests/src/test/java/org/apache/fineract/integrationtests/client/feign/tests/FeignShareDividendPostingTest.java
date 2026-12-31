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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetShareProductDividendDetailsPageItems;
import org.apache.fineract.client.models.PostShareProductDividendsRequest;
import org.apache.fineract.client.models.SavingsAccountTransactionData;
import org.apache.fineract.infrastructure.jobs.service.JobName;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignShareAccountHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.junit.jupiter.api.Test;

class FeignShareDividendPostingTest extends FeignSavingsTestBase {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String START_DATE = "01 January 2025";
    private static final String BUSINESS_DATE = "01 March 2025";

    private final FeignShareAccountHelper shareAccountHelper = new FeignShareAccountHelper(
            FineractFeignClientHelper.getFineractFeignClient());

    @Test
    void zeroDividendIsSettledWithoutSavingsTransaction() {
        runAt(BUSINESS_DATE, () -> {
            final Long savingsProductId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct().nominalAnnualInterestRate(0.0)
                    .isDormancyTrackingActive(true).daysToInactive(30L).daysToDormancy(365L).daysToEscheat(730L)).getResourceId();
            final Long shareProductId = shareAccountHelper
                    .createShareProduct(FeignShareAccountHelper.defaultShareProduct().digitsAfterDecimal(2));

            // Equal holdings share one cent, so one account is allocated 0.01 and the other 0.00
            final Map<Long, Long> savingsByShareAccount = new HashMap<>();
            for (int i = 0; i < 2; i++) {
                final Long clientId = createClient(START_DATE);
                final Long savingsId = createApproveActivateSavings(clientId, savingsProductId, START_DATE);
                savingsByShareAccount.put(createActiveShareAccount(clientId, shareProductId, savingsId), savingsId);
            }
            SchedulerJobHelper.executeAndAwaitJob(JobName.UPDATE_SAVINGS_DORMANT_ACCOUNTS.toString());
            savingsByShareAccount.values().forEach(
                    savingsId -> SavingsTestValidators.verifySavingsSubStatusIsInactive(savingsHelper.getSavingsSubStatus(savingsId)));

            final Long dividendId = shareAccountHelper.createDividend(shareProductId,
                    new PostShareProductDividendsRequest().dividendPeriodStartDate(START_DATE).dividendPeriodEndDate("31 January 2025")
                            .dividendAmount(new BigDecimal("0.01")).dateFormat(DATE_FORMAT).locale("en"));
            shareAccountHelper.approveDividend(shareProductId, dividendId);
            // The job posts every approved dividend in the tenant, and other test classes can leave some it cannot post
            SchedulerJobHelper.executeAndAwaitJobWithResult(JobName.POST_DIVIDENTS_FOR_SHARES.toString());

            final List<GetShareProductDividendDetailsPageItems> details = shareAccountHelper.getDividendDetails(shareProductId, dividendId)
                    .getPageItems();
            assertEquals(2, details.size());
            for (GetShareProductDividendDetailsPageItems detail : details) {
                assertEquals("shareAccountDividendStatusType.posted", detail.getStatus().getCode());
                final Long savingsId = savingsByShareAccount.get(detail.getAccountData().getId());
                final List<SavingsAccountTransactionData> transactions = savingsHelper.getSavingsDetails(savingsId, "transactions")
                        .getTransactions();
                if (detail.getAmount().signum() == 0) {
                    assertNull(detail.getSavingsTransactionId());
                    assertTrue(transactions == null || transactions.isEmpty(), "Zero dividend created a savings transaction");
                    SavingsTestValidators.verifySavingsSubStatusIsInactive(savingsHelper.getSavingsSubStatus(savingsId));
                } else {
                    assertEquals(0, new BigDecimal("0.01").compareTo(detail.getAmount()));
                    assertNotNull(detail.getSavingsTransactionId());
                    assertEquals(1, transactions.size());
                    assertEquals(0, new BigDecimal("0.01").compareTo(transactions.get(0).getAmount()));
                }
            }
            assertEquals(1, details.stream().filter(detail -> detail.getAmount().signum() == 0).count());
            assertEquals("shareAccountDividendStatusType.approved",
                    shareAccountHelper.getDividends(shareProductId).getPageItems().get(0).getStatus().getCode());
        });
    }

    @Test
    void redemptionAfterPeriodEndDoesNotChangeAllocations() {
        runAt(BUSINESS_DATE, () -> {
            final Long savingsProductId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();
            final Long shareProductId = shareAccountHelper
                    .createShareProduct(FeignShareAccountHelper.defaultShareProduct().digitsAfterDecimal(2));
            final Long redeemingAccountId = createActiveShareAccount(shareProductId, savingsProductId);
            final Long holdingAccountId = createActiveShareAccount(shareProductId, savingsProductId);
            shareAccountHelper.redeemShares(redeemingAccountId, 40L, "20 February 2025", DATE_FORMAT, "en");

            final Long dividendId = shareAccountHelper.createDividend(shareProductId,
                    new PostShareProductDividendsRequest().dividendPeriodStartDate(START_DATE).dividendPeriodEndDate("31 January 2025")
                            .dividendAmount(new BigDecimal("100.00")).dateFormat(DATE_FORMAT).locale("en"));

            final Map<Long, BigDecimal> amounts = new HashMap<>();
            shareAccountHelper.getDividendDetails(shareProductId, dividendId).getPageItems()
                    .forEach(detail -> amounts.put(detail.getAccountData().getId(), detail.getAmount().setScale(2)));
            assertEquals(Map.of(redeemingAccountId, new BigDecimal("50.00"), holdingAccountId, new BigDecimal("50.00")), amounts);
        });
    }

    private Long createActiveShareAccount(final Long shareProductId, final Long savingsProductId) {
        final Long clientId = createClient(START_DATE);
        return createActiveShareAccount(clientId, shareProductId, createApproveActivateSavings(clientId, savingsProductId, START_DATE));
    }

    private Long createActiveShareAccount(final Long clientId, final Long shareProductId, final Long savingsId) {
        final Long shareAccountId = shareAccountHelper.applyShareAccount(
                new AccountRequest().clientId(clientId).productId(shareProductId).savingsAccountId(savingsId).submittedDate(START_DATE)
                        .applicationDate(START_DATE).requestedShares(100L).dateFormat(DATE_FORMAT).locale("en_GB"));
        shareAccountHelper.approve(shareAccountId, START_DATE, "approved", DATE_FORMAT, "en");
        shareAccountHelper.activate(shareAccountId, START_DATE, DATE_FORMAT, "en");
        return shareAccountId;
    }
}
