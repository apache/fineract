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

import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignDepositTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.client.feign.modules.DepositRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.DepositTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-2929: undo and adjust on a recurring deposit account that allows withdrawals re-validate the balance with
 * the same force withdrawal rule as savings accounts, so an earlier authorized force withdrawal does not make them
 * fail.
 */
public class DepositAccountForceWithdrawalIntegrationTest extends FeignDepositTestBase {

    private static final long FORCE_WITHDRAWAL_LIMIT = 5000L;

    private static FeignSavingsTransactionHelper savingsTransactionHelper;
    private GlobalConfigurationPropertyData originalForceWithdrawalConfiguration;

    @BeforeAll
    public static void setupSavingsTransactionHelper() {
        savingsTransactionHelper = new FeignSavingsTransactionHelper(FineractFeignClientHelper.getFineractFeignClient());
    }

    @BeforeEach
    public void enableForceWithdrawal() {
        originalForceWithdrawalConfiguration = globalConfigurationHelper
                .retrieveConfigurationByName(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT);
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                new PutGlobalConfigurationsRequest().value(FORCE_WITHDRAWAL_LIMIT).enabled(true));
    }

    @AfterEach
    public void restoreForceWithdrawal() {
        if (originalForceWithdrawalConfiguration != null) {
            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.FORCE_WITHDRAWAL_ON_SAVINGS_ACCOUNT,
                    new PutGlobalConfigurationsRequest().value(originalForceWithdrawalConfiguration.getValue())
                            .enabled(originalForceWithdrawalConfiguration.getEnabled()));
        }
    }

    @Test
    public void undoOnRecurringDepositSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        // the test product has a one month lock-in, so the withdrawal goes after it
        LocalDate start = Utils.getLocalDateOfTenant().minusMonths(3);
        LocalDate afterLockIn = start.plusMonths(2);
        Long accountId = activeRecurringDeposit(start);

        recurringDepositHelper.deposit(accountId, date(start), new BigDecimal("100"));
        savingsTransactionHelper.forceWithdraw(accountId, "500", date(afterLockIn));
        recurringDepositHelper.deposit(accountId, date(afterLockIn.plusDays(1)), new BigDecimal("1000"));
        Long lastDepositId = recurringDepositHelper.deposit(accountId, date(afterLockIn.plusDays(2)), new BigDecimal("100"))
                .getResourceId();

        recurringDepositHelper.undoTransaction(accountId, lastDepositId, date(afterLockIn.plusDays(2)), new BigDecimal("100"));

        SavingsTestValidators.verifyAmount(new BigDecimal("600"), recurringDepositHelper.getSummary(accountId).getAccountBalance(),
                "Recurring deposit balance after undoing a deposit made after the force withdrawal");
    }

    @Test
    public void adjustOnRecurringDepositSucceedsAfterEarlierForceWithdrawalRecoversBalance() {
        // the test product has a one month lock-in, so the withdrawal goes after it
        LocalDate start = Utils.getLocalDateOfTenant().minusMonths(3);
        LocalDate afterLockIn = start.plusMonths(2);
        Long accountId = activeRecurringDeposit(start);

        recurringDepositHelper.deposit(accountId, date(start), new BigDecimal("100"));
        savingsTransactionHelper.forceWithdraw(accountId, "500", date(afterLockIn));
        recurringDepositHelper.deposit(accountId, date(afterLockIn.plusDays(1)), new BigDecimal("1000"));
        Long lastDepositId = recurringDepositHelper.deposit(accountId, date(afterLockIn.plusDays(2)), new BigDecimal("100"))
                .getResourceId();

        recurringDepositHelper.updateTransaction(accountId, lastDepositId, date(afterLockIn.plusDays(2)), new BigDecimal("200"));

        SavingsTestValidators.verifyAmount(new BigDecimal("800"), recurringDepositHelper.getSummary(accountId).getAccountBalance(),
                "Recurring deposit balance after adjusting a deposit made after the force withdrawal");
    }

    private Long activeRecurringDeposit(LocalDate start) {
        LocalDate today = Utils.getLocalDateOfTenant();
        Long productId = recurringDepositProductHelper.createProduct(DepositRequestBuilders.withChart(
                DepositRequestBuilders.recurringDepositProduct().accountingRule(SavingsTestData.AccountingRule.NONE).allowWithdrawal(true),
                date(today.minusMonths(6)), date(today.plusYears(10)), DepositTestData.recurringChartSlabsFor("period"))).getResourceId();

        Long accountId = recurringDepositHelper.submitApplication(DepositRequestBuilders.recurringDepositAccount(createClient(), productId,
                date(start), date(start), DepositTestData.PreClosurePenalInterestOnType.WHOLE_TERM)).getSavingsId();
        recurringDepositHelper.approve(accountId, date(start));
        recurringDepositHelper.activate(accountId, date(start));
        return accountId;
    }

    private Long createClient() {
        return clientHelper.createClient(new PostClientsRequest().officeId(1L).legalFormId(1L).firstname(Utils.randomFirstNameGenerator())
                .lastname(Utils.randomLastNameGenerator()).active(true).activationDate(ClientTestData.DEFAULT_ACTIVATION_DATE)
                .dateFormat(SavingsTestData.DATETIME_PATTERN).locale(SavingsTestData.LOCALE)).getClientId();
    }

    private static String date(LocalDate date) {
        return Utils.dateFormatter.format(date);
    }
}
