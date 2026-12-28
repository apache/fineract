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
package org.apache.fineract.portfolio.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.apache.fineract.portfolio.account.domain.AccountTransferDetailRepository;
import org.apache.fineract.portfolio.account.domain.AccountTransferDetails;
import org.apache.fineract.portfolio.account.domain.AccountTransferRepository;
import org.apache.fineract.portfolio.account.domain.AccountTransferStandingInstruction;
import org.apache.fineract.portfolio.account.domain.AccountTransferTransaction;
import org.apache.fineract.portfolio.account.domain.StandingInstructionRepository;
import org.apache.fineract.portfolio.account.domain.StandingInstructionStatus;
import org.apache.fineract.portfolio.account.exception.AccountTransferNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanAccountTransfersServiceImplTest {

    private static final Long TRANSFER_ID = 1L;

    @Mock
    private AccountTransferRepository accountTransferRepository;
    @Mock
    private AccountTransferDetailRepository accountTransferDetailRepository;
    @Mock
    private StandingInstructionRepository standingInstructionRepository;
    @InjectMocks
    private LoanAccountTransfersServiceImpl underTest;

    @Test
    void returnsTheLoanTransactionOfTheTransfer() {
        final LoanTransaction loanTransaction = mock(LoanTransaction.class);
        final AccountTransferTransaction transferTransaction = mock(AccountTransferTransaction.class);
        final AccountTransferDetails transferDetails = mock(AccountTransferDetails.class);
        when(transferTransaction.getToLoanTransaction()).thenReturn(loanTransaction);
        when(transferDetails.getAccountTransferTransactions()).thenReturn(List.of(transferTransaction));
        when(accountTransferDetailRepository.findById(TRANSFER_ID)).thenReturn(Optional.of(transferDetails));

        assertThat(underTest.getLoanTransactionOfTransfer(TRANSFER_ID)).isSameAs(loanTransaction);
    }

    @Test
    void failsWhenTheTransferDoesNotExist() {
        when(accountTransferDetailRepository.findById(TRANSFER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.getLoanTransactionOfTransfer(TRANSFER_ID)).isInstanceOf(AccountTransferNotFoundException.class);
    }

    @Test
    void disablesTheActiveStandingInstructionsOfTheLoan() {
        final Loan loan = mock(Loan.class);
        final AccountTransferStandingInstruction standingInstruction = mock(AccountTransferStandingInstruction.class);
        when(standingInstructionRepository.findByLoanAccountAndStatus(loan, StandingInstructionStatus.ACTIVE.getValue()))
                .thenReturn(List.of(standingInstruction));

        underTest.disableActiveStandingInstructions(loan);

        verify(standingInstruction).updateStatus(StandingInstructionStatus.DISABLED.getValue());
        verify(standingInstructionRepository).save(standingInstruction);
    }
}
