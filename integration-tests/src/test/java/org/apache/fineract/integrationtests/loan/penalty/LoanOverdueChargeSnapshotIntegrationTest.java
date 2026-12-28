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
package org.apache.fineract.integrationtests.loan.penalty;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.ChargeUpdateRequest;
import org.apache.fineract.client.models.GetLoansLoanIdChargesChargeIdResponse;
import org.apache.fineract.client.models.LoanProductChargeData;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3412: once a loan is disbursed, its overdue-installment configuration is frozen onto the loan
 * (m_loan_overdue_charge_snapshot) and is authoritative from then on, independent of later changes to the product.
 * <p>
 * The scheduled job ("Apply penalty to overdue loans") and the Close of Business step (APPLY_CHARGE_TO_OVERDUE_LOANS)
 * read this configuration through two different code paths - {@code retrieveAllLoansWithOverdueInstallments} (SQL) and
 * {@code retrieveAllOverdueInstallmentsForLoan} (Java) - so the scenarios below exercise both.
 */
public class LoanOverdueChargeSnapshotIntegrationTest extends FeignLoanTestBase {

    private static final String LOAN_COB_JOB = "LOAN_CLOSE_OF_BUSINESS";
    private static final String APPLY_PENALTY_TO_OVERDUE_LOANS_JOB = "Apply penalty to overdue loans";

    @BeforeEach
    public void before() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.PENALTY_WAIT_PERIOD,
                new PutGlobalConfigurationsRequest().value(0L).enabled(true));
    }

    @AfterEach
    public void after() {
        // go back to defaults
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.PENALTY_WAIT_PERIOD,
                new PutGlobalConfigurationsRequest().value(2L).enabled(true));
    }

    @Test
    public void scheduledJob_appliesTheSnapshottedAmount_whenTheProductChargeChangesAfterDisbursement() {
        final Long chargeId = createOverdueFeeCharge(5.0);
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt("01 January 2024", () -> {
            final Long productId = createLoanProduct(productWithOverdueCharge(chargeId));
            final Long clientId = createClient();
            final Long loanId = applyAndApproveLoan(clientId, productId, "01 January 2024", 1000.0);
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 January 2024");
            loanIdRef.set(loanId);
        });

        // Edited after disbursement; the already-disbursed loan must not see this.
        chargesHelper.updateCharge(chargeId, new ChargeUpdateRequest().locale("en").amount(50.0));

        // The single 30-day installment is due 31 January 2024; this is well past it.
        runAt("05 February 2024", () -> {
            schedulerHelper.executeAndAwaitJob(APPLY_PENALTY_TO_OVERDUE_LOANS_JOB);

            assertThat(onlyOverdueCharge(loanIdRef.get(), chargeId).getAmount())
                    .as("the scheduled job must apply the amount frozen at disbursement, not the product's current amount").isEqualTo(5.0);
        });
    }

    @Test
    public void cob_appliesTheSnapshottedAmount_whenTheProductChargeChangesAfterDisbursement() {
        final Long chargeId = createOverdueFeeCharge(5.0);
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt("01 January 2024", () -> {
            final Long productId = createLoanProduct(productWithOverdueCharge(chargeId));
            final Long clientId = createClient();
            final Long loanId = applyAndApproveLoan(clientId, productId, "01 January 2024", 1000.0);
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 January 2024");
            loanIdRef.set(loanId);
        });

        // Edited after disbursement; the already-disbursed loan must not see this.
        chargesHelper.updateCharge(chargeId, new ChargeUpdateRequest().locale("en").amount(50.0));

        // The single 30-day installment is due 31 January 2024; this is well past it.
        runAt("05 February 2024", () -> runOverdueChargeCobStepOnly(() -> {
            schedulerHelper.executeAndAwaitJob("Loan COB");

            assertThat(onlyOverdueCharge(loanIdRef.get(), chargeId).getAmount())
                    .as("Close of Business must apply the amount frozen at disbursement, not the product's current amount").isEqualTo(5.0);
        }));
    }

    @Test
    public void overdueChargeAddedToTheProductAfterDisbursement_isNotAppliedToTheDisbursedLoan() {
        final Long chargeId = createOverdueFeeCharge(5.0);
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> productIdRef = new AtomicReference<>();

        runAt("01 January 2024", () -> {
            // the product has no overdue charge at disbursement time, so the loan's snapshot is empty
            final Long productId = createLoanProduct(productWithOverdueCharge(null));
            productIdRef.set(productId);
            final Long clientId = createClient();
            final Long loanId = applyAndApproveLoan(clientId, productId, "01 January 2024", 1000.0);
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 January 2024");
            loanIdRef.set(loanId);
        });

        // the charge is added to the product only after this loan already disbursed
        updateLoanProduct(productIdRef.get(),
                new PutLoanProductsProductIdRequest().charges(List.of(new LoanProductChargeData().id(chargeId))));

        // The single 30-day installment is due 31 January 2024; this is well past it.
        runAt("05 February 2024", () -> {
            schedulerHelper.executeAndAwaitJob(APPLY_PENALTY_TO_OVERDUE_LOANS_JOB);
            runOverdueChargeCobStepOnly(() -> schedulerHelper.executeAndAwaitJob("Loan COB"));

            assertThat(getLoanCharges(loanIdRef.get()).stream().filter(charge -> chargeId.equals(charge.getChargeId())).toList())
                    .as("a charge added to the product after disbursement must never reach the already-disbursed loan").isEmpty();
        });
    }

    @Test
    public void undoDisbursalAndRedisburse_picksUpTheCurrentProductConfiguration() {
        final Long chargeId = createOverdueFeeCharge(5.0);
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt("01 January 2024", () -> {
            final Long productId = createLoanProduct(productWithOverdueCharge(chargeId));
            final Long clientId = createClient();
            final Long loanId = applyAndApproveLoan(clientId, productId, "01 January 2024", 1000.0);
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 January 2024");
            loanIdRef.set(loanId);

            undoDisbursement(loanId);
            // changed while the loan is back in APPROVED, before the redisbursement that follows
            chargesHelper.updateCharge(chargeId, new ChargeUpdateRequest().locale("en").amount(50.0));
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 January 2024");
        });

        // The single 30-day installment is due 31 January 2024; this is well past it.
        runAt("05 February 2024", () -> {
            schedulerHelper.executeAndAwaitJob(APPLY_PENALTY_TO_OVERDUE_LOANS_JOB);

            assertThat(onlyOverdueCharge(loanIdRef.get(), chargeId).getAmount())
                    .as("redisbursement must take a fresh snapshot of the product's current configuration").isEqualTo(50.0);
        });
    }

    /**
     * Restricts the "Loan COB" job to only the step under test, so the assertion isn't affected by other steps touching
     * loan charges, then restores whatever was configured before.
     */
    private void runOverdueChargeCobStepOnly(Runnable action) {
        final FeignBusinessStepHelper businessStepHelper = new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient());
        final List<BusinessStep> configuredSteps = businessStepHelper.getConfiguredBusinessStepsByJobName(LOAN_COB_JOB).getBusinessSteps();
        businessStepHelper.updateSteps(LOAN_COB_JOB, "APPLY_CHARGE_TO_OVERDUE_LOANS");
        try {
            action.run();
        } finally {
            businessStepHelper.updateBusinessSteps(LOAN_COB_JOB, configuredSteps);
        }
    }

    private GetLoansLoanIdChargesChargeIdResponse onlyOverdueCharge(Long loanId, Long chargeId) {
        final List<GetLoansLoanIdChargesChargeIdResponse> matches = getLoanCharges(loanId).stream()
                .filter(charge -> chargeId.equals(charge.getChargeId())).toList();
        assertThat(matches).as("exactly one overdue charge instance is expected on the loan").hasSize(1);
        return matches.get(0);
    }

    private PostLoanProductsRequest productWithOverdueCharge(Long chargeId) {
        final PostLoanProductsRequest product = createOnePeriod30DaysLongNoInterestPeriodicAccrualProduct();
        return chargeId == null ? product : product.charges(List.of(new LoanProductChargeData().id(chargeId)));
    }

    private Long createOverdueFeeCharge(double amount) {
        final ChargeCreateRequest chargeRequest = ChargeRequestBuilders.loanOverdueFee(amount);
        return chargesHelper.createCharge(chargeRequest).getResourceId();
    }
}
