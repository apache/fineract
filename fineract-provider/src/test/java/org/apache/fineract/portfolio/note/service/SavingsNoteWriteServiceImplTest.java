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
package org.apache.fineract.portfolio.note.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.portfolio.note.domain.Note;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.note.domain.NoteType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsNoteWriteServiceImplTest {

    @Mock
    private NoteRepository repository;
    @Mock
    private SavingsAccount account;
    @InjectMocks
    private SavingsNoteWriteServiceImpl service;

    @Test
    void savesAnAccountNote() {
        service.saveAccountNote(account, "approved");

        ArgumentCaptor<Note> captor = ArgumentCaptor.forClass(Note.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue()).extracting("note", "savingsAccount", "savingsTransaction", "noteTypeId").containsExactly("approved",
                account, null, NoteType.SAVING_ACCOUNT.getValue());
    }

    @Test
    void savesATransactionNote(@Mock SavingsAccountTransaction transaction) {
        service.saveTransactionNote(account, transaction, "deposit");

        ArgumentCaptor<Note> captor = ArgumentCaptor.forClass(Note.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue()).extracting("note", "savingsAccount", "savingsTransaction", "noteTypeId").containsExactly("deposit",
                account, transaction, NoteType.SAVINGS_TRANSACTION.getValue());
    }

    @Test
    void deletesSavingsNotesByAccount() {
        service.deleteAllBySavingsAccount(account);
        verify(repository).deleteAllBySavingsAccount(account);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void deletesOnlyTheNotesFoundForTheDeposit() {
        List<Note> notes = List.of(Note.savingNote(account, "closed"));
        when(repository.findBySavingsAccount(account)).thenReturn(notes);

        service.deleteDepositNotesInBatch(account);

        verify(repository).deleteAllInBatch(notes);
    }
}
