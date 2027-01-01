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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonInclude;
import feign.Body;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.feign.util.FeignCalls;
import org.apache.fineract.client.models.PaymentTypeCreateRequest;
import org.apache.fineract.client.models.PaymentTypeCreateResponse;
import org.apache.fineract.client.models.PaymentTypeData;
import org.apache.fineract.client.models.PaymentTypeUpdateRequest;
import org.apache.fineract.client.models.PaymentTypeUpdateResponse;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignPaymentTypeHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

public class PaymentTypeIntegrationTest extends FeignIntegrationTest {

    private FeignPaymentTypeHelper paymentTypeHelper;

    @BeforeAll
    public void setup() {
        paymentTypeHelper = new FeignPaymentTypeHelper(fineractClient());
    }

    @Test
    public void testPaymentType() {
        // 1. Setup Data
        String name = Utils.randomStringGenerator("P_T", 5);
        String description = Utils.randomStringGenerator("PT_Desc", 15);
        Boolean isCashPayment = true;
        Long position = 1L;

        // 2. Create Payment Type
        var paymentTypesResponse = paymentTypeHelper.createPaymentType(
                new PaymentTypeCreateRequest().name(name).description(description).isCashPayment(isCashPayment).position(position));

        Long paymentTypeId = paymentTypesResponse.getResourceId();
        Assertions.assertNotNull(paymentTypeId, "Payment Type Resource ID should not be null");

        // 3. Verify Creation
        assertEquals(paymentTypeId, paymentTypeHelper.retrievePaymentType(paymentTypeId).getId(), "ERROR IN CREATING THE PAYMENT TYPE");

        // 4. Retrieve and Assert
        PaymentTypeData paymentTypeResponse = paymentTypeHelper.retrievePaymentType(paymentTypeId);
        Assertions.assertEquals(name, paymentTypeResponse.getName(), "Name mismatch after creation");

        // 5. Update Payment Type
        String newName = Utils.randomStringGenerator("P_TU", 5);
        paymentTypeHelper.updatePaymentType(paymentTypeId, new PaymentTypeUpdateRequest().name(newName).description(description)
                .isCashPayment(isCashPayment).position(position).isSystemDefined(false));

        // 6. Verify Update
        var paymentTypeUpdatedResponse = paymentTypeHelper.retrievePaymentType(paymentTypeId);
        Assertions.assertEquals(newName, paymentTypeUpdatedResponse.getName(), "Name mismatch after update");

        // 7. Delete Payment Type
        var responseDelete = paymentTypeHelper.deletePaymentType(paymentTypeId);
        Assertions.assertEquals(paymentTypeId, responseDelete.getResourceId(), "Deleted Resource ID mismatch");

        final CallFailedRuntimeException exception = paymentTypeHelper.retrievePaymentTypeExpectingError(paymentTypeId);

        assertEquals(404, exception.getStatus());
    }

    @Test
    public void testUpdateWithExplicitNullIsSystemDefinedLeavesItUnchanged() {
        Long paymentTypeId = createPaymentType(true);
        try {
            String newName = Utils.randomStringGenerator("P_TN", 5);

            ok(() -> fineractClient().create(ExplicitNullIsSystemDefinedPaymentTypeApi.class).updatePaymentType(paymentTypeId,
                    new ExplicitNullIsSystemDefinedUpdateRequest(newName, 1L)));

            PaymentTypeData updated = paymentTypeHelper.retrievePaymentType(paymentTypeId);
            assertEquals(newName, updated.getName());
            assertTrue(updated.getIsSystemDefined(), "isSystemDefined must not change when the request sends null");
        } finally {
            paymentTypeHelper.deletePaymentType(paymentTypeId);
        }
    }

    @Test
    public void testUpdateWithOnlyNameAndDescriptionKeepsTheOtherFields() {
        // The web app sends only these two fields for a system-defined payment type
        String codeName = Utils.randomStringGenerator("PT_CODE_", 6);
        Long paymentTypeId = paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest().name(Utils.randomStringGenerator("P_T", 5))
                .description(Utils.randomStringGenerator("PT_Desc", 15)).isCashPayment(true).position(2L).codeName(codeName)
                .isSystemDefined(true)).getResourceId();
        try {
            String newDescription = Utils.randomStringGenerator("PT_NewDesc", 15);
            paymentTypeHelper.updatePaymentType(paymentTypeId, new PaymentTypeUpdateRequest()
                    .name(paymentTypeHelper.retrievePaymentType(paymentTypeId).getName()).description(newDescription));

            PaymentTypeData updated = paymentTypeHelper.retrievePaymentType(paymentTypeId);
            assertEquals(newDescription, updated.getDescription());
            assertEquals(codeName, updated.getCodeName());
            assertEquals(2L, updated.getPosition());
            assertTrue(updated.getIsCashPayment());
            assertTrue(updated.getIsSystemDefined());
        } finally {
            paymentTypeHelper.deletePaymentType(paymentTypeId);
        }
    }

    @Test
    public void testCreateWithOnlyANameUsesTheDefaults() {
        Long paymentTypeId = paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest().name(Utils.randomStringGenerator("P_T", 5)))
                .getResourceId();
        try {
            PaymentTypeData created = paymentTypeHelper.retrievePaymentType(paymentTypeId);
            assertEquals(0L, created.getPosition());
            assertFalse(created.getIsSystemDefined());
        } finally {
            paymentTypeHelper.deletePaymentType(paymentTypeId);
        }
    }

    @Test
    public void testInvalidPaymentTypesAreRefused() {
        assertRefused("The parameter 'name' cannot be blank", () -> paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest()));
        assertRefused("The parameter 'name' cannot be blank",
                () -> paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest().name("")));
        assertRefused("The parameter 'position' must be zero or positive", () -> paymentTypeHelper
                .createPaymentType(new PaymentTypeCreateRequest().name(Utils.randomStringGenerator("P_T", 5)).position(-1L)));

        Long paymentTypeId = createPaymentType(false);
        try {
            assertRefused("The parameter 'name' cannot be blank",
                    () -> paymentTypeHelper.updatePaymentType(paymentTypeId, new PaymentTypeUpdateRequest().name("")));
        } finally {
            paymentTypeHelper.deletePaymentType(paymentTypeId);
        }
    }

    @Test
    public void testNullRequestBodyIsRefused() {
        NullBodyPaymentTypeApi api = fineractClient().create(NullBodyPaymentTypeApi.class);
        assertRefused("The request body is mandatory", () -> FeignCalls.ok(api::createPaymentType));

        Long paymentTypeId = createPaymentType(false);
        try {
            assertRefused("The request body is mandatory", () -> FeignCalls.ok(() -> api.updatePaymentType(paymentTypeId)));
        } finally {
            paymentTypeHelper.deletePaymentType(paymentTypeId);
        }
    }

    private static void assertRefused(String message, Executable call) {
        CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class, call);
        assertEquals(400, exception.getStatus());
        assertTrue(exception.getMessage().contains(message), exception.getMessage());
    }

    private Long createPaymentType(boolean isSystemDefined) {
        return paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest().name(Utils.randomStringGenerator("P_T", 5))
                .description(Utils.randomStringGenerator("PT_Desc", 15)).isCashPayment(true).position(1L).isSystemDefined(isSystemDefined))
                .getResourceId();
    }

    /**
     * The generated {@code PaymentTypeUpdateRequest} cannot send <code>"isSystemDefined": null</code>: the mapper's
     * global {@code NON_NULL} drops it.
     */
    @Headers({ "Accept: application/json", "Content-Type: application/json" })
    interface ExplicitNullIsSystemDefinedPaymentTypeApi {

        @RequestLine("PUT /v1/paymenttypes/{paymentTypeId}")
        PaymentTypeUpdateResponse updatePaymentType(@Param("paymentTypeId") Long paymentTypeId,
                ExplicitNullIsSystemDefinedUpdateRequest request);
    }

    record ExplicitNullIsSystemDefinedUpdateRequest(String name, Long position,
            @JsonInclude(JsonInclude.Include.ALWAYS) Boolean isSystemDefined) {

        ExplicitNullIsSystemDefinedUpdateRequest(String name, Long position) {
            this(name, position, null);
        }
    }

    /** The generated client never sends the JSON value {@code null} as a request body. */
    @Headers({ "Accept: application/json", "Content-Type: application/json" })
    interface NullBodyPaymentTypeApi {

        @RequestLine("POST /v1/paymenttypes")
        @Body("null")
        PaymentTypeCreateResponse createPaymentType();

        @RequestLine("PUT /v1/paymenttypes/{paymentTypeId}")
        @Body("null")
        PaymentTypeUpdateResponse updatePaymentType(@Param("paymentTypeId") Long paymentTypeId);
    }
}
