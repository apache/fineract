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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.PostSavingsAccountTransactionsResponse;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.client.models.PostSavingsProductsResponse;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

public class SavingsAccountForceWithdrawalTest extends FeignSavingsTestBase {

    private static final String DEPOSIT_DATE = "04 March 2013";
    private static final String WITHDRAWAL_DATE = "05 March 2013";
    private static final String RECOVERY_DATE = "06 March 2013";
    private static final long FORCE_WITHDRAWAL_LIMIT = 5000L;
    private static final long SMALL_FORCE_WITHDRAWAL_LIMIT = 50L;
    private final List<Long> createdSavingsAccountIds = new ArrayList<>();
    private GlobalConfigurationPropertyData originalForceWithdrawalConfiguration;
    private static final BigDecimal OVERDRAFT_LIMIT = new BigDecimal("100");

    @BeforeEach
    public void saveForceWithdrawalConfiguration() {
        originalForceWithdrawalConfiguration = null;
        originalForceWithdrawalConfiguration = globalConfigurationHelper
                .retrieveConfigurationByName(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT);
    }

    @Test
    public void testForceWithdrawal() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                new PutGlobalConfigurationsRequest().value(FORCE_WITHDRAWAL_LIMIT).enabled(true));

        GlobalConfigurationPropertyData config = globalConfigurationHelper
                .getGlobalConfigurationByName(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT);
        assertEquals(FORCE_WITHDRAWAL_LIMIT, config.getValue());

        Long clientId = createClient();
        assertNotNull(clientId);

        PostSavingsProductsResponse savingsProduct = createSavingsProduct(
                SavingsRequestBuilders.savingsProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY,
                        SavingsTestData.InterestPostingPeriodType.DAILY, SavingsTestData.InterestCalculationType.DAILY_BALANCE));
        assertNotNull(savingsProduct.getResourceId());

        Long savingsId = submitSavingsApplication(clientId, savingsProduct.getResourceId(), DEPOSIT_DATE).getSavingsId();
        assertNotNull(savingsId);
        createdSavingsAccountIds.add(savingsId);
        approveSavings(savingsId, DEPOSIT_DATE);
        activateSavings(savingsId, DEPOSIT_DATE);
        SavingsTestValidators.verifySavingsIsActive(savingsHelper.getSavingsStatus(savingsId));

        deposit(savingsId, "100", DEPOSIT_DATE);

        PostSavingsAccountTransactionsResponse response = savingsTransactionHelper.forceWithdraw(savingsId, "200", WITHDRAWAL_DATE);

        assertNotNull(response.getResourceId(), "Force withdrawal did not create a transaction");
        SavingsTestValidators.verifyAmount(new BigDecimal("-100"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after forcing a withdrawal past the available balance");
    }

    @Test
    public void testRegularWithdrawalSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                new PutGlobalConfigurationsRequest().value(FORCE_WITHDRAWAL_LIMIT).enabled(true));

        Long clientId = createClient();
        assertNotNull(clientId);

        PostSavingsProductsResponse savingsProduct = createSavingsProduct(
                SavingsRequestBuilders.savingsProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY,
                        SavingsTestData.InterestPostingPeriodType.DAILY, SavingsTestData.InterestCalculationType.DAILY_BALANCE));
        assertNotNull(savingsProduct.getResourceId());

        Long savingsId = submitSavingsApplication(clientId, savingsProduct.getResourceId(), DEPOSIT_DATE).getSavingsId();
        assertNotNull(savingsId);
        createdSavingsAccountIds.add(savingsId);
        approveSavings(savingsId, DEPOSIT_DATE);
        activateSavings(savingsId, DEPOSIT_DATE);
        SavingsTestValidators.verifySavingsIsActive(savingsHelper.getSavingsStatus(savingsId));

        deposit(savingsId, "10", DEPOSIT_DATE);

        PostSavingsAccountTransactionsResponse forced = savingsTransactionHelper.forceWithdraw(savingsId, "15", WITHDRAWAL_DATE);
        assertNotNull(forced.getResourceId(), "Force withdrawal did not create a transaction");
        SavingsTestValidators.verifyAmount(new BigDecimal("-5"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after forcing a withdrawal past the available balance");

        deposit(savingsId, "20", WITHDRAWAL_DATE);

        deposit(savingsId, "5", WITHDRAWAL_DATE);

        PostSavingsAccountTransactionsResponse regular = savingsTransactionHelper.withdraw(savingsId, "3", WITHDRAWAL_DATE);
        assertNotNull(regular.getResourceId(), "Regular withdrawal after balance recovery unexpectedly failed");
        SavingsTestValidators.verifyAmount(new BigDecimal("17"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after a regular withdrawal following a fully-recovered forced-withdrawal dip");
    }

    @Test
    public void testForceFlagSurvivesBalanceRecalculationReplacement() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                new PutGlobalConfigurationsRequest().value(FORCE_WITHDRAWAL_LIMIT).enabled(true));

        Long clientId = createClient();
        assertNotNull(clientId);

        PostSavingsProductsResponse savingsProduct = createSavingsProduct(
                SavingsRequestBuilders.savingsProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY,
                        SavingsTestData.InterestPostingPeriodType.DAILY, SavingsTestData.InterestCalculationType.DAILY_BALANCE));
        assertNotNull(savingsProduct.getResourceId());

        Long savingsId = submitSavingsApplication(clientId, savingsProduct.getResourceId(), DEPOSIT_DATE).getSavingsId();
        assertNotNull(savingsId);
        createdSavingsAccountIds.add(savingsId);
        approveSavings(savingsId, DEPOSIT_DATE);
        activateSavings(savingsId, DEPOSIT_DATE);
        SavingsTestValidators.verifySavingsIsActive(savingsHelper.getSavingsStatus(savingsId));

        deposit(savingsId, "100", DEPOSIT_DATE);

        savingsTransactionHelper.forceWithdraw(savingsId, "110", WITHDRAWAL_DATE);
        SavingsTestValidators.verifyAmount(new BigDecimal("-10"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after the forced withdrawal");

        deposit(savingsId, "3", DEPOSIT_DATE);
        SavingsTestValidators.verifyAmount(new BigDecimal("-7"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after the back-dated deposit");

        deposit(savingsId, "60", WITHDRAWAL_DATE);

        PostSavingsAccountTransactionsResponse regular = savingsTransactionHelper.withdraw(savingsId, "3", WITHDRAWAL_DATE);
        assertNotNull(regular.getResourceId(), "Regular withdrawal failed after the forced withdrawal was replaced by a copy");
        SavingsTestValidators.verifyAmount(new BigDecimal("50"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after a regular withdrawal following the replaced forced withdrawal");
    }

    @Test
    public void testUndoSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "100", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "110", WITHDRAWAL_DATE);
        PostSavingsAccountTransactionsResponse depositToUndo = deposit(savingsId, "5", RECOVERY_DATE);
        deposit(savingsId, "5", RECOVERY_DATE);
        deposit(savingsId, "50", RECOVERY_DATE);

        savingsTransactionHelper.undoTransaction(savingsId, depositToUndo.getResourceId());

        SavingsTestValidators.verifyAmount(new BigDecimal("45"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after undoing a deposit that followed a recovered forced-withdrawal dip");
    }

    @Test
    public void testAdjustSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "100", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "110", WITHDRAWAL_DATE);
        PostSavingsAccountTransactionsResponse depositToAdjust = deposit(savingsId, "5", RECOVERY_DATE);
        deposit(savingsId, "5", RECOVERY_DATE);
        deposit(savingsId, "50", RECOVERY_DATE);

        savingsTransactionHelper.modifyTransaction(savingsId, depositToAdjust.getResourceId(), "7", RECOVERY_DATE);

        SavingsTestValidators.verifyAmount(new BigDecimal("52"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after adjusting a deposit that followed a recovered forced-withdrawal dip");
    }

    @Test
    public void testAdjustingTheForcedWithdrawalKeepsItForced() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "100", DEPOSIT_DATE);
        PostSavingsAccountTransactionsResponse forced = savingsTransactionHelper.forceWithdraw(savingsId, "110", WITHDRAWAL_DATE);
        deposit(savingsId, "5", RECOVERY_DATE);
        deposit(savingsId, "5", RECOVERY_DATE);
        deposit(savingsId, "50", RECOVERY_DATE);

        savingsTransactionHelper.modifyTransaction(savingsId, forced.getResourceId(), "120", WITHDRAWAL_DATE);

        SavingsTestValidators.verifyAmount(new BigDecimal("40"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after adjusting the forced withdrawal");

        withdraw(savingsId, "3", RECOVERY_DATE);

        SavingsTestValidators.verifyAmount(new BigDecimal("37"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after a regular withdrawal following the adjusted forced withdrawal");
    }

    @Test
    public void testWaiveChargeSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "100", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "110", WITHDRAWAL_DATE);
        deposit(savingsId, "60", RECOVERY_DATE);

        Long chargeId = savingsChargeHelper
                .createCharge(SavingsRequestBuilders.savingsSpecifiedDueDateCharge(10.0, SavingsTestData.CURRENCY_CODE)).getResourceId();
        Long savingsChargeId = savingsChargeHelper.addChargeWithDueDate(savingsId, chargeId, RECOVERY_DATE, "10").getResourceId();

        runAtWithRestoredBusinessDate(RECOVERY_DATE, () -> assertNotNull(savingsChargeHelper.waiveCharge(savingsId, savingsChargeId),
                "Waiving the charge did not return a result"));

        SavingsTestValidators.verifyAmount(new BigDecimal("50"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after waiving an unpaid charge");
    }

    @Test
    public void testPayChargeSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT);

        deposit(savingsId, "100", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "110", WITHDRAWAL_DATE);
        deposit(savingsId, "60", RECOVERY_DATE);

        Long chargeId = savingsChargeHelper
                .createCharge(SavingsRequestBuilders.savingsSpecifiedDueDateCharge(10.0, SavingsTestData.CURRENCY_CODE)).getResourceId();
        Long savingsChargeId = savingsChargeHelper.addChargeWithDueDate(savingsId, chargeId, RECOVERY_DATE, "10").getResourceId();

        savingsChargeHelper.payCharge(savingsId, savingsChargeId, "10", RECOVERY_DATE);

        SavingsTestValidators.verifyAmount(new BigDecimal("40"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after paying a charge following a recovered forced-withdrawal dip");
    }

    @Test
    public void testUndoIsStillRejectedWhenItWouldExceedTheForceWithdrawalLimit() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(SMALL_FORCE_WITHDRAWAL_LIMIT);

        PostSavingsAccountTransactionsResponse initialDeposit = deposit(savingsId, "100", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "130", WITHDRAWAL_DATE);
        deposit(savingsId, "100", RECOVERY_DATE);

        assertThrows(CallFailedRuntimeException.class,
                () -> savingsTransactionHelper.undoTransaction(savingsId, initialDeposit.getResourceId()));

        SavingsTestValidators.verifyAmount(new BigDecimal("70"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance must be untouched after the rejected undo");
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

    private PostSavingsProductsRequest overdraftProduct() {
        return defaultProduct().allowOverdraft(true).overdraftLimit(OVERDRAFT_LIMIT);
    }

    @Test
    public void testAdjustingForcedWithdrawalPastTheOverdraftLimitSucceeds() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT, overdraftProduct());

        deposit(savingsId, "100", DEPOSIT_DATE);
        PostSavingsAccountTransactionsResponse forced = savingsTransactionHelper.forceWithdraw(savingsId, "250", WITHDRAWAL_DATE);
        SavingsTestValidators.verifyAmount(new BigDecimal("-150"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after a forced withdrawal past the overdraft limit");

        savingsTransactionHelper.modifyTransaction(savingsId, forced.getResourceId(), "260", WITHDRAWAL_DATE);

        SavingsTestValidators.verifyAmount(new BigDecimal("-160"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after adjusting the forced withdrawal past the overdraft limit");
    }

    @Test
    public void testUndoSucceedsWhenForcedWithdrawalKeepsOverdraftAccountPastTheLimit() {
        Long savingsId = createActiveSavingsWithForceWithdrawal(FORCE_WITHDRAWAL_LIMIT, overdraftProduct());

        PostSavingsAccountTransactionsResponse initialDeposit = deposit(savingsId, "100", DEPOSIT_DATE);
        savingsTransactionHelper.forceWithdraw(savingsId, "250", WITHDRAWAL_DATE);

        savingsTransactionHelper.undoTransaction(savingsId, initialDeposit.getResourceId());

        SavingsTestValidators.verifyAmount(new BigDecimal("-250"), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Balance after undoing the deposit that preceded a forced withdrawal past the overdraft limit");
    }

    @AfterEach
    public void cleanupSavingsAndResetConfiguration() {
        List<Long> accountIds = List.copyOf(createdSavingsAccountIds);
        createdSavingsAccountIds.clear();

        List<Executable> cleanups = new ArrayList<>();
        for (Long savingsId : accountIds) {
            cleanups.add(() -> cleanupSavingsAccount(savingsId, RECOVERY_DATE));
        }

        assertAll("Savings cleanup and state restoration", () -> {
            if (!accountIds.isEmpty()) {
                runAtWithRestoredBusinessDate(RECOVERY_DATE, () -> assertAll("Clean up owned accounts", cleanups));
            }
        }, () -> {
            if (originalForceWithdrawalConfiguration != null) {
                globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                        new PutGlobalConfigurationsRequest().value(originalForceWithdrawalConfiguration.getValue())
                                .enabled(originalForceWithdrawalConfiguration.getEnabled()));
            }
        });
    }
}
