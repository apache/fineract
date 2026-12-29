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
package org.apache.fineract.portfolio.loanproduct.serialization;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingHelper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanproduct.LoanProductConstants;
import org.apache.fineract.portfolio.loanproduct.domain.AdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.loanproduct.domain.AdvancedPaymentAllocationsValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * {@code enableBuyDownFee} is validated with {@code ignoreIfNull}, which says it may be absent as a value even when the
 * parameter is present - and it then decided a branch by unboxing, so a request that sent it as JSON null answered HTTP
 * 500 with a NullPointerException.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanProductDataValidatorBuyDownFeeTest {

    private static final String PROGRESSIVE = "{\"transactionProcessingStrategyCode\":\""
            + LoanProductConstants.ADVANCED_PAYMENT_ALLOCATION_STRATEGY + "\"";

    @Mock
    private LoanRepaymentScheduleTransactionProcessorFactory loanRepaymentScheduleTransactionProcessorFactory;
    @Mock
    private AdvancedPaymentAllocationsJsonParser advancedPaymentAllocationsJsonParser;
    @Mock
    private AdvancedPaymentAllocationsValidator advancedPaymentAllocationsValidator;
    @Mock
    private ProductToGLAccountMappingHelper productToGLAccountMappingHelper;

    private LoanProductDataValidator underTest;

    @BeforeEach
    void setUp() {
        underTest = new LoanProductDataValidator(new FromJsonHelper(), loanRepaymentScheduleTransactionProcessorFactory,
                advancedPaymentAllocationsJsonParser, advancedPaymentAllocationsValidator, productToGLAccountMappingHelper);
    }

    @Test
    void anExplicitlyNullEnableBuyDownFeeIsReportedAndNotCrashed() {
        final List<ApiParameterError> errors = errorsOf(PROGRESSIVE + ",\"enableBuyDownFee\":null}");

        assertFalse(hasErrorAbout(errors, "buyDownFeeCalculationType"),
                "a flag that is not a boolean does not make the buy down fee details mandatory");
    }

    @Test
    void enableBuyDownFeeSetToTrueStillMakesTheBuyDownFeeDetailsMandatory() {
        final List<ApiParameterError> errors = errorsOf(PROGRESSIVE + ",\"enableBuyDownFee\":true}");

        assertTrue(hasErrorAbout(errors, "buyDownFeeCalculationType"));
    }

    @Test
    void enableBuyDownFeeSetToFalseDoesNotAskForTheBuyDownFeeDetails() {
        final List<ApiParameterError> errors = errorsOf(PROGRESSIVE + ",\"enableBuyDownFee\":false}");

        assertFalse(hasErrorAbout(errors, "buyDownFeeCalculationType"));
    }

    private List<ApiParameterError> errorsOf(final String json) {
        return assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateForCreate(JsonCommand.from(json)))
                .getErrors();
    }

    private static boolean hasErrorAbout(final List<ApiParameterError> errors, final String parameterName) {
        return errors.stream().anyMatch(error -> parameterName.equals(error.getParameterName()));
    }
}
