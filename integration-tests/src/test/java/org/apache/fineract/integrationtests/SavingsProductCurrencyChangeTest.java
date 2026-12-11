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

import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetSavingsProductsResponse;
import org.apache.fineract.client.models.PostSavingsCharges;
import org.apache.fineract.client.models.PutSavingsProductsProductIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.junit.jupiter.api.Test;

public class SavingsProductCurrencyChangeTest extends FeignSavingsTestBase {

    private static final String PRODUCT_CURRENCY = "USD";
    private static final String OTHER_CURRENCY = "EUR";
    private static final double FEE_AMOUNT = 10.0;

    @Test
    public void savingsProductCurrencyChangeRejectsAttachedChargeInOldCurrencyTest() {
        final Long chargeId = savingsChargeHelper
                .createCharge(SavingsRequestBuilders.savingsSpecifiedDueDateCharge(FEE_AMOUNT, PRODUCT_CURRENCY)).getResourceId();
        final Long productId = savingsProductHelper.createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()
                .currencyCode(PRODUCT_CURRENCY).charges(List.of(new PostSavingsCharges().id(chargeId)))).getResourceId();

        // the request changes only the currency: the attached charge still has the old currency
        final CallFailedRuntimeException failure = savingsProductHelper.updateSavingsProductExpectingError(productId,
                new PutSavingsProductsProductIdRequest().locale(SavingsTestData.LOCALE).currencyCode(OTHER_CURRENCY));

        assertEquals(403, failure.getStatus(), () -> "unexpected response " + failure.getResponseBody());
        assertEquals(List.of("error.msg.charge.attach.to.savings.product.invalid.currency"), errorCodesOf(failure));
        assertEquals(PRODUCT_CURRENCY, currencyOf(productId));
    }

    @Test
    public void savingsProductCurrencyChangeWithoutChargesTest() {
        final Long productId = savingsProductHelper
                .createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct().currencyCode(PRODUCT_CURRENCY)).getResourceId();

        savingsProductHelper.updateSavingsProduct(productId,
                new PutSavingsProductsProductIdRequest().locale(SavingsTestData.LOCALE).currencyCode(OTHER_CURRENCY));

        assertEquals(OTHER_CURRENCY, currencyOf(productId));
    }

    // The read of one savings product cannot parse its charges, thus the currency comes from the list of all products.
    private String currencyOf(final Long productId) {
        final GetSavingsProductsResponse product = savingsProductHelper.getAllSavingsProducts().stream()
                .filter(candidate -> candidate.getId() != null && productId.longValue() == candidate.getId().longValue()).findFirst()
                .orElseThrow();
        return product.getCurrency().getCode();
    }
}
