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

import java.util.Collections;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.GetAccountsTypeAccountIdResponse;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignShareAccountHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.ParallelExecutionHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Additional shares are added to a share account once, however often the approval is sent, and only while the account
 * is active. An account is closed only after each of its purchases is approved or rejected.
 */
public class ShareAccountAdditionalSharesTest extends FeignSavingsTestBase {

    private static final String DATE = "01 January 2026";
    private static final String NOT_PENDING = "validation.msg.sharesaccount.requestedShares.is.not.pending.for.approval";
    private static final String NOT_ACTIVE = "validation.msg.sharesaccount.is.not.in.active.state";
    private static final String PENDING_PURCHASES = "validation.msg.sharesaccount.share.account.cannot.be.closed.with.pending.purchases";
    private static final String APPROVED = "approved";
    private static final long SHARES = 20L;
    private static final int PARALLEL_APPROVALS = 6;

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
    public void additionalSharesAreApprovedOnlyOnce() {
        runAt(DATE, () -> {
            Long shareAccountId = applyForShares(shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct()));
            approve(shareAccountId);
            activate(shareAccountId);
            shareAccountHelper.applyAdditionalShares(shareAccountId, 5L, DATE, SavingsTestData.DATETIME_PATTERN, "en");
            Long purchaseId = latestPurchase(shareAccountId).getId();
            shareAccountHelper.approveAdditionalShares(shareAccountId, purchaseId);
            assertShares(shareAccountId, 25, 0);

            assertRefused(NOT_PENDING, () -> shareAccountHelper.approveAdditionalShares(shareAccountId, purchaseId));
            assertRefused(NOT_PENDING, () -> shareAccountHelper.rejectAdditionalShares(shareAccountId, purchaseId));
            assertRefused(NOT_PENDING, () -> shareAccountHelper.approveAdditionalShares(shareAccountId, Long.MAX_VALUE));
            assertShares(shareAccountId, 25, 0);
        });
    }

    @Test
    public void initialPurchaseIsNotApprovedAsAdditionalShares() {
        runAt(DATE, () -> {
            Long shareAccountId = applyForShares(shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct()));
            Long purchaseId = latestPurchase(shareAccountId).getId();

            assertRefused(NOT_ACTIVE, () -> shareAccountHelper.approveAdditionalShares(shareAccountId, purchaseId));
            assertRefused(NOT_ACTIVE, () -> shareAccountHelper.rejectAdditionalShares(shareAccountId, purchaseId));
            assertShares(shareAccountId, 0, 20);

            approve(shareAccountId);
            assertRefused(NOT_ACTIVE, () -> shareAccountHelper.approveAdditionalShares(shareAccountId, purchaseId));
            assertRefused(NOT_ACTIVE, () -> shareAccountHelper.rejectAdditionalShares(shareAccountId, purchaseId));
            assertShares(shareAccountId, 20, 0);
        });
    }

    @Test
    public void accountIsNotClosedWhileAPurchaseIsPending() {
        runAt(DATE, () -> {
            Long shareAccountId = applyForShares(shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct()));
            approve(shareAccountId);
            activate(shareAccountId);
            shareAccountHelper.applyAdditionalShares(shareAccountId, 5L, DATE, SavingsTestData.DATETIME_PATTERN, "en");
            Long purchaseId = latestPurchase(shareAccountId).getId();

            assertRefused(PENDING_PURCHASES, () -> close(shareAccountId));
            assertShares(shareAccountId, 20, 5);

            shareAccountHelper.rejectAdditionalShares(shareAccountId, purchaseId);
            close(shareAccountId);
            assertRefused(NOT_ACTIVE, () -> shareAccountHelper.approveAdditionalShares(shareAccountId, purchaseId));
            assertRefused(NOT_ACTIVE, () -> shareAccountHelper.rejectAdditionalShares(shareAccountId, purchaseId));
            assertShares(shareAccountId, 0, 0);
        });
    }

    @Test
    public void simultaneousApprovalsAddTheSharesOnce() {
        runAt(DATE, () -> {
            Long shareAccountId = applyForShares(shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct()));
            approve(shareAccountId);
            activate(shareAccountId);
            shareAccountHelper.applyAdditionalShares(shareAccountId, 5L, DATE, SavingsTestData.DATETIME_PATTERN, "en");
            Long purchaseId = latestPurchase(shareAccountId).getId();

            List<String> outcomes = ParallelExecutionHelper.mapInParallel(Collections.nCopies(PARALLEL_APPROVALS, purchaseId),
                    id -> approveAdditionalShares(shareAccountId, id));

            assertEquals(1, outcomes.stream().filter(APPROVED::equals).count(), outcomes.toString());
            assertTrue(outcomes.stream().filter(outcome -> !APPROVED.equals(outcome)).allMatch(outcome -> outcome.contains(NOT_PENDING)),
                    outcomes.toString());
            assertShares(shareAccountId, 25, 0);
        });
    }

    private String approveAdditionalShares(Long shareAccountId, Long purchaseId) {
        try {
            shareAccountHelper.approveAdditionalShares(shareAccountId, purchaseId);
            return APPROVED;
        } catch (CallFailedRuntimeException e) {
            return e.getStatus() + " " + e.getMessage();
        }
    }

    private static void assertRefused(String errorCode, Executable call) {
        CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class, call);
        assertEquals(400, exception.getStatus());
        assertTrue(exception.getMessage().contains(errorCode), exception.getMessage());
    }

    private void assertShares(Long shareAccountId, int approved, int pending) {
        GetAccountsTypeAccountIdResponse account = shareAccountHelper.getShareAccount(shareAccountId);
        assertEquals(approved, account.getSummary().getTotalApprovedShares());
        assertEquals(pending, account.getSummary().getTotalPendingForApprovalShares());
    }

    private GetAccountsPurchasedShares latestPurchase(Long shareAccountId) {
        return shareAccountHelper.getShareAccount(shareAccountId).getPurchasedShares().stream()
                .max((a, b) -> Long.compare(a.getId(), b.getId())).orElseThrow();
    }

    private Long applyForShares(Long shareProductId) {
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

    private void close(Long shareAccountId) {
        shareAccountHelper.close(shareAccountId, DATE, "closed", SavingsTestData.DATETIME_PATTERN, "en");
    }

    private void activate(Long shareAccountId) {
        shareAccountHelper.activate(shareAccountId, DATE, SavingsTestData.DATETIME_PATTERN, "en");
    }
}
