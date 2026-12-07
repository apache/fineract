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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.GetLoansLoanIdChargesChargeIdResponse;
import org.apache.fineract.client.models.LoanProductChargeData;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Regression test for the Close of Business "Apply charge to overdue loans" step: it must build a row for every
 * overdue-installment charge configured on the loan's product, the same way the "Apply penalty to overdue loans"
 * scheduled job already does, instead of only the first one.
 */
public class LoanOverdueChargeCobAppliesAllProductChargesTest extends FeignLoanTestBase {

    private static final String LOAN_COB_JOB = "LOAN_CLOSE_OF_BUSINESS";

    @BeforeEach
    public void before() {
        PutGlobalConfigurationsRequest request = new PutGlobalConfigurationsRequest().value(0L).enabled(true);
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.PENALTY_WAIT_PERIOD, request);
    }

    @AfterEach
    public void after() {
        // go back to defaults
        PutGlobalConfigurationsRequest request = new PutGlobalConfigurationsRequest().value(2L).enabled(true);
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.PENALTY_WAIT_PERIOD, request);
    }

    @Test
    public void closeOfBusinessAppliesEveryOverdueInstallmentChargeOfTheProduct() {
        final FeignBusinessStepHelper businessStepHelper = new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient());
        final List<BusinessStep> configuredSteps = businessStepHelper.getConfiguredBusinessStepsByJobName(LOAN_COB_JOB).getBusinessSteps();
        // Only the step under test runs, so the assertion isn't affected by other steps touching loan charges.
        businessStepHelper.updateSteps(LOAN_COB_JOB, "APPLY_CHARGE_TO_OVERDUE_LOANS");
        try {
            verifyCloseOfBusinessAppliesEveryOverdueInstallmentChargeOfTheProduct();
        } finally {
            businessStepHelper.updateBusinessSteps(LOAN_COB_JOB, configuredSteps);
        }
    }

    private void verifyCloseOfBusinessAppliesEveryOverdueInstallmentChargeOfTheProduct() {
        final Long firstChargeId = createOverdueFeeCharge(10.0);
        final Long secondChargeId = createOverdueFeeCharge(20.0);
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt("01 January 2024", () -> {
            final PostLoanProductsRequest productRequest = createOnePeriod30DaysLongNoInterestPeriodicAccrualProduct()
                    .charges(List.of(new LoanProductChargeData().id(firstChargeId), new LoanProductChargeData().id(secondChargeId)));
            final Long productId = createLoanProduct(productRequest);

            final Long clientId = createClient();
            final Long loanId = applyAndApproveLoan(clientId, productId, "01 January 2024", 1000.0);
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 January 2024");
            loanIdRef.set(loanId);
        });

        // The single 30-day installment is due 31 January 2024; this is well past it.
        runAt("05 February 2024", () -> {
            schedulerHelper.executeAndAwaitJob("Loan COB");

            final Long loanId = loanIdRef.get();
            final Map<Long, Double> appliedChargeAmountsById = getLoanCharges(loanId).stream()
                    .filter(charge -> List.of(firstChargeId, secondChargeId).contains(charge.getChargeId())).collect(Collectors
                            .toMap(GetLoansLoanIdChargesChargeIdResponse::getChargeId, GetLoansLoanIdChargesChargeIdResponse::getAmount));
            Assertions.assertEquals(Map.of(firstChargeId, 10.0, secondChargeId, 20.0), appliedChargeAmountsById,
                    "Close of Business must apply every overdue-installment charge configured on the product, each with its own amount");
        });
    }

    private Long createOverdueFeeCharge(double amount) {
        ChargeCreateRequest chargeRequest = ChargeRequestBuilders.loanOverdueFee(amount);
        return chargesHelper.createCharge(chargeRequest).getResourceId();
    }
}
