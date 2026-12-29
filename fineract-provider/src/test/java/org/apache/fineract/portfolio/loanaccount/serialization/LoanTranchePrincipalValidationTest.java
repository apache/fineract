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
package org.apache.fineract.portfolio.loanaccount.serialization;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanTranchePrincipalValidationTest {

    private static final BigDecimal APPROVED = BigDecimal.valueOf(1000);

    @Spy
    private FromJsonHelper fromJsonHelper = new FromJsonHelper();
    @Mock
    private LoanApplicationValidator loanApplicationValidator;
    @InjectMocks
    private LoanApplicationValidator applicationValidator;
    @InjectMocks
    private LoanTransactionValidatorImpl transactionValidator;

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 1000)
    void aNegativeTrancheIsRejectedWithAndWithoutATotalAmount(final Long total) {
        final PlatformApiDataValidationException failure = assertThrows(PlatformApiDataValidationException.class,
                () -> validateTranches("5000", "-4000", total == null ? null : BigDecimal.valueOf(total)));

        assertEquals(List.of("validation.msg.loan.disbursementData.not.zero.or.greater"),
                failure.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }

    @Test
    void tranchesWithinTheApprovedAmountAreAccepted() {
        assertDoesNotThrow(() -> validateTranches("600", "400", APPROVED));
    }

    @Test
    void aTrancheCannotBeUpdatedToANegativePrincipal() {
        final String json = "{\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\", \"expectedDisbursementDate\": \"2026-01-01\", "
                + "\"updatedPrincipal\": -1, \"approvedLoanAmount\": 1000}";

        final PlatformApiDataValidationException failure = assertThrows(PlatformApiDataValidationException.class,
                () -> transactionValidator.validateUpdateDisbursementDateAndAmount(json, mock(LoanDisbursementDetails.class)));

        assertEquals(List.of("validation.msg.loan.update.disbursement.principal.not.zero.or.greater"),
                failure.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }

    private void validateTranches(final String first, final String second, final BigDecimal total) {
        final String json = "{\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\", \"disbursementData\": ["
                + "{\"expectedDisbursementDate\": \"2026-01-01\", \"principal\": " + first + "}, "
                + "{\"expectedDisbursementDate\": \"2026-02-01\", \"principal\": " + second + "}]}";
        applicationValidator.validateLoanMultiDisbursementDate(fromJsonHelper.parse(json), LocalDate.of(2026, 1, 1), total, null);
    }
}
