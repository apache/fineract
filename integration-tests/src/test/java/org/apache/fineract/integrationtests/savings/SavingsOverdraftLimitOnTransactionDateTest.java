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
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.PostSavingsAccountBulkReversalTransactionsRequest;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.junit.jupiter.api.Test;

/**
 * An overdraft savings account must stay within its overdraft limit on the date of each withdrawal, not only after the
 * last transaction (FINERACT-3312).
 */
class SavingsOverdraftLimitOnTransactionDateTest extends FeignSavingsTestBase {

    private static final String INSUFFICIENT_BALANCE = "error.msg.savingsaccount.transaction.insufficient.account.balance";
    private static final BigDecimal OVERDRAFT_LIMIT = new BigDecimal("3000");

    @Test
    void backdatedWithdrawalPastTheLimitOnItsDateIsRefused() {
        runAt("10 January 2026", () -> {
            final Long savingsId = createOverdraftAccount(createOverdraftProduct(BigDecimal.ZERO));
            deposit(savingsId, "1000", "01 January 2026");
            deposit(savingsId, "5000", "10 January 2026");

            // 1000 - 5500 = -4500 on 05 January, 1500 past the limit, although the final balance would be 500
            final CallFailedRuntimeException error = savingsTransactionHelper.withdrawExpectingError(savingsId, "5500", "05 January 2026");

            assertEquals(403, error.getStatus());
            SavingsTestValidators.verifyFirstErrorCode(INSUFFICIENT_BALANCE, error);
            assertBalance(savingsId, "6000");
        });
    }

    @Test
    void backdatedWithdrawalWithinTheLimitOnItsDateIsAccepted() {
        runAt("10 January 2026", () -> {
            final Long savingsId = createOverdraftAccount(createOverdraftProduct(BigDecimal.ZERO));
            deposit(savingsId, "1000", "01 January 2026");
            deposit(savingsId, "5000", "10 January 2026");

            // 1000 - 4000 = -3000 on 05 January, exactly the limit
            withdraw(savingsId, "4000", "05 January 2026");

            assertBalance(savingsId, "2000");
        });
    }

    @Test
    void undoingADepositThatLeavesAnEarlierDatePastTheLimitIsRefused() {
        runAt("10 January 2026", () -> {
            final Long savingsId = createOverdraftAccount(createOverdraftProduct(BigDecimal.ZERO));
            deposit(savingsId, "1000", "01 January 2026");
            final Long depositToUndo = deposit(savingsId, "5000", "03 January 2026").getResourceId();
            withdraw(savingsId, "5500", "05 January 2026");
            deposit(savingsId, "5000", "10 January 2026");

            // without the 03 January deposit, 05 January would be at 1000 - 5500 = -4500
            final CallFailedRuntimeException error = fail(
                    () -> fineractClient().savingsAccountTransactions().adjustSavingsAccountTransaction(savingsId, depositToUndo,
                            new PostSavingsAccountBulkReversalTransactionsRequest(), "undo"));

            assertEquals(403, error.getStatus());
            SavingsTestValidators.verifyFirstErrorCode(INSUFFICIENT_BALANCE, error);
            assertBalance(savingsId, "5500");
        });
    }

    @Test
    void overdraftInterestPastTheLimitDoesNotBlockLaterWithdrawals() {
        final Long savingsId = createOverdraftAccount(createOverdraftProduct(new BigDecimal("120")));
        runAt("01 January 2026", () -> withdraw(savingsId, "3000", "01 January 2026"));

        runAt("01 February 2026", () -> {
            savingsTransactionHelper.postInterestAsOn(savingsId, "31 January 2026");
            // the overdraft interest of January is posted on top of the full overdraft
            assertTrue(savingsHelper.getSavingsSummary(savingsId).getAccountBalance().compareTo(OVERDRAFT_LIMIT.negate()) < 0);

            deposit(savingsId, "500", "01 February 2026");
            withdraw(savingsId, "100", "01 February 2026");
        });
    }

    @Test
    void forceWithdrawalPastTheLimitDoesNotBlockUndoingALaterTransaction() {
        final GlobalConfigurationPropertyData original = globalConfigurationHelper
                .retrieveConfigurationByName(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT);
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                new PutGlobalConfigurationsRequest().value(5000L).enabled(true));
        try {
            runAt("10 January 2026", () -> {
                final Long savingsId = createOverdraftAccount(createOverdraftProduct(BigDecimal.ZERO));
                deposit(savingsId, "1000", "01 January 2026");
                // 1000 - 5000 = -4000 on 03 January, past the overdraft limit but within the force withdrawal limit
                savingsTransactionHelper.forceWithdraw(savingsId, "5000", "03 January 2026");
                deposit(savingsId, "5000", "05 January 2026");
                final Long depositToUndo = deposit(savingsId, "200", "06 January 2026").getResourceId();

                savingsTransactionHelper.undoTransaction(savingsId, depositToUndo);

                assertBalance(savingsId, "1000");
            });
        } finally {
            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                    new PutGlobalConfigurationsRequest().value(original.getValue()).enabled(original.getEnabled()));
        }
    }

    private Long createOverdraftProduct(final BigDecimal overdraftInterestRate) {
        final PostSavingsProductsRequest request = SavingsRequestBuilders.defaultSavingsProduct()//
                .nominalAnnualInterestRate(0.0)//
                .minRequiredOpeningBalance(BigDecimal.ZERO)//
                .allowOverdraft(true)//
                .overdraftLimit(OVERDRAFT_LIMIT)//
                .nominalAnnualInterestRateOverdraft(overdraftInterestRate);
        return createSavingsProduct(request).getResourceId();
    }

    private Long createOverdraftAccount(final Long productId) {
        return createApproveActivateSavings(createClient("01 January 2026"), productId, "01 January 2026");
    }

    private void assertBalance(final Long savingsId, final String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()));
    }
}
