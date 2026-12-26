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
package org.apache.fineract.portfolio.repaymentwithpostdatedchecks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.data.PostDatedChecksStatus;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecks;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecksRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RepaymentWithPostDatedChecksWritePlatformServiceImplTest {

    private static final Long CHECK_ID = 7L;
    private static final Long LOAN_ID = 3L;

    @Mock
    private PostDatedChecksRepository postDatedChecksRepository;
    @Mock
    private LoanRepository loanRepository;

    @Test
    void bouncedCheckIsReplacedByAPendingCheck() {
        final Loan loan = mock(Loan.class);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loanRepository.findById(LOAN_ID)).thenReturn(Optional.of(loan));
        final PostDatedChecks bouncedCheck = PostDatedChecks.instanceOf(1L, "Bank", BigDecimal.TEN, installment, loan, 100L);
        when(postDatedChecksRepository.findById(CHECK_ID)).thenReturn(Optional.of(bouncedCheck));

        final JsonCommand command = mock(JsonCommand.class);
        when(command.entityId()).thenReturn(CHECK_ID);
        when(command.getLoanId()).thenReturn(LOAN_ID);
        when(command.parameterExists("locale")).thenReturn(true);
        when(command.json()).thenReturn("""
                {"name": "Bank", "amount": 10, "accountNo": 1, "checkNo": 101, "installmentId": 1, "locale": "en"}""");

        new RepaymentWithPostDatedChecksWritePlatformServiceImpl(postDatedChecksRepository, new FromJsonHelper(), loanRepository)
                .bouncePostDatedChecks(command);

        final ArgumentCaptor<PostDatedChecks> replacement = ArgumentCaptor.forClass(PostDatedChecks.class);
        verify(postDatedChecksRepository).saveAndFlush(replacement.capture());
        assertEquals(PostDatedChecksStatus.POST_DATED_CHECKS_BOUNCED, bouncedCheck.getStatus());
        assertEquals(101L, replacement.getValue().getCheckNo());
        assertEquals(PostDatedChecksStatus.POST_DATED_CHECKS_PENDING, replacement.getValue().getStatus());
    }
}
