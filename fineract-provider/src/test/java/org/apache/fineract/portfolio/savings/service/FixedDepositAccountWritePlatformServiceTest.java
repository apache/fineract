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
package org.apache.fineract.portfolio.savings.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.domain.DepositAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountCreditsBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountDebitsBlockedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Adjusting a transaction replaces it with a new one of the same type, so adjustFDTransaction has to honour the
 * account's blocked sub-status the way the ordinary deposit and withdrawal paths do. See FINERACT-3388.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FixedDepositAccountWritePlatformServiceTest {

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper;
    @Mock
    private SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    @Mock
    private DepositAccountAssembler depositAccountAssembler;
    @Mock
    private DepositAccountTransactionDataValidator depositAccountTransactionDataValidator;
    @Mock
    private AccountTransfersReadPlatformService accountTransfersReadPlatformService;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private DepositAccountWriteHelper depositAccountWriteHelper;

    @InjectMocks
    private FixedDepositAccountWritePlatformService service;

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void adjustFDTransaction_withdrawalOnADebitBlockedAccount_isRefusedBeforeAnythingIsUndone() {
        final FixedDepositAccount account = accountUnderAdjustment(false);
        doThrow(new SavingsAccountDebitsBlockedException(1L)).when(account).validateForDebitBlock();

        assertThatThrownBy(() -> service.adjustFDTransaction(1L, 2L, mock(JsonCommand.class)))
                .isInstanceOf(SavingsAccountDebitsBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void adjustFDTransaction_depositOnACreditBlockedAccount_isRefusedBeforeAnythingIsUndone() {
        final FixedDepositAccount account = accountUnderAdjustment(true);
        doThrow(new SavingsAccountCreditsBlockedException(1L)).when(account).validateForCreditBlock();

        assertThatThrownBy(() -> service.adjustFDTransaction(1L, 2L, mock(JsonCommand.class)))
                .isInstanceOf(SavingsAccountCreditsBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void adjustFDTransaction_fullyBlockedAccount_isRefusedBeforeAnythingIsUndone() {
        final FixedDepositAccount account = accountUnderAdjustment(false);
        doThrow(new SavingsAccountBlockedException(1L)).when(account).validateForAccountBlock();

        assertThatThrownBy(() -> service.adjustFDTransaction(1L, 2L, mock(JsonCommand.class)))
                .isInstanceOf(SavingsAccountBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    /**
     * Undo is a user-initiated command, so the account's blocked sub-status is read before the transaction is taken
     * back. See FINERACT-3428.
     */
    @Test
    void undoFDTransaction_blockedAccount_isRefusedBeforeTheTransactionIsTakenBack() {
        final FixedDepositAccount account = accountUnderAdjustment(true);
        doThrow(new SavingsAccountBlockedException(1L)).when(account).validateForBlockBeforeUndo(any());

        assertThatThrownBy(() -> service.undoFDTransaction(1L, 2L, false)).isInstanceOf(SavingsAccountBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    /**
     * An account transfer reversal is a side effect of an action already checked on the account that triggered it, so
     * the block is not read again here.
     */
    @Test
    void undoFDTransaction_forAnAccountTransferReversal_doesNotReadTheBlock() {
        final FixedDepositAccount account = accountUnderAdjustment(true);
        doThrow(new SavingsAccountBlockedException(1L)).when(account).validateForBlockBeforeUndo(any());

        // The block is read immediately before the transaction is taken back, so reaching undoTransaction is what
        // shows it was skipped. What the rest of the path does is not this test's business.
        catchThrowable(() -> service.undoFDTransaction(1L, 2L, true));

        verify(account, never()).validateForBlockBeforeUndo(any());
        verify(account).undoTransaction(2L);
    }

    /**
     * An active account whose transaction 2 is adjustable: everything adjustFDTransaction reads before it reaches the
     * blocked sub-status, and no more.
     */
    private FixedDepositAccount accountUnderAdjustment(final boolean deposit) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 2, 2))));

        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.isDeposit()).thenReturn(deposit);
        when(transaction.isWithdrawal()).thenReturn(!deposit);
        when(savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(2L, 1L)).thenReturn(transaction);

        final FixedDepositAccount account = mock(FixedDepositAccount.class);
        when(account.isTransactionsAllowed()).thenReturn(true);
        when(depositAccountAssembler.assembleFromInUserScope(1L, DepositAccountType.FIXED_DEPOSIT)).thenReturn(account);
        return account;
    }
}
