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

import java.math.BigDecimal;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;

public class LoanUndoDisbursalAccrualTest extends FeignLoanTestBase {

    @Test
    public void redisbursedCumulativeLoanAccruesSameInterestAsLoanThatWasNeverUndone() {
        final Long[] loanIds = new Long[2];
        runAt("01 January 2026", () -> {
            final Long clientId = createClient("01 January 2026");
            final Long loanProductId = createLoanProduct(fourInstallmentsCumulativeTemplate()
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY).multiDisburseLoan(true)
                    .maxTrancheCount(2).outstandingLoanBalance(10000.0).disallowExpectedDisbursements(true));
            loanIds[0] = createLoanWithFirstTranche(clientId, loanProductId);
            loanIds[1] = createLoanWithFirstTranche(clientId, loanProductId);
        });
        runAt("15 February 2026", () -> {
            runPeriodicAccrualAccounting("15 February 2026");

            undoDisbursement(loanIds[1]);
            disburseLoan(loanIds[1], LoanRequestBuilders.disburseLoan(1000.0, "01 January 2026"));
            runPeriodicAccrualAccounting("15 February 2026");

            final BigDecimal expected = accruedInterest(getLoanDetails(loanIds[0]));
            assertThat(expected).isPositive();
            assertThat(accruedInterest(getLoanDetails(loanIds[1]))).isEqualByComparingTo(expected);
        });
    }

    private Long createLoanWithFirstTranche(final Long clientId, final Long loanProductId) {
        final Long loanId = applyForLoan(
                LoanRequestBuilders.applyCumulativeLoan(clientId, loanProductId, "01 January 2026", 2000.0, 4, 12.0)
                        .maxOutstandingLoanBalance(BigDecimal.valueOf(10000)));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(2000.0, "01 January 2026"));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(1000.0, "01 January 2026"));
        return loanId;
    }

    private static BigDecimal accruedInterest(final GetLoansLoanIdResponse loan) {
        return loan.getTransactions().stream()
                .filter(t -> Boolean.TRUE.equals(t.getType().getAccrual()) && !Boolean.TRUE.equals(t.getManuallyReversed()))
                .map(t -> t.getInterestPortion() == null ? BigDecimal.ZERO : t.getInterestPortion())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
