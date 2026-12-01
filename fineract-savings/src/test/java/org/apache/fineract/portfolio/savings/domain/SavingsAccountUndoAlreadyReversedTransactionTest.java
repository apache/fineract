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
package org.apache.fineract.portfolio.savings.domain;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountTransactionAlreadyReversedException;
import org.junit.jupiter.api.Test;

/**
 * A transaction that is already reversed must not be undone a second time. A back-dated transaction reverses the
 * transactions after it and puts copies with new ids in their place, so the id a client holds after a withdrawal can
 * end up pointing at a reversed transaction; undoing by that id used to reverse it again and answer success while the
 * live copy, and the money, stayed. See FINERACT-3313.
 */
class SavingsAccountUndoAlreadyReversedTransactionTest {

    private static final LocalDate WITHDRAWAL_DATE = LocalDate.of(2026, 1, 17);

    @Test
    void undoingAnAlreadyReversedTransactionIsRefused() {
        final var account = new SavingsAccount() {};
        final SavingsAccountTransaction replaced = reversedTransaction(1L);
        final SavingsAccountTransaction replacement = transaction(2L);
        account.transactions = new ArrayList<>(List.of(replaced, replacement));

        assertThrows(SavingsAccountTransactionAlreadyReversedException.class, () -> account.undoTransaction(1L));

        verify(replaced, never()).reverse();
        verify(replacement, never()).reverse();
    }

    @Test
    void undoingAnAlreadyReversedTransactionWithPivotDateIsRefused() {
        final var account = new SavingsAccount() {};
        final SavingsAccountTransaction replaced = reversedTransaction(1L);
        account.savingsAccountTransactions = new ArrayList<>(List.of(replaced));

        assertThrows(SavingsAccountTransactionAlreadyReversedException.class, () -> account.undoSavingsTransaction(1L));

        verify(replaced, never()).reverse();
    }

    @Test
    void undoingATransactionTwiceIsRefusedTheSecondTime() {
        final var account = new SavingsAccount() {};
        final SavingsAccountTransaction withdrawal = transaction(1L);
        account.transactions = new ArrayList<>(List.of(withdrawal));

        account.undoTransaction(1L);
        verify(withdrawal).reverse();

        when(withdrawal.isReversed()).thenReturn(true);
        assertThrows(SavingsAccountTransactionAlreadyReversedException.class, () -> account.undoTransaction(1L));

        verify(withdrawal).reverse();
    }

    @Test
    void undoingAReversedTransactionByReferenceIsRefused() {
        final var account = new SavingsAccount() {};
        final SavingsAccountTransaction replaced = reversedTransaction(1L);
        account.transactions = new ArrayList<>(List.of(replaced));

        assertThrows(SavingsAccountTransactionAlreadyReversedException.class, () -> account.undoTransaction(replaced, false));

        verify(replaced, never()).reverse();
    }

    private static SavingsAccountTransaction reversedTransaction(final Long id) {
        final SavingsAccountTransaction transaction = transaction(id);
        when(transaction.isReversed()).thenReturn(true);
        return transaction;
    }

    private static SavingsAccountTransaction transaction(final Long id) {
        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getId()).thenReturn(id);
        when(transaction.isIdentifiedBy(id)).thenReturn(true);
        when(transaction.getTransactionType()).thenReturn(SavingsAccountTransactionType.WITHDRAWAL);
        when(transaction.getTransactionDate()).thenReturn(WITHDRAWAL_DATE);
        when(transaction.getDateOf()).thenReturn(WITHDRAWAL_DATE);
        return transaction;
    }
}
