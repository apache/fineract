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
package org.apache.fineract.test.stepdef.common;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PaymentTypeCreateRequest;
import org.apache.fineract.client.models.PaymentTypeData;
import org.apache.fineract.client.models.PaymentTypeUpdateRequest;

@RequiredArgsConstructor
public class PaymentTypeStepDef {

    private static final String BLANK_NAME = "org.apache.fineract.portfolio.paymenttype.name.not-blank";
    private static final String NEGATIVE_POSITION = "org.apache.fineract.portfolio.paymenttype.position.positive-or-zero";

    private final FineractFeignClient fineractClient;

    private String name;
    private Long paymentTypeId;

    @When("Admin creates a payment type with only a name")
    public void createPaymentTypeWithOnlyAName() {
        name = uniqueName();
        paymentTypeId = ok(() -> fineractClient.paymentType().createPaymentType(new PaymentTypeCreateRequest().name(name))).getResourceId();
    }

    @Then("The payment type has position {long} and is not system defined")
    public void verifyPaymentTypeDefaults(long position) {
        PaymentTypeData paymentType = retrievePaymentType();
        assertThat(paymentType.getPosition()).isEqualTo(position);
        assertThat(paymentType.getIsSystemDefined()).isFalse();
    }

    @Then("Creating a payment type with name {string} is refused because the name is blank")
    public void createWithBlankNameIsRefused(String blankName) {
        assertRefused(BLANK_NAME, () -> fineractClient.paymentType().createPaymentType(new PaymentTypeCreateRequest().name(blankName)));
    }

    @Then("Creating a payment type with position {long} is refused because the position is negative")
    public void createWithNegativePositionIsRefused(long position) {
        assertRefused(NEGATIVE_POSITION,
                () -> fineractClient.paymentType().createPaymentType(new PaymentTypeCreateRequest().name(uniqueName()).position(position)));
    }

    @Then("Updating the payment type with name {string} is refused because the name is blank")
    public void updateWithBlankNameIsRefused(String blankName) {
        assertRefused(BLANK_NAME,
                () -> fineractClient.paymentType().updatePaymentType(paymentTypeId, new PaymentTypeUpdateRequest().name(blankName)));
    }

    @Then("Updating the payment type with position {long} is refused because the position is negative")
    public void updateWithNegativePositionIsRefused(long position) {
        assertRefused(NEGATIVE_POSITION, () -> fineractClient.paymentType().updatePaymentType(paymentTypeId,
                new PaymentTypeUpdateRequest().name(name).position(position)));
    }

    @Then("The payment type still has its name and position {long}")
    public void verifyPaymentTypeIsUnchanged(long position) {
        PaymentTypeData paymentType = retrievePaymentType();
        assertThat(paymentType.getName()).isEqualTo(name);
        assertThat(paymentType.getPosition()).isEqualTo(position);
    }

    @After("@PaymentTypeFeature")
    public void deleteCreatedPaymentType() {
        if (paymentTypeId != null) {
            ok(() -> fineractClient.paymentType().deleteCodePaymentType(paymentTypeId));
        }
    }

    private PaymentTypeData retrievePaymentType() {
        return ok(() -> fineractClient.paymentType().retrieveOnePaymentType(paymentTypeId));
    }

    private static void assertRefused(String errorCode, Supplier<?> call) {
        CallFailedRuntimeException failure = fail(call);
        assertThat(failure.getStatus()).isEqualTo(400);
        assertThat(failure.getResponseBody()).contains("\"userMessageGlobalisationCode\":\"" + errorCode + "\"");
    }

    private static String uniqueName() {
        return "Payment type " + UUID.randomUUID();
    }
}
