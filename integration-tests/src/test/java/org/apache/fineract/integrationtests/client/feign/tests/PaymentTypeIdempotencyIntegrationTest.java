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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.apache.fineract.client.models.PaymentTypeCreateRequest;
import org.apache.fineract.client.models.PaymentTypeCreateResponse;
import org.apache.fineract.client.models.PaymentTypeDeleteResponse;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignPaymentTypeHelper;
import org.apache.fineract.integrationtests.client.feign.modules.IdempotentCallOutcome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Idempotency on an endpoint served by the new command processing. A repeat of a key is answered from what the original
 * request was answered with - for a failure, the status and body the response capture filter recorded on the way out.
 * That record is written through the tenant's database, so it only works while the capture filter runs inside the
 * tenant filters; this test is what notices if it does not, because the repeat then comes back 500 with no body.
 */
public class PaymentTypeIdempotencyIntegrationTest extends FeignIntegrationTest {

    private static final long UNKNOWN_PAYMENT_TYPE_ID = 999_999_999L;
    private static final String PAYMENT_TYPE_NOT_FOUND = "error.msg.payment.type.invalid";

    private FeignPaymentTypeHelper paymentTypeHelper;

    @BeforeAll
    public void setupPaymentTypeHelper() {
        paymentTypeHelper = new FeignPaymentTypeHelper(fineractClient());
    }

    @Test
    void repeatOfAFailedCommandIsAnsweredWithTheOriginalStatusAndBody() {
        String key = UUID.randomUUID().toString();

        IdempotentCallOutcome<PaymentTypeDeleteResponse> first = deleteUnknownPaymentType(key);
        assertEquals(404, first.status(), "The original request must fail as not found: " + first);
        assertFalse(first.servedFromCache(), "The original request must be executed, not replayed: " + first);
        assertTrue(first.errorCodes().contains(PAYMENT_TYPE_NOT_FOUND), "Unexpected error codes: " + first);

        IdempotentCallOutcome<PaymentTypeDeleteResponse> repeat = deleteUnknownPaymentType(key);
        assertEquals(404, repeat.status(), "The repeat must replay the original status: " + repeat);
        assertTrue(repeat.servedFromCache(), "The repeat must be served from the command store: " + repeat);
        assertEquals(first.responseBody(), repeat.responseBody(), "The repeat must replay the original body");
    }

    @Test
    void repeatOfACompletedCommandIsAnsweredWithTheOriginalResult() {
        String key = UUID.randomUUID().toString();
        PaymentTypeCreateRequest request = new PaymentTypeCreateRequest().name("Idempotency " + key).description("idempotency replay")
                .position(1L);

        IdempotentCallOutcome<PaymentTypeCreateResponse> first = createPaymentType(request, key);
        assertEquals(200, first.status(), "The original request must succeed: " + first);
        assertFalse(first.servedFromCache(), "The original request must be executed, not replayed: " + first);
        Long paymentTypeId = first.data().getResourceId();
        assertNotNull(paymentTypeId);

        try {
            IdempotentCallOutcome<PaymentTypeCreateResponse> repeat = createPaymentType(request, key);
            assertEquals(200, repeat.status(), "The repeat must replay the original status: " + repeat);
            assertTrue(repeat.servedFromCache(), "The repeat must be served from the command store: " + repeat);
            assertEquals(paymentTypeId, repeat.data().getResourceId(), "The repeat must not create a second payment type");
        } finally {
            paymentTypeHelper.deletePaymentType(paymentTypeId);
        }
    }

    private IdempotentCallOutcome<PaymentTypeDeleteResponse> deleteUnknownPaymentType(String key) {
        return IdempotentCallOutcome.capture(() -> paymentTypeHelper.deletePaymentTypeWithIdempotencyKey(UNKNOWN_PAYMENT_TYPE_ID, key));
    }

    private IdempotentCallOutcome<PaymentTypeCreateResponse> createPaymentType(PaymentTypeCreateRequest request, String key) {
        return IdempotentCallOutcome.capture(() -> paymentTypeHelper.createPaymentTypeWithIdempotencyKey(request, key));
    }
}
