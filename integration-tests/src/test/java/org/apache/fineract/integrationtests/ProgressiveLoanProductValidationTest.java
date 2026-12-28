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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper.errorCodesOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AdvancedPaymentData;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.RecalculationRestFrequencyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class ProgressiveLoanProductValidationTest extends FeignLoanTestBase {

    private static final String FUTURE_INSTALLMENT_RULE_PARAM = "futureInstallmentAllocationRule";
    private static final String FUTURE_INSTALLMENT_RULE_ERROR = "advanced-payment-strategy.with.not.valid.future.installment.allocation.rule";
    private static final String REST_FREQUENCY_TYPE_PARAM = "recalculationRestFrequencyType";
    private static final String REST_FREQUENCY_TYPE_ERROR = "validation.msg.loanproduct.recalculationRestFrequencyType."
            + "recalculation.rest.frequency.type.not.supported.for.loan.schedule.type.progressive";

    @Test
    public void createRejectsPaymentAllocationWithoutFutureInstallmentAllocationRule() {
        final CallFailedRuntimeException failure = loanHelper.createLoanProductExpectingError(
                create4IProgressive().paymentAllocation(List.of(allocationWithoutFutureInstallmentRule())));

        assertValidationError(failure, FUTURE_INSTALLMENT_RULE_ERROR, FUTURE_INSTALLMENT_RULE_PARAM);
    }

    @Test
    public void updateRejectsPaymentAllocationWithoutFutureInstallmentAllocationRule() {
        final Long productId = createLoanProduct(create4IProgressive());

        final CallFailedRuntimeException failure = loanHelper.updateLoanProductExpectingError(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE)
                        .paymentAllocation(List.of(allocationWithoutFutureInstallmentRule())));

        assertValidationError(failure, FUTURE_INSTALLMENT_RULE_ERROR, FUTURE_INSTALLMENT_RULE_PARAM);
    }

    @ParameterizedTest(name = "rest frequency type: {0}")
    @ValueSource(ints = { 3, 4 })
    public void createRejectsWeeklyAndMonthlyRestFrequency(final int restFrequencyType) {
        final CallFailedRuntimeException failure = loanHelper
                .createLoanProductExpectingError(create4IProgressive().recalculationRestFrequencyType(restFrequencyType));

        assertValidationError(failure, REST_FREQUENCY_TYPE_ERROR, REST_FREQUENCY_TYPE_PARAM);
    }

    @ParameterizedTest(name = "rest frequency type: {0}")
    @ValueSource(ints = { 3, 4 })
    public void updateRejectsWeeklyAndMonthlyRestFrequency(final int restFrequencyType) {
        final Long productId = createLoanProduct(create4IProgressive());

        // the request does not send loanScheduleType: the check must use the schedule type of the product
        final CallFailedRuntimeException failure = loanHelper.updateLoanProductExpectingError(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE).recalculationRestFrequencyType(restFrequencyType));

        assertValidationError(failure, REST_FREQUENCY_TYPE_ERROR, REST_FREQUENCY_TYPE_PARAM);
        assertEquals(RecalculationRestFrequencyType.DAILY.longValue(),
                retrieveLoanProduct(productId).getInterestRecalculationData().getRecalculationRestFrequencyType().getId().longValue());
    }

    private static AdvancedPaymentData allocationWithoutFutureInstallmentRule() {
        return LoanRequestBuilders.defaultPaymentAllocation().futureInstallmentAllocationRule(null);
    }

    private static void assertValidationError(final CallFailedRuntimeException failure, final String code, final String parameterName) {
        assertEquals(400, failure.getStatus(), () -> "unexpected response " + failure.getResponseBody());
        assertEquals(List.of(code), errorCodesOf(failure));
        assertTrue(failure.getResponseBody().replace(" ", "").contains("\"parameterName\":\"" + parameterName + "\""),
                () -> "unexpected response " + failure.getResponseBody());
    }
}
