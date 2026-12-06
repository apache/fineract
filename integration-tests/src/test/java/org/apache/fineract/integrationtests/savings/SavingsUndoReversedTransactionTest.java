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
package org.apache.fineract.integrationtests.savings;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostSavingsAccountBulkReversalTransactionsRequest;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.junit.jupiter.api.Test;

/**
 * Undoing or reversing a savings transaction that is already reversed is refused with 403 instead of answering 200 and
 * changing nothing, or 404 as if the transaction did not exist (FINERACT-3313).
 */
class SavingsUndoReversedTransactionTest extends FeignSavingsTestBase {

    private static final String ALREADY_REVERSED = "error.msg.savings.account.transaction.already.reversed";

    @Test
    void undoingAWithdrawalTwiceIsRefused() {
        runAt("10 January 2026", () -> {
            final Long savingsId = createAccount(SavingsRequestBuilders.defaultSavingsProduct().nominalAnnualInterestRate(0.0));
            deposit(savingsId, "1000", "01 January 2026");
            final Long withdrawalId = withdraw(savingsId, "100", "05 January 2026").getResourceId();
            savingsTransactionHelper.undoTransaction(savingsId, withdrawalId);

            final CallFailedRuntimeException error = undoExpectingError(savingsId, withdrawalId);

            assertEquals(403, error.getStatus());
            SavingsTestValidators.verifyFirstErrorCode(ALREADY_REVERSED, error);
            assertBalance(savingsId, "1000");
        });
    }

    @Test
    void reversingAWithdrawalTwiceIsRefused() {
        runAt("10 January 2026", () -> {
            final Long savingsId = createAccount(SavingsRequestBuilders.defaultSavingsProduct().nominalAnnualInterestRate(0.0));
            deposit(savingsId, "1000", "01 January 2026");
            final Long withdrawalId = withdraw(savingsId, "100", "05 January 2026").getResourceId();
            savingsTransactionHelper.reverseTransaction(savingsId, withdrawalId);

            final CallFailedRuntimeException error = adjustExpectingError(savingsId, withdrawalId, "reverse");

            assertEquals(403, error.getStatus());
            SavingsTestValidators.verifyFirstErrorCode(ALREADY_REVERSED, error);
            assertBalance(savingsId, "1000");
        });
    }

    @Test
    void undoingAWithdrawalThatABackdatedDepositReplacedIsRefused() {
        final Long savingsId = createAccount(SavingsRequestBuilders.defaultSavingsProduct()//
                .minRequiredOpeningBalance(BigDecimal.ZERO)//
                .allowOverdraft(true)//
                .overdraftLimit(new BigDecimal("3000")));
        runAt("01 January 2026", () -> {
            deposit(savingsId, "10000", "01 January 2026");
            withdraw(savingsId, "6000", "01 January 2026");
        });
        final Long[] withdrawal = new Long[1];
        runAt("29 January 2026", () -> withdrawal[0] = withdraw(savingsId, "6000", "17 January 2026").getResourceId());
        final Long withdrawalId = withdrawal[0];

        runAt("17 February 2026", () -> {
            // on an overdrawn account the back-dated deposit replaces the later withdrawal with a copy that has a new
            // id
            deposit(savingsId, "50", "10 January 2026");
            assertTrue(Boolean.TRUE.equals(savingsTransactionHelper.getTransaction(savingsId, withdrawalId).getReversed()));
            final BigDecimal balance = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();

            final CallFailedRuntimeException error = undoExpectingError(savingsId, withdrawalId);

            assertEquals(403, error.getStatus());
            SavingsTestValidators.verifyFirstErrorCode(ALREADY_REVERSED, error);
            assertEquals(0, balance.compareTo(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()));
        });
    }

    private Long createAccount(final PostSavingsProductsRequest product) {
        final Long productId = createSavingsProduct(product).getResourceId();
        return createApproveActivateSavings(createClient("01 January 2026"), productId, "01 January 2026");
    }

    private CallFailedRuntimeException undoExpectingError(final Long savingsId, final Long transactionId) {
        return adjustExpectingError(savingsId, transactionId, "undo");
    }

    private CallFailedRuntimeException adjustExpectingError(final Long savingsId, final Long transactionId, final String command) {
        return fail(() -> fineractClient().savingsAccountTransactions().adjustSavingsAccountTransaction(savingsId, transactionId,
                new PostSavingsAccountBulkReversalTransactionsRequest(), command));
    }

    private void assertBalance(final Long savingsId, final String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()));
    }
}
