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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.OffsetDateTime;
import org.apache.fineract.cob.loan.LoanCOBConstant;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.jobs.service.RunningJobBusinessDateService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/** A COB lock left without an error by a run that is no longer alive is released by the next catch-up. */
class LoanCOBCatchUpServiceImplTest {

    private final RunningJobBusinessDateService runningJobService = mock(RunningJobBusinessDateService.class);
    private final LoanAccountLockService accountLockService = mock(LoanAccountLockService.class);
    private final LoanCOBCatchUpServiceImpl service = new LoanCOBCatchUpServiceImpl(mock(AsyncLoanCOBExecutorService.class),
            runningJobService, mock(RetrieveLoanIdService.class), accountLockService);

    @Test
    void abandonedLocksAreMarkedBeforeTheFailedLocksAreReleased() {
        OffsetDateTime before = DateUtils.getAuditOffsetDateTime();
        when(runningJobService.hasLiveStep(LoanCOBConstant.JOB_NAME)).thenReturn(false);

        service.unlockHardLockedLoans();

        InOrder order = inOrder(accountLockService);
        ArgumentCaptor<OffsetDateTime> placedBefore = ArgumentCaptor.forClass(OffsetDateTime.class);
        order.verify(accountLockService).markAbandonedChunkLocks(placedBefore.capture());
        order.verify(accountLockService).updateCobAndRemoveLocks();
        assertThat(placedBefore.getValue()).isAfterOrEqualTo(before);
    }

    @Test
    void theLocksOfALiveRunAreLeftAlone() {
        when(runningJobService.hasLiveStep(LoanCOBConstant.JOB_NAME)).thenReturn(true);

        service.unlockHardLockedLoans();

        verify(accountLockService, never()).markAbandonedChunkLocks(any());
        verify(accountLockService).updateCobAndRemoveLocks();
    }

    @Test
    void abandonedInlineLocksAreMarkedBeforeTheFailedLocksAreReleasedEvenWhileARunIsLive() {
        when(runningJobService.hasLiveStep(LoanCOBConstant.JOB_NAME)).thenReturn(true);

        service.unlockHardLockedLoans();

        InOrder order = inOrder(accountLockService);
        order.verify(accountLockService).markAbandonedInlineLocks(any());
        order.verify(accountLockService).updateCobAndRemoveLocks();
    }

    @Test
    void onlyInlineLocksOlderThanAnHourCountAsAbandoned() {
        when(runningJobService.hasLiveStep(LoanCOBConstant.JOB_NAME)).thenReturn(false);

        service.unlockHardLockedLoans();

        ArgumentCaptor<OffsetDateTime> checkedAt = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> inlinePlacedBefore = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(accountLockService).markAbandonedChunkLocks(checkedAt.capture());
        verify(accountLockService).markAbandonedInlineLocks(inlinePlacedBefore.capture());
        assertThat(Duration.between(inlinePlacedBefore.getValue(), checkedAt.getValue())).isEqualTo(Duration.ofHours(1));
    }
}
