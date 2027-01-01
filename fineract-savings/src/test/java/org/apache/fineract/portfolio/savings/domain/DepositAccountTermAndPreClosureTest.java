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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.savings.DepositAccountOnClosureType;
import org.apache.fineract.portfolio.savings.DepositsApiConstants;
import org.apache.fineract.portfolio.savings.SavingsPeriodFrequencyType;
import org.junit.jupiter.api.Test;

class DepositAccountTermAndPreClosureTest {

    private final FromJsonHelper fromApiJsonHelper = new FromJsonHelper();

    private DepositAccountTermAndPreClosure createTermAndPreClosure() {
        return DepositAccountTermAndPreClosure.createNew(null, null, null, BigDecimal.valueOf(1000), null, LocalDate.of(2027, 1, 1), 12,
                SavingsPeriodFrequencyType.MONTHS, null, DepositAccountOnClosureType.TRANSFER_TO_SAVINGS, false, 42L, false);
    }

    private JsonCommand commandFrom(String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), fromApiJsonHelper, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    @Test
    void shouldPreserveMaturityInstructionAndTransferSavingsIdOnPartialUpdate() {
        DepositAccountTermAndPreClosure termAndPreClosure = createTermAndPreClosure();
        JsonCommand command = commandFrom("{\"depositAmount\": 2000, \"locale\": \"en\"}");

        Map<String, Object> actualChanges = termAndPreClosure.update(command, new DataValidatorBuilder(new ArrayList<>()));

        assertEquals(DepositAccountOnClosureType.TRANSFER_TO_SAVINGS.getValue(), termAndPreClosure.getOnAccountClosureType());
        assertEquals(42L, termAndPreClosure.getTransferToSavingsAccountId());
        assertFalse(actualChanges.containsKey(DepositsApiConstants.maturityInstructionIdParamName));
        assertFalse(actualChanges.containsKey(DepositsApiConstants.transferToSavingsIdParamName));
        assertEquals(BigDecimal.valueOf(2000), actualChanges.get(DepositsApiConstants.depositAmountParamName));
    }

    @Test
    void shouldClearMaturityInstructionAndTransferSavingsIdWhenExplicitlyNull() {
        DepositAccountTermAndPreClosure termAndPreClosure = createTermAndPreClosure();
        JsonCommand command = commandFrom("{\"maturityInstructionId\": null, \"transferToSavingsId\": null}");

        Map<String, Object> actualChanges = termAndPreClosure.update(command, new DataValidatorBuilder(new ArrayList<>()));

        assertNull(termAndPreClosure.getOnAccountClosureType());
        assertNull(termAndPreClosure.getTransferToSavingsAccountId());
        assertTrue(actualChanges.containsKey(DepositsApiConstants.maturityInstructionIdParamName));
        assertTrue(actualChanges.containsKey(DepositsApiConstants.transferToSavingsIdParamName));
        assertNull(actualChanges.get(DepositsApiConstants.maturityInstructionIdParamName));
        assertNull(actualChanges.get(DepositsApiConstants.transferToSavingsIdParamName));
    }

    @Test
    void shouldSupportLongTransferToSavingsIdExceedingIntegerMaxValue() {
        DepositAccountTermAndPreClosure termAndPreClosure = createTermAndPreClosure();
        long largeSavingsId = 3_000_000_000L;
        JsonCommand command = commandFrom("{\"transferToSavingsId\": " + largeSavingsId + "}");

        Map<String, Object> actualChanges = termAndPreClosure.update(command, new DataValidatorBuilder(new ArrayList<>()));

        assertEquals(largeSavingsId, termAndPreClosure.getTransferToSavingsAccountId());
        assertEquals(largeSavingsId, actualChanges.get(DepositsApiConstants.transferToSavingsIdParamName));
    }
}
