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
package org.apache.fineract.integrationtests.savings;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.junit.jupiter.api.Test;

/**
 * The raw JSON of the savings product, account and transaction reads, which the generated client models don't show in
 * full: the fields the Gson serialization wrote are still there, dates are written as arrays, and {@code fields} prunes
 * the response (FINERACT-3176).
 */
class SavingsResponseJsonTest extends FeignSavingsTestBase {

    @Test
    void productKeepsTheFieldsGsonWrote() {
        final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();

        final Map<String, Object> product = ok(() -> rawApi().product(productId));

        assertTrue(product.containsKey("shortName"), product.toString());
        assertTrue(product.containsKey("accountingRule"), product.toString());
    }

    @Test
    void productFieldsPruneTheResponse() {
        final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();

        final Map<String, Object> product = ok(() -> rawApi().product(productId, "id,name"));

        assertEquals(productId, ((Number) product.get("id")).longValue());
        assertTrue(product.containsKey("name"), product.toString());
        assertFalse(product.containsKey("currency"), "currency is supported but was not requested: " + product);
        assertFalse(product.containsKey("shortName"), "shortName is supported but was not requested: " + product);
    }

    @Test
    void productFieldsRejectAnUnsupportedField() {
        final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();

        final CallFailedRuntimeException exception = fail(() -> rawApi().product(productId, "bogus"));

        assertEquals(400, exception.getStatus(), exception.getMessage());
    }

    @Test
    void transactionFieldsPruneTheResponseAndKeepTheDateArray() {
        runAt("10 January 2026", () -> {
            final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();
            final Long savingsId = createApproveActivateSavings(createClient("01 January 2026"), productId, "01 January 2026");
            final Long transactionId = deposit(savingsId, "100", "05 January 2026").getResourceId();

            final Map<String, Object> transaction = ok(() -> rawApi().transaction(savingsId, transactionId, "amount,date"));

            assertEquals(100, ((Number) transaction.get("amount")).intValue());
            assertEquals(List.of(2026, 1, 5), transaction.get("date"));
            assertFalse(transaction.containsKey("runningBalance"), "runningBalance is supported but was not requested: " + transaction);
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void pagedAccountFieldsArePrunedInsideThePageItems() {
        final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();
        createApproveActivateSavings(createClient("01 January 2026"), productId, "01 January 2026");

        final Map<String, Object> page = ok(() -> rawApi().accounts("accountNo"));

        assertTrue(page.containsKey("totalFilteredRecords"), page.toString());
        final List<Map<String, Object>> accounts = (List<Map<String, Object>>) page.get("pageItems");
        assertFalse(accounts.isEmpty());
        accounts.forEach(account -> {
            assertTrue(account.containsKey("accountNo"), account.toString());
            assertFalse(account.containsKey("id"), account.toString());
        });
    }

    private RawSavingsApi rawApi() {
        return fineractClient().create(RawSavingsApi.class);
    }

    @Headers("Accept: application/json")
    interface RawSavingsApi {

        @RequestLine("GET /v1/savingsproducts/{productId}")
        Map<String, Object> product(@Param("productId") Long productId);

        @RequestLine("GET /v1/savingsproducts/{productId}?fields={fields}")
        Map<String, Object> product(@Param("productId") Long productId, @Param("fields") String fields);

        @RequestLine("GET /v1/savingsaccounts/{savingsId}/transactions/{transactionId}?fields={fields}")
        Map<String, Object> transaction(@Param("savingsId") Long savingsId, @Param("transactionId") Long transactionId,
                @Param("fields") String fields);

        @RequestLine("GET /v1/savingsaccounts?limit=5&fields={fields}")
        Map<String, Object> accounts(@Param("fields") String fields);
    }
}
