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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.portfolio.savings.DepositsApiConstants;
import org.apache.fineract.portfolio.savings.contract.SavingsNoteWriteService;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * A deposit or withdrawal on a deposit account may carry a note, and it has to be saved the way a savings account saves
 * it. See FINERACT-3584.
 */
@ExtendWith(MockitoExtension.class)
class DepositAccountWriteHelperTest {

    @Mock
    private SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    @Mock
    private JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private SavingsNoteWriteService savingsNoteWriteService;

    @InjectMocks
    private DepositAccountWriteHelper helper;

    @Test
    void saveTransactionNote_withText_savesTheNoteAgainstTheTransaction() {
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);

        helper.saveTransactionNote(account, transaction, commandWithNote("Deposit made at the branch"));

        // the notes endpoint reads the note through the transaction, so the transaction has to be passed on
        verify(savingsNoteWriteService).createSavingsTransactionNote(account, transaction, "Deposit made at the branch");
    }

    @Test
    void saveTransactionNote_withoutNote_savesNothing() {
        // a request with no note parameter reads back as an empty string, not null
        helper.saveTransactionNote(mock(SavingsAccount.class), mock(SavingsAccountTransaction.class), commandWithNote(""));

        verifyNoInteractions(savingsNoteWriteService);
    }

    @Test
    void saveTransactionNote_withBlankNote_savesNothing() {
        helper.saveTransactionNote(mock(SavingsAccount.class), mock(SavingsAccountTransaction.class), commandWithNote("   "));

        verifyNoInteractions(savingsNoteWriteService);
    }

    private JsonCommand commandWithNote(final String noteText) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.stringValueOfParameterNamed(DepositsApiConstants.noteParamName)).thenReturn(noteText);
        return command;
    }
}
