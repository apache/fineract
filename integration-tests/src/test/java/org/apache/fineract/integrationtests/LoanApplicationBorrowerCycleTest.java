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
import org.apache.fineract.client.models.GetClientsLoanAccounts;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.Test;

public class LoanApplicationBorrowerCycleTest extends FeignLoanTestBase {

    @Test
    public void testFirstLoanApplicationOnBorrowerCycleProductSucceeds() {
        final Long clientId = createClient();

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder() //
                .withPrincipal("10000.00") //
                .withNumberOfRepayments("6") //
                .withRepaymentAfterEvery("1") //
                .withRepaymentTypeAsMonth() //
                .withinterestRatePerPeriod("2") //
                .withInterestRateFrequencyTypeAsMonths() //
                .withRepaymentStrategy(LoanProductTestBuilder.DEFAULT_STRATEGY) //
                .withAmortizationTypeAsEqualPrincipalPayment() //
                .withInterestTypeAsDecliningBalance() //
                .currencyDetails("0", "0") //
                .buildRequest(null) //
                .useBorrowerCycle(true));

        // the client has no loans for this product yet, so its loan counter lookup finds no rows
        final Long loanId = applyForLoan(
                LoanRequestBuilders.legacyIndividualApplication(clientId, loanProductId, "10000", 6, BigDecimal.valueOf(2), "12 July 2022") //
                        .interestType(LoanTestData.InterestType.FLAT) //
                        .submittedOnDate("10 July 2022"));

        assertNotNull(loanId);
    }

    @Test
    public void testManualCloseKeepsLoanCycles() {
        runAt("15 March 2024", () -> {
            final Long clientId = createClient();
            final Long loanProductId = createLoanProduct(new LoanProductTestBuilder() //
                    .withInArrearsTolerance("5") //
                    .buildRequest(null) //
                    .includeInBorrowerCycle(true));

            final Long firstLoanId = createApproveAndDisburseLoan(clientId, loanProductId, "01 January 2024", 1000.0, 1);
            final Long secondLoanId = createApproveAndDisburseLoan(clientId, loanProductId, "01 February 2024", 1000.0, 1);
            assertEquals(1, getLoanCycle(clientId, firstLoanId));
            assertEquals(2, getLoanCycle(clientId, secondLoanId));

            // 2 is left unpaid, which is within the arrears tolerance, so the loan stays active until it is closed
            // manually
            addRepayment(firstLoanId, repayment(998.0, "01 March 2024"));
            verifyLoanStatus(firstLoanId, LoanStatus.ACTIVE);
            closeLoan(firstLoanId, LoanRequestBuilders.closeLoan("01 March 2024"));
            verifyLoanStatus(firstLoanId, LoanStatus.CLOSED_OBLIGATIONS_MET);

            assertEquals(1, getLoanCycle(clientId, firstLoanId));
            assertEquals(2, getLoanCycle(clientId, secondLoanId));

            final Long thirdLoanId = createApproveAndDisburseLoan(clientId, loanProductId, "15 March 2024", 1000.0, 1);
            assertEquals(3, getLoanCycle(clientId, thirdLoanId));
        });
    }

    private Integer getLoanCycle(final Long clientId, final Long loanId) {
        return clientHelper.getClientAccounts(clientId).getLoanAccounts().stream() //
                .filter(account -> loanId.equals(account.getId())) //
                .map(GetClientsLoanAccounts::getLoanCycle) //
                .findFirst().orElseThrow();
    }
}
