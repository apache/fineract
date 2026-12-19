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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@Slf4j
public class LoanAccrualTransactionOnDisbursementByAccountingTypeTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "01 January 2024";
    private static final Double LOAN_AMOUNT = 1000.0;
    private static final double INTEREST_RATE_PER_PERIOD = 12.0; // 12% annual

    // Customizer to set non-zero interest rate on the loan application
    // (applyLoanRequest defaults to interestRatePerPeriod=0 which would result in no interest and no accrual)
    private static final Consumer<PostLoansRequest> WITH_INTEREST = request -> request
            .interestRatePerPeriod(BigDecimal.valueOf(INTEREST_RATE_PER_PERIOD));

    private static final int ACCOUNTING_NONE = 1;
    private static final int ACCOUNTING_CASH_BASED = 2;
    private static final int ACCOUNTING_ACCRUAL_PERIODIC = 3;
    private static final int ACCOUNTING_ACCRUAL_UPFRONT = 4;

    private static Stream<Arguments> accountingTypeCases() {
        return Stream.of(//
                // new behavior: allow-cash-and-non-cash-accrual = false
                Arguments.of("NONE, flag disabled", ACCOUNTING_NONE, false, false), //
                Arguments.of("CASH_BASED, flag disabled", ACCOUNTING_CASH_BASED, false, false), //
                Arguments.of("ACCRUAL_UPFRONT, flag disabled", ACCOUNTING_ACCRUAL_UPFRONT, false, true), //
                Arguments.of("ACCRUAL_PERIODIC, flag disabled", ACCOUNTING_ACCRUAL_PERIODIC, false, false), //
                // legacy behavior: allow-cash-and-non-cash-accrual = true (default)
                Arguments.of("NONE, flag enabled", ACCOUNTING_NONE, true, true), //
                Arguments.of("CASH_BASED, flag enabled", ACCOUNTING_CASH_BASED, true, true));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("accountingTypeCases")
    public void testAccrualTransactionOnDisbursementByAccountingType(String name, int accountingRule, boolean allowCashAndNonCashAccrual,
            boolean accrualExpected) {
        runAt(DISBURSEMENT_DATE, () -> {
            globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ALLOW_CASH_AND_NON_CASH_ACCRUAL,
                    new PutGlobalConfigurationsRequest().enabled(allowCashAndNonCashAccrual));
            try {
                PostClientsResponse client = clientHelper.createClient(ClientRequestBuilders.defaultClient());

                Long loanProductId = createLoanProduct(productRequest(accountingRule));
                Long loanId = applyAndApproveLoan(client.getClientId(), loanProductId, DISBURSEMENT_DATE, LOAN_AMOUNT, 1, WITH_INTEREST);
                disburseLoan(loanId, BigDecimal.valueOf(LOAN_AMOUNT), DISBURSEMENT_DATE);

                List<GetLoansLoanIdTransactions> accrualTransactions = getLoanDetails(loanId).getTransactions().stream()
                        .filter(t -> "Accrual".equals(t.getType().getValue())).toList();

                if (accrualExpected) {
                    assertEquals(1, accrualTransactions.size(), "Exactly one accrual transaction should be created at disbursement");
                    BigDecimal interestPortion = accrualTransactions.getFirst().getInterestPortion();
                    assertTrue(interestPortion != null && interestPortion.compareTo(BigDecimal.ZERO) > 0,
                            "Accrual transaction should have a positive interest portion");
                } else {
                    assertTrue(accrualTransactions.isEmpty(),
                            "No accrual transactions should be created at disbursement, but found: " + accrualTransactions.size());
                }
            } finally {
                globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ALLOW_CASH_AND_NON_CASH_ACCRUAL,
                        new PutGlobalConfigurationsRequest().enabled(true));
            }
        });
    }

    private PostLoanProductsRequest productRequest(int accountingRule) {
        // createOnePeriod30DaysPeriodicAccrualProduct uses ACCRUAL_PERIODIC with all GL accounts
        PostLoanProductsRequest request = createOnePeriod30DaysPeriodicAccrualProduct(INTEREST_RATE_PER_PERIOD)
                .accountingRule(accountingRule);
        if (accountingRule == ACCOUNTING_NONE) {
            request.fundSourceAccountId(null) //
                    .loanPortfolioAccountId(null) //
                    .transfersInSuspenseAccountId(null) //
                    .interestOnLoanAccountId(null) //
                    .incomeFromFeeAccountId(null) //
                    .incomeFromPenaltyAccountId(null) //
                    .incomeFromRecoveryAccountId(null) //
                    .writeOffAccountId(null) //
                    .overpaymentLiabilityAccountId(null) //
                    .receivableInterestAccountId(null) //
                    .receivableFeeAccountId(null) //
                    .receivablePenaltyAccountId(null) //
                    .goodwillCreditAccountId(null) //
                    .incomeFromGoodwillCreditInterestAccountId(null) //
                    .incomeFromGoodwillCreditFeesAccountId(null) //
                    .incomeFromGoodwillCreditPenaltyAccountId(null) //
                    .incomeFromChargeOffInterestAccountId(null) //
                    .incomeFromChargeOffFeesAccountId(null) //
                    .incomeFromChargeOffPenaltyAccountId(null) //
                    .chargeOffExpenseAccountId(null) //
                    .chargeOffFraudExpenseAccountId(null);
        } else if (accountingRule == ACCOUNTING_CASH_BASED) {
            request.receivableInterestAccountId(null) //
                    .receivableFeeAccountId(null) //
                    .receivablePenaltyAccountId(null);
        }
        return request;
    }
}
