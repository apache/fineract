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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetWorkingCapitalLoanProductsTemplateResponse;
import org.apache.fineract.client.models.PaymentAllocationOrder;
import org.apache.fineract.client.models.PostWorkingCapitalLoanProductsRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoanProductsProductIdRequest;
import org.apache.fineract.client.models.WorkingCapitalBreachRequest;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloanbreach.WorkingCapitalBreachHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class WorkingCapitalLoanProductValidationTest {

    private WorkingCapitalLoanProductHelper wclProductHelper;
    private final WorkingCapitalBreachHelper breachHelper = new WorkingCapitalBreachHelper();

    @BeforeEach
    public void setup() {
        this.wclProductHelper = new WorkingCapitalLoanProductHelper();
    }

    private static Stream<Arguments> invalidCreateRequests() {
        return Stream.of(row("missing name", () -> builder().withName(null).build(), mandatory("name")),
                row("missing currencyCode", () -> builder().withCurrencyCode(null).build(), mandatory("currencyCode")),
                row("missing digitsAfterDecimal", () -> builder().withDecimalPlace(null).build(), mandatory("digitsAfterDecimal")),
                row("negative digitsAfterDecimal", () -> builder().withDecimalPlace(-1).build(),
                        "Validation errors: [digitsAfterDecimal] The parameter `digitsAfterDecimal` must be between 0 and 6."),
                row("digitsAfterDecimal above 6", () -> builder().withDecimalPlace(7).build(),
                        "Validation errors: [digitsAfterDecimal] The parameter `digitsAfterDecimal` must be between 0 and 6."),
                row("missing inMultiplesOf", () -> builder().withCurrencyInMultiplesOf(null).build(), mandatory("inMultiplesOf")),
                row("negative inMultiplesOf", () -> builder().withCurrencyInMultiplesOf(-1).build(),
                        "Validation errors: [inMultiplesOf] The parameter `inMultiplesOf` must be zero or greater."),
                row("missing npvDayCount", () -> builder().withNpvDayCount(null).build(), mandatory("npvDayCount")),
                row("zero npvDayCount", () -> builder().withNpvDayCount(0).build(),
                        "Validation errors: [npvDayCount] The parameter `npvDayCount` must be greater than 0."),
                row("missing principal", () -> builder().withPrincipalAmountDefault(null).build(), mandatory("principal")),
                row("negative principal", () -> builder().withPrincipalAmountDefault(BigDecimal.valueOf(-100)).build(),
                        "Validation errors: [principal] The parameter `principal` must be greater than 0."),
                row("zero principal", () -> builder().withPrincipalAmountDefault(BigDecimal.ZERO).build(),
                        "Validation errors: [principal] The parameter `principal` must be greater than 0."),
                row("negative fundId", () -> builder().withFundId(-1L).build(),
                        "Validation errors: [fundId] The parameter `fundId` must be greater than 0."),
                row("negative delinquencyBucketId", () -> builder().withDelinquencyBucketId(-1L).build(),
                        "Validation errors: [delinquencyBucketId] The parameter `delinquencyBucketId` must be greater than 0."),
                row("zero breachId", () -> builder().withBreachId(0L).build(),
                        "Validation errors: [breachId] The parameter `breachId` must be greater than 0."),
                row("negative discount", () -> builder().withDiscount(BigDecimal.valueOf(-1)).build(),
                        "Validation errors: [discount] The parameter `discount` must be greater than or equal to 0."),
                row("zero minPrincipal", () -> builder().withPrincipalAmountMin(BigDecimal.ZERO).build(),
                        "Validation errors: [minPrincipal] The parameter `minPrincipal` must be greater than 0."),
                row("zero maxPrincipal", () -> builder().withPrincipalAmountMax(BigDecimal.ZERO).build(),
                        "Validation errors: [maxPrincipal] The parameter `maxPrincipal` must be greater than 0."),
                row("negative minPeriodPaymentRate", () -> builder().withMinPeriodPaymentRate(BigDecimal.valueOf(-1)).build(),
                        "Validation errors: [minPeriodPaymentRate] The parameter `minPeriodPaymentRate` must be greater than or equal to 0."),
                row("negative maxPeriodPaymentRate", () -> builder().withMaxPeriodPaymentRate(BigDecimal.valueOf(-1)).build(),
                        "Validation errors: [maxPeriodPaymentRate] The parameter `maxPeriodPaymentRate` must be greater than or equal to 0."),
                row("missing periodPaymentRate", () -> builder().withPeriodPaymentRate(null).build(), mandatory("periodPaymentRate")),
                row("negative periodPaymentRate", () -> builder().withPeriodPaymentRate(BigDecimal.valueOf(-1.0)).build(),
                        "Validation errors: [periodPaymentRate] The parameter `periodPaymentRate` must be greater than or equal to 0."),
                row("missing repaymentEvery", () -> builder().withRepaymentEvery(null).build(), mandatory("repaymentEvery")),
                row("zero repaymentEvery", () -> builder().withRepaymentEvery(0).build(),
                        "Validation errors: [repaymentEvery] The parameter `repaymentEvery` must be greater than 0."),
                row("missing repaymentFrequencyType", () -> builder().withRepaymentFrequencyType(null).build(),
                        mandatory("repaymentFrequencyType")),
                row("empty payment allocation order", () -> {
                    final PostWorkingCapitalLoanProductsRequest request = builder().build();
                    request.getPaymentAllocation().get(0).setPaymentAllocationOrder(List.of());
                    return request;
                }, "Validation errors: [id] Payment allocation order cannot be empty"), //
                row("payment allocation with one rule", () -> {
                    final PostWorkingCapitalLoanProductsRequest request = builder().build();
                    request.getPaymentAllocation().get(0).setPaymentAllocationOrder(
                            List.of(new PaymentAllocationOrder().order(1).paymentAllocationRule("DUE_PRINCIPAL")));
                    return request;
                }, "Validation errors: [id] Each provided payment allocation must contain exactly 6 allocation rules, but 1 were provided"),
                row("minPrincipal greater than maxPrincipal",
                        () -> principalRange(BigDecimal.valueOf(2000), BigDecimal.valueOf(2000), BigDecimal.valueOf(1000)),
                        "Validation errors: [minPrincipal] Failed data validation due to: must.be.less.than.or.equal.to.max.; "
                                + "[principal] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                row("principal less than minPrincipal",
                        () -> principalRange(BigDecimal.valueOf(1000), BigDecimal.valueOf(500), BigDecimal.valueOf(2000)),
                        "Validation errors: [principal] Failed data validation due to: must.be.greater.than.or.equal.to.min."),
                row("principal greater than maxPrincipal",
                        () -> principalRange(BigDecimal.valueOf(1000), BigDecimal.valueOf(3000), BigDecimal.valueOf(2000)),
                        "Validation errors: [principal] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                row("minPeriodPaymentRate greater than maxPeriodPaymentRate",
                        () -> rateRange(BigDecimal.valueOf(30), BigDecimal.valueOf(30), BigDecimal.valueOf(20)),
                        "Validation errors: [minPeriodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max.; "
                                + "[periodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                row("periodPaymentRate less than minPeriodPaymentRate",
                        () -> rateRange(BigDecimal.valueOf(10), BigDecimal.valueOf(5), BigDecimal.valueOf(25)),
                        "Validation errors: [periodPaymentRate] Failed data validation due to: must.be.greater.than.or.equal.to.min."),
                row("periodPaymentRate greater than maxPeriodPaymentRate",
                        () -> rateRange(BigDecimal.valueOf(5), BigDecimal.valueOf(30), BigDecimal.valueOf(25)),
                        "Validation errors: [periodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max."));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCreateRequests")
    public void testCreateWorkingCapitalLoanProductWithInvalidField(final String scenario,
            final Supplier<PostWorkingCapitalLoanProductsRequest> request, final String expectedMessage) {
        final PostWorkingCapitalLoanProductsRequest body = request.get();
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(body));
        assertEquals(400, exception.getStatus());
        assertNotNull(exception.getDeveloperMessage());
        assertEquals(expectedMessage, exception.getDeveloperMessage());
    }

    private static Stream<Arguments> validBoundaryCreateRequests() {
        // A zero discount and a zero min or max rate are valid. The rate must stay in its range, so it is zero too.
        return Stream.of(Arguments.of("zero discount", (Supplier<PostWorkingCapitalLoanProductsRequest>) () -> uniqueBuilder() //
                .withDiscount(BigDecimal.ZERO).build()),
                Arguments.of("zero minPeriodPaymentRate", (Supplier<PostWorkingCapitalLoanProductsRequest>) () -> uniqueBuilder() //
                        .withMinPeriodPaymentRate(BigDecimal.ZERO).withPeriodPaymentRate(BigDecimal.ZERO).build()),
                Arguments.of("zero maxPeriodPaymentRate", (Supplier<PostWorkingCapitalLoanProductsRequest>) () -> uniqueBuilder() //
                        .withMaxPeriodPaymentRate(BigDecimal.ZERO).withPeriodPaymentRate(BigDecimal.ZERO).build()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validBoundaryCreateRequests")
    public void testCreateWorkingCapitalLoanProductWithValidBoundaryValue(final String scenario,
            final Supplier<PostWorkingCapitalLoanProductsRequest> request) {
        final Long productId = wclProductHelper.createWorkingCapitalLoanProduct(request.get()).getResourceId();
        assertTrue(productId != null && productId > 0);

        wclProductHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testCreateWorkingCapitalLoanProductWithMissingShortName() {
        // Given
        final PostWorkingCapitalLoanProductsRequest request = new WorkingCapitalLoanProductTestBuilder().withShortName(null).build();
        request.setShortName(null); // Explicitly set to null

        // When & Then - Should throw CallFailedRuntimeException with status 400
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(request));
        assertEquals(400, exception.getStatus());
        assertTrue(exception.getMessage().contains("validation") || exception.getMessage().contains("required")
                || exception.getDeveloperMessage() != null);
    }

    @Test
    public void testCreateWorkingCapitalLoanProductWithInvalidAmortization() {
        // Given - Missing amortizationType (null) - API should return 400
        final PostWorkingCapitalLoanProductsRequest baseForNull = new WorkingCapitalLoanProductTestBuilder().withAmortizationType("EIR")
                .build();
        final PostWorkingCapitalLoanProductsRequest[] requestNullHolder = new PostWorkingCapitalLoanProductsRequest[1];
        try {
            final Field field = PostWorkingCapitalLoanProductsRequest.class.getDeclaredField("amortizationType");
            field.setAccessible(true);
            field.set(baseForNull, null);
            requestNullHolder[0] = baseForNull;
        } catch (final Exception e) {
            final PostWorkingCapitalLoanProductsRequest tempRequest = new PostWorkingCapitalLoanProductsRequest();
            tempRequest.setName("Test Product");
            tempRequest.setShortName("TP");
            tempRequest.setCurrencyCode("USD");
            tempRequest.setDigitsAfterDecimal(2);
            tempRequest.setInMultiplesOf(1);
            tempRequest.setNpvDayCount(360);
            tempRequest.setPrincipal(BigDecimal.valueOf(10000));
            tempRequest.setPeriodPaymentRate(BigDecimal.valueOf(1.0));
            tempRequest.setRepaymentEvery(30);
            tempRequest.setRepaymentFrequencyType(PostWorkingCapitalLoanProductsRequest.RepaymentFrequencyTypeEnum.DAYS);
            tempRequest.setLocale("en");
            tempRequest.setDateFormat("yyyy-MM-dd");
            requestNullHolder[0] = tempRequest;
        }

        final CallFailedRuntimeException exceptionNull = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(requestNullHolder[0]));
        assertEquals(400, exceptionNull.getStatus());
        assertNotNull(exceptionNull.getDeveloperMessage());
        assertEquals("Validation errors: [amortizationType] The parameter `amortizationType` is mandatory.",
                exceptionNull.getDeveloperMessage());
    }

    @Test
    public void testCreateWorkingCapitalLoanProductWithDuplicateName() {
        // Given
        final String uniqueName = "Test wcl Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName1 = Utils.uniqueRandomStringGenerator("", 8);
        final String uniqueShortName2 = Utils.uniqueRandomStringGenerator("", 8);
        final PostWorkingCapitalLoanProductsRequest request1 = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName)
                .withShortName(uniqueShortName1).build();
        final PostWorkingCapitalLoanProductsRequest request2 = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName)
                .withShortName(uniqueShortName2).build();
        final Long productId = wclProductHelper.createWorkingCapitalLoanProduct(request1).getResourceId();

        // When & Then - Duplicate name is a domain rule violation (403)
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(request2));
        assertEquals(403, exception.getStatus());
        assertNotNull(exception.getDeveloperMessage());
        assertTrue(exception.getDeveloperMessage().contains("Validation errors: [id] Working Capital Loan Product with name"));
        assertTrue(exception.getDeveloperMessage().contains("already exists"));

        wclProductHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testCreateWorkingCapitalLoanProductWithDuplicateShortName() {
        // Given
        final String uniqueName1 = "Test wcl Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueName2 = "Test wcl Product " + UUID.randomUUID().toString().substring(0, 8);
        final String shortName = Utils.uniqueRandomStringGenerator("", 8);
        final PostWorkingCapitalLoanProductsRequest request1 = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName1)
                .withShortName(shortName).build();
        final PostWorkingCapitalLoanProductsRequest request2 = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName2)
                .withShortName(shortName).build();
        final Long productId = wclProductHelper.createWorkingCapitalLoanProduct(request1).getResourceId();

        // When & Then - Duplicate shortName is a domain rule violation (403)
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(request2));
        assertEquals(403, exception.getStatus());
        assertNotNull(exception.getDeveloperMessage());
        assertTrue(exception.getDeveloperMessage().contains("Validation errors: [id] Working Capital Loan Product with short name"));
        assertTrue(exception.getDeveloperMessage().contains("already exists"));

        wclProductHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testCreateWorkingCapitalLoanProductWithDuplicateExternalId() {
        // Given
        final String uniqueName1 = "Test wcl Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueName2 = "Test wcl Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName1 = Utils.uniqueRandomStringGenerator("", 8);
        final String uniqueShortName2 = Utils.uniqueRandomStringGenerator("", 8);
        final String externalId = UUID.randomUUID().toString();
        final PostWorkingCapitalLoanProductsRequest request1 = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName1)
                .withShortName(uniqueShortName1).withExternalId(externalId).build();
        final PostWorkingCapitalLoanProductsRequest request2 = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName2)
                .withShortName(uniqueShortName2).withExternalId(externalId).build();
        final Long productId = wclProductHelper.createWorkingCapitalLoanProduct(request1).getResourceId();

        // When & Then - Duplicate externalId is a domain rule violation (403)
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(request2));
        assertEquals(403, exception.getStatus());
        assertNotNull(exception.getDeveloperMessage());
        assertTrue(exception.getDeveloperMessage().contains("Validation errors: [id] Working Capital Loan Product with external id"));
        assertTrue(exception.getDeveloperMessage().contains("already exists"));

        wclProductHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testUpdateWorkingCapitalLoanProductWithInvalidDateRange() {
        // Given
        final String uniqueName = "Test wcl Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 8);
        final PostWorkingCapitalLoanProductsRequest createRequest = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName)
                .withShortName(uniqueShortName).build();
        final Long productId = wclProductHelper.createWorkingCapitalLoanProduct(createRequest).getResourceId();

        // When - update with invalid date range (startDate > closeDate)
        final PutWorkingCapitalLoanProductsProductIdRequest updateRequest = new WorkingCapitalLoanProductTestBuilder().withName(uniqueName)
                .withShortName(uniqueShortName).buildUpdateRequest();
        updateRequest.setStartDate("2025-12-31");
        updateRequest.setCloseDate("2025-01-01");

        // Then - Invalid date range is a domain rule violation (400 or 403)
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.updateWorkingCapitalLoanProductById(productId, updateRequest));
        assertTrue(exception.getStatus() == 400);
        assertNotNull(exception.getDeveloperMessage());
        assertEquals("Validation errors: [closeDate] Failed data validation due to: must.be.after.startDate.",
                exception.getDeveloperMessage());

        wclProductHelper.deleteWorkingCapitalLoanProductById(productId);
    }

    @Test
    public void testCreateWorkingCapitalLoanProductWithNegativeBreachGraceDays() {
        // Given - breachGraceDays must be >= 0
        final GetWorkingCapitalLoanProductsTemplateResponse template = wclProductHelper.retrieveTemplate();
        Long breachId = template.getBreachOptions() != null && !template.getBreachOptions().isEmpty()
                ? template.getBreachOptions().getFirst().getId()
                : null;
        if (breachId == null) {
            final WorkingCapitalBreachRequest createBody = breachHelper.createBreachRequest(Utils.randomStringGenerator("Breach", 20), 20,
                    "DAYS", "PERCENTAGE", BigDecimal.valueOf(7.5));
            breachId = breachHelper.create(createBody);
        }
        assertNotNull(breachId);
        final PostWorkingCapitalLoanProductsRequest request = new WorkingCapitalLoanProductTestBuilder().withBreachId(breachId)
                .withBreachGraceDays(-1).build();

        // When & Then
        final CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> wclProductHelper.createWorkingCapitalLoanProduct(request));
        assertEquals(400, exception.getStatus());
        assertNotNull(exception.getDeveloperMessage());
        assertEquals("Validation errors: [breachGraceDays] The parameter `breachGraceDays` must be zero or greater.",
                exception.getDeveloperMessage());
    }

    private static Arguments row(final String scenario, final Supplier<PostWorkingCapitalLoanProductsRequest> request,
            final String expectedMessage) {
        return Arguments.of(scenario, request, expectedMessage);
    }

    private static String mandatory(final String parameter) {
        return "Validation errors: [" + parameter + "] The parameter `" + parameter + "` is mandatory.";
    }

    private static WorkingCapitalLoanProductTestBuilder builder() {
        return new WorkingCapitalLoanProductTestBuilder();
    }

    private static WorkingCapitalLoanProductTestBuilder uniqueBuilder() {
        return builder().withName("Test wcl Product " + UUID.randomUUID().toString().substring(0, 8))
                .withShortName(Utils.uniqueRandomStringGenerator("", 8));
    }

    private static PostWorkingCapitalLoanProductsRequest principalRange(final BigDecimal min, final BigDecimal principal,
            final BigDecimal max) {
        return builder().withPrincipalAmountMin(min).withPrincipalAmountDefault(principal).withPrincipalAmountMax(max).build();
    }

    private static PostWorkingCapitalLoanProductsRequest rateRange(final BigDecimal min, final BigDecimal rate, final BigDecimal max) {
        return builder().withMinPeriodPaymentRate(min).withPeriodPaymentRate(rate).withMaxPeriodPaymentRate(max).build();
    }
}
