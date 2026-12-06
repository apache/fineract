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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.List;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.savings.domain.SavingsProduct;
import org.junit.jupiter.api.Test;

/**
 * The savings withdrawal fee moved to the charges mechanism, and {@code withdrawalFeeAmount} and
 * {@code withdrawalFeeType} are no longer stored on the product. They stayed in the request parameter set, so the API
 * answered 200 and dropped them. They are now rejected like any other unsupported parameter.
 */
class SavingsProductDataValidatorWithdrawalFeeTest {

    private final SavingsProductDataValidator validator = new SavingsProductDataValidator(new FromJsonHelper(),
            mock(SavingsProductAccountingDataValidator.class));

    @Test
    void creatingAProductWithAWithdrawalFeeAmountIsRejected() {
        final UnsupportedParameterException exception = assertThrows(UnsupportedParameterException.class,
                () -> validator.validateForCreate("{\"name\":\"Savings\",\"withdrawalFeeAmount\":50}"));

        assertEquals(List.of("withdrawalFeeAmount"), exception.getUnsupportedParameters());
    }

    @Test
    void creatingAProductWithAWithdrawalFeeTypeIsRejected() {
        final UnsupportedParameterException exception = assertThrows(UnsupportedParameterException.class,
                () -> validator.validateForCreate("{\"name\":\"Savings\",\"withdrawalFeeType\":1}"));

        assertEquals(List.of("withdrawalFeeType"), exception.getUnsupportedParameters());
    }

    @Test
    void updatingAProductWithBothWithdrawalFeeParametersIsRejected() {
        final UnsupportedParameterException exception = assertThrows(UnsupportedParameterException.class,
                () -> validator.validateForUpdate("{\"withdrawalFeeAmount\":50,\"withdrawalFeeType\":1}", mock(SavingsProduct.class)));

        assertEquals(2, exception.getUnsupportedParameters().size());
        assertTrue(exception.getUnsupportedParameters().contains("withdrawalFeeAmount"));
        assertTrue(exception.getUnsupportedParameters().contains("withdrawalFeeType"));
    }

    @Test
    void withdrawalFeeForTransfersIsStillAccepted() {
        // the unsupported parameter check runs before every other rule, so reaching the ordinary validation errors is
        // what tells us the parameter itself is still supported
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate("{\"withdrawalFeeForTransfers\":true}"));
    }
}
