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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.LoanRepaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.TransactionCtx;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.ProgressiveTransactionCtx;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanTransactionCtxServiceImplTest {

    private static final LocalDate TRANSACTION_DATE = LocalDate.of(2024, 2, 10);

    @Mock
    private InterestScheduleModelRepositoryWrapper interestScheduleModelRepositoryWrapper;
    @Mock
    private Loan loan;
    @Mock
    private LoanTransaction loanTransaction;
    @InjectMocks
    private LoanTransactionCtxServiceImpl underTest;

    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
        ThreadLocalContextUtil.reset();
    }

    @Test
    void progressiveLoanGetsAContextWithItsSavedModelAndState() {
        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        givenLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.isTerminatedEarly()).thenReturn(true);
        when(loanTransaction.getTransactionDate()).thenReturn(TRANSACTION_DATE);
        when(interestScheduleModelRepositoryWrapper.getSavedModel(loan, TRANSACTION_DATE)).thenReturn(Optional.of(model));

        final TransactionCtx ctx = underTest.createForLatestTransaction(loan, loanTransaction,
                mock(AdvancedPaymentScheduleTransactionProcessor.class));

        assertThat(ctx).isInstanceOfSatisfying(ProgressiveTransactionCtx.class, progressiveCtx -> {
            assertThat(progressiveCtx.getModel()).isSameAs(model);
            assertThat(progressiveCtx.isChargedOff()).isTrue();
            assertThat(progressiveCtx.isWrittenOff()).isFalse();
            assertThat(progressiveCtx.isContractTerminated()).isTrue();
        });
    }

    @Test
    void progressiveLoanWithoutSavedModelIsRejected() {
        when(loanTransaction.getTransactionDate()).thenReturn(TRANSACTION_DATE);
        when(interestScheduleModelRepositoryWrapper.getSavedModel(loan, TRANSACTION_DATE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.createForLatestTransaction(loan, loanTransaction,
                mock(AdvancedPaymentScheduleTransactionProcessor.class))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("No saved model found for loan transaction");
    }

    @Test
    void cumulativeLoanGetsAPlainContext() {
        givenLoan();

        final TransactionCtx ctx = underTest.createForLatestTransaction(loan, loanTransaction,
                mock(LoanRepaymentScheduleTransactionProcessor.class));

        assertThat(ctx).isExactlyInstanceOf(TransactionCtx.class);
        verifyNoInteractions(interestScheduleModelRepositoryWrapper);
    }

    @Test
    void updateModelBringsTheSavedModelToTheBusinessDate() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TRANSACTION_DATE)));

        underTest.updateModel(loan);

        verify(interestScheduleModelRepositoryWrapper).getSavedModel(loan, TRANSACTION_DATE);
    }

    private void givenLoan() {
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        when(loan.getActiveCharges()).thenReturn(Set.of());
    }
}
