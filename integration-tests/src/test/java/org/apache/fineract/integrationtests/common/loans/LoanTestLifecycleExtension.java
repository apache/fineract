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
package org.apache.fineract.integrationtests.common.loans;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.ParallelExecutionHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

@Slf4j
public class LoanTestLifecycleExtension implements AfterEachCallback, BeforeEachCallback {

    private final FineractFeignClient fineractClient = FineractFeignClientHelper.getFineractFeignClient();

    @Override
    public void afterEach(ExtensionContext context) {
        closeOpenLoans();
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        closeOpenLoans();
    }

    private void closeOpenLoans() {
        // The COB partition query counts submitted, approved and active loans. Move all of them to a final status.
        updateLoanStatuses(LoanStatus.ACTIVE, LoanStatus.CLOSED_OBLIGATIONS_MET);
        updateLoanStatuses(LoanStatus.APPROVED, LoanStatus.REJECTED);
        updateLoanStatuses(LoanStatus.SUBMITTED_AND_PENDING_APPROVAL, LoanStatus.REJECTED);
    }

    private void updateLoanStatuses(LoanStatus currentStatus, LoanStatus newStatus) {
        List<Long> loanIds = getLoanIdsByStatusId(currentStatus.getValue());
        ParallelExecutionHelper.runInParallel(loanIds, loanId -> updateLoanStatus(loanId, newStatus));
    }

    private void updateLoanStatus(Long loanId, LoanStatus newStatus) {
        try {
            fineractClient.defaultApi().updateLoanStatus(loanId, newStatus.getValue());
        } catch (Exception e) {
            log.warn("Could not change status of loan {} to {}: {}", loanId, newStatus, e.getMessage());
        }
    }

    private List<Long> getLoanIdsByStatusId(Integer statusId) {
        return ok(() -> fineractClient.defaultApi().getLoansByStatus(statusId));
    }
}
