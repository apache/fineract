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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.domain.DepositAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.DepositAccountDomainService;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccount;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * A savings deposit or withdrawal saves the note sent with it, so a fixed or recurring deposit account has to save it
 * too. See FINERACT-3584.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DepositAccountTransactionNoteTest {

    private static final Long SAVINGS_ID = 1L;

    @Mock
    private DepositAccountTransactionDataValidator depositAccountTransactionDataValidator;
    @Mock
    private DepositAccountAssembler depositAccountAssembler;
    @Mock
    private PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    @Mock
    private DepositAccountDomainService depositAccountDomainService;
    @Mock
    private DepositAccountWriteHelper depositAccountWriteHelper;

    @InjectMocks
    private RecurringDepositAccountWritePlatformService recurringDepositService;
    @InjectMocks
    private FixedDepositAccountWritePlatformService fixedDepositService;
    @InjectMocks
    private DepositAccountTransactionWritePlatformService transactionService;

    @Test
    void depositToRDAccount_passesTheNoteOn() {
        final JsonCommand command = depositCommand();
        final RecurringDepositAccount account = mock(RecurringDepositAccount.class);
        when(depositAccountAssembler.assembleFromInUserScope(SAVINGS_ID, DepositAccountType.RECURRING_DEPOSIT)).thenReturn(account);

        final SavingsAccountTransaction deposit = mock(SavingsAccountTransaction.class);
        when(depositAccountDomainService.handleRDDeposit(any(), any(), any(), any(), any(), anyBoolean())).thenReturn(deposit);

        recurringDepositService.depositToRDAccount(SAVINGS_ID, command);

        verify(depositAccountWriteHelper).saveTransactionNote(account, deposit, command);
    }

    @Test
    void depositToFDAccount_passesTheNoteOn() {
        final JsonCommand command = depositCommand();
        final FixedDepositAccount account = mock(FixedDepositAccount.class);
        when(depositAccountAssembler.assembleFromInUserScope(SAVINGS_ID, DepositAccountType.FIXED_DEPOSIT)).thenReturn(account);

        final SavingsAccountTransaction deposit = mock(SavingsAccountTransaction.class);
        when(depositAccountDomainService.handleFDDeposit(any(), any(), any(), any(), any())).thenReturn(deposit);

        fixedDepositService.depositToFDAccount(SAVINGS_ID, command);

        verify(depositAccountWriteHelper).saveTransactionNote(account, deposit, command);
    }

    @Test
    void withdrawalOnFixedDeposit_passesTheNoteOn() {
        assertWithdrawalPassesTheNoteOn(DepositAccountType.FIXED_DEPOSIT);
    }

    @Test
    void withdrawalOnRecurringDeposit_passesTheNoteOn() {
        assertWithdrawalPassesTheNoteOn(DepositAccountType.RECURRING_DEPOSIT);
    }

    /**
     * Both deposit account types withdraw through the same method, so both have to keep the note.
     */
    private void assertWithdrawalPassesTheNoteOn(final DepositAccountType depositAccountType) {
        final JsonCommand command = depositCommand();
        final SavingsAccount account = mock(SavingsAccount.class);
        when(depositAccountAssembler.assembleFromInUserScope(SAVINGS_ID, depositAccountType)).thenReturn(account);

        final SavingsAccountTransaction withdrawal = mock(SavingsAccountTransaction.class);
        when(depositAccountDomainService.handleWithdrawal(any(), any(), any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenReturn(withdrawal);

        transactionService.withdrawal(SAVINGS_ID, command, depositAccountType);

        verify(depositAccountWriteHelper).saveTransactionNote(account, withdrawal, command);
    }

    /**
     * Only the parameters the three transaction methods read before they save the note.
     */
    private JsonCommand depositCommand() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");
        when(command.localDateValueOfParameterNamed("transactionDate")).thenReturn(LocalDate.of(2026, 1, 5));
        when(command.bigDecimalValueOfParameterNamed("transactionAmount")).thenReturn(new BigDecimal("1000"));
        return command;
    }
}
