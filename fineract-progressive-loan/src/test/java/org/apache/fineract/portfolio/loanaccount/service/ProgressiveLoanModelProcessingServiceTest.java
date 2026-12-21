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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.ProgressiveLoanModel;
import org.apache.fineract.portfolio.loanaccount.repository.ProgressiveLoanModelRepository;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProgressiveLoanModelProcessingServiceTest {

    private static final LocalDate SAVED_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 5, 10);

    @Mock
    private ProgressiveLoanModelRepository progressiveLoanModelRepository;

    @Mock
    private InterestScheduleModelRepositoryWrapper modelRepositoryWrapper;

    @Mock
    private ProgressiveLoanModelRecalculationService modelRecalculationService;

    @Mock
    private Loan loan;

    @Mock
    private ProgressiveLoanInterestScheduleModel rebuiltModel;

    @InjectMocks
    private ProgressiveLoanModelProcessingService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void outdatedModelIsRebuiltUpToTheDateItWasSavedFor() {
        ProgressiveLoanModel outdatedModel = new ProgressiveLoanModel();
        outdatedModel.setBusinessDate(SAVED_DATE);
        when(loan.getId()).thenReturn(1L);
        when(modelRepositoryWrapper.findOneByLoanId(1L)).thenReturn(Optional.of(outdatedModel));
        when(modelRecalculationService.getRecalculatedModel(1L, SAVED_DATE)).thenReturn(rebuiltModel);

        service.recalculateModelAndSave(loan);

        verify(modelRepositoryWrapper).writeInterestScheduleModel(loan, rebuiltModel, SAVED_DATE);
    }

    @Test
    void missingModelIsBuiltUpToTheBusinessDate() {
        when(loan.getId()).thenReturn(1L);
        when(modelRepositoryWrapper.findOneByLoanId(1L)).thenReturn(Optional.empty());
        when(modelRecalculationService.getRecalculatedModel(1L, BUSINESS_DATE)).thenReturn(rebuiltModel);

        service.recalculateModelAndSave(loan);

        verify(modelRepositoryWrapper).writeInterestScheduleModel(loan, rebuiltModel, BUSINESS_DATE);
    }

    @Test
    void hasValidModelChecksTheCurrentModelVersion() {
        when(progressiveLoanModelRepository.hasValidModel(1L, ProgressiveLoanInterestScheduleModel.getModelVersion())).thenReturn(true);

        assertTrue(service.hasValidModel(1L));
    }
}
