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
package org.apache.fineract.integrationtests.savings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.junit.jupiter.api.Test;

/**
 * Undoing a savings transaction that is already reversed must be refused rather than answered with a success that
 * changes nothing. See FINERACT-3313.
 */
class SavingsUndoAlreadyReversedTransactionTest extends FeignSavingsTestBase {

    private static final String ACTIVATION_DATE = "01 January 2013";
    private static final String TRANSACTION_DATE = "02 January 2013";
    private static final String ALREADY_REVERSED = "error.msg.savings.account.transaction.already.reversed";

    @Test
    void undoingTheSameWithdrawalTwiceIsRefused() {
        runAt(TRANSACTION_DATE, () -> {
            final Long savingsId = createSavingsAccount();

            deposit(savingsId, "1000", TRANSACTION_DATE);
            final Long withdrawalId = withdraw(savingsId, "100", TRANSACTION_DATE).getResourceId();
            assertBalance("900", savingsId);

            savingsTransactionHelper.undoTransaction(savingsId, withdrawalId);
            assertBalance("1000", savingsId);

            final CallFailedRuntimeException failure = assertThrows(CallFailedRuntimeException.class,
                    () -> savingsTransactionHelper.undoTransaction(savingsId, withdrawalId));

            assertEquals(403, failure.getStatus(), "Undoing an already reversed transaction should be refused");
            SavingsTestValidators.verifyFirstErrorCode(ALREADY_REVERSED, failure);
            assertBalance("1000", savingsId);
        });
    }

    @Test
    void undoingTheSameDepositTwiceIsRefused() {
        runAt(TRANSACTION_DATE, () -> {
            final Long savingsId = createSavingsAccount();

            deposit(savingsId, "1000", TRANSACTION_DATE);
            final Long depositId = deposit(savingsId, "250", TRANSACTION_DATE).getResourceId();

            savingsTransactionHelper.undoTransaction(savingsId, depositId);
            assertBalance("1000", savingsId);

            final CallFailedRuntimeException failure = assertThrows(CallFailedRuntimeException.class,
                    () -> savingsTransactionHelper.undoTransaction(savingsId, depositId));

            assertEquals(403, failure.getStatus(), "Undoing an already reversed transaction should be refused");
            SavingsTestValidators.verifyFirstErrorCode(ALREADY_REVERSED, failure);
            assertBalance("1000", savingsId);
        });
    }

    private Long createSavingsAccount() {
        final Long clientId = createClient(ACTIVATION_DATE);
        final Long productId = savingsProductHelper
                .createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct().minRequiredOpeningBalance(BigDecimal.ZERO))
                .getResourceId();
        return createApproveActivateSavings(clientId, productId, ACTIVATION_DATE);
    }

    private void assertBalance(final String expected, final Long savingsId) {
        SavingsTestValidators.verifyAmount(new BigDecimal(expected), savingsHelper.getSavingsSummary(savingsId).getAccountBalance(),
                "Account balance of savings account " + savingsId);
    }
}
