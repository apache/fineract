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
package org.apache.fineract.integrationtests.client.feign.helpers;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.ParallelExecutionHelper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

@Slf4j
public class FeignSavingsLifecycleExtension implements AfterEachCallback, BeforeEachCallback {

    private final FineractFeignClient fineractClient = FineractFeignClientHelper.getFineractFeignClient();

    @Override
    public void afterEach(ExtensionContext context) {
        closeOpenSavings();
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        closeOpenSavings();
    }

    private void closeOpenSavings() {
        // The COB partition query counts submitted, approved and active accounts. Move all of them to a final status.
        updateSavingsStatuses(SavingsAccountStatusType.ACTIVE, SavingsAccountStatusType.CLOSED);
        updateSavingsStatuses(SavingsAccountStatusType.APPROVED, SavingsAccountStatusType.REJECTED);
        updateSavingsStatuses(SavingsAccountStatusType.SUBMITTED_AND_PENDING_APPROVAL, SavingsAccountStatusType.REJECTED);
    }

    private void updateSavingsStatuses(SavingsAccountStatusType currentStatus, SavingsAccountStatusType newStatus) {
        List<Long> savingsAccountIds = getSavingIdsByStatusId(currentStatus.getValue());
        ParallelExecutionHelper.runInParallel(savingsAccountIds, savingsAccountId -> updateSavingsStatus(savingsAccountId, newStatus));
    }

    private void updateSavingsStatus(Long savingsAccountId, SavingsAccountStatusType newStatus) {
        try {
            fineractClient.defaultApi().updateSavingsAccountStatus(savingsAccountId, newStatus.getValue());
        } catch (Exception e) {
            log.warn("Could not change status of savings account {} to {}: {}", savingsAccountId, newStatus, e.getMessage());
        }
    }

    private List<Long> getSavingIdsByStatusId(Integer statusId) {
        return ok(() -> fineractClient.defaultApi().getSavingsAccountsByStatus(statusId));
    }
}
