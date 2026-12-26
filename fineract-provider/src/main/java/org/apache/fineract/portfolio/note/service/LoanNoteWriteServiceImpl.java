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

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.loanaccount.contract.LoanNoteWriteService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.note.domain.Note;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LoanNoteWriteServiceImpl implements LoanNoteWriteService {

    private final NoteRepository noteRepository;

    @Override
    public void createLoanNote(final Loan loan, final String note) {
        this.noteRepository.save(Note.loanNote(loan, note));
    }

    @Override
    public void createLoanTransactionNote(final Loan loan, final LoanTransaction loanTransaction, final String note) {
        this.noteRepository.save(Note.loanTransactionNote(loan, loanTransaction, note));
    }

    @Override
    public void deleteNotesByLoan(final Loan loan) {
        final List<Note> relatedNotes = this.noteRepository.findByLoanId(loan.getId());
        this.noteRepository.deleteAllInBatch(relatedNotes);
    }
}
