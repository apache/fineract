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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The class has no loan lifecycle extension. All rejected requests use the shared client, products and submitted loans
 * below. A rejected request does not change a loan, so the tests can share them.
 */
public class WorkingCapitalLoanApplicationValidationTest {

    private static final FeignDelinquencyHelper DELINQUENCY_HELPER = new FeignDelinquencyHelper(
            FineractFeignClientHelper.getFineractFeignClient());
    private static final FeignClientHelper CLIENT_HELPER = new FeignClientHelper(FineractFeignClientHelper.getFineractFeignClient());
    private static final WorkingCapitalLoanHelper APPLICATION_HELPER = new WorkingCapitalLoanHelper();
    private static final WorkingCapitalLoanProductHelper PRODUCT_HELPER = new WorkingCapitalLoanProductHelper();
    private static final BigDecimal DEFAULT_RATE = WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT;

    private static Long delinquencyBucketId;
    private static Long breachId;
    private static Long clientId;
    private static Long productId;
    private static Long minMaxProductId;
    private static Long discountAllowedProductId;
    private static Long discountNotOverridableProductId;
    private static Long delinquencyBucketOverrideProductId;
    private static Long breachOverrideProductId;
    private static String sharedAccountNo;
    private static String sharedExternalId;
    private static Long submittedLoanId;
    private static Long minMaxLoanId;

    @BeforeAll
    static void initSharedFixtures() {
        delinquencyBucketId = DELINQUENCY_HELPER.createDefaultWorkingCapitalBucket();
        final WorkingCapitalBreachHelper helper = new WorkingCapitalBreachHelper();
        breachId = helper.create(
                helper.createBreachRequest(Utils.randomStringGenerator("Breach", 20), 30, "DAYS", "PERCENTAGE", BigDecimal.valueOf(10)));

        clientId = CLIENT_HELPER.createClient(ClientRequestBuilders.defaultClient()).getClientId();
        productId = createProduct(productBuilder());
        minMaxProductId = createProduct(productBuilder() //
                .withPrincipalAmountMin(BigDecimal.valueOf(1000)) //
                .withPrincipalAmountMax(BigDecimal.valueOf(20000)) //
                .withPrincipalAmountDefault(BigDecimal.valueOf(10500)) //
                .withMinPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT) //
                .withMaxPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT));
        discountAllowedProductId = createProduct(productBuilder().withAllowAttributeOverrides(Map.of("discountDefault", Boolean.TRUE)));
        discountNotOverridableProductId = createProduct(productBuilder().withAllowAttributeOverrides(Map.of("discountDefault", false)));
        delinquencyBucketOverrideProductId = createProduct(productBuilder().withDelinquencyBucketId(delinquencyBucketId)
                .withAllowAttributeOverrides(Map.of("delinquencyBucketClassification", true)));
        breachOverrideProductId = createProduct(
                productBuilder().withBreachId(breachId).withAllowAttributeOverrides(Map.of("breach", true)));

        sharedAccountNo = "wcl-acc-" + UUID.randomUUID().toString().substring(0, 8);
        sharedExternalId = "wcl-ext-" + UUID.randomUUID().toString().substring(0, 8);
        submittedLoanId = APPLICATION_HELPER
                .submit(submitBuilder(productId).withAccountNo(sharedAccountNo).withExternalId(sharedExternalId).buildSubmitRequest());
        minMaxLoanId = APPLICATION_HELPER.submit(submitBuilder(minMaxProductId).buildSubmitRequest());
    }

    @AfterAll
    static void cleanupSharedFixtures() {
        APPLICATION_HELPER.deleteById(submittedLoanId);
        APPLICATION_HELPER.deleteById(minMaxLoanId);
        for (final Long id : List.of(productId, minMaxProductId, discountAllowedProductId, discountNotOverridableProductId,
                delinquencyBucketOverrideProductId, breachOverrideProductId)) {
            PRODUCT_HELPER.deleteWorkingCapitalLoanProductById(id);
        }
    }

    @Test
    public void testSubmitWithMissingClientId() {
        final var json = buildSubmitRequestWithoutField(submitBuilder(productId).buildSubmitRequest(), "clientId");

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("Validation errors: [clientId] The parameter `clientId` is mandatory."));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = { "productId", "principalAmount", "periodPaymentRate", "totalPaymentVolume", "expectedDisbursementDate" })
    public void testSubmitWithMissingMandatoryField(final String field) {
        final var json = buildSubmitRequestWithoutField(submitBuilder(productId).buildSubmitRequest(), field);

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals("Validation errors: [" + field + "] The parameter `" + field + "` is mandatory.", ex.getDeveloperMessage());
    }

    @Test
    public void testSubmitWithInvalidBreachStartType() {
        final PostWorkingCapitalLoansRequest request = submitBuilder(productId).withBreachStartType("FOO").buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(request);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("invalid.breach.start.type"),
                "Expected invalid.breach.start.type error: " + ex.getDeveloperMessage());
    }

    private static Stream<Arguments> invalidSubmitRequests() {
        return Stream.of(
                submitRow("negative principal", () -> productId, b -> b.withPrincipal(BigDecimal.valueOf(-100)), 400,
                        "Validation errors: [principalAmount] The parameter `principalAmount` must be greater than 0."),
                submitRow("zero principal", () -> productId, b -> b.withPrincipal(BigDecimal.ZERO), 400,
                        "Validation errors: [principalAmount] The parameter `principalAmount` must be greater than 0."),
                submitRow("negative period payment rate", () -> productId, b -> b.withPeriodPaymentRate(BigDecimal.valueOf(-1)), 400,
                        "Validation errors: [periodPaymentRate] The parameter `periodPaymentRate` must be greater than or equal to 0."),
                submitRow("negative fund id", () -> productId, b -> b.withFundId(-1L), 400,
                        "Validation errors: [fundId] The parameter `fundId` must be greater than 0."),
                submitRow("negative delinquency bucket id", () -> delinquencyBucketOverrideProductId, b -> b.withDelinquencyBucketId(-1L),
                        400, "Validation errors: [delinquencyBucketId] The parameter `delinquencyBucketId` must be greater than 0."),
                submitRow("zero breach id", () -> breachOverrideProductId, b -> b.withBreachId(0L), 400,
                        "Validation errors: [breachId] The parameter `breachId` must be greater than 0."),
                submitRow("submitted on note longer than 500", () -> productId, b -> b.withSubmittedOnNote("a".repeat(501)), 400,
                        "Validation errors: [submittedOnNote] The parameter `submittedOnNote` exceeds max length of 500."),
                submitRow("principal below product min", () -> minMaxProductId,
                        b -> b.withPrincipal(BigDecimal.valueOf(500)).withTotalPaymentVolume(BigDecimal.valueOf(550)), 400,
                        "Validation errors: [principalAmount] Failed data validation due to: must.be.greater.than.or.equal.to.min."),
                submitRow("principal above product max", () -> minMaxProductId,
                        b -> b.withPrincipal(BigDecimal.valueOf(25000)).withTotalPaymentVolume(BigDecimal.valueOf(27500)), 400,
                        "Validation errors: [principalAmount] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                submitRow("period payment rate below product min", () -> minMaxProductId,
                        b -> b.withPeriodPaymentRate(BigDecimal.valueOf(2)).withTotalPaymentVolume(BigDecimal.valueOf(5100)), 400,
                        "Validation errors: [periodPaymentRate] Failed data validation due to: must.be.greater.than.or.equal.to.min."),
                submitRow("period payment rate above product max", () -> minMaxProductId,
                        b -> b.withPeriodPaymentRate(BigDecimal.valueOf(30)).withTotalPaymentVolume(BigDecimal.valueOf(6500)), 400,
                        "Validation errors: [periodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                submitRow("duplicate account number", () -> productId,
                        b -> b.withAccountNo(sharedAccountNo).withPrincipal(BigDecimal.valueOf(6000))
                                .withTotalPaymentVolume(BigDecimal.valueOf(6600)),
                        403, "Validation errors: [id] Loan with account number is already registered."),
                submitRow("duplicate external id", () -> productId,
                        b -> b.withExternalId(sharedExternalId).withPrincipal(BigDecimal.valueOf(6000))
                                .withTotalPaymentVolume(BigDecimal.valueOf(6600)),
                        403, "Validation errors: [id] Loan with externalId is already registered."),
                submitRow("submitted on date after expected disbursement date", () -> productId,
                        b -> b.withSubmittedOnDate(Utils.getLocalDateOfTenant().plusDays(14))
                                .withExpectedDisbursementDate(Utils.getLocalDateOfTenant().plusDays(7)),
                        403, "Validation errors: [id] The date on which a loan is submitted cannot be in the future."));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSubmitRequests")
    public void testSubmitWithInvalidValue(final String scenario, final Supplier<Long> product,
            final UnaryOperator<WorkingCapitalLoanApplicationTestBuilder> change, final int expectedStatus, final String expectedMessage) {
        final var json = change.apply(submitBuilder(product.get())).buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(expectedStatus, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals(expectedMessage, ex.getDeveloperMessage());
    }

    @Test
    public void testSubmitWithNegativeDiscount() {
        final var json = submitBuilder(discountAllowedProductId).withDiscount(BigDecimal.valueOf(-1)).buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("discount") && ex.getDeveloperMessage().contains("must be greater than or equal to 0"),
                "Expected discount >= 0 error: " + ex.getDeveloperMessage());
    }

    @Test
    public void testSubmitWithNonExistingDelinquencyBucketId() {
        final long nonExistingBucketId = Integer.MAX_VALUE;
        final var json = submitBuilder(delinquencyBucketOverrideProductId).withDelinquencyBucketId(nonExistingBucketId)
                .buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getResponseBody());
        assertTrue(ex.getResponseBody().contains("error.msg.delinquency.bucket.not.found"));
        assertTrue(ex.getResponseBody().contains("Delinquency bucket with id `" + nonExistingBucketId + "` is not found."));
    }

    @Test
    public void testSubmitWithNonExistingBreachId() {
        final var json = submitBuilder(breachOverrideProductId).withBreachId(Long.MAX_VALUE).buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(403, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("Working Capital Breach with id"));
        assertTrue(ex.getDeveloperMessage().contains("was not found"));
    }

    /**
     * Ids are longs: one beyond the int range must reach the bucket lookup instead of failing int parsing with a 500.
     */
    @Test
    public void testSubmitWithDelinquencyBucketIdBeyondIntRange() {
        final var json = submitBuilder(delinquencyBucketOverrideProductId).withDelinquencyBucketId(Long.MAX_VALUE).buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getResponseBody());
        assertTrue(ex.getResponseBody().contains("error.msg.delinquency.bucket.not.found"));
    }

    private static Stream<Arguments> overridesNotAllowedByProduct() {
        return Stream.of(
                overrideRow("discount when the product sets discount not overridable", () -> discountNotOverridableProductId,
                        b -> b.withDiscount(BigDecimal.ONE), List.of("discount")),
                overrideRow("discount when the product has no overrides", () -> productId, b -> b.withDiscount(BigDecimal.ONE),
                        List.of("discount")),
                overrideRow("breach when the product has no overrides", () -> productId, b -> b.withBreachId(breachId),
                        List.of("breachId")),
                overrideRow("grace days and start types when the product has no overrides", () -> productId,
                        b -> b.withDelinquencyGraceDays(5).withDelinquencyStartType("DISBURSEMENT").withBreachGraceDays(3)
                                .withBreachStartType("LOAN_CREATION"),
                        List.of("delinquencyGraceDays", "delinquencyStartType", "breachGraceDays", "breachStartType")));
    }

    /**
     * A loan cannot override a product attribute that the product does not allow to override.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("overridesNotAllowedByProduct")
    public void testSubmitWithOverrideNotAllowedByProduct(final String scenario, final Supplier<Long> product,
            final UnaryOperator<WorkingCapitalLoanApplicationTestBuilder> change, final List<String> expectedParameters) {
        final var json = change.apply(submitBuilder(product.get())).buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("override.not.allowed.by.product"),
                "Expected override.not.allowed.by.product in: " + ex.getDeveloperMessage());
        for (final String parameter : expectedParameters) {
            assertTrue(ex.getDeveloperMessage().contains(parameter), "Expected " + parameter + " in: " + ex.getDeveloperMessage());
        }
    }

    @Test
    public void testSubmitWithDelinquencyGraceDaysNotAllowedWhileBreachOverrideIsAllowed() {
        final var json = submitBuilder(breachOverrideProductId).withDelinquencyGraceDays(5).withBreachGraceDays(3).buildSubmitRequest();

        final CallFailedRuntimeException ex = APPLICATION_HELPER.runSubmitExpectingFailure(json);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("delinquencyGraceDays"),
                "Expected delinquencyGraceDays in: " + ex.getDeveloperMessage());
        assertFalse(ex.getDeveloperMessage().contains("breachGraceDays"),
                "breachGraceDays is overridable on this product: " + ex.getDeveloperMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = { "DOWN_PAYMENT", "INTEREST_REFUND", "MERCHANT_ISSUED_REFUND", "default" })
    public void testSubmitAndModifyWithUnsupportedPaymentAllocationTransactionType(final String transactionType) {
        final PostWorkingCapitalLoansRequest submitRequest = submitBuilder(productId)
                .withPaymentAllocationTypes(
                        List.of("DUE_PENALTY", "DUE_FEE", "DUE_PRINCIPAL", "IN_ADVANCE_PRINCIPAL", "IN_ADVANCE_FEE", "IN_ADVANCE_PENALTY"))
                .buildSubmitRequest();
        final PostPaymentAllocationRule defaultRule = submitRequest.getPaymentAllocation().getFirst();
        final List<PostPaymentAllocationRule> rules = List.of(defaultRule, new PostPaymentAllocationRule().transactionType(transactionType)
                .paymentAllocationOrder(defaultRule.getPaymentAllocationOrder()));

        final CallFailedRuntimeException submitError = APPLICATION_HELPER.runSubmitExpectingFailure(submitRequest.paymentAllocation(rules));
        assertEquals(400, submitError.getStatus());
        assertTrue(submitError.getResponseBody().contains("wc-payment-allocation.with.not.valid.transaction.type"));

        final CallFailedRuntimeException modifyError = APPLICATION_HELPER.runModifyExpectingFailure(submittedLoanId,
                new PutWorkingCapitalLoansLoanIdRequest().paymentAllocation(rules));
        assertEquals(400, modifyError.getStatus());
        assertTrue(modifyError.getResponseBody().contains("wc-payment-allocation.with.not.valid.transaction.type"));
    }

    private static Stream<Arguments> invalidModifyRequests() {
        return Stream.of(
                modifyRow("empty request", () -> submittedLoanId, PutWorkingCapitalLoansLoanIdRequest::new, 400,
                        "Validation errors: [id] No parameters passed for update."),
                modifyRow("submitted on date after expected disbursement date", () -> submittedLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withSubmittedOnDate(Utils.getLocalDateOfTenant().plusDays(14))
                                .withExpectedDisbursementDate(Utils.getLocalDateOfTenant().plusDays(7)).buildModifyRequest(),
                        403, "Validation errors: [id] The date on which a loan is submitted cannot be in the future."),
                modifyRow("principal below product min", () -> minMaxLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(500)).buildModifyRequest(),
                        400, "Validation errors: [principalAmount] Failed data validation due to: must.be.greater.than.or.equal.to.min."),
                modifyRow("principal above product max", () -> minMaxLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(25000)).buildModifyRequest(),
                        400, "Validation errors: [principalAmount] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                modifyRow("period payment rate below product min", () -> minMaxLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withPeriodPaymentRate(BigDecimal.valueOf(2))
                                .buildModifyRequest(),
                        400, "Validation errors: [periodPaymentRate] Failed data validation due to: must.be.greater.than.or.equal.to.min."),
                modifyRow("period payment rate above product max", () -> minMaxLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withPeriodPaymentRate(BigDecimal.valueOf(30))
                                .buildModifyRequest(),
                        400, "Validation errors: [periodPaymentRate] Failed data validation due to: must.be.less.than.or.equal.to.max."),
                modifyRow("negative principal", () -> submittedLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withPrincipal(BigDecimal.valueOf(-100)).buildModifyRequest(),
                        400, "Validation errors: [principalAmount] The parameter `principalAmount` must be greater than 0."),
                modifyRow("negative period payment rate", () -> submittedLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withPeriodPaymentRate(BigDecimal.valueOf(-1))
                                .buildModifyRequest(),
                        400,
                        "Validation errors: [periodPaymentRate] The parameter `periodPaymentRate` must be greater than or equal to 0."),
                modifyRow("negative fund id", () -> submittedLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withFundId(-1L).buildModifyRequest(), 400,
                        "Validation errors: [fundId] The parameter `fundId` must be greater than 0."),
                modifyRow("blank account number", () -> submittedLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withAccountNo("").buildModifyRequest(), 400,
                        "Validation errors: [accountNo] The parameter `accountNo` is mandatory."),
                modifyRow("external id of another loan", () -> minMaxLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withExternalId(sharedExternalId).buildModifyRequest(), 403,
                        "Validation errors: [id] Loan with externalId is already registered."),
                modifyRow("account number of another loan", () -> minMaxLoanId,
                        () -> new WorkingCapitalLoanApplicationTestBuilder().withAccountNo(sharedAccountNo).buildModifyRequest(), 403,
                        "Validation errors: [id] Loan with account number is already registered."));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidModifyRequests")
    public void testModifyWithInvalidValue(final String scenario, final Supplier<Long> loan,
            final Supplier<PutWorkingCapitalLoansLoanIdRequest> request, final int expectedStatus, final String expectedMessage) {
        final CallFailedRuntimeException ex = APPLICATION_HELPER.runModifyExpectingFailure(loan.get(), request.get());
        assertEquals(expectedStatus, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertEquals(expectedMessage, ex.getDeveloperMessage());
    }

    @Test
    public void testModifyWithNegativeDiscount() {
        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder().withDiscount(BigDecimal.valueOf(-1)).buildModifyRequest();
        final CallFailedRuntimeException ex = APPLICATION_HELPER.runModifyExpectingFailure(submittedLoanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage()
                .contains("Validation errors: [discount] The parameter `discount` must be greater than or equal to 0."));
    }

    /**
     * Modify with submittedOnNote exceeding 500 chars must be rejected (same as standard Loan).
     */
    @Test
    public void testModifyWithSubmittedOnNoteExceedingLength() {
        final String longNote = "a".repeat(501);
        final var modifyJson = new WorkingCapitalLoanApplicationTestBuilder() //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withSubmittedOnNote(longNote) //
                .buildModifyRequest();
        final CallFailedRuntimeException ex = APPLICATION_HELPER.runModifyExpectingFailure(submittedLoanId, modifyJson);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("submittedOnNote") && ex.getDeveloperMessage().contains("exceeds max length of 500"),
                "Expected submittedOnNote length error: " + ex.getDeveloperMessage());
    }

    @Test
    public void testModifyNonExistentLoan() {
        final long nonExistentLoanId = 999_999_999L;
        final CallFailedRuntimeException ex = APPLICATION_HELPER.runModifyExpectingFailure(nonExistentLoanId,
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
                () -> APPLICATION_HELPER.deleteById(nonExistentLoanId));
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
    }

    @Test
    public void testDeleteByNonExistentExternalId() {
        final String nonExistentExternalId = "non-existent-ext-" + UUID.randomUUID();
        final CallFailedRuntimeException ex = assertThrows(CallFailedRuntimeException.class,
                () -> APPLICATION_HELPER.deleteByExternalId(nonExistentExternalId));
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
    }

    @Test
    public void testRetrieveByNonExistentId() {
        final long nonExistentLoanId = 999_999_999L;
        final CallFailedRuntimeException ex = assertThrows(CallFailedRuntimeException.class,
                () -> APPLICATION_HELPER.retrieveById(nonExistentLoanId));
        assertEquals(404, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
    }

    @Test
    public void testSubmitWithValidZeroDiscount() {
        final var json = submitBuilder(discountAllowedProductId).withDiscount(BigDecimal.ZERO).buildSubmitRequest();

        final Long loanId = APPLICATION_HELPER.submit(json);

        assertNotNull(loanId);
        assertTrue(loanId > 0);
        APPLICATION_HELPER.deleteById(loanId);
    }

    private static Arguments submitRow(final String scenario, final Supplier<Long> product,
            final UnaryOperator<WorkingCapitalLoanApplicationTestBuilder> change, final int expectedStatus, final String expectedMessage) {
        return Arguments.of(scenario, product, change, expectedStatus, expectedMessage);
    }

    private static Arguments overrideRow(final String scenario, final Supplier<Long> product,
            final UnaryOperator<WorkingCapitalLoanApplicationTestBuilder> change, final List<String> expectedParameters) {
        return Arguments.of(scenario, product, change, expectedParameters);
    }

    private static Arguments modifyRow(final String scenario, final Supplier<Long> loan,
            final Supplier<PutWorkingCapitalLoansLoanIdRequest> request, final int expectedStatus, final String expectedMessage) {
        return Arguments.of(scenario, loan, request, expectedStatus, expectedMessage);
    }

    private static WorkingCapitalLoanApplicationTestBuilder submitBuilder(final Long loanProductId) {
        return new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(loanProductId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(DEFAULT_RATE) //
                .withTotalPaymentVolume(BigDecimal.valueOf(5500));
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

    private static WorkingCapitalLoanProductTestBuilder productBuilder() {
        return new WorkingCapitalLoanProductTestBuilder() //
                .withName("WCL Product " + UUID.randomUUID().toString().substring(0, 8)) //
                .withShortName(Utils.uniqueRandomStringGenerator("", 8));
    }

    private static Long createProduct(final WorkingCapitalLoanProductTestBuilder builder) {
        return PRODUCT_HELPER.createWorkingCapitalLoanProduct(builder.build()).getResourceId();
    }
}
