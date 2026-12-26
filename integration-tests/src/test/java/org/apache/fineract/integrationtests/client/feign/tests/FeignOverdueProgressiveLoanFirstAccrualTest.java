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

import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.accounting.PeriodicAccrualAccountingHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The first accrual of an overdue progressive loan with interest recalculation must hold the full interest of all past
 * installments. The installments of such a loan can still hold the interest of the original schedule. The accrual read
 * the past installments before the interest recalculation updated them, and after maturity no later accrual added the
 * missing amount.
 */
public class FeignOverdueProgressiveLoanFirstAccrualTest extends FeignLoanTestBase {

    private static final String LOAN_COB = "LOAN_CLOSE_OF_BUSINESS";
    private static final String DISBURSEMENT_DATE = "01 January 2026";

    private static FeignBusinessStepHelper businessStepHelper;
    private static String[] originalSteps;

    @BeforeAll
    static void configureCobSteps() {
        businessStepHelper = new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient());
        originalSteps = businessStepHelper.getConfiguredBusinessStepsByJobName(LOAN_COB).getBusinessSteps().stream()
                .map(BusinessStep::getStepName).toArray(String[]::new);
        businessStepHelper.updateSteps(LOAN_COB, "ADD_PERIODIC_ACCRUAL_ENTRIES", "LOAN_INTEREST_RECALCULATION");
    }

    @AfterAll
    static void restoreCobSteps() {
        businessStepHelper.updateSteps(LOAN_COB, originalSteps);
    }

    @Test
    void firstCloseOfBusinessAfterMaturityAccruesFullInterest() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();

            updateBusinessDate("10 May 2026");
            executeInlineCOB(loanId);
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE), transaction(40.0, "Accrual", "01 May 2026"));
            verifyTRJournalEntries(getAccrualId(loanId), debit(getAssetAccountId("interestReceivable"), 40.0),
                    credit(getIncomeAccountId("interestIncome"), 40.0));

            updateBusinessDate("11 May 2026");
            executeInlineCOB(loanId);
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE), transaction(40.0, "Accrual", "01 May 2026"));

            // the payoff has no interest left to accrue
            addRepaymentForLoan(loanId, 1040.0, "11 May 2026");
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE), transaction(40.0, "Accrual", "01 May 2026"),
                    transaction(1040.0, "Repayment", "11 May 2026"));
        });
    }

    @Test
    void firstCloseOfBusinessBeforeMaturityAccruesFullInterestOfPastInstallments() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();

            updateBusinessDate("10 April 2026");
            executeInlineCOB(loanId);
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE),
                    transaction(32.67, "Accrual", "09 April 2026"));

            updateBusinessDate("11 April 2026");
            executeInlineCOB(loanId);
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE),
                    transaction(32.67, "Accrual", "09 April 2026"), transaction(0.33, "Accrual", "10 April 2026"));
        });
    }

    @Test
    void firstPeriodicAccrualRunAfterMaturityAccruesFullInterest() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();

            updateBusinessDate("20 May 2026");
            PeriodicAccrualAccountingHelper.runPeriodicAccrualAccounting("20 May 2026");
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE), transaction(40.0, "Accrual", "01 May 2026"));
        });
    }

    private Long createLoan() {
        Long clientId = createClient(DISBURSEMENT_DATE);
        Long productId = createLoanProduct(progressiveWithInterestRecalculation());
        Long loanId = applyForLoan(LoanRequestBuilders.applyProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, 1000.0, 4, 12.0));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, DISBURSEMENT_DATE));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(1000.0, DISBURSEMENT_DATE));
        return loanId;
    }

    private Long getAccrualId(Long loanId) {
        return getLoanDetails(loanId).getTransactions().stream().filter(t -> Boolean.TRUE.equals(t.getType().getAccrual())).findFirst()
                .map(GetLoansLoanIdTransactions::getId).orElseThrow();
    }

    private PostLoanProductsRequest progressiveWithInterestRecalculation() {
        return customizeProduct(create4IProgressive(), p -> p//
                .numberOfRepayments(4)//
                .interestRatePerPeriod(12.0)//
                .multiDisburseLoan(false)//
                .disallowExpectedDisbursements(false)//
                .maxTrancheCount(null)//
                .outstandingLoanBalance(null));
    }
}
