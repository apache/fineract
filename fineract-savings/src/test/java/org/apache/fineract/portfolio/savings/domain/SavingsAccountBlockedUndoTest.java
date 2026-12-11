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

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountCreditsBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountDebitsBlockedException;
import org.junit.jupiter.api.Test;

/**
 * Taking a transaction back moves money the other way, so the direction a block refuses is the opposite of the
 * transaction's own. See FINERACT-3428.
 */
class SavingsAccountBlockedUndoTest {

    @Test
    void takingBackADepositIsRefusedWhenDebitsAreBlocked() {
        final SavingsAccount account = accountWithSubStatus(SavingsAccountSubStatusEnum.BLOCK_DEBIT);

        assertThatThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.DEPOSIT)))
                .isInstanceOf(SavingsAccountDebitsBlockedException.class);
    }

    @Test
    void takingBackAWithdrawalIsRefusedWhenCreditsAreBlocked() {
        final SavingsAccount account = accountWithSubStatus(SavingsAccountSubStatusEnum.BLOCK_CREDIT);

        assertThatThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.WITHDRAWAL)))
                .isInstanceOf(SavingsAccountCreditsBlockedException.class);
    }

    /**
     * The block only refuses the direction the balance actually moves, so a credit block does not stand in the way of
     * taking back a deposit.
     */
    @Test
    void takingBackADepositIsAllowedWhenOnlyCreditsAreBlocked() {
        final SavingsAccount account = accountWithSubStatus(SavingsAccountSubStatusEnum.BLOCK_CREDIT);

        assertThatNoException()
                .isThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.DEPOSIT)));
    }

    @Test
    void takingBackAWithdrawalIsAllowedWhenOnlyDebitsAreBlocked() {
        final SavingsAccount account = accountWithSubStatus(SavingsAccountSubStatusEnum.BLOCK_DEBIT);

        assertThatNoException()
                .isThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.WITHDRAWAL)));
    }

    @Test
    void aFullBlockRefusesEitherDirection() {
        final SavingsAccount account = accountWithSubStatus(SavingsAccountSubStatusEnum.BLOCK);

        assertThatThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.DEPOSIT)))
                .isInstanceOf(SavingsAccountBlockedException.class);
        assertThatThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.WITHDRAWAL)))
                .isInstanceOf(SavingsAccountBlockedException.class);
    }

    @Test
    void anAccountThatIsNotBlockedIsNotRefused() {
        final SavingsAccount account = accountWithSubStatus(SavingsAccountSubStatusEnum.NONE);

        assertThatNoException()
                .isThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.DEPOSIT)));
        assertThatNoException()
                .isThrownBy(() -> account.validateForBlockBeforeUndo(transactionOfType(SavingsAccountTransactionType.WITHDRAWAL)));
    }

    private static SavingsAccount accountWithSubStatus(final SavingsAccountSubStatusEnum subStatus) {
        final SavingsAccount account = new SavingsAccount() {};
        account.sub_status = subStatus.getValue();
        return account;
    }

    /** The entry type comes from {@link SavingsAccountTransactionType} itself rather than from this test. */
    private static SavingsAccountTransaction transactionOfType(final SavingsAccountTransactionType type) {
        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getTransactionType()).thenReturn(type);
        when(transaction.isCreditType()).thenReturn(type.isCredit());
        when(transaction.isDebitType()).thenReturn(type.isDebit());
        return transaction;
    }
}
