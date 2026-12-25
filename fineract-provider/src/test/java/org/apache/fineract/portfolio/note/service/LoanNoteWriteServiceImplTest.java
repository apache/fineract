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

import java.util.List;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.note.domain.Note;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.note.domain.NoteType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanNoteWriteServiceImplTest {

    @Mock
    private NoteRepository noteRepository;
    @Mock
    private Loan loan;
    @Mock
    private LoanTransaction loanTransaction;
    @Mock
    private Client client;
    @Mock
    private Note note;
    @Captor
    private ArgumentCaptor<Note> noteCaptor;

    @InjectMocks
    private LoanNoteWriteServiceImpl subject;

    @Test
    void createLoanNoteLinksLoanAndClient() {
        when(loan.client()).thenReturn(client);

        subject.createLoanNote(loan, "loan note");

        verify(noteRepository).save(noteCaptor.capture());
        assertThat(noteCaptor.getValue()).hasFieldOrPropertyWithValue("loan", loan).hasFieldOrPropertyWithValue("loanTransaction", null)
                .hasFieldOrPropertyWithValue("client", client).hasFieldOrPropertyWithValue("note", "loan note")
                .hasFieldOrPropertyWithValue("noteTypeId", NoteType.LOAN.getValue());
    }

    @Test
    void createLoanTransactionNoteLinksTransaction() {
        when(loan.client()).thenReturn(client);

        subject.createLoanTransactionNote(loan, loanTransaction, "transaction note");

        verify(noteRepository).save(noteCaptor.capture());
        assertThat(noteCaptor.getValue()).hasFieldOrPropertyWithValue("loan", loan)
                .hasFieldOrPropertyWithValue("loanTransaction", loanTransaction).hasFieldOrPropertyWithValue("client", client)
                .hasFieldOrPropertyWithValue("note", "transaction note")
                .hasFieldOrPropertyWithValue("noteTypeId", NoteType.LOAN_TRANSACTION.getValue());
    }

    @Test
    void deleteNotesByLoanDeletesTheNotesOfTheLoan() {
        when(loan.getId()).thenReturn(5L);
        when(noteRepository.findByLoanId(5L)).thenReturn(List.of(note));

        subject.deleteNotesByLoan(loan);

        verify(noteRepository).deleteAllInBatch(List.of(note));
    }
}
