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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanBuyDownFeeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.exception.InvalidLoanTransactionTypeException;
import org.apache.fineract.portfolio.loanaccount.repository.LoanBuyDownFeeBalanceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BuyDownFeeBalanceServiceImplTest {

    private static final Long LOAN_ID = 1L;
    private static final Long TRANSACTION_ID = 2L;

    @Mock
    private LoanBuyDownFeeBalanceRepository balanceRepository;
    @Mock
    private Loan loan;
    @Mock
    private LoanTransaction transaction;
    @InjectMocks
    private BuyDownFeeBalanceServiceImpl underTest;

    @Test
    void reversingATransactionWithoutAdjustmentDeletesItsBalance() {
        final LoanBuyDownFeeBalance balance = givenBalanceOfTransaction(BigDecimal.ZERO);

        underTest.reverseBuyDownFee(loan, transaction);

        assertThat(balance.isDeleted()).isTrue();
        verify(balanceRepository).saveAndFlush(balance);
    }

    @Test
    void reversingATransactionWithAnAdjustmentIsRejected() {
        final LoanBuyDownFeeBalance balance = givenBalanceOfTransaction(BigDecimal.TEN);

        assertThatThrownBy(() -> underTest.reverseBuyDownFee(loan, transaction))
                .isInstanceOfSatisfying(InvalidLoanTransactionTypeException.class, e -> assertThat(e.getGlobalisationMessageCode())
                        .isEqualTo("error.msg.loan.transaction.buy.down.fee.cannot.be.reversed.when.adjusted"));

        assertThat(balance.isDeleted()).isFalse();
        verify(balanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void reversingAnAdjustmentGivesItsAmountBackToTheBalance() {
        final LoanBuyDownFeeBalance balance = new LoanBuyDownFeeBalance();
        balance.setAmountAdjustment(new BigDecimal("30"));
        balance.setUnrecognizedAmount(new BigDecimal("70"));
        when(transaction.getId()).thenReturn(TRANSACTION_ID);
        when(transaction.getAmount()).thenReturn(new BigDecimal("10"));
        when(balanceRepository.findBalanceForAdjustment(TRANSACTION_ID)).thenReturn(balance);

        underTest.reverseBuyDownFeeAdjustment(transaction);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("20");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("80");
    }

    private LoanBuyDownFeeBalance givenBalanceOfTransaction(final BigDecimal amountAdjustment) {
        final LoanBuyDownFeeBalance balance = new LoanBuyDownFeeBalance();
        balance.setAmountAdjustment(amountAdjustment);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(transaction.getId()).thenReturn(TRANSACTION_ID);
        when(balanceRepository.findByLoanIdAndLoanTransactionIdAndDeletedFalseAndClosedFalse(LOAN_ID, TRANSACTION_ID)).thenReturn(balance);
        return balance;
    }
}
