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

import static org.apache.fineract.integrationtests.client.feign.modules.FeignErrors.errorGlobalisationCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignShareAccountHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Two requests at the same time used to be checked against the same old numbers, so a share product could sell more
 * shares than it issued and an account could redeem the same shares twice. The share account and the share product are
 * now versioned: the request that loses is run again and checked against the new numbers.
 */
class ShareAccountConcurrencyTest extends FeignSavingsTestBase {

    private static final String DATE = "01 January 2016";
    private static final String REDEEM_DATE = "01 February 2016";
    private static final String LOCALE = "en";
    private static final int SHARES = 25;
    // one round does not always make the requests overlap
    private static final int ROUNDS = 5;
    private static final String NOT_ENOUGH_SHARES_ISSUED = "validation.msg.sharesaccount.shares.requested.can.not.be.approved.exceeding.totalshares.issuable";
    // continues with ".for.this.redeem.date" when the request read the account before, and its transactions after, the
    // commit
    private static final String NOT_ENOUGH_SHARES_HELD = "validation.msg.sharesaccount.cannot.be.redeemed.due.to.insufficient.shares";

    private FeignShareAccountHelper shareAccountHelper;
    private Long clientId;
    private Long savingsProductId;

    @BeforeAll
    void setupShareFixture() {
        shareAccountHelper = new FeignShareAccountHelper(FineractFeignClientHelper.getFineractFeignClient());
        clientId = createClient();
        savingsProductId = createDefaultSavingsProduct().getResourceId();
    }

    @Test
    void concurrentApprovalsDoNotExceedTheSharesIssued() throws Exception {
        final Long savingsId = createApproveActivateSavings(clientId, savingsProductId, DATE);
        for (int round = 0; round < ROUNDS; round++) {
            final Long productId = createShareProduct(SHARES);
            final Long firstAccountId = applyForShares(productId, savingsId);
            final Long secondAccountId = applyForShares(productId, savingsId);

            final List<CallFailedRuntimeException> failures = runAtTheSameTime(() -> approve(firstAccountId),
                    () -> approve(secondAccountId));

            assertOnlyFailure(NOT_ENOUGH_SHARES_ISSUED, failures);
            assertEquals(SHARES, approvedShares(firstAccountId) + approvedShares(secondAccountId));
        }
    }

    @Test
    void concurrentApprovalsAreAllCounted() throws Exception {
        final Long savingsId = createApproveActivateSavings(clientId, savingsProductId, DATE);
        for (int round = 0; round < ROUNDS; round++) {
            final Long productId = createShareProduct(2 * SHARES);
            final Long firstAccountId = applyForShares(productId, savingsId);
            final Long secondAccountId = applyForShares(productId, savingsId);

            assertEquals(List.of(), runAtTheSameTime(() -> approve(firstAccountId), () -> approve(secondAccountId)));

            final Long thirdAccountId = applyForShares(productId, savingsId);
            assertOnlyFailure(NOT_ENOUGH_SHARES_ISSUED, runAtTheSameTime(() -> approve(thirdAccountId)));
        }
    }

    @Test
    void concurrentRedemptionsDoNotRedeemTheSameSharesTwice() throws Exception {
        final Long savingsId = createApproveActivateSavings(clientId, savingsProductId, DATE);
        for (int round = 0; round < ROUNDS; round++) {
            final Long accountId = applyForShares(createShareProduct(SHARES), savingsId);
            approve(accountId);
            shareAccountHelper.activate(accountId, DATE, SavingsTestData.DATETIME_PATTERN, LOCALE);

            final List<CallFailedRuntimeException> failures = runAtTheSameTime(() -> redeemAll(accountId), () -> redeemAll(accountId));

            assertOnlyFailure(NOT_ENOUGH_SHARES_HELD, failures);
            assertEquals(0, approvedShares(accountId));
        }
    }

    private Long createShareProduct(final int sharesIssued) {
        return shareAccountHelper.createShareProduct(FeignShareAccountHelper.defaultShareProduct().totalShares(sharesIssued)
                .sharesIssued(sharesIssued).maximumShares(sharesIssued));
    }

    private Long applyForShares(final Long productId, final Long savingsId) {
        return shareAccountHelper.applyShareAccount(
                new AccountRequest().clientId(clientId).productId(productId).savingsAccountId(savingsId).submittedDate(DATE)
                        .applicationDate(DATE).requestedShares((long) SHARES).dateFormat(SavingsTestData.DATETIME_PATTERN).locale(LOCALE));
    }

    private void approve(final Long accountId) {
        shareAccountHelper.approve(accountId, DATE, "", SavingsTestData.DATETIME_PATTERN, LOCALE);
    }

    private void redeemAll(final Long accountId) {
        shareAccountHelper.redeemShares(accountId, SHARES, REDEEM_DATE, SavingsTestData.DATETIME_PATTERN, LOCALE);
    }

    private int approvedShares(final Long accountId) {
        final Integer shares = shareAccountHelper.getShareAccount(accountId).getSummary().getTotalApprovedShares();
        return shares == null ? 0 : shares;
    }

    private static void assertOnlyFailure(final String expectedCode, final List<CallFailedRuntimeException> failures) {
        assertEquals(1, failures.size(), "failed requests");
        assertEquals(400, failures.get(0).getStatus());
        final String code = errorGlobalisationCode(failures.get(0));
        assertTrue(code.startsWith(expectedCode), code);
    }

    /** Sends the requests together and returns the failures. */
    private static List<CallFailedRuntimeException> runAtTheSameTime(final Runnable... requests) throws Exception {
        final CyclicBarrier start = new CyclicBarrier(requests.length);
        try (ExecutorService executor = Executors.newFixedThreadPool(requests.length)) {
            final List<Future<CallFailedRuntimeException>> results = Arrays.stream(requests).map(request -> executor.submit(() -> {
                start.await(1, TimeUnit.MINUTES);
                try {
                    request.run();
                    return null;
                } catch (CallFailedRuntimeException e) {
                    return e;
                }
            })).toList();
            final List<CallFailedRuntimeException> failures = new ArrayList<>();
            for (Future<CallFailedRuntimeException> result : results) {
                final CallFailedRuntimeException failure = result.get(2, TimeUnit.MINUTES);
                if (failure != null) {
                    failures.add(failure);
                }
            }
            return failures;
        }
    }
}
