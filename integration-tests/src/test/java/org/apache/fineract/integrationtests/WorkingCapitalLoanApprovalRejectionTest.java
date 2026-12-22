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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.PostWorkingCapitalLoansLoanIdRequest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanApplicationTestBuilder;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class WorkingCapitalLoanApprovalRejectionTest {

    private final FeignClientHelper clientHelper = new FeignClientHelper(FineractFeignClientHelper.getFineractFeignClient());
    private final WorkingCapitalLoanHelper applicationHelper = new WorkingCapitalLoanHelper();
    private final WorkingCapitalLoanProductHelper productHelper = new WorkingCapitalLoanProductHelper();

    private Long clientId;
    private Long productId;
    private Long discountProductId;
    // Use these loans only for rejected requests. A test that changes a loan must create its own loan.
    private Long submittedLoanId;
    private LocalDate submittedLoanSubmittedOnDate;
    private Long approvedLoanId;
    private LocalDate approvedLoanSubmittedOnDate;

    @BeforeAll
    void createSharedFixtures() {
        clientId = createClient();
        productId = createProduct();
        discountProductId = createProductWithDiscountOverride();
        submittedLoanId = submitLoan(clientId, productId);
        submittedLoanSubmittedOnDate = getSubmittedOnDate(submittedLoanId);
        approvedLoanId = submitLoan(clientId, productId);
        approvedLoanSubmittedOnDate = getSubmittedOnDate(approvedLoanId);
        applicationHelper.approveById(approvedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(approvedLoanSubmittedOnDate));
    }

    @AfterAll
    void deleteSharedLoans() {
        applicationHelper.undoApprovalById(approvedLoanId, WorkingCapitalLoanApplicationTestBuilder.buildUndoApproveRequest());
        applicationHelper.deleteById(approvedLoanId);
        applicationHelper.deleteById(submittedLoanId);
    }

    // ===== AC: User should be able to approve the created loan account (via API) =====

    @Test
    public void testApproveWorkingCapitalLoan() {
        final Long loanId = submitLoan(clientId, productId);

        final LocalDate approvedOnDate = getSubmittedOnDate(loanId);
        applicationHelper.approveById(loanId, WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(approvedOnDate));

        final GetWorkingCapitalLoansLoanIdResponse data = retrieveLoan(loanId);
        assert data.getStatus() != null;
        assertEquals("loanStatusType.approved", data.getStatus().getCode());
        assertEquals(approvedOnDate, data.getTimeline().getApprovedOnDate());
        // approvedPrincipal should default to proposedPrincipal
        assertNotNull(data.getApprovedPrincipal());
    }

    // ===== AC: Fields modifiable during approval: Principal, Discount, Date, ExpDisbDate =====

    @Test
    public void testApproveWithPrincipalAndDiscountOverride() {
        // Submit with discount = 100
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(discountProductId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(100000)) //
                .withDiscount(BigDecimal.valueOf(100)) //
                .buildSubmitRequest());

        final LocalDate approvedOnDate = getSubmittedOnDate(loanId);
        final BigDecimal approvedAmount = BigDecimal.valueOf(3000);
        final BigDecimal discountAmount = BigDecimal.valueOf(50); // reduced from 100 to 50

        applicationHelper.approveById(loanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(approvedOnDate, approvedAmount, discountAmount));

        final GetWorkingCapitalLoansLoanIdResponse data = retrieveLoan(loanId);
        assert data.getStatus() != null;
        assertEquals("loanStatusType.approved", data.getStatus().getCode());
        assertEqualBigDecimal(approvedAmount, data.getApprovedPrincipal());
        assertEqualBigDecimal(BigDecimal.valueOf(100), data.getProposedDiscountFee());
        assertEqualBigDecimal(discountAmount, data.getApprovedDiscountFee());
        assertNull(data.getDiscountFee());
    }

    @Test
    public void testRejectWorkingCapitalLoan() {
        final Long loanId = submitLoan(clientId, productId);

        final LocalDate rejectedOnDate = getSubmittedOnDate(loanId);
        applicationHelper.rejectById(loanId, WorkingCapitalLoanApplicationTestBuilder.buildRejectRequest(rejectedOnDate));

        final GetWorkingCapitalLoansLoanIdResponse data = retrieveLoan(loanId);
        assert data.getStatus() != null;
        assertEquals("loanStatusType.rejected", data.getStatus().getCode());
        assertEquals(rejectedOnDate, data.getTimeline().getRejectedOnDate());
    }

    // ===== AC: User should be able to undo the approval; moves back to created state =====

    @Test
    public void testUndoApprovalResetsToCreatedState() {
        // Submit with discount = 100
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(discountProductId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(100000)) //
                .withDiscount(BigDecimal.valueOf(100)) //
                .buildSubmitRequest());

        // Approve with reduced principal and discount
        applicationHelper.approveById(loanId, WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(getSubmittedOnDate(loanId),
                BigDecimal.valueOf(3000), BigDecimal.valueOf(50)));

        final GetWorkingCapitalLoansLoanIdResponse approvedData = retrieveLoan(loanId);
        assertEqualBigDecimal(BigDecimal.valueOf(3000), approvedData.getApprovedPrincipal());
        assertEqualBigDecimal(BigDecimal.valueOf(100), approvedData.getProposedDiscountFee());
        assertEqualBigDecimal(BigDecimal.valueOf(50), approvedData.getApprovedDiscountFee());
        assertNull(approvedData.getDiscountFee());

        // Undo approval
        applicationHelper.undoApprovalById(loanId, WorkingCapitalLoanApplicationTestBuilder.buildUndoApproveRequest());

        final GetWorkingCapitalLoansLoanIdResponse undoData = retrieveLoan(loanId);
        assert undoData.getStatus() != null;
        assertEquals("loanStatusType.submitted.and.pending.approval", undoData.getStatus().getCode());
        // approvedPrincipal should reset to 0 after undo (loan is back in submitted state, not yet approved)
        assertEqualBigDecimal(BigDecimal.ZERO, undoData.getApprovedPrincipal());

        applicationHelper.deleteById(loanId);
    }

    // ========== State transition validation tests ==========

    @Test
    public void testApproveAlreadyApprovedLoanFails() {
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(approvedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(approvedLoanSubmittedOnDate));
        assertNotNull(ex);
    }

    @Test
    public void testRejectApprovedLoanFails() {
        CallFailedRuntimeException ex = applicationHelper.runRejectExpectingFailure(approvedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildRejectRequest(approvedLoanSubmittedOnDate));
        assertNotNull(ex);
    }

    @Test
    public void testUndoNonApprovedLoanFails() {
        CallFailedRuntimeException ex = applicationHelper.runUndoApprovalExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildUndoApproveRequest());
        assertNotNull(ex);
    }

    // ========== Input validation tests ==========

    @Test
    public void testApproveWithoutApprovedOnDateFails() {
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(null));
        assertNotNull(ex);
    }

    @Test
    public void testApproveWithFutureDateFails() {
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(submittedLoanSubmittedOnDate.plusDays(10)));
        assertNotNull(ex);
    }

    @Test
    public void testApproveWithDateBeforeSubmittedOnDateFails() {
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(submittedLoanSubmittedOnDate.minusDays(1)));
        assertNotNull(ex);
    }

    @Test
    public void testRejectWithoutRejectedOnDateFails() {
        CallFailedRuntimeException ex = applicationHelper.runRejectExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildRejectRequest(null));
        assertNotNull(ex);
    }

    @Test
    public void testApproveWithNegativeAmountFails() {
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(submittedLoanSubmittedOnDate, BigDecimal.valueOf(-100), null));
        assertNotNull(ex);
    }

    @Test
    public void testApproveWithAmountExceedingProposedPrincipalFails() {
        // The proposed principal of the shared loan is 5000.
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(submittedLoanSubmittedOnDate, BigDecimal.valueOf(6000), null));
        assertNotNull(ex);
    }

    @Test
    public void testApproveWithoutExpectedDisbursementDateFails() {
        final var request = new PostWorkingCapitalLoansLoanIdRequest().locale("en").dateFormat("yyyy-MM-dd")
                .approvedOnDate(submittedLoanSubmittedOnDate.toString());
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId, request);
        assertNotNull(ex);
    }

    @Test
    public void testApproveWithDiscountExceedingCreatedValueFails() {
        // Submit with discount = 100
        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(discountProductId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(100000)) //
                .withDiscount(BigDecimal.valueOf(100)) //
                .buildSubmitRequest());

        // Approve with discount = 200 (exceeds creation-time 100) → should fail
        CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(loanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(getSubmittedOnDate(loanId), null, BigDecimal.valueOf(200)));
        assertNotNull(ex);

        applicationHelper.deleteById(loanId);
    }

    @Test
    public void testApproveWithDiscountFailsWhenProductDisallowsDiscountOverride() {
        final CallFailedRuntimeException ex = applicationHelper.runApproveExpectingFailure(submittedLoanId,
                WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(submittedLoanSubmittedOnDate, BigDecimal.valueOf(5000),
                        BigDecimal.valueOf(10)));
        assertNotNull(ex);
        assertEquals(400, ex.getStatus());
        assertNotNull(ex.getDeveloperMessage());
        assertTrue(ex.getDeveloperMessage().contains("override.not.allowed.by.product"));
    }

    // ========== External-ID endpoint tests ==========

    @Test
    public void testApproveAndUndoByExternalId() {
        final String externalId = UUID.randomUUID().toString();

        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(100000)) //
                .withExternalId(externalId) //
                .buildSubmitRequest());

        final LocalDate approvedOnDate = getSubmittedOnDate(loanId);
        applicationHelper.approveByExternalId(externalId, WorkingCapitalLoanApplicationTestBuilder.buildApproveRequest(approvedOnDate));

        GetWorkingCapitalLoansLoanIdResponse data = retrieveLoan(loanId);
        assert data.getStatus() != null;
        assertEquals("loanStatusType.approved", data.getStatus().getCode());

        applicationHelper.undoApprovalByExternalId(externalId, WorkingCapitalLoanApplicationTestBuilder.buildUndoApproveRequest());

        data = retrieveLoan(loanId);
        assert data.getStatus() != null;
        assertEquals("loanStatusType.submitted.and.pending.approval", data.getStatus().getCode());
    }

    @Test
    public void testRejectByExternalId() {
        final String externalId = UUID.randomUUID().toString();

        final Long loanId = applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(100000)) //
                .withExternalId(externalId) //
                .buildSubmitRequest());

        final LocalDate rejectedOnDate = getSubmittedOnDate(loanId);
        applicationHelper.rejectByExternalId(externalId, WorkingCapitalLoanApplicationTestBuilder.buildRejectRequest(rejectedOnDate));

        final GetWorkingCapitalLoansLoanIdResponse data = retrieveLoan(loanId);
        assert data.getStatus() != null;
        assertEquals("loanStatusType.rejected", data.getStatus().getCode());
    }

    // ========== Helper methods ==========

    private Long submitLoan(final Long clientId, final Long productId) {
        return applicationHelper.submit(new WorkingCapitalLoanApplicationTestBuilder() //
                .withClientId(clientId) //
                .withProductId(productId) //
                .withPrincipal(BigDecimal.valueOf(5000)) //
                .withPeriodPaymentRate(WorkingCapitalLoanProductTestBuilder.DEFAULT_PERIOD_PAYMENT_RATE_PERCENT) //
                .withTotalPaymentVolume(BigDecimal.valueOf(100000)) //
                .buildSubmitRequest());
    }

    private GetWorkingCapitalLoansLoanIdResponse retrieveLoan(final Long loanId) {
        final GetWorkingCapitalLoansLoanIdResponse response = applicationHelper.retrieveById(loanId);
        assertNotNull(response);
        return response;
    }

    /**
     * Retrieves the submittedOnDate from the server for the given loan. This avoids timezone mismatches between the
     * test JVM and the server (which uses the tenant timezone).
     */
    private LocalDate getSubmittedOnDate(final Long loanId) {
        return retrieveLoan(loanId).getTimeline().getSubmittedOnDate();
    }

    private Long createProduct() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 8);
        return productHelper
                .createWorkingCapitalLoanProduct(
                        new WorkingCapitalLoanProductTestBuilder().withName(uniqueName).withShortName(uniqueShortName).build())
                .getResourceId();
    }

    private Long createProductWithDiscountOverride() {
        final String uniqueName = "WCL Product " + UUID.randomUUID().toString().substring(0, 8);
        final String uniqueShortName = Utils.uniqueRandomStringGenerator("", 8);
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder() //
                .withName(uniqueName) //
                .withShortName(uniqueShortName) //
                .withAllowAttributeOverrides(Map.of("discountDefault", true)) //
                .build()).getResourceId();
    }

    private Long createClient() {
        return clientHelper.createClient(ClientRequestBuilders.defaultClient()).getClientId();
    }

    private static void assertEqualBigDecimal(final BigDecimal expected, final BigDecimal actual) {
        assertNotNull(actual, "Expected value for field");
        assertEquals(0, expected.compareTo(actual), "Expected " + expected + " but got " + actual);
    }
}
