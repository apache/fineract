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
import static org.mockito.Mockito.when;

import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.note.domain.Note;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.note.domain.NoteType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsNoteWriteServiceImplTest {

    @Mock
    private NoteRepository noteRepository;
    @Mock
    private SavingsAccount savingsAccount;
    @Mock
    private SavingsAccountTransaction savingsTransaction;
    @Mock
    private Client client;
    @Captor
    private ArgumentCaptor<Note> noteCaptor;

    @InjectMocks
    private SavingsNoteWriteServiceImpl subject;

    @Test
    void createSavingsNoteLinksAccountAndClient() {
        when(savingsAccount.getClient()).thenReturn(client);

        subject.createSavingsNote(savingsAccount, "savings note");

        verify(noteRepository).save(noteCaptor.capture());
        assertThat(noteCaptor.getValue()).hasFieldOrPropertyWithValue("savingsAccount", savingsAccount)
                .hasFieldOrPropertyWithValue("savingsTransaction", null).hasFieldOrPropertyWithValue("client", client)
                .hasFieldOrPropertyWithValue("note", "savings note")
                .hasFieldOrPropertyWithValue("noteTypeId", NoteType.SAVING_ACCOUNT.getValue());
    }

    @Test
    void createSavingsTransactionNoteLinksTransaction() {
        when(savingsAccount.getClient()).thenReturn(client);

        subject.createSavingsTransactionNote(savingsAccount, savingsTransaction, "transaction note");

        verify(noteRepository).save(noteCaptor.capture());
        assertThat(noteCaptor.getValue()).hasFieldOrPropertyWithValue("savingsAccount", savingsAccount)
                .hasFieldOrPropertyWithValue("savingsTransaction", savingsTransaction).hasFieldOrPropertyWithValue("client", client)
                .hasFieldOrPropertyWithValue("note", "transaction note")
                .hasFieldOrPropertyWithValue("noteTypeId", NoteType.SAVINGS_TRANSACTION.getValue());
    }

    @Test
    void deleteNotesBySavingsAccountDeletesTheNotesOfTheAccount() {
        subject.deleteNotesBySavingsAccount(savingsAccount);

        verify(noteRepository).deleteAllBySavingsAccount(savingsAccount);
    }
}
