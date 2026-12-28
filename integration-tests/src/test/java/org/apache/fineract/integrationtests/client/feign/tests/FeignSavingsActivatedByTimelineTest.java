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

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.integrationtests.client.feign.FeignDepositTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.DepositRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.DepositTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3371: the activated-by user of a savings or deposit account is read on its own id, so the timeline returns
 * it once the account is activated.
 */
public class FeignSavingsActivatedByTimelineTest extends FeignDepositTestBase {

    private RawAccountsApi rawApi;

    @BeforeAll
    public void setupRawApi() {
        rawApi = fineractClient().create(RawAccountsApi.class);
    }

    @Test
    void clientAccountsReturnTheActivatedByUserOfASavingsAccount() {
        String date = Utils.dateFormatter.format(Utils.getLocalDateOfTenant().minusMonths(1));
        Long clientId = clientHelper.createClient();
        Long productId = savingsProductHelper.createDefaultSavingsProduct().getResourceId();
        Long savingsId = savingsHelper.createApproveActivateSavings(clientId, productId, date);

        Map<String, Object> savingsAccount = savingsAccounts(ok(() -> rawApi.clientAccounts(clientId))).stream()
                .filter(account -> savingsId.equals(((Number) account.get("id")).longValue())).findFirst().orElseThrow();

        assertActivatedBySubmittingUser(timeline(savingsAccount));
    }

    @Test
    void fixedDepositAccountReturnsTheActivatedByUser() {
        LocalDate today = Utils.getLocalDateOfTenant();
        String validFrom = Utils.dateFormatter.format(today.minusMonths(3));
        String validTo = Utils.dateFormatter.format(today.plusYears(10));
        String startDate = Utils.dateFormatter.format(today.minusMonths(1));
        Long clientId = clientHelper.createClient();
        Long productId = fixedDepositProductHelper.createProduct(DepositRequestBuilders.withChart(
                DepositRequestBuilders.fixedDepositProduct().accountingRule(SavingsTestData.AccountingRule.NONE), validFrom, validTo,
                DepositTestData.periodRangeChartSlabs())).getResourceId();
        Long accountId = fixedDepositHelper.submitApplication(DepositRequestBuilders.fixedDepositAccount(clientId, productId, startDate,
                DepositTestData.PreClosurePenalInterestOnType.WHOLE_TERM)).getSavingsId();
        fixedDepositHelper.approve(accountId, startDate);
        ok(() -> fineractClient().fixedDepositAccount().handleCommandsFixedDepositAccount(accountId,
                DepositRequestBuilders.activateFixedDeposit(startDate), "activate"));

        assertActivatedBySubmittingUser(timeline(ok(() -> rawApi.fixedDepositAccount(accountId))));
    }

    private static void assertActivatedBySubmittingUser(Map<String, Object> timeline) {
        assertNotNull(timeline.get("submittedByUsername"), timeline.toString());
        assertEquals(timeline.get("submittedByUsername"), timeline.get("activatedByUsername"), timeline.toString());
        assertEquals(timeline.get("submittedByFirstname"), timeline.get("activatedByFirstname"), timeline.toString());
        assertEquals(timeline.get("submittedByLastname"), timeline.get("activatedByLastname"), timeline.toString());
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> savingsAccounts(Map<String, Object> accounts) {
        return (List<Map<String, Object>>) accounts.get("savingsAccounts");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> timeline(Map<String, Object> account) {
        Map<String, Object> timeline = (Map<String, Object>) account.get("timeline");
        assertNotNull(timeline, account.toString());
        return timeline;
    }

    @Headers("Accept: application/json")
    interface RawAccountsApi {

        @RequestLine("GET /v1/clients/{clientId}/accounts")
        Map<String, Object> clientAccounts(@Param("clientId") Long clientId);

        @RequestLine("GET /v1/fixeddepositaccounts/{accountId}")
        Map<String, Object> fixedDepositAccount(@Param("accountId") Long accountId);
    }
}
