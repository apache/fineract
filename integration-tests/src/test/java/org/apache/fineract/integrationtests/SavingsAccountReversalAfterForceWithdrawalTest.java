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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.client.models.PostSavingsProductsResponse;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.SavingsAccountTransactionData;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Reversing a transaction after an authorized force withdrawal took a savings account below zero. Reversing a debit can
 * only raise the balance, so it is always allowed, even with an on-hold amount. Reversing a credit is allowed while the
 * balance stays within the force withdrawal limit, the same rule applied when the force withdrawal was made, and the
 * on-hold amount check still applies to it.
 */
public class SavingsAccountReversalAfterForceWithdrawalTest extends FeignSavingsTestBase {

    private static final String DEPOSIT_DATE = "04 March 2013";
    private static final String WITHDRAWAL_DATE = "05 March 2013";
    private static final long FORCE_WITHDRAWAL_LIMIT = 1000L;
    private static final long SMALL_FORCE_WITHDRAWAL_LIMIT = 150L;

    private final List<Long> createdSavingsAccountIds = new ArrayList<>();
    private GlobalConfigurationPropertyData originalForceWithdrawalConfiguration;

    @BeforeEach
    public void saveForceWithdrawalConfiguration() {
        originalForceWithdrawalConfiguration = globalConfigurationHelper
                .retrieveConfigurationByName(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT);
    }

    @Test
    public void testReversingWithdrawalSucceedsAfterLaterForceWithdrawalTookBalanceNegative() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "500", DEPOSIT_DATE);
        Long withdrawalId = savingsTransactionHelper.withdraw(savingsId, "400", WITHDRAWAL_DATE).getResourceId();
        savingsTransactionHelper.forceWithdraw(savingsId, "600", WITHDRAWAL_DATE);
        verifyBalance(savingsId, "-500", "Balance after the force withdrawal");

        savingsTransactionHelper.reverseTransaction(savingsId, withdrawalId);

        // -500 before the reversal plus the 400 reversed
        verifyBalance(savingsId, "-100", "Balance after reversing the withdrawal made before the force withdrawal");
        verifyReversalEntry(savingsId, withdrawalId, "400");
    }

    @Test
    public void testReversingDepositWithinForceWithdrawalLimitSucceeds() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "500", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "600", WITHDRAWAL_DATE);
        Long depositId = deposit(savingsId, "50", WITHDRAWAL_DATE).getResourceId();
        verifyBalance(savingsId, "-50", "Balance after a deposit following the force withdrawal");

        savingsTransactionHelper.reverseTransaction(savingsId, depositId);

        // -50 before the reversal minus the 50 reversed
        verifyBalance(savingsId, "-100", "Balance after reversing a deposit within the force withdrawal limit");
        verifyReversalEntry(savingsId, depositId, "50");
    }

    @Test
    public void testReversingDepositBeyondForceWithdrawalLimitIsRejected() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(SMALL_FORCE_WITHDRAWAL_LIMIT);

        Long depositId = deposit(savingsId, "500", DEPOSIT_DATE).getResourceId();
        savingsTransactionHelper.forceWithdraw(savingsId, "600", WITHDRAWAL_DATE);
        verifyBalance(savingsId, "-100", "Balance after the force withdrawal");

        assertThrows(CallFailedRuntimeException.class, () -> savingsTransactionHelper.reverseTransaction(savingsId, depositId),
                "Reversing the deposit would take the balance to -600, beyond the force withdrawal limit");

        verifyBalance(savingsId, "-100", "Balance after the rejected reversal");
    }

    @Test
    public void testReversingDepositWithoutForceWithdrawalIsStillRejected() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        Long depositId = deposit(savingsId, "500", DEPOSIT_DATE).getResourceId();
        savingsTransactionHelper.withdraw(savingsId, "400", WITHDRAWAL_DATE);
        verifyBalance(savingsId, "100", "Balance after a regular withdrawal");

        assertThrows(CallFailedRuntimeException.class, () -> savingsTransactionHelper.reverseTransaction(savingsId, depositId),
                "Without a force withdrawal, a reversal must not take the balance below zero");

        verifyBalance(savingsId, "100", "Balance after the rejected reversal");
    }

    @Test
    public void testReversingWithdrawalSucceedsWithActiveHoldOnNegativeAccount() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT, lienProduct());

        deposit(savingsId, "500", DEPOSIT_DATE);
        Long withdrawalId = savingsTransactionHelper.withdraw(savingsId, "400", WITHDRAWAL_DATE).getResourceId();
        savingsTransactionHelper.forceWithdraw(savingsId, "600", WITHDRAWAL_DATE);
        Long holdId = savingsTransactionHelper.holdAmount(savingsId, "50", WITHDRAWAL_DATE, "Reversal test", true).getResourceId();
        verifyBalance(savingsId, "-500", "Balance after the force withdrawal");

        savingsTransactionHelper.reverseTransaction(savingsId, withdrawalId);

        // reversing a debit only raises the balance, so the on-hold amount does not block it
        verifyBalance(savingsId, "-100", "Balance after reversing a withdrawal with an active hold");
        verifyReversalEntry(savingsId, withdrawalId, "400");
        runAtWithRestoredBusinessDate(WITHDRAWAL_DATE, () -> savingsTransactionHelper.releaseAmount(savingsId, holdId));
    }

    @Test
    public void testReversingDepositWithActiveHoldIsStillRejected() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT, lienProduct());

        deposit(savingsId, "500", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "600", WITHDRAWAL_DATE);
        Long depositId = deposit(savingsId, "50", WITHDRAWAL_DATE).getResourceId();
        Long holdId = savingsTransactionHelper.holdAmount(savingsId, "20", WITHDRAWAL_DATE, "Reversal test", true).getResourceId();
        verifyBalance(savingsId, "-50", "Balance after a deposit following the force withdrawal");

        // within the force withdrawal limit, but the balance minus the on-hold amount would be negative
        assertThrows(CallFailedRuntimeException.class, () -> savingsTransactionHelper.reverseTransaction(savingsId, depositId),
                "The on-hold amount check still applies to the reversal of a credit");

        verifyBalance(savingsId, "-50", "Balance after the rejected reversal");
        runAtWithRestoredBusinessDate(WITHDRAWAL_DATE, () -> savingsTransactionHelper.releaseAmount(savingsId, holdId));
    }

    @Test
    public void testReversingDepositAfterBalanceRecoveredFromForceWithdrawalIsRejected() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "500", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "600", WITHDRAWAL_DATE);
        Long recoveryDepositId = deposit(savingsId, "900", WITHDRAWAL_DATE).getResourceId();
        verifyBalance(savingsId, "800", "Balance after recovering from the force withdrawal");

        // the earlier force withdrawal no longer keeps the account below the minimum, so the reversal must not take it
        // to -100
        assertThrows(CallFailedRuntimeException.class, () -> savingsTransactionHelper.reverseTransaction(savingsId, recoveryDepositId),
                "An old force withdrawal must not let a credit reversal take a recovered account below the minimum");

        verifyBalance(savingsId, "800", "Balance after the rejected reversal");
    }

    @AfterEach
    public void cleanupSavingsAndResetConfiguration() {
        List<Long> accountIds = List.copyOf(createdSavingsAccountIds);
        createdSavingsAccountIds.clear();

        List<Executable> cleanups = new ArrayList<>();
        for (Long savingsId : accountIds) {
            cleanups.add(() -> cleanupSavingsAccount(savingsId, WITHDRAWAL_DATE));
        }

        assertAll("Savings cleanup and state restoration", () -> {
            if (!accountIds.isEmpty()) {
                runAtWithRestoredBusinessDate(WITHDRAWAL_DATE, () -> assertAll("Clean up owned accounts", cleanups));
            }
        }, () -> {
            if (originalForceWithdrawalConfiguration != null) {
                globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                        new PutGlobalConfigurationsRequest().value(originalForceWithdrawalConfiguration.getValue())
                                .enabled(originalForceWithdrawalConfiguration.getEnabled()));
            }
        });
    }

    private Long createActiveSavingsWithForceWithdrawal(long forceWithdrawalLimit) {
        return createActiveSavingsWithForceWithdrawal(forceWithdrawalLimit, defaultProduct());
    }

    private Long createActiveSavingsWithForceWithdrawal(long forceWithdrawalLimit, PostSavingsProductsRequest product) {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                new PutGlobalConfigurationsRequest().value(forceWithdrawalLimit).enabled(true));

        Long clientId = createClient();
        assertNotNull(clientId);

        PostSavingsProductsResponse savingsProduct = createSavingsProduct(product);
        assertNotNull(savingsProduct.getResourceId());

        Long savingsId = submitSavingsApplication(clientId, savingsProduct.getResourceId(), DEPOSIT_DATE).getSavingsId();
        assertNotNull(savingsId);
        createdSavingsAccountIds.add(savingsId);
        approveSavings(savingsId, DEPOSIT_DATE);
        activateSavings(savingsId, DEPOSIT_DATE);
        SavingsTestValidators.verifySavingsIsActive(savingsHelper.getSavingsStatus(savingsId));
        return savingsId;
    }

    private PostSavingsProductsRequest defaultProduct() {
        return SavingsRequestBuilders.savingsProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY,
                SavingsTestData.InterestPostingPeriodType.DAILY, SavingsTestData.InterestCalculationType.DAILY_BALANCE);
    }

    /** A hold can only be placed on a negative balance as a lien. */
    private PostSavingsProductsRequest lienProduct() {
        return defaultProduct().lienAllowed(true).maxAllowedLienLimit(new BigDecimal("1000"));
    }

    private void verifyReversalEntry(Long savingsId, Long reversedTransactionId, String amount) {
        SavingsAccountTransactionData reversal = savingsTransactionHelper.getTransactions(savingsId).stream()
                .filter(transaction -> reversedTransactionId.equals(transaction.getOriginalTransactionId())).findFirst().orElseThrow();
        assertTrue(Boolean.TRUE.equals(reversal.getIsReversal()), "The reversal entry must be flagged as a reversal");
        assertEquals(0, new BigDecimal(amount).compareTo(reversal.getAmount()), "The reversal entry must carry the reversed amount");
    }

    private void verifyBalance(Long savingsId, String expected, String message) {
        SavingsTestValidators.verifyAmount(new BigDecimal(expected), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                message);
    }
}
