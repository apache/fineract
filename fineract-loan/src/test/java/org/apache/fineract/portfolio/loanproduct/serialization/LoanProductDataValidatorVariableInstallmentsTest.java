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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

@ExtendWith(MockitoExtension.class)
class LoanProductDataValidatorVariableInstallmentsTest {

    private static final String MINIMUM_GAP = LoanProductConstants.minimumGapBetweenInstallments;
    private static final String MAXIMUM_GAP = LoanProductConstants.maximumGapBetweenInstallments;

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
    void maximumGapWithoutMinimumGapIsRejected() {
        final List<ApiParameterError> errors = validateForCreate("\"" + MAXIMUM_GAP + "\": 10");

        assertEquals(List.of("validation.msg.loanproduct." + MINIMUM_GAP + ".is.mandatory.when.allowVariableInstallments.is.true"),
                errorCodesFor(errors, MINIMUM_GAP));
        assertEquals(List.of(), errorCodesFor(errors, MAXIMUM_GAP));
    }

    @Test
    void maximumGapWithNullMinimumGapIsRejected() {
        final List<ApiParameterError> errors = validateForCreate("\"" + MINIMUM_GAP + "\": null, \"" + MAXIMUM_GAP + "\": 10");

        assertEquals(List.of("validation.msg.loanproduct." + MINIMUM_GAP + ".cannot.be.blank"), errorCodesFor(errors, MINIMUM_GAP));
        assertEquals(List.of(), errorCodesFor(errors, MAXIMUM_GAP));
    }

    @Test
    void nullMaximumGapIsReportedForMaximumGapOnly() {
        final List<ApiParameterError> errors = validateForCreate("\"" + MINIMUM_GAP + "\": 5, \"" + MAXIMUM_GAP + "\": null");

        assertEquals(List.of(), errorCodesFor(errors, MINIMUM_GAP));
        assertEquals(List.of("validation.msg.loanproduct." + MAXIMUM_GAP + ".cannot.be.blank"), errorCodesFor(errors, MAXIMUM_GAP));
    }

    @Test
    void maximumGapMustBeGreaterThanMinimumGap() {
        final List<ApiParameterError> errors = validateForCreate("\"" + MINIMUM_GAP + "\": 5, \"" + MAXIMUM_GAP + "\": 5");

        assertEquals(List.of(), errorCodesFor(errors, MINIMUM_GAP));
        assertEquals(List.of("validation.msg.loanproduct." + MAXIMUM_GAP + ".not.greater.than.specified.number"),
                errorCodesFor(errors, MAXIMUM_GAP));
    }

    private List<ApiParameterError> validateForCreate(final String gaps) {
        final String json = "{\"locale\": \"en\", \"" + LoanProductConstants.allowVariableInstallmentsParamName + "\": true, " + gaps + "}";
        return assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateForCreate(JsonCommand.from(json)))
                .getErrors();
    }

    private static List<String> errorCodesFor(final List<ApiParameterError> errors, final String parameterName) {
        return errors.stream().filter(error -> parameterName.equals(error.getParameterName()))
                .map(ApiParameterError::getUserMessageGlobalisationCode).toList();
    }
}
