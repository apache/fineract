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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.ChangedTransactionDetail;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * A progressive loan gets the date of the last interest recalculation each time its interest model is calculated.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProgressiveLoanInterestRecalculatedOnTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 1, 16);

    @Mock
    private LoanRepaymentScheduleTransactionProcessorFactory transactionProcessorFactory;
    @Mock
    private InterestScheduleModelRepositoryWrapper modelRepository;
    @Mock
    private AdvancedPaymentScheduleTransactionProcessor processor;
    @Mock
    private ProgressiveLoanInterestScheduleModel model;
    @Mock
    private LoanTransaction transaction;
    @Mock
    private Loan loan;

    @InjectMocks
    private LoanTransactionProcessingServiceImpl processingService;
    @InjectMocks
    private ReprocessLoanTransactionsServiceImpl reprocessService;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        when(transaction.getLoan()).thenReturn(loan);
        when(transactionProcessorFactory.determineProcessor(any())).thenReturn(processor);
        when(processor.reprocessProgressiveLoanTransactions(any(), any(), any(), any(), any(), any()))
                .thenReturn(Pair.of(new ChangedTransactionDetail(), model));
        when(modelRepository.getSavedModel(any(), any())).thenReturn(Optional.of(model));
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void reprocessedTransactionsUpdateTheDate() {
        reprocess();

        verify(modelRepository).writeInterestScheduleModel(loan, model);
        verify(loan).setInterestRecalculatedOn(BUSINESS_DATE);
    }

    @Test
    void readOnlyReprocessDoesNotUpdateTheDate() {
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);

        reprocess();

        verify(loan, never()).setInterestRecalculatedOn(any());
    }

    @Test
    void loanWithoutInterestRecalculationDoesNotGetTheDate() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);

        reprocess();
        reprocessService.updateModel(loan);

        verify(loan, never()).setInterestRecalculatedOn(any());
    }

    @Test
    void nonPerformingLoanDoesNotGetTheDate() {
        when(loan.isNpa()).thenReturn(true);

        reprocess();
        reprocessService.updateModel(loan);

        verify(loan, never()).setInterestRecalculatedOn(any());
    }

    @Test
    void updatedModelUpdatesTheDate() {
        reprocessService.updateModel(loan);

        verify(modelRepository).getSavedModel(loan, BUSINESS_DATE);
        verify(loan).setInterestRecalculatedOn(BUSINESS_DATE);
    }

    private void reprocess() {
        processingService.reprocessLoanTransactions("advanced", BUSINESS_DATE, List.of(transaction), null, List.of(), Set.of());
    }
}
