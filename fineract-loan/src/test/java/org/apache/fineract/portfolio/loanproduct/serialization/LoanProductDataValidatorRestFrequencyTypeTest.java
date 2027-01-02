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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingHelper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleProcessingType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanproduct.LoanProductConstants;
import org.apache.fineract.portfolio.loanproduct.domain.AdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.loanproduct.domain.AdvancedPaymentAllocationsValidator;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductInterestRecalculationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;

@ExtendWith(MockitoExtension.class)
class LoanProductDataValidatorRestFrequencyTypeTest {

    private static final String PARAM = LoanProductConstants.recalculationRestFrequencyTypeParameterName;
    private static final String ERROR_CODE = "validation.msg.loanproduct." + PARAM
            + ".recalculation.rest.frequency.type.not.supported.for.loan.schedule.type.progressive";

    // The code under test dereferences enum, BigDecimal and Money getters of the mocked domain objects unconditionally.
    private static final Answer<Object> DOMAIN_DEFAULTS = new Answer<>() {

        @Override
        public Object answer(final InvocationOnMock invocation) throws Throwable {
            final Class<?> returnType = invocation.getMethod().getReturnType();
            if (returnType.isEnum()) {
                return returnType.getEnumConstants()[0];
            }
            if (returnType == BigDecimal.class) {
                return BigDecimal.ZERO;
            }
            if (returnType == Money.class) {
                return mock(Money.class, this);
            }
            return Answers.RETURNS_DEFAULTS.answer(invocation);
        }
    };

    @Mock
    private LoanRepaymentScheduleTransactionProcessorFactory loanRepaymentScheduleTransactionProcessorFactory;
    @Mock
    private AdvancedPaymentAllocationsJsonParser advancedPaymentAllocationsJsonParser;
    @Mock
    private AdvancedPaymentAllocationsValidator advancedPaymentAllocationsValidator;
    @Mock
    private ProductToGLAccountMappingHelper productToGLAccountMappingHelper;
    private LoanProduct loanProduct;
    private LoanProductRelatedDetail loanProductRelatedDetail;
    private LoanProductInterestRecalculationDetails recalculationDetails;

    private LoanProductDataValidator underTest;

    @BeforeEach
    void setUp() {
        underTest = new LoanProductDataValidator(new FromJsonHelper(), loanRepaymentScheduleTransactionProcessorFactory,
                advancedPaymentAllocationsJsonParser, advancedPaymentAllocationsValidator, productToGLAccountMappingHelper);
        loanProduct = mock(LoanProduct.class, withSettings().defaultAnswer(DOMAIN_DEFAULTS));
        loanProductRelatedDetail = mock(LoanProductRelatedDetail.class, withSettings().defaultAnswer(DOMAIN_DEFAULTS));
        recalculationDetails = mock(LoanProductInterestRecalculationDetails.class, withSettings().defaultAnswer(DOMAIN_DEFAULTS));
        lenient().when(loanProduct.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        lenient().when(loanProduct.getProductInterestRecalculationDetails()).thenReturn(recalculationDetails);
        lenient().when(loanProductRelatedDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
    }

    @ParameterizedTest
    @CsvSource({ "PROGRESSIVE, 1, 0", "PROGRESSIVE, 2, 0", "PROGRESSIVE, 3, 1", "PROGRESSIVE, 4, 1", //
            "CUMULATIVE, 1, 0", "CUMULATIVE, 2, 0", "CUMULATIVE, 3, 0", "CUMULATIVE, 4, 0" })
    void createRejectsWeeklyAndMonthlyOnlyForProgressive(final String scheduleType, final int restFrequencyType, final long errorCount) {
        final PlatformApiDataValidationException thrown = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.validateForCreate(JsonCommand.from("{\"isInterestRecalculationEnabled\": true, \"loanScheduleType\": \""
                        + scheduleType + "\", \"" + PARAM + "\": " + restFrequencyType + ", \"rescheduleStrategyMethod\": 4}")));

        assertEquals(errorCount, countErrors(thrown.getErrors()));
    }

    @ParameterizedTest
    @CsvSource({ "PROGRESSIVE, 1, 0", "PROGRESSIVE, 2, 0", "PROGRESSIVE, 3, 1", "PROGRESSIVE, 4, 1", //
            "CUMULATIVE, 3, 0", "CUMULATIVE, 4, 0" })
    void updateUsesScheduleTypeOfProduct(final LoanScheduleType scheduleType, final int restFrequencyType, final long errorCount) {
        givenProduct(scheduleType, true, RecalculationFrequencyType.DAILY);

        assertEquals(errorCount, countErrors(validateForUpdate("{\"" + PARAM + "\": " + restFrequencyType + "}")));
    }

    @ParameterizedTest
    @EnumSource(value = RecalculationFrequencyType.class, names = { "WEEKLY", "MONTHLY" })
    void updateToProgressiveUsesRestFrequencyOfProduct(final RecalculationFrequencyType restFrequencyType) {
        givenProduct(LoanScheduleType.CUMULATIVE, true, restFrequencyType);

        assertEquals(1, countErrors(validateForUpdate("{\"loanScheduleType\": \"PROGRESSIVE\"}")));
    }

    @Test
    void updateThatEnablesInterestRecalculationIsChecked() {
        givenProduct(LoanScheduleType.PROGRESSIVE, false, RecalculationFrequencyType.WEEKLY);

        assertEquals(1, countErrors(validateForUpdate("{\"isInterestRecalculationEnabled\": true}")));
    }

    @Test
    void updateThatEnablesInterestRecalculationWithoutExistingDetailsRequiresMandatoryParams() {
        givenProduct(LoanScheduleType.PROGRESSIVE, false, RecalculationFrequencyType.DAILY);
        lenient().when(loanProduct.getProductInterestRecalculationDetails()).thenReturn(null);

        final List<ApiParameterError> errors = validateForUpdate("{\"isInterestRecalculationEnabled\": true}");
        final List<String> errorCodes = errors.stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList();

        assertTrue(errorCodes.contains("validation.msg.loanproduct.interestRecalculationCompoundingMethod.cannot.be.blank"));
        assertTrue(errorCodes.contains("validation.msg.loanproduct.rescheduleStrategyMethod.cannot.be.blank"));
        assertTrue(errorCodes.contains("validation.msg.loanproduct.recalculationRestFrequencyType.cannot.be.blank"));
        assertTrue(errorCodes.contains("validation.msg.loanproduct.recalculationRestFrequencyInterval.cannot.be.blank"));
    }

    @Test
    void updateThatEnablesInterestRecalculationWithoutExistingDetailsWithFullParamsHasNoRecalculationErrors() {
        givenProduct(LoanScheduleType.PROGRESSIVE, false, RecalculationFrequencyType.DAILY);
        lenient().when(loanProduct.getProductInterestRecalculationDetails()).thenReturn(null);

        final List<ApiParameterError> errors = validateForUpdate(
                "{\"isInterestRecalculationEnabled\": true, \"interestRecalculationCompoundingMethod\": 0,"
                        + " \"rescheduleStrategyMethod\": 4, \"recalculationRestFrequencyType\": 1}");
        final List<String> recalculationParams = List.of(LoanProductConstants.interestRecalculationCompoundingMethodParameterName,
                LoanProductConstants.rescheduleStrategyMethodParameterName,
                LoanProductConstants.recalculationRestFrequencyTypeParameterName,
                LoanProductConstants.recalculationRestFrequencyIntervalParameterName,
                LoanProductConstants.recalculationCompoundingFrequencyTypeParameterName,
                LoanProductConstants.recalculationCompoundingFrequencyIntervalParameterName);
        final List<ApiParameterError> recalculationErrors = errors.stream()
                .filter(error -> recalculationParams.contains(error.getParameterName())).toList();

        assertTrue(recalculationErrors.isEmpty(), () -> "Expected no recalculation validation errors, got: " + recalculationErrors);
    }

    @Test
    void updateThatEnablesInterestRecalculationWithCompoundingWithoutExistingDetailsRequiresCompoundingParams() {
        givenProduct(LoanScheduleType.PROGRESSIVE, false, RecalculationFrequencyType.DAILY);
        lenient().when(loanProduct.getProductInterestRecalculationDetails()).thenReturn(null);

        final List<ApiParameterError> errors = validateForUpdate(
                "{\"isInterestRecalculationEnabled\": true, \"interestRecalculationCompoundingMethod\": 1,"
                        + " \"rescheduleStrategyMethod\": 4, \"recalculationRestFrequencyType\": 1}");
        final List<String> errorCodes = errors.stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList();

        assertTrue(errorCodes.contains("validation.msg.loanproduct.recalculationCompoundingFrequencyType.cannot.be.blank"));
        assertTrue(errorCodes.contains("validation.msg.loanproduct.recalculationCompoundingFrequencyInterval.cannot.be.blank"));
    }

    @Test
    void updateThatDisablesInterestRecalculationIsAllowed() {
        givenProduct(LoanScheduleType.PROGRESSIVE, true, RecalculationFrequencyType.WEEKLY);

        assertEquals(0, countErrors(validateForUpdate("{\"isInterestRecalculationEnabled\": false}")));
    }

    @Test
    void updateOfOtherParametersIsAllowedForExistingProduct() {
        givenProduct(LoanScheduleType.PROGRESSIVE, true, RecalculationFrequencyType.WEEKLY);

        assertEquals(0, countErrors(validateForUpdate("{\"name\": \"New name\"}")));
    }

    private void givenProduct(final LoanScheduleType scheduleType, final boolean interestRecalculationEnabled,
            final RecalculationFrequencyType restFrequencyType) {
        lenient().when(loanProductRelatedDetail.getLoanScheduleType()).thenReturn(scheduleType);
        lenient().when(loanProduct.isInterestRecalculationEnabled()).thenReturn(interestRecalculationEnabled);
        lenient().when(recalculationDetails.getRestFrequencyType()).thenReturn(restFrequencyType);
    }

    private List<ApiParameterError> validateForUpdate(final String json) {
        try {
            underTest.validateForUpdate(JsonCommand.from(json), loanProduct);
            return List.of();
        } catch (PlatformApiDataValidationException e) {
            return e.getErrors();
        }
    }

    private static long countErrors(final List<ApiParameterError> errors) {
        return errors.stream()
                .filter(error -> PARAM.equals(error.getParameterName()) && ERROR_CODE.equals(error.getUserMessageGlobalisationCode()))
                .count();
    }
}
