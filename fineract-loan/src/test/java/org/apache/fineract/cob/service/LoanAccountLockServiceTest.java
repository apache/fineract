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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import org.apache.fineract.cob.domain.AccountLockRepository;
import org.apache.fineract.cob.domain.CustomLoanAccountLockRepository;
import org.apache.fineract.cob.domain.LoanAccountLock;
import org.apache.fineract.cob.domain.LockOwner;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LoanAccountLockServiceTest {

    @SuppressWarnings("unchecked")
    private final AccountLockRepository<LoanAccountLock> repository = mock(AccountLockRepository.class);
    @SuppressWarnings("unchecked")
    private final LoanAccountLockService service = new LoanAccountLockService(repository, mock(CustomLoanAccountLockRepository.class));

    @Test
    void abandonedInlineLocksAreMarkedWithAnErrorThatFitsTheColumn() {
        OffsetDateTime placedBefore = OffsetDateTime.parse("2026-12-08T10:00:00Z");
        when(repository.markLocksWithoutError(eq(LockOwner.LOAN_INLINE_COB_PROCESSING), eq(placedBefore), anyString())).thenReturn(2);

        assertThat(service.markAbandonedInlineLocks(placedBefore)).isEqualTo(2);

        ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
        verify(repository).markLocksWithoutError(eq(LockOwner.LOAN_INLINE_COB_PROCESSING), eq(placedBefore), error.capture());
        assertThat(error.getValue()).isNotBlank().hasSizeLessThanOrEqualTo(255);
    }
}
