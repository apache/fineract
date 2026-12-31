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

package org.apache.fineract.cob.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.cob.COBConstant;
import org.apache.fineract.cob.data.COBIdAndLastClosedBusinessDate;
import org.apache.fineract.cob.data.IsCatchUpRunningDTO;
import org.apache.fineract.cob.data.OldestCOBProcessedLoanDTO;
import org.apache.fineract.cob.domain.AccountLock;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractContext;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.service.RunningJobBusinessDateService;

@Slf4j
@RequiredArgsConstructor
public abstract class CommonCOBCatchUpService<T extends AccountLock> implements COBCatchUpService {

    static final Duration INLINE_LOCK_ABANDONED_AFTER = Duration.ofHours(1);

    private final AsyncCOBExecutorService asyncLoanCOBExecutorService;
    private final RunningJobBusinessDateService runningJobBusinessDateService;
    private final RetrieveIdService retrieveIdService;
    private final AccountLockService<T> accountLockService;

    @Override
    public void unlockHardLockedLoans() {
        // A COB chunk lock without an error belongs to a running COB, or to a run that ended without processing the
        // account (a killed worker, a chunk rolled back without an error); only the latter may be released. The time is
        // taken before the check, so the locks of a run starting after it are never touched.
        OffsetDateTime checkedAt = DateUtils.getAuditOffsetDateTime();
        if (!runningJobBusinessDateService.hasLiveStep(getJobName())) {
            int abandonedLocks = accountLockService.markAbandonedChunkLocks(checkedAt);
            if (abandonedLocks > 0) {
                log.warn("Releasing {} account lock(s) left without an error by an earlier {} run; the accounts are processed again",
                        abandonedLocks, getJobName());
            }
        }
        int abandonedInlineLocks = accountLockService.markAbandonedInlineLocks(checkedAt.minus(INLINE_LOCK_ABANDONED_AFTER));
        if (abandonedInlineLocks > 0) {
            log.warn("Releasing {} inline COB account lock(s) left without an error for more than {}; the accounts are processed again",
                    abandonedInlineLocks, INLINE_LOCK_ABANDONED_AFTER);
        }
        accountLockService.updateCobAndRemoveLocks();
    }

    @Override
    public OldestCOBProcessedLoanDTO getOldestCOBProcessedLoan() {
        List<COBIdAndLastClosedBusinessDate> loanIdAndLastClosedBusinessDate = retrieveIdService
                .retrieveLoanIdsOldestCobProcessed(ThreadLocalContextUtil.getBusinessDateByType(BusinessDateType.COB_DATE));
        OldestCOBProcessedLoanDTO oldestCOBProcessedLoanDTO = new OldestCOBProcessedLoanDTO();
        oldestCOBProcessedLoanDTO.setLoanIds(loanIdAndLastClosedBusinessDate.stream().map(COBIdAndLastClosedBusinessDate::getId).toList());
        oldestCOBProcessedLoanDTO
                .setCobProcessedDate(loanIdAndLastClosedBusinessDate.stream().map(COBIdAndLastClosedBusinessDate::getLastClosedBusinessDate)
                        .findFirst().orElse(ThreadLocalContextUtil.getBusinessDateByType(BusinessDateType.COB_DATE)));
        oldestCOBProcessedLoanDTO.setCobBusinessDate(ThreadLocalContextUtil.getBusinessDateByType(BusinessDateType.COB_DATE));
        return oldestCOBProcessedLoanDTO;
    }

    @Override
    public void executeLoanCOBCatchUp() {
        FineractContext context = ThreadLocalContextUtil.getContext();
        asyncLoanCOBExecutorService.executeLoanCOBCatchUpAsync(context);
    }

    @Override
    public IsCatchUpRunningDTO isCatchUpRunning() {
        LocalDate runningCatchUpBusinessDate = runningJobBusinessDateService.getBusinessDateOfRunningJobByExecutionParameter(getJobName(),
                COBConstant.COB_CUSTOM_JOB_PARAMETER_KEY, COBConstant.IS_CATCH_UP_PARAMETER_NAME, "true",
                COBConstant.BUSINESS_DATE_PARAMETER_NAME);
        return new IsCatchUpRunningDTO(runningCatchUpBusinessDate != null, runningCatchUpBusinessDate);
    }

    public abstract String getJobName();
}
