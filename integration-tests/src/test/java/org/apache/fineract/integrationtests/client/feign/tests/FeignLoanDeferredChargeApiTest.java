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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper.errorCodesOf;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.LoanDeferredChargeDetails;
import org.apache.fineract.client.models.PostLoansLoanIdChargesChargeIdRequest;
import org.apache.fineract.client.models.PostLoansLoanIdChargesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRoleHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.ParallelExecutionHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * Access rules of the deferred charge endpoints, and creation of the deferred charge by requests that run at the same
 * time.
 */
public class FeignLoanDeferredChargeApiTest extends FeignLoanTestBase {

    private static final String CURRENCY = "USD";
    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String DISBURSEMENT_DATE = "01 January 2026";
    private static final String CHARGE_DUE_DATE = "05 January 2026";
    private static final double CHARGE_AMOUNT = 50.0;
    private static final double ADJUSTMENT_AMOUNT = 5.0;
    private static final int CONCURRENT_ADJUSTMENTS = 6;

    @Test
    public void chargeOfAnotherLoanIsReportedLikeAnUnknownCharge() {
        runAt(DISBURSEMENT_DATE, () -> {
            final Long productId = createAmortizingProduct();
            final Long chargeId = createAmortizedCharge();
            final Long loanId = createDisbursedLoan(productId);
            final Long otherLoanId = createDisbursedLoan(productId);
            final String externalId = UUID.randomUUID().toString();
            final String otherExternalId = UUID.randomUUID().toString();
            final Long loanChargeId = addCharge(loanId, chargeId, DISBURSEMENT_DATE, externalId);
            final Long otherLoanChargeId = addCharge(otherLoanId, chargeId, DISBURSEMENT_DATE, otherExternalId);
            final String unknownExternalId = UUID.randomUUID().toString();
            final FineractFeignClient admin = FineractFeignClientHelper.getFineractFeignClient();

            assertThat(ok(() -> admin.loanDeferredCharges().fetchDeferredChargeAmortizationSchedule(loanId, loanChargeId)).getPeriods())
                    .isNotEmpty();
            assertThat(ok(() -> admin.loanDeferredCharges().fetchDeferredChargeAmortizationScheduleByChargeExternalId(loanId, externalId))
                    .getPeriods()).isNotEmpty();

            for (final Long invalidId : List.of(otherLoanChargeId, Long.MAX_VALUE)) {
                assertNotFound("error.msg.loanCharge.id.invalid.for.given.loan",
                        fail(() -> admin.loanDeferredCharges().fetchDeferredChargeAmortizationSchedule(loanId, invalidId)));
            }
            for (final String invalidExternalId : List.of(otherExternalId, unknownExternalId)) {
                final CallFailedRuntimeException failure = fail(() -> admin.loanDeferredCharges()
                        .fetchDeferredChargeAmortizationScheduleByChargeExternalId(loanId, invalidExternalId));
                assertNotFound("error.msg.loanCharge.external.id.invalid", failure);
                assertThat(failure.getResponseBody()).contains(invalidExternalId);
            }
        });
    }

    @Test
    public void deferredChargeEndpointsNeedTheReadLoanPermission() {
        runAt(DISBURSEMENT_DATE, () -> {
            final Long loanId = createDisbursedLoan(createAmortizingProduct());
            final String chargeExternalId = UUID.randomUUID().toString();
            final Long loanChargeId = addCharge(loanId, createAmortizedCharge(), DISBURSEMENT_DATE, chargeExternalId);
            final String loanExternalId = getLoanDetails(loanId).getExternalId();
            final FineractFeignClient user = createUser(Map.of("READ_CLIENT", true));
            final FineractFeignClient loanReader = createUser(Map.of("READ_LOAN", true));

            assertThat(ok(() -> loanReader.loanDeferredCharges().fetchDeferredChargeDetails(loanId))).hasSize(1);

            assertForbidden(fail(() -> user.loanDeferredCharges().fetchDeferredChargeDetails(loanId)));
            assertForbidden(fail(() -> user.loanDeferredCharges().fetchDeferredChargeDetailsByExternalId(loanExternalId)));
            assertForbidden(fail(() -> user.loanDeferredCharges().fetchCombinedDeferredChargeAmortizationSchedule(loanId)));
            assertForbidden(
                    fail(() -> user.loanDeferredCharges().fetchCombinedDeferredChargeAmortizationScheduleByExternalId(loanExternalId)));
            assertForbidden(fail(() -> user.loanDeferredCharges().fetchDeferredChargeAmortizationSchedule(loanId, loanChargeId)));
            assertForbidden(fail(() -> user.loanDeferredCharges().fetchDeferredChargeAmortizationScheduleByLoanExternalId(loanExternalId,
                    loanChargeId)));
            assertForbidden(fail(
                    () -> user.loanDeferredCharges().fetchDeferredChargeAmortizationScheduleByChargeExternalId(loanId, chargeExternalId)));
            assertForbidden(fail(() -> user.loanDeferredCharges().fetchDeferredChargeAmortizationScheduleByExternalIds(loanExternalId,
                    chargeExternalId)));
        });
    }

    @Test
    public void concurrentRequestsDeferTheSameChargeOnlyOnce() {
        final Long[] ids = new Long[2];
        runAt(DISBURSEMENT_DATE, () -> {
            ids[0] = createDisbursedLoan(createAmortizingProduct());
            ids[1] = addCharge(ids[0], createAmortizedCharge(), CHARGE_DUE_DATE, UUID.randomUUID().toString());
            assertThat(retrieveDeferredCharges(ids[0])).isEmpty();
        });
        runAt(CHARGE_DUE_DATE, () -> {
            // The charge is due, but no COB deferred it. Each adjustment tries to create the deferred charge first.
            final long applied = ParallelExecutionHelper
                    .mapInParallel(IntStream.range(0, CONCURRENT_ADJUSTMENTS).boxed().toList(), i -> tryAdjustCharge(ids[0], ids[1]))
                    .stream().filter(Boolean::booleanValue).count();

            assertThat(applied).isPositive();
            final List<LoanDeferredChargeDetails> deferredCharges = retrieveDeferredCharges(ids[0]);
            assertThat(deferredCharges).hasSize(1);
            assertThat(deferredCharges.getFirst().getAmount()).isEqualByComparingTo("50");
            assertThat(deferredCharges.getFirst().getAdjustment().doubleValue()).isEqualTo(applied * ADJUSTMENT_AMOUNT);
            assertThat(getLoanDetails(ids[0]).getTransactions().stream()
                    .filter(transaction -> "loanTransactionType.deferredCharge".equals(transaction.getType().getCode())).count())
                    .isEqualTo(1);
        });
    }

    private boolean tryAdjustCharge(final Long loanId, final Long loanChargeId) {
        try {
            loanHelper.adjustLoanCharge(loanId, loanChargeId,
                    new PostLoansLoanIdChargesChargeIdRequest().amount(ADJUSTMENT_AMOUNT).locale(LoanTestData.LOCALE));
            return true;
        } catch (CallFailedRuntimeException e) {
            // The server can refuse a request that lost the race for the loan. It must not leave a second deferral.
            assertThat(e.getStatus()).isEqualTo(409);
            return false;
        }
    }

    private List<LoanDeferredChargeDetails> retrieveDeferredCharges(final Long loanId) {
        return ok(() -> FineractFeignClientHelper.getFineractFeignClient().loanDeferredCharges().fetchDeferredChargeDetails(loanId));
    }

    private Long createAmortizingProduct() {
        return createLoanProduct(fourInstallmentsProgressiveWithAdvancedAllocation().currencyCode(CURRENCY).enableChargeAmortization(true)
                .deferredIncomeLiabilityAccountId(getLiabilityAccountId("deferredIncomeLiability")));
    }

    private Long createAmortizedCharge() {
        return chargesHelper.createCharge(ChargeRequestBuilders.loanSpecifiedDueDateFee(CHARGE_AMOUNT, CURRENCY)
                .amortizationPeriodType("FULL_LOAN_TERM").amortizationIncomeType("FEE")).getResourceId();
    }

    private Long createDisbursedLoan(final Long productId) {
        final Long loanId = applyAndApproveProgressiveLoan(createClient(), productId, DISBURSEMENT_DATE, 1000.0, 0.0, 4,
                request -> request.externalId(UUID.randomUUID().toString()));
        disburseLoan(loanId, DISBURSEMENT_DATE, 1000.0);
        return loanId;
    }

    private Long addCharge(final Long loanId, final Long chargeId, final String dueDate, final String externalId) {
        return loanHelper.addLoanCharge(loanId, new PostLoansLoanIdChargesRequest().chargeId(chargeId).amount(CHARGE_AMOUNT)
                .dueDate(dueDate).externalId(externalId).dateFormat(LoanTestData.DATETIME_PATTERN).locale(LoanTestData.LOCALE))
                .getResourceId();
    }

    private static FineractFeignClient createUser(final Map<String, Boolean> permissions) {
        final String username = Utils.uniqueRandomStringGenerator("usr", 8);
        final Long roleId = FeignRoleHelper.createRole();
        FeignRoleHelper.addPermissionsToRole(roleId, permissions);
        FeignUserHelper.createUser(new PostUsersRequest().username(username).firstname("Test").lastname("User").email("test@localhost")
                .officeId(1L).roles(List.of(roleId)).password(PASSWORD).repeatPassword(PASSWORD).sendPasswordToEmail(false));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }

    private static void assertForbidden(final CallFailedRuntimeException failure) {
        assertThat(failure.getStatus()).isEqualTo(403);
        assertThat(failure.getUserMessageGlobalisationCode()).isEqualTo("error.msg.not.authorized");
    }

    private static void assertNotFound(final String expectedCode, final CallFailedRuntimeException failure) {
        assertThat(failure.getStatus()).isEqualTo(404);
        assertThat(errorCodesOf(failure)).isEqualTo(List.of(expectedCode));
    }
}
