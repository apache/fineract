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
package org.apache.fineract.integrationtests.loan.repayment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.TransactionProcessingStrategyCode;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * Two repayments on the same date must keep their original order when a back-dated repayment makes Fineract
 * reverse-replay them (acceptance criteria of FINERACT-1946).
 */
class LoanSameDayRepaymentOrderAfterBackdatedReplayTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "01 January 2026";
    private static final double PRINCIPAL = 10000.0;
    private static final int NUMBER_OF_REPAYMENTS = 4;
    private static final double MONTHLY_INTEREST_RATE = 2.0;

    @Test
    void sameDayRepaymentsKeepTheirOrderAfterBackdatedRepayment_cumulative() {
        runScenarioAndVerify(TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY);
    }

    // Control: the progressive processor already keeps the order, so this one passes
    @Test
    void sameDayRepaymentsKeepTheirOrderAfterBackdatedRepayment_progressive() {
        runScenarioAndVerify(TransactionProcessingStrategyCode.ADVANCED_PAYMENT_ALLOCATION_STRATEGY);
    }

    private void runScenarioAndVerify(String repaymentStrategy) {
        AtomicReference<Long> loanIdRef = new AtomicReference<>();

        // Section 1: a disbursed loan whose first installment has interest to split
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoanWithInterest(repaymentStrategy);
            loanIdRef.set(loanId);
            verifyFirstInstallment(loanId, 200.0, 2626.24);
        });

        // Section 2: repayments A-D. "Today" is 8 January, so the 5 and 4 January repayments are back-dated
        runAt("08 January 2026", () -> {
            Long loanId = loanIdRef.get();
            addRepayment(loanId, repayment(1000.0, "08 January 2026")); // A
            addRepayment(loanId, repayment(3000.0, "08 January 2026")); // B
            addRepayment(loanId, repayment(100.0, "05 January 2026")); // C
            addRepayment(loanId, repayment(50.0, "04 January 2026")); // D
        });

        // Section 3: the 1,000 was paid first, so it must still take the interest first (FINERACT-1946)
        LocalDate sameDay = LocalDate.of(2026, 1, 8);
        verifyActiveRepayment(loanIdRef.get(), sameDay, 1000.0, 950.0, 50.0);
        verifyActiveRepayment(loanIdRef.get(), sameDay, 3000.0, 2848.52, 151.48);
    }

    private Long createDisbursedLoanWithInterest(String repaymentStrategy) {
        Long clientId = createClient(DISBURSEMENT_DATE);

        PostLoanProductsRequest product = create4Period1MonthLongWithoutInterestProduct(repaymentStrategy)//
                .interestRatePerPeriod(MONTHLY_INTEREST_RATE)//
                // the template rounds installments to whole units (2626.00); without rounding they are 2626.24
                .installmentAmountInMultiplesOf(null);
        if (TransactionProcessingStrategyCode.ADVANCED_PAYMENT_ALLOCATION_STRATEGY.equals(repaymentStrategy)) {
            // the template pays principal before interest; use the old processor's order so both types split payments
            // alike
            product.paymentAllocation(List.of(LoanRequestBuilders.paymentAllocation("DEFAULT", "NEXT_INSTALLMENT", "PAST_DUE_PENALTY",
                    "PAST_DUE_FEE", "PAST_DUE_INTEREST", "PAST_DUE_PRINCIPAL", "DUE_PENALTY", "DUE_FEE", "DUE_INTEREST", "DUE_PRINCIPAL",
                    "IN_ADVANCE_PENALTY", "IN_ADVANCE_FEE", "IN_ADVANCE_INTEREST", "IN_ADVANCE_PRINCIPAL")));
        }
        Long productId = createLoanProduct(product);

        // LoanRequestBuilders.applyLoan sets the rate to zero, and the application's rate overrides the product's
        PostLoansRequest application = LoanRequestBuilders
                .applyLoan(clientId, productId, DISBURSEMENT_DATE, PRINCIPAL, NUMBER_OF_REPAYMENTS)//
                .interestRatePerPeriod(BigDecimal.valueOf(MONTHLY_INTEREST_RATE))//
                .transactionProcessingStrategyCode(repaymentStrategy);
        Long loanId = applyForLoan(application);

        approveLoan(loanId, approveLoanRequest(PRINCIPAL, DISBURSEMENT_DATE));
        disburseLoan(loanId, BigDecimal.valueOf(PRINCIPAL), DISBURSEMENT_DATE);
        return loanId;
    }

    private void verifyFirstInstallment(Long loanId, double expectedInterest, double expectedTotal) {
        GetLoansLoanIdRepaymentPeriod firstInstallment = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream()
                .filter(period -> Integer.valueOf(1).equals(period.getPeriod())).findFirst().orElseThrow();
        assertEquals(expectedInterest, Utils.getDoubleValue(firstInstallment.getInterestDue()), "first installment interest");
        assertEquals(expectedTotal, Utils.getDoubleValue(firstInstallment.getTotalDueForPeriod()), "first installment total");
    }

    private void verifyActiveRepayment(Long loanId, LocalDate date, double amount, double expectedPrincipal, double expectedInterest) {
        GetLoansLoanIdTransactions repayment = getLoanDetails(loanId).getTransactions().stream()//
                .filter(transaction -> "Repayment".equals(transaction.getType().getValue()))//
                .filter(transaction -> !Boolean.TRUE.equals(transaction.getManuallyReversed()))//
                .filter(transaction -> date.equals(transaction.getDate()))//
                .filter(transaction -> amount == toDouble(transaction.getAmount()))//
                .findFirst().orElseThrow();
        assertEquals(expectedPrincipal, toDouble(repayment.getPrincipalPortion()), amount + " repayment principal");
        assertEquals(expectedInterest, toDouble(repayment.getInterestPortion()), amount + " repayment interest");
    }

    // the API leaves a zero portion empty (null); count it as 0
    private static double toDouble(BigDecimal value) {
        return value == null ? 0.0 : Utils.getDoubleValue(value);
    }
}
