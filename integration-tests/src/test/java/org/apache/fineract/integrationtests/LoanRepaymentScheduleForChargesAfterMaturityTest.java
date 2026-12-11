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

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class LoanRepaymentScheduleForChargesAfterMaturityTest extends FeignLoanTestBase {

    /**
     * A charge due after the maturity date makes an extra (N+1) installment. The reschedule moves the maturity date to
     * 15 May 2023. A charge due after the new maturity date keeps its N+1 installment. A charge due before it moves
     * into the last installment.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({ "cumulative - N+1 installment retained, false, 23 May 2023, false",
            "cumulative - N+1 installment adjusted, false, 13 May 2023, true",
            "advanced payment allocation - N+1 installment retained, true, 23 May 2023, false",
            "advanced payment allocation - N+1 installment adjusted, true, 13 May 2023, true" })
    public void loanNPlusOneInstallmentAfterRescheduleTest(final String description, final boolean advancedPaymentAllocation,
            final String chargeDueDate, final boolean chargeMovesIntoLastInstallment) {
        runAt("03 March 2023", () -> {
            Long clientId = clientHelper.createClient(ClientRequestBuilders.defaultClient()).getClientId();
            Long loanProductId = advancedPaymentAllocation
                    ? createLoanProductWithMultiDisbursalAndRepaymentsWithAdvancedPaymentAllocationStrategy()
                    : createLoanProductWithMultiDisbursalAndRepayments();

            Long loanId = applyAndApproveLoan(clientId, loanProductId, "01 March 2023", 1500.0, 4, req -> {
                req.setRepaymentEvery(15);
                req.setLoanTermFrequency(60);
                if (advancedPaymentAllocation) {
                    req.setTransactionProcessingStrategyCode("advanced-payment-allocation-strategy");
                }
            });

            disburseLoan(loanId, BigDecimal.valueOf(1000.00), "01 March 2023");

            verifyRepaymentSchedule(loanId, //
                    installment(1000.0, null, "01 March 2023"), //
                    installment(250.0, false, "16 March 2023"), //
                    installment(250.0, false, "31 March 2023"), //
                    installment(250.0, false, "15 April 2023"), //
                    installment(250.0, false, "30 April 2023")//
            );

            addCharge(loanId, false, 50, chargeDueDate);

            verifyRepaymentSchedule(loanId, //
                    installment(1000.0, null, "01 March 2023"), //
                    installment(250.0, false, "16 March 2023"), //
                    installment(250.0, false, "31 March 2023"), //
                    installment(250.0, false, "15 April 2023"), //
                    installment(250.0, false, "30 April 2023"), //
                    installment(0.0, 0.0, 50.0, 50.0, false, chargeDueDate)//
            );

            createAndApproveReschedule(loanId, "03 March 2023", "15 April 2023", "30 April 2023");
            if (chargeMovesIntoLastInstallment) {
                verifyRepaymentSchedule(loanId, //
                        installment(1000.0, null, "01 March 2023"), //
                        installment(250.0, false, "16 March 2023"), //
                        installment(250.0, false, "31 March 2023"), //
                        installment(250.0, false, "30 April 2023"), //
                        installment(250.0, 0.0, 50.0, 300.0, false, "15 May 2023")//
                );
            } else {
                verifyRepaymentSchedule(loanId, //
                        installment(1000.0, null, "01 March 2023"), //
                        installment(250.0, false, "16 March 2023"), //
                        installment(250.0, false, "31 March 2023"), //
                        installment(250.0, false, "30 April 2023"), //
                        installment(250.0, false, "15 May 2023"), //
                        installment(0.0, 0.0, 50.0, 50.0, false, chargeDueDate)//
                );
            }
        });
    }

    @Test
    public void incorrectValueAfterCharge() {
        runAt("20 December 2024", () -> {
            Long clientId = clientHelper.createClient(ClientRequestBuilders.defaultClient()).getClientId();
            PostLoanProductsRequest product = createOnePeriod30DaysLongNoInterestPeriodicAccrualProductWithAdvancedPaymentAllocation()
                    .minPrincipal(100.0);
            Long loanProductId = createLoanProduct(product);

            Long loanId = applyAndApproveLoan(clientId, loanProductId, "20 December 2024", 800.0, 4, req -> {
                req.setRepaymentEvery(30);
                req.setLoanTermFrequency(120);
                req.setTransactionProcessingStrategyCode("advanced-payment-allocation-strategy");
            });

            disburseLoan(loanId, BigDecimal.valueOf(800.00), "20 December 2024");

            addCharge(loanId, false, 123456789012.12, "23 December 2024");

            verifyRepaymentSchedule(loanId, //
                    installment(800.0, null, "20 December 2024"), //
                    installment(200.0, 0.0, 123456789212.12, false, "19 January 2025"), //
                    installment(200.0, 0.0, 200.0, false, "18 February 2025"), //
                    installment(200.0, 0.0, 200.0, false, "20 March 2025"), //
                    installment(200.0, 0.0, 200.0, false, "19 April 2025")//
            );
        });
    }

    private Long createLoanProductWithMultiDisbursalAndRepayments() {
        boolean multiDisburseEnabled = true;
        PostLoanProductsRequest product = createOnePeriod30DaysLongNoInterestPeriodicAccrualProduct();
        product.setMultiDisburseLoan(multiDisburseEnabled);
        product.setNumberOfRepayments(4);
        product.setRepaymentEvery(15);

        if (!multiDisburseEnabled) {
            product.disallowExpectedDisbursements(null);
            product.setAllowApprovedDisbursedAmountsOverApplied(null);
            product.overAppliedCalculationType(null);
            product.overAppliedNumber(null);
        }

        Long loanProductId = createLoanProduct(product);
        GetLoanProductsProductIdResponse getLoanProductsProductIdResponse = retrieveLoanProduct(loanProductId);
        assertNotNull(getLoanProductsProductIdResponse);
        return loanProductId;

    }

    private Long createLoanProductWithMultiDisbursalAndRepaymentsWithAdvancedPaymentAllocationStrategy() {
        boolean multiDisburseEnabled = true;
        PostLoanProductsRequest product = createOnePeriod30DaysLongNoInterestPeriodicAccrualProductWithAdvancedPaymentAllocation();
        product.setMultiDisburseLoan(multiDisburseEnabled);
        product.setNumberOfRepayments(4);
        product.setRepaymentEvery(15);

        if (!multiDisburseEnabled) {
            product.disallowExpectedDisbursements(null);
            product.setAllowApprovedDisbursedAmountsOverApplied(null);
            product.overAppliedCalculationType(null);
            product.overAppliedNumber(null);
        }

        Long loanProductId = createLoanProduct(product);
        GetLoanProductsProductIdResponse getLoanProductsProductIdResponse = retrieveLoanProduct(loanProductId);
        assertNotNull(getLoanProductsProductIdResponse);
        return loanProductId;
    }
}
