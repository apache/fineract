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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.DaysInMonthType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.DaysInYearType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.RecalculationRestFrequencyType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.RepaymentFrequencyType;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.SupportedInterestRefundTypesItem;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.portfolio.loanaccount.domain.reaging.LoanReAgeInterestHandlingType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3310: on a progressive loan re-aged with {@code EQUAL_AMORTIZATION_FULL_INTEREST}, the contractual interest
 * to the (old) maturity date is pinned as fixed interest onto the re-aged installments. The Interest Refund simulation
 * summed that fixed interest in full regardless of the refund date, so a Merchant Issued Refund issued on the re-age
 * date generated an Interest Refund that included interest attributable to periods after the refund date. This
 * reproduces TestRail C4193 (LoanReAgingEqualAmortization-Part1.feature, UC6.4).
 * <p>
 * The same fix also bounds fixed interest for {@code EQUAL_AMORTIZATION_PAYABLE_INTEREST} (the other UC6.4 scenario in
 * that feature, where the Interest Refund changes from 0.49 to 0.37); this test covers the FULL_INTEREST handling type
 * only.
 */
public class LoanInterestRefundAfterReAgeFullInterestTest extends FeignLoanTestBase {

    private static PostClientsResponse client;

    @BeforeAll
    public static void setup() {
        client = clientHelper.createClient(ClientRequestBuilders.defaultClient());
    }

    @Test
    public void interestRefundAfterReAgeWithFullInterestIsBoundedByTheRefundDate() {
        AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt("01 January 2024", () -> {
            Long loanProduct = createLoanProduct(create4IProgressive() //
                    .numberOfRepayments(6) //
                    .interestRatePerPeriod(7.0) //
                    .daysInMonthType(DaysInMonthType.DAYS_30) //
                    .daysInYearType(DaysInYearType.DAYS_360) //
                    .recalculationRestFrequencyType(RecalculationRestFrequencyType.DAILY) //
                    .addSupportedInterestRefundTypesItem(SupportedInterestRefundTypesItem.MERCHANT_ISSUED_REFUND) //
            );
            Long loanId = applyAndApproveProgressiveLoan(client.getClientId(), loanProduct, "01 January 2024", 100.0, 7.0, 6, null);
            Assertions.assertNotNull(loanId);
            loanIdRef.set(loanId);
            disburseLoan(loanId, BigDecimal.valueOf(100), "01 January 2024");
        });

        runAt("01 February 2024", () -> {
            Long loanId = loanIdRef.get();
            makeLoanRepayment(loanId, "Repayment", "01 February 2024", 17.01);
        });

        runAt("15 March 2024", () -> {
            Long loanId = loanIdRef.get();
            reAgeLoan(loanId, RepaymentFrequencyType.MONTHS_STRING, 1, "01 April 2024", 6,
                    LoanReAgeInterestHandlingType.EQUAL_AMORTIZATION_FULL_INTEREST.name());
        });

        runAt("01 April 2024", () -> {
            Long loanId = loanIdRef.get();
            makeLoanRepayment(loanId, "MerchantIssuedRefund", "01 April 2024", 34.02);

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            assertNotNull(loanDetails.getTransactions());

            List<GetLoansLoanIdTransactions> interestRefunds = loanDetails.getTransactions().stream()
                    .filter(tr -> "Interest Refund".equals(tr.getType().getValue()) && tr.getDate().equals(LocalDate.of(2024, 4, 1)))
                    .toList();
            assertEquals(1, interestRefunds.size(), "Expected exactly one Interest Refund transaction on 01 April 2024");

            double interestRefundAmount = Utils.getDoubleValue(interestRefunds.get(0).getAmount());

            // Before the fix, the refund also returned interest pinned to the re-aged installments beyond the
            // refund date - all the way to the new (re-aged) maturity date of 01 September 2024 - and amounted to
            // 0.77 (reproduced from TestRail C4193). After the fix it is bounded by the interest accrued up to the
            // refund date itself: the first re-aged installment (15 March - 01 April) is exactly due on the refund
            // date, so its share of the re-aged interest is recognized, but nothing from the installments after it.
            assertEquals(0.54, interestRefundAmount, 0.001,
                    "Interest Refund must not include interest attributable to periods after the refund date");
        });
    }
}
