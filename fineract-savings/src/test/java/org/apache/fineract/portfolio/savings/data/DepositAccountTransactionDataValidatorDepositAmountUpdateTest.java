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
package org.apache.fineract.portfolio.savings.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;
import org.junit.jupiter.api.Test;

class DepositAccountTransactionDataValidatorDepositAmountUpdateTest {

    private final DepositAccountTransactionDataValidator validator = new DepositAccountTransactionDataValidator(mock(FromJsonHelper.class));

    @Test
    void activeAccountPasses() {
        RecurringDepositAccount account = mock(RecurringDepositAccount.class);
        when(account.isNotActive()).thenReturn(false);

        assertDoesNotThrow(() -> validator.validateAccountActiveForDepositAmountUpdate(account));
    }

    @Test
    void inactiveAccountIsRejected() {
        RecurringDepositAccount account = mock(RecurringDepositAccount.class);
        when(account.isNotActive()).thenReturn(true);

        List<ApiParameterError> errors = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateAccountActiveForDepositAmountUpdate(account)).getErrors();

        assertEquals(1, errors.size());
        assertEquals("error.msg.recurringdepositaccount.is.not.active", errors.get(0).getUserMessageGlobalisationCode());
        assertEquals("Updates to the recommended deposit amount are allowed only when the underlying account is active.",
                errors.get(0).getDefaultUserMessage());
    }
}
