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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.portfolio.note.domain.Note;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.savings.DepositsApiConstants;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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
    private NoteRepository noteRepository;

    @InjectMocks
    private DepositAccountWriteHelper helper;

    @Captor
    private ArgumentCaptor<Note> noteCaptor;

    @Test
    void saveTransactionNote_withText_savesTheNoteAgainstTheTransaction() {
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);

        helper.saveTransactionNote(account, transaction, commandWithNote("Deposit made at the branch"));

        verify(noteRepository).save(noteCaptor.capture());
        final Note saved = noteCaptor.getValue();
        assertThat(saved.getNote()).isEqualTo("Deposit made at the branch");
        // the notes endpoint reads the note through the transaction, so the link has to be there
        assertThat(ReflectionTestUtils.getField(saved, "savingsAccount")).isSameAs(account);
        assertThat(ReflectionTestUtils.getField(saved, "savingsTransaction")).isSameAs(transaction);
    }

    @Test
    void saveTransactionNote_withoutNote_savesNothing() {
        // a request with no note parameter reads back as an empty string, not null
        helper.saveTransactionNote(mock(SavingsAccount.class), mock(SavingsAccountTransaction.class), commandWithNote(""));

        verify(noteRepository, never()).save(any(Note.class));
    }

    @Test
    void saveTransactionNote_withBlankNote_savesNothing() {
        helper.saveTransactionNote(mock(SavingsAccount.class), mock(SavingsAccountTransaction.class), commandWithNote("   "));

        verify(noteRepository, never()).save(any(Note.class));
    }

    private JsonCommand commandWithNote(final String noteText) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.stringValueOfParameterNamed(DepositsApiConstants.noteParamName)).thenReturn(noteText);
        return command;
    }
}
