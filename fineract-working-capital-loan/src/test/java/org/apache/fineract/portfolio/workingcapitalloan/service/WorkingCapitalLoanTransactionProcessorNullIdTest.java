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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.junit.jupiter.api.Test;

class WorkingCapitalLoanTransactionProcessorNullIdTest {

    private static final LocalDate PAYMENT_DATE = LocalDate.of(2026, 6, 1);
    private static final LocalDate ADJUSTMENT_DATE = LocalDate.of(2026, 6, 2);

    @Test
    void findStartOfCurrentOverpaymentHandlesNullAdjustmentId() {
        final WorkingCapitalLoanTransaction duePayment = transaction(1L, LoanTransactionType.REPAYMENT, PAYMENT_DATE,
                new BigDecimal("100.00"), new BigDecimal("20.00"));
        final WorkingCapitalLoanTransaction adjustment = transaction(null, LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, ADJUSTMENT_DATE,
                new BigDecimal("10.00"), BigDecimal.ZERO);

        final Optional<LocalDate> result = assertDoesNotThrow(
                () -> WorkingCapitalLoanTransactionProcessor.findStartOfCurrentOverpayment(List.of(duePayment, adjustment)));

        assertEquals(Optional.of(PAYMENT_DATE), result);
    }

    @Test
    void findStartOfCurrentOverpaymentHandlesNullDuePaymentId() {
        final WorkingCapitalLoanTransaction duePayment = transaction(null, LoanTransactionType.REPAYMENT, PAYMENT_DATE,
                new BigDecimal("100.00"), new BigDecimal("20.00"));
        final WorkingCapitalLoanTransaction adjustment = transaction(2L, LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, ADJUSTMENT_DATE,
                new BigDecimal("10.00"), BigDecimal.ZERO);

        final Optional<LocalDate> result = assertDoesNotThrow(
                () -> WorkingCapitalLoanTransactionProcessor.findStartOfCurrentOverpayment(List.of(duePayment, adjustment)));

        assertEquals(Optional.of(PAYMENT_DATE), result);
    }

    private static WorkingCapitalLoanTransaction transaction(final Long id, final LoanTransactionType type, final LocalDate date,
            final BigDecimal amount, final BigDecimal overpaymentPortion) {
        final WorkingCapitalLoanTransaction txn = mock(WorkingCapitalLoanTransaction.class);
        final WorkingCapitalLoanTransactionAllocation allocation = mock(WorkingCapitalLoanTransactionAllocation.class);
        when(txn.getId()).thenReturn(id);
        when(txn.getTypeOf()).thenReturn(type);
        when(txn.getTransactionDate()).thenReturn(date);
        when(txn.getSubmittedOnDate()).thenReturn(date);
        when(txn.getTransactionAmount()).thenReturn(amount);
        when(txn.isReversed()).thenReturn(false);
        when(txn.getAllocation()).thenReturn(allocation);
        when(allocation.getOverpaymentPortion()).thenReturn(overpaymentPortion);
        return txn;
    }
}
