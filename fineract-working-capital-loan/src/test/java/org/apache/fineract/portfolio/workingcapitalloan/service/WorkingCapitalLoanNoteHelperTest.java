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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanNoteHelperTest {

    @Mock
    private WorkingCapitalLoanNoteRepository noteRepository;

    @InjectMocks
    private WorkingCapitalLoanNoteHelper noteHelper;

    @Test
    void createNote_persistsWhenNonBlank() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);

        noteHelper.createNote("Approved with note", loan);

        verify(noteRepository).save(any(WorkingCapitalLoanNote.class));
    }

    @Test
    void createNote_ignoresBlankText() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);

        noteHelper.createNote("   ", loan);
        noteHelper.createNote(null, loan);

        verifyNoInteractions(noteRepository);
    }

    @Test
    void handleNote_recordsChangeAndSavesWhenPresent() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
        final JsonCommand command = mock(JsonCommand.class);
        final Map<String, Object> changes = new LinkedHashMap<>();
        when(command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName)).thenReturn("Disbursed");

        noteHelper.handleNote(loan, command, changes);

        assertThat(changes).containsEntry(WorkingCapitalLoanConstants.noteParamName, "Disbursed");
        verify(noteRepository).save(any(WorkingCapitalLoanNote.class));
    }

    @Test
    void handleNote_skipsChangesAndSaveWhenBlank() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
        final JsonCommand command = mock(JsonCommand.class);
        final Map<String, Object> changes = new LinkedHashMap<>();
        when(command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName)).thenReturn(" ");

        noteHelper.handleNote(loan, command, changes);

        assertThat(changes).isEmpty();
        verify(noteRepository, never()).save(any());
    }
}
