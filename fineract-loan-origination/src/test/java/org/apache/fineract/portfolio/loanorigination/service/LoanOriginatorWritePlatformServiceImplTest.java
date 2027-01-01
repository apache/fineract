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
package org.apache.fineract.portfolio.loanorigination.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanorigination.domain.LoanOriginator;
import org.apache.fineract.portfolio.loanorigination.domain.LoanOriginatorMappingRepository;
import org.apache.fineract.portfolio.loanorigination.domain.LoanOriginatorRepository;
import org.apache.fineract.portfolio.loanorigination.domain.LoanOriginatorStatus;
import org.apache.fineract.portfolio.loanorigination.domain.WorkingCapitalLoanOriginatorMappingRepository;
import org.apache.fineract.portfolio.loanorigination.exception.LoanOriginatorCannotBeDeletedException;
import org.apache.fineract.portfolio.loanorigination.exception.LoanOriginatorNotFoundException;
import org.apache.fineract.portfolio.loanorigination.serialization.LoanOriginatorDataValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * {@link LoanOriginatorWritePlatformServiceImpl} test class.
 */
@ExtendWith(MockitoExtension.class)
class LoanOriginatorWritePlatformServiceImplTest {

    private static final Long ORIGINATOR_ID = 7L;
    private static final ExternalId EXTERNAL_ID = new ExternalId("originator-ext-7");

    @Mock
    private LoanOriginatorRepository loanOriginatorRepository;

    @Mock
    private LoanOriginatorMappingRepository loanOriginatorMappingRepository;

    @Mock
    private WorkingCapitalLoanOriginatorMappingRepository workingCapitalLoanOriginatorMappingRepository;

    @Mock
    private LoanOriginatorDataValidator loanOriginatorDataValidator;

    @Mock
    private CodeValueRepositoryWrapper codeValueRepositoryWrapper;

    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;

    @InjectMocks
    private LoanOriginatorWritePlatformServiceImpl underTest;

    @Test
    void deleteRemovesOriginatorThatIsNotMappedToAnyLoan() {
        final LoanOriginator originator = givenExistingOriginator();
        when(loanOriginatorMappingRepository.existsByOriginatorId(ORIGINATOR_ID)).thenReturn(false);
        when(workingCapitalLoanOriginatorMappingRepository.existsByOriginatorId(ORIGINATOR_ID)).thenReturn(false);

        final CommandProcessingResult result = underTest.delete(ORIGINATOR_ID);

        verify(loanOriginatorRepository).delete(originator);
        assertEquals(ORIGINATOR_ID, result.getResourceId());
        assertEquals(EXTERNAL_ID, result.getResourceExternalId());
    }

    @Test
    void deleteFailsWhenOriginatorIsMappedToLoan() {
        givenExistingOriginator();
        when(loanOriginatorMappingRepository.existsByOriginatorId(ORIGINATOR_ID)).thenReturn(true);

        assertThrows(LoanOriginatorCannotBeDeletedException.class, () -> underTest.delete(ORIGINATOR_ID));

        verify(loanOriginatorRepository, never()).delete(any(LoanOriginator.class));
    }

    @Test
    void deleteFailsWhenOriginatorIsMappedOnlyToWorkingCapitalLoan() {
        givenExistingOriginator();
        when(loanOriginatorMappingRepository.existsByOriginatorId(ORIGINATOR_ID)).thenReturn(false);
        when(workingCapitalLoanOriginatorMappingRepository.existsByOriginatorId(ORIGINATOR_ID)).thenReturn(true);

        assertThrows(LoanOriginatorCannotBeDeletedException.class, () -> underTest.delete(ORIGINATOR_ID));

        verify(loanOriginatorRepository, never()).delete(any(LoanOriginator.class));
    }

    @Test
    void deleteFailsWhenOriginatorDoesNotExist() {
        when(loanOriginatorRepository.findById(ORIGINATOR_ID)).thenReturn(Optional.empty());

        assertThrows(LoanOriginatorNotFoundException.class, () -> underTest.delete(ORIGINATOR_ID));

        verify(loanOriginatorRepository, never()).delete(any(LoanOriginator.class));
    }

    private LoanOriginator givenExistingOriginator() {
        final LoanOriginator originator = LoanOriginator.create(EXTERNAL_ID, "Test Originator", LoanOriginatorStatus.ACTIVE, null, null);
        when(loanOriginatorRepository.findById(ORIGINATOR_ID)).thenReturn(Optional.of(originator));
        return originator;
    }
}
