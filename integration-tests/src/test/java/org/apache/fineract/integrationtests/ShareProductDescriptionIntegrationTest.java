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

import static org.apache.fineract.integrationtests.common.Utils.uniqueRandomStringGenerator;

import org.apache.fineract.client.models.GetProductsTypeProductIdResponse;
import org.apache.fineract.client.models.PostProductsTypeRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.junit.jupiter.api.Test;

class ShareProductDescriptionIntegrationTest extends FeignIntegrationTest {

    @Test
    void createsShareProductWithoutDescription() {
        PostProductsTypeRequest request = new PostProductsTypeRequest().name(uniqueRandomStringGenerator("SHARE_PRODUCT_", 6))
                .shortName(uniqueRandomStringGenerator("", 4)).currencyCode("USD").digitsAfterDecimal(2).inMultiplesOf(0).locale("en")
                .totalShares(1000).sharesIssued(1000).unitPrice(10).nominalShares(1).allowDividendCalculationForInactiveClients(false)
                .accountingRule(SavingsTestData.AccountingRule.NONE);

        Long productId = ok(() -> fineractClient().products().createShareProduct("share", request)).getResourceId();
        GetProductsTypeProductIdResponse product = ok(() -> fineractClient().products().retrieveOneShareProduct(productId, "share"));

        assertThat(product.getName()).isEqualTo(request.getName());
        assertThat(product.getDescription()).isNull();
    }
}
