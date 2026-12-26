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

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.junit.jupiter.api.Test;

class RecurringDepositAccountDataTest {

    @Test
    void instanceReportsRecurringDepositType() {
        final DepositAccountData depositAccountData = DepositAccountData.lookup(1L, "000000001", null);

        final RecurringDepositAccountData data = RecurringDepositAccountData.instance(depositAccountData, false, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, false, false, false, false, false);

        assertEquals((long) DepositAccountType.RECURRING_DEPOSIT.getValue(), data.getDepositType().getId().longValue());
    }
}
