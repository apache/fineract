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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostPaymentAllocationRule;
import org.apache.fineract.client.models.PostWorkingCapitalLoansRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoansLoanIdRequest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignDelinquencyHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanApplicationTestBuilder;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanbreach.WorkingCapitalBreachHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class WorkingCapitalLoanApplicationValidationTest {

    private static final FeignDelinquencyHelper DELINQUENCY_HELPER = new FeignDelinquencyHelper(
            FineractFeignClientHelper.getFineractFeignClient());
    private static Long delinquencyBucketId;
    private static Long breachId;

    private final FeignClientHelper clientHelper = new FeignClientHelper(FineractFeignClientHelper.getFineractFeignClient());
    private final WorkingCapitalLoanHelper applicationHelper = new WorkingCapitalLoanHelper();
    private final WorkingCapitalLoanProductHelper productHelper = new WorkingCapitalLoanProductHelper();
    private final WorkingCapitalBreachHelper breachHelper = new WorkingCapitalBreachHelper();

    @BeforeAll
    static void initSharedFixtures() {
        delinquencyBucketId = DELINQUENCY_HELPER.createDefaultWorkingCapitalBucket();
        final WorkingCapitalBreachHelper helper = new WorkingCapitalBreachHelper();
        breachId = helper.create(
                helper.createBreachRequest(Utils.randomStringGenerator("Breach", 20), 30, "DAYS", "PERCENTAGE", BigDecimal.valueOf(10)));
    }

    @Test
    public void testSubmitWithMissingClientId() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = buildSubmitRequestWithoutField(new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).buildSubmitRequest(), "clientId");

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("Validation errors: [clientId] The parameter `clientId` is mandatory."));
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithMissingProductId() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = buildSubmitRequestWithoutField(new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).buildSubmitRequest(), "productId");

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [productId] The parameter `productId` is mandatory.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithMissingPrincipal() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = buildSubmitRequestWithoutField(new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).buildSubmitRequest(), "principalAmount");

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] The parameter `principalAmount` is mandatory.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithMissingPeriodPaymentRate() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = buildSubmitRequestWithoutField(new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).buildSubmitRequest(), "periodPaymentRate");

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] The parameter `periodPaymentRate` is mandatory.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithMissingtotalPaymentVolume() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = buildSubmitRequestWithoutField(new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).buildSubmitRequest(), "totalPaymentVolume");

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [totalPaymentVolume] The parameter `totalPaymentVolume` is mandatory.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithMissingExpectedDisbursementDate() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = buildSubmitRequestWithoutField(new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).buildSubmitRequest(), "expectedDisbursementDate");

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [expectedDisbursementDate] The parameter `expectedDisbursementDate` is mandatory.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithInvalidBreachStartType() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final PostWorkingCapitalLoansRequest request = new WorkingCapitalLoanApplicationTestBuilder().withClientId(clientId)
                .withProductId(productId).withPrincipal(BigDecimal.valueOf(5000))
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT)
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)).withBreachStartType("FOO").buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(request);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("invalid.breach.start.type"),
                "Expected invalid.breach.start.type error: " + ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithNegativePrincipal() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(-100)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] The parameter `principalAmount` must be greater than 0.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithZeroPrincipal() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.ZERO) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] The parameter `principalAmount` must be greater than 0.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithNegativePeriodPaymentRate() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(BigDecimal.valueOf(-1)) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] The parameter `periodPaymentRate` must be greater than or equal to 0.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithNegativeDiscount() {
        final Long productId = createProductWithDiscountAllowed();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDiscount(BigDecimal.valueOf(-1)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("discount") && ex.getDeveloperMessage().contains("must be greater than or equal to 0"),
                "Expected discount >= 0 error: " + ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithInvalidFundId() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withFundId(-1L) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [fundId] The parameter `fundId` must be greater than 0.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithInvalidDelinquencyBucketId() {
        final Long productId = createProductWithDelinquencyBucketOverride();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDelinquencyBucketId(-1L) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [delinquencyBucketId] The parameter `delinquencyBucketId` must be greater than 0.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithNonExistingDelinquencyBucketId() {
        final Long productId = createProductWithDelinquencyBucketOverride();
        final long nonExistingBucketId = Integer.MAX_VALUE;
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDelinquencyBucketId(nonExistingBucketId) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getResponseBody());
        assertTrue(ex.getResponseBody().contains("error.msg.delinquency.bucket.not.found"));
        assertTrue(ex.getResponseBody().contains("Delinquency bucket with id `" + nonExistingBucketId + "` is not found."));
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithInvalidBreachId() {
        final Long productId = createProductWithBreachOverride();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withBreachId(0L) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [breachId] The parameter `breachId` must be greater than 0.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithNonExistingBreachId() {
        final Long productId = createProductWithBreachOverride();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withBreachId(Long.MAX_VALUE) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("Working Capital Breach with id"));
        assertTrue(ex.getDeveloperMessage().contains("was not found"));
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    /**
     * Ids are longs: one beyond the int range must reach the bucket lookup instead of failing int parsing with a 500.
     */
    @Test
    public void testSubmitWithDelinquencyBucketIdBeyondIntRange() {
        final Long productId = createProductWithDelinquencyBucketOverride();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDelinquencyBucketId(Long.MAX_VALUE) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getResponseBody());
        assertTrue(ex.getResponseBody().contains("error.msg.delinquency.bucket.not.found"));
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithSubmittedOnNoteExceedingLength() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final String longNote = "a".repeat(501);
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withSubmittedOnNote(longNote) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [submittedOnNote] The parameter `submittedOnNote` exceeds max length of 500.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithPrincipalBelowProductMin() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(500)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(550)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] Failed data validation due to: must.be.greater.than.or.equal.to.min.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithPrincipalAboveProductMax() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(25000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(27500)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] Failed data validation due to: must.be.less.than.or.equal.to.max.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithPeriodPaymentRateBelowProductMin() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(BigDecimal.valueOf(2)) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5100)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] Failed data validation due to: must.be.greater.than.or.equal.to.min.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithPeriodPaymentRateAboveProductMax() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(BigDecimal.valueOf(30)) //
                .withTotalPaymentVolume(BigDecimal.valueOf(6500)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max.",
                ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    /**
     * When product has overridable attribute set to false, submitting a loan with that attribute must be rejected
     * (cannot override product value).
     */
    @Test
    public void testSubmitWithOverrideNotAllowedByProduct() {
        final Long productId = createProductWithOverridableFalseForDiscountDefault();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDiscount(BigDecimal.ONE) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("override.not.allowed.by.product"),
                "Expected override.not.allowed.by.product in: " + ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("discount"), "Expected discount in: " + ex.getDeveloperMessage());

        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    /**
     * Product created without allowAttributeOverrides (all default to false). Discount override should be rejected.
     */
    @Test
    public void testSubmitWithDiscountOverrideWhenProductHasNoOverridesConfigured() {
        final Long productId = createProductWithoutOverrides();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDiscount(BigDecimal.ONE) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("override.not.allowed.by.product"),
                "Expected override.not.allowed.by.product in: " + ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("discount"), "Expected discount in: " + ex.getDeveloperMessage());

        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithOverrideNotAllowedByProductForBreach() {
        final Long productId = createProduct();
        final Long clientId = createClient();

        final Long loanBreachId = breachHelper.create(breachHelper.createBreachRequest(Utils.randomStringGenerator("Breach", 20), 30,
                "DAYS", "PERCENTAGE", BigDecimal.valueOf(10)));

        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withBreachId(loanBreachId) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("override.not.allowed.by.product"),
                "Expected override.not.allowed.by.product in: " + ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("breachId"), "Expected breachId in: " + ex.getDeveloperMessage());

        productHelper.deleteWorkingCapitalLoanProductById(productId);
        breachHelper.delete(loanBreachId);
    }

    @Test
    public void testSubmitWithGraceDaysAndStartTypesNotAllowedByProduct() {
        final Long productId = createProductWithoutOverrides();
        final Long clientId = createClient();

        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDelinquencyGraceDays(5) //
                .withDelinquencyStartType("DISBURSEMENT") //
                .withBreachGraceDays(3) //
                .withBreachStartType("LOAN_CREATION") //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("override.not.allowed.by.product"),
                "Expected override.not.allowed.by.product in: " + ex.getDeveloperMessage());
        for (final String parameter : List.of("delinquencyGraceDays", "delinquencyStartType", "breachGraceDays", "breachStartType")) {
            assertTrue(ex.getDeveloperMessage().contains(parameter), "Expected " + parameter + " in: " + ex.getDeveloperMessage());
        }

        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithDelinquencyGraceDaysNotAllowedWhileBreachOverrideIsAllowed() {
        final Long productId = createProductWithBreachOverride();
        final Long clientId = createClient();

        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDelinquencyGraceDays(5) //
                .withBreachGraceDays(3) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("delinquencyGraceDays"),
                "Expected delinquencyGraceDays in: " + ex.getDeveloperMessage());
        assertFalse(ex.getDeveloperMessage().contains("breachGraceDays"),
                "breachGraceDays is overridable on this product: " + ex.getDeveloperMessage());

        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithDuplicateAccountNo() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final String accountNo = "wcl-acc-" + UUID.randomUUID().toString().substring(0, 8);
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withAccountNo(accountNo) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withAccountNo(accountNo) //
                .withPrincipal(BigDecimal.valueOf(6000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(6600)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] Loan with account number is already registered.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithDuplicateExternalId() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final String externalId = "wcl-ext-" + UUID.randomUUID().toString().substring(0, 8);
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withExternalId(externalId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withExternalId(externalId) //
                .withPrincipal(BigDecimal.valueOf(6000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(6600)) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] Loan with externalId is already registered.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testSubmitWithSubmittedOnDateAfterExpectedDisbursementDate() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final LocalDate submittedOn = LocalDate.now(ZoneId.systemDefault()).plusDays(14);
        final LocalDate expectedDisbursement = LocalDate.now(ZoneId.systemDefault()).plusDays(7);
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withSubmittedOnDate(submittedOn) //
                .withExpectedDisbursementDate(expectedDisbursement) //
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = applicationHelper.runSubmitExpectingFailure(json);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] The date on which a loan is submitted cannot be in the future.", ex.getDeveloperMessage());
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @ParameterizedTest
    @ValueSource(strings = { "DOWN_PAYMENT", "INTEREST_REFUND", "MERCHANT_ISSUED_REFUND", "default" })
    public void testSubmitAndModifyWithUnsupportedPaymentAllocationTransactionType(final String transactionType) {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final WorkingCapitalLoanApplicationTestBuilder builder = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withPaymentAllocationTypes(
                        List.of("DUE_PENALTY", "DUE_FEE", "DUE_PRINCIPAL", "IN_ADVANCE_PRINCIPAL", "IN_ADVANCE_FEE", "IN_ADVANCE_PENALTY"));
        final PostWorkingCapitalLoansRequest submitRequest = builder.buildSubmitRequest();
        final PostPaymentAllocationRule defaultRule = submitRequest.getPaymentAllocation().getFirst();
        final List<PostPaymentAllocationRule> rules = List.of(defaultRule, new PostPaymentAllocationRule().transactionType(transactionType)
                .paymentAllocationOrder(defaultRule.getPaymentAllocationOrder()));

        final CallFailedRuntimeException submitError = applicationHelper.runSubmitExpectingFailure(submitRequest.paymentAllocation(rules));
        assertEquals(400, submitError.getStatus());
        assertTrue(submitError.getResponseBody().contains("wc-payment-allocation.with.not.valid.transaction.type"));

        final Long loanId = applicationHelper.submit(builder.buildSubmitRequest());
        final CallFailedRuntimeException modifyError = applicationHelper.runModifyExpectingFailure(loanId,
                new PutWorkingCapitalLoansLoanIdRequest().paymentAllocation(rules));
        assertEquals(400, modifyError.getStatus());
        assertTrue(modifyError.getResponseBody().contains("wc-payment-allocation.with.not.valid.transaction.type"));

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithEmptyJson() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId,
                new PutWorkingCapitalLoansLoanIdRequest());
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] No parameters passed for update.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithInvalidDateRange() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder() //
                .withSubmittedOnDate(LocalDate.now(ZoneId.systemDefault()).plusDays(14)) //
                .withExpectedDisbursementDate(LocalDate.now(ZoneId.systemDefault()).plusDays(7)) //
                .buildModifyRequest();

        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] The date on which a loan is submitted cannot be in the future.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    // ---------- Modify validation: min/max and invalid values ----------

    @Test
    public void testModifyWithPrincipalBelowProductMin() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(500)).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] Failed data validation due to: must.be.greater.than.or.equal.to.min.",
                ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithPrincipalAboveProductMax() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(25000)).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] Failed data validation due to: must.be.less.than.or.equal.to.max.",
                ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithPeriodPaymentRateBelowProductMin() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withPeriodPaymentRate(BigDecimal.valueOf(2))
                .buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] Failed data validation due to: must.be.greater.than.or.equal.to.min.",
                ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithPeriodPaymentRateAboveProductMax() {
        final Long productId = createProductWithMinMax(1000, 20000,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT,
                WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT);
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withPeriodPaymentRate(BigDecimal.valueOf(30))
                .buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max.",
                ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithNegativePrincipal() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(-100)).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [principalAmount] The parameter `principalAmount` must be greater than 0.",
                ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithNegativePeriodPaymentRate() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withPeriodPaymentRate(BigDecimal.valueOf(-1))
                .buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [periodPaymentRate] The parameter `periodPaymentRate` must be greater than or equal to 0.",
                ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithNegativeDiscount() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withDiscount(BigDecimal.valueOf(-1)).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage()
                .contains("Validation errors: [discount] The parameter `discount` must be greater than or equal to 0."));

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    /**
     * Modify with submittedOnNote exceeding 500 chars must be rejected (same as standard Loan).
     */
    @Test
    public void testModifyWithSubmittedOnNoteExceedingLength() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final String longNote = "a".repeat(501);
        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder() //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withSubmittedOnNote(longNote) //
                .buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("submittedOnNote") && ex.getDeveloperMessage().contains("exceeds max length of 500"),
                "Expected submittedOnNote length error: " + ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithInvalidFundId() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withFundId(-1L).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [fundId] The parameter `fundId` must be greater than 0.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithDuplicateExternalId() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final String externalId1 = "wcl-me1-" + UUID.randomUUID().toString().substring(0, 8);
        final String externalId2 = "wcl-me2-" + UUID.randomUUID().toString().substring(0, 8);
        final Long loanId1 = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withExternalId(externalId1) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());
        final Long loanId2 = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withExternalId(externalId2) //
                .withPrincipal(BigDecimal.valueOf(6000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(6600)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withExternalId(externalId1).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId2, modifyJson);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] Loan with externalId is already registered.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId1);
        applicationHelper.deleteById(loanId2);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithBlankAccountNo() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withAccountNo("").buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [accountNo] The parameter `accountNo` is mandatory.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyWithDuplicateAccountNo() {
        final Long productId = createProduct();
        final Long clientId = createClient();
        final String accountNo1 = "wcl-mda-" + UUID.randomUUID().toString().substring(0, 8);
        final String accountNo2 = "wcl-mdb-" + UUID.randomUUID().toString().substring(0, 8);
        final Long loanId1 = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withAccountNo(accountNo1) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .buildSubmitRequest());
        final Long loanId2 = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withAccountNo(accountNo2) //
                .withPrincipal(BigDecimal.valueOf(6000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(6600)) //
                .buildSubmitRequest());

        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withAccountNo(accountNo1).buildModifyRequest();
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(loanId2, modifyJson);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [id] Loan with account number is already registered.", ex.getDeveloperMessage());

        applicationHelper.deleteById(loanId1);
        applicationHelper.deleteById(loanId2);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testModifyNonExistentLoan() {
        final long nonExistentLoanId = 999_999_999L;
        final CallFailedRuntimeException ex = applicationHelper.runModifyExpectingFailure(nonExistentLoanId,
                new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(1000)).buildModifyRequest());
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        final String msg = ex.getDeveloperMessage().toLowerCase(Locale.ROOT);
        assertTrue(msg.contains("not found") || msg.contains("not available") || msg.contains("resource not found")
                || msg.contains("does not exist"), "Expected message to indicate resource not found: " + ex.getDeveloperMessage());
    }

    // ---------- Delete / Retrieve non-existent resource ----------

    @Test
    public void testDeleteByNonExistentId() {
        final long nonExistentLoanId = 999_999_999L;
        final CallFailedRuntimeException ex = assertThrows(CallFailedRuntimeException.class,
                () -> applicationHelper.deleteById(nonExistentLoanId));
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
    }

    @Test
    public void testDeleteByNonExistentExternalId() {
        final String nonExistentExternalId = "non-existent-ext-" + UUID.randomUUID();
        final CallFailedRuntimeException ex = assertThrows(CallFailedRuntimeException.class,
                () -> applicationHelper.deleteByExternalId(nonExistentExternalId));
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
    }

    @Test
    public void testRetrieveByNonExistentId() {
        final long nonExistentLoanId = 999_999_999L;
        final CallFailedRuntimeException ex = assertThrows(CallFailedRuntimeException.class,
                () -> applicationHelper.retrieveById(nonExistentLoanId));
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
    }

    @Test
    public void testSubmitWithValidZeroDiscount() {
        final Long productId = createProductWithDiscountAllowed();
        final Long clientId = createClient();
        final var json = new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500)) //
                .withDiscount(BigDecimal.ZERO) //
                .buildSubmitRequest();

        final Long loanId = applicationHelper.submit(json);

        assertNotNull(loanId);
        assertTrue(loanId > 0);
        applicationHelper.deleteById(loanId);
        productHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    private PostWorkingCapitalLoansRequest buildSubmitRequestWithoutField(final PostWorkingCapitalLoansRequest request,
            final String fieldToOmit) {
        switch (fieldToOmit) {
            case "clientId" -> request.clientId(null);
            case "productId" -> request.productId(null);
            case "principalAmount" -> request.principalAmount(null);
            case "periodPaymentRate" -> request.periodPaymentRate(null);
            case "totalPaymentVolume" -> request.totalPaymentVolume(null);
            case "expectedDisbursementDate" -> request.expectedDisbursementDate(null);
            default -> throw new IllegalArgumentException("Unsupported field: " + fieldToOmit);
        }
        return request;
    }

    private Long createProduct() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper
                .createWorkingCapitalLoanProduct(
                        new WorkingCapitalLoanProductTestBuilder().withName(uniqueName).withShortName(uniqueShortName).build())
                .getResourceId();
    }

    private Long createProductWithMinMax(final int minPrincipal, final int maxPrincipal, final BigDecimal minRate,
            final BigDecimal maxRate) {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .withPrincipalAmountMin(BigDecimal.valueOf(minPrincipal)) //
                .withPrincipalAmountMax(BigDecimal.valueOf(maxPrincipal)) //
                .withPrincipalAmountDefault(BigDecimal.valueOf((minPrincipal + maxPrincipal) / 2)) //
                .withMinPeriodPaymentRate(minRate) //
                .withMaxPeriodPaymentRate(maxRate) //
                .withPeriodPaymentRate(minRate) //
                .build()) //
                .getResourceId();
    }

    private Long createProductWithDelinquencyBucketOverride() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .withDelinquencyBucketId(delinquencyBucketId) //
                .withAllowAttributeOverrides(Map.of("delinquencyBucketClassification", true)) //
                .build()) //
                .getResourceId();
    }

    private Long createProductWithDiscountAllowed() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .withAllowAttributeOverrides(Map.of("discountDefault", Boolean.TRUE)) //
                .build()) //
                .getResourceId();
    }

    private Long createProductWithOverridableFalseForDiscountDefault() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .withAllowAttributeOverrides(Map.of("discountDefault", false)) //
                .build()) //
                .getResourceId();
    }

    private Long createProductWithBreachOverride() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .withBreachId(breachId) //
                .withAllowAttributeOverrides(Map.of("breach", true)) //
                .build()) //
                .getResourceId();
    }

    private Long createProductWithoutOverrides() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 4);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .build()) //
                .getResourceId();
    }

    private Long createClient() {
        return clientHelper.createClient(ClientRequestBuilders.defaultClient()).getClientId();
    }
}
