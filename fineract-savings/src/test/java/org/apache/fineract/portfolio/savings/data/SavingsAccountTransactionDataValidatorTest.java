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

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.service.BackdatedTransactionValidationService;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsAccountTransactionDataValidatorTest {

    private static final String TENANT_IDENTIFIER = "default";
    private static final int HALF_EVEN_ROUNDING_MODE = 6;
    private static final String EXPECTED_ERROR_CODE = "validation.msg." + SavingsApiConstants.SAVINGS_ACCOUNT_TRANSACTION_RESOURCE_NAME
            + "." + SavingsApiConstants.transactionAmountParamName + ".must.be.greater.than.zero.after.rounding";

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, 0);
    private static final MonetaryCurrency JPY = new MonetaryCurrency("JPY", 0, 0);

    @Mock
    private FromJsonHelper fromApiJsonHelper;

    @Mock
    private ConfigurationDomainService configurationDomainService;

    @Mock
    private BackdatedTransactionValidationService backdatedTransactionValidationService;

    private SavingsAccountTransactionDataValidator validator;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, TENANT_IDENTIFIER, "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode(TENANT_IDENTIFIER, HALF_EVEN_ROUNDING_MODE);
        validator = new SavingsAccountTransactionDataValidator(fromApiJsonHelper, configurationDomainService,
                backdatedTransactionValidationService);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant(TENANT_IDENTIFIER);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void validateTransactionAmountNotZeroAfterRoundingRejectsUsdRoundingToZero() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateTransactionAmountNotZeroAfterRounding(new BigDecimal("0.001"), USD));

        final List<ApiParameterError> errors = exception.getErrors();
        assertEquals(1, errors.size());
        assertEquals(SavingsApiConstants.transactionAmountParamName, errors.get(0).getParameterName());
        assertEquals(EXPECTED_ERROR_CODE, errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void validateTransactionAmountNotZeroAfterRoundingAcceptsUsdRoundingToNonZero() {
        assertDoesNotThrow(() -> validator.validateTransactionAmountNotZeroAfterRounding(new BigDecimal("0.019"), USD));
    }

    @Test
    void validateTransactionAmountNotZeroAfterRoundingRejectsJpyRoundingToZero() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateTransactionAmountNotZeroAfterRounding(new BigDecimal("0.4"), JPY));

        final List<ApiParameterError> errors = exception.getErrors();
        assertEquals(1, errors.size());
        assertEquals(SavingsApiConstants.transactionAmountParamName, errors.get(0).getParameterName());
        assertEquals(EXPECTED_ERROR_CODE, errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void validateTransactionAmountNotZeroAfterRoundingAcceptsJpyRoundingToNonZero() {
        assertDoesNotThrow(() -> validator.validateTransactionAmountNotZeroAfterRounding(new BigDecimal("1.4"), JPY));
    }

    @Test
    void validateTransactionAmountNotZeroAfterRoundingIgnoresNullInputs() {
        assertDoesNotThrow(() -> validator.validateTransactionAmountNotZeroAfterRounding(null, USD));
        assertDoesNotThrow(() -> validator.validateTransactionAmountNotZeroAfterRounding(new BigDecimal("1"), null));
        assertDoesNotThrow(() -> validator.validateTransactionAmountNotZeroAfterRounding(null, null));
    }
}
