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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Function;
import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostGlClosuresRequest;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdChargesRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The interest of a progressive loan can change after the loan is accrued up to its last due date, for example when a
 * repayment is reversed or backdated after maturity. The next close of business must correct the accrual by the
 * difference, once, on the last due date.
 */
public class FeignProgressiveLoanAccrualAfterMaturityTest extends FeignLoanTestBase {

    private static final String LOAN_COB = "LOAN_CLOSE_OF_BUSINESS";
    private static final String DISBURSEMENT_DATE = "01 January 2024";
    private static final String REPAYMENT_DATE = "15 March 2024";
    private static final String LAST_DUE_DATE = "01 April 2024";
    private static final Long HEAD_OFFICE_ID = 1L;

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
    void reversedRepaymentAfterMaturityIncreasesTheAccrualOnce() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();
            updateBusinessDate(REPAYMENT_DATE);
            Long repaymentId = addRepaymentForLoan(loanId, 950.0, REPAYMENT_DATE);
            runCloseOfBusinessOn("02 April 2024", loanId);
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE),
                    transaction(950.0, "Repayment", REPAYMENT_DATE), transaction(24.90, "Accrual", LAST_DUE_DATE));

            updateBusinessDate("03 April 2024");
            undoRepayment(loanId, repaymentId, REPAYMENT_DATE);
            for (String date : new String[] { "04 April 2024", "05 April 2024", "06 April 2024" }) {
                runCloseOfBusinessOn(date, loanId);
                verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE),
                        reversedTransaction(950.0, "Repayment", REPAYMENT_DATE), transaction(24.90, "Accrual", LAST_DUE_DATE),
                        transaction(5.10, "Accrual", LAST_DUE_DATE));
            }
            verifyTRJournalEntries(getTransactionId(loanId, "5.10"), debit(getAssetAccountId("interestReceivable"), 5.10),
                    credit(getIncomeAccountId("interestIncome"), 5.10));
        });
    }

    @Test
    void backdatedRepaymentAfterMaturityDecreasesTheAccrualOnce() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();
            runCloseOfBusinessOn("02 April 2024", loanId);
            verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE), transaction(30.0, "Accrual", LAST_DUE_DATE));

            updateBusinessDate("03 April 2024");
            addRepaymentForLoan(loanId, 950.0, REPAYMENT_DATE);
            for (String date : new String[] { "04 April 2024", "05 April 2024", "06 April 2024" }) {
                runCloseOfBusinessOn(date, loanId);
                verifyTransactions(loanId, transaction(1000.0, "Disbursement", DISBURSEMENT_DATE),
                        transaction(950.0, "Repayment", REPAYMENT_DATE), transaction(30.0, "Accrual", LAST_DUE_DATE),
                        transaction(5.10, "Accrual Adjustment", LAST_DUE_DATE));
            }
            verifyTRJournalEntries(getTransactionId(loanId, "5.10"), credit(getAssetAccountId("interestReceivable"), 5.10),
                    debit(getIncomeAccountId("interestIncome"), 5.10));
        });
    }

    /**
     * The correction is on the last due date. When the accounting of that date is closed, the close of business must
     * not fail. It leaves the accrual as it is, and corrects it after the closure is removed.
     */
    @Test
    void closedAccountingDoesNotFailTheCloseOfBusiness() {
        verifyClosedAccounting(false);
    }

    /**
     * An active charge on the last due date makes each close of business calculate the accrual of that date again.
     */
    @Test
    void closedAccountingDoesNotFailTheCloseOfBusinessWithAChargeOnTheLastDueDate() {
        verifyClosedAccounting(true);
    }

    private void verifyClosedAccounting(boolean chargeOnLastDueDate) {
        String fee = chargeOnLastDueDate ? "10.00" : "0.00";
        // The repayment also pays the charge, so more principal is outstanding after it
        String interest = chargeOnLastDueDate ? "24.95" : "24.90";
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();
            updateBusinessDate(REPAYMENT_DATE);
            if (chargeOnLastDueDate) {
                addCharge(loanId, LAST_DUE_DATE);
            }
            Long repaymentId = addRepaymentForLoan(loanId, 950.0, REPAYMENT_DATE);
            runCloseOfBusinessOn("02 April 2024", loanId);
            updateBusinessDate("03 April 2024");
            undoRepayment(loanId, repaymentId, REPAYMENT_DATE);

            Long closureId = ok(() -> fineractClient().accountingClosure().createGLClosure(new PostGlClosuresRequest()
                    .officeId(HEAD_OFFICE_ID).closingDate(LocalDate.of(2024, 4, 1)).dateFormat("yyyy-MM-dd").locale("en"))).getResourceId();
            try {
                runCloseOfBusinessOn("04 April 2024", loanId);
                assertThat(getLoanDetails(loanId).getLastClosedBusinessDate()).isEqualTo(LocalDate.of(2024, 4, 3));
                verifyAccrued(loanId, interest, fee);
            } finally {
                executeVoid(() -> fineractClient().accountingClosure().deleteGLClosure(closureId));
            }

            runCloseOfBusinessOn("05 April 2024", loanId);
            verifyAccrued(loanId, "30.00", fee);
        });
    }

    /**
     * A charge that is due after maturity adds an installment without interest, and moves the last due date.
     */
    @Test
    void chargeAfterMaturityDoesNotRepeatTheCorrection() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();
            updateBusinessDate(REPAYMENT_DATE);
            Long repaymentId = addRepaymentForLoan(loanId, 950.0, REPAYMENT_DATE);
            runCloseOfBusinessOn("02 April 2024", loanId);
            addCharge(loanId, "10 April 2024");
            runCloseOfBusinessOn("12 April 2024", loanId);
            undoRepayment(loanId, repaymentId, REPAYMENT_DATE);

            for (String date : new String[] { "13 April 2024", "14 April 2024", "15 April 2024" }) {
                runCloseOfBusinessOn(date, loanId);
                verifyAccrued(loanId, "30.00", "10.00");
            }
        });
    }

    @Test
    void backdatedRepaymentDecreasesTheAccrualWithAChargeAfterMaturity() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan();
            runCloseOfBusinessOn("02 April 2024", loanId);
            addCharge(loanId, "10 April 2024");
            runCloseOfBusinessOn("12 April 2024", loanId);
            verifyAccrued(loanId, "30.00", "10.00");
            addRepaymentForLoan(loanId, 950.0, REPAYMENT_DATE);

            for (String date : new String[] { "13 April 2024", "14 April 2024", "15 April 2024" }) {
                runCloseOfBusinessOn(date, loanId);
                verifyAccrued(loanId, "24.90", "10.00");
            }
        });
    }

    /**
     * With this product setting the interest is calculated up to one day after the last due date.
     */
    @Test
    void backdatedRepaymentDecreasesTheAccrualWithInterestRecognitionOnDisbursementDate() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createLoan(progressiveWithInterestRecalculation().interestRecognitionOnDisbursementDate(true));
            runCloseOfBusinessOn("02 April 2024", loanId);
            verifyAccrued(loanId, "30.00", "0.00");
            updateBusinessDate("03 April 2024");
            addRepaymentForLoan(loanId, 950.0, REPAYMENT_DATE);

            for (String date : new String[] { "04 April 2024", "05 April 2024", "06 April 2024" }) {
                runCloseOfBusinessOn(date, loanId);
                verifyAccrued(loanId, "24.90", "0.00");
            }
        });
    }

    private void runCloseOfBusinessOn(String date, Long loanId) {
        updateBusinessDate(date);
        executeInlineCOB(loanId);
    }

    private void addCharge(Long loanId, String dueDate) {
        Long chargeId = chargesHelper.createLoanSpecifiedDueDateCharge(10.0, "EUR").getResourceId();
        addChargesForLoan(loanId, new PostLoansLoanIdChargesRequest().chargeId(chargeId).dateFormat(DATETIME_PATTERN).locale("en")
                .amount(10.0).dueDate(dueDate));
    }

    private void verifyAccrued(Long loanId, String interest, String fee) {
        assertThat(accrued(loanId, GetLoansLoanIdTransactions::getInterestPortion)).as("accrued interest").isEqualByComparingTo(interest);
        assertThat(accrued(loanId, GetLoansLoanIdTransactions::getFeeChargesPortion)).as("accrued fee").isEqualByComparingTo(fee);
    }

    private Long createLoan() {
        return createLoan(progressiveWithInterestRecalculation());
    }

    private Long createLoan(PostLoanProductsRequest product) {
        Long clientId = createClient(DISBURSEMENT_DATE);
        Long productId = createLoanProduct(product);
        Long loanId = applyForLoan(LoanRequestBuilders.applyProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, 1000.0, 3, 12.0));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, DISBURSEMENT_DATE));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(1000.0, DISBURSEMENT_DATE));
        return loanId;
    }

    private Long getTransactionId(Long loanId, String amount) {
        return getLoanDetails(loanId).getTransactions().stream().filter(t -> t.getAmount().compareTo(new BigDecimal(amount)) == 0)
                .findFirst().map(GetLoansLoanIdTransactions::getId).orElseThrow();
    }

    /**
     * The accrued amount of the loan: the accruals minus the accrual adjustments.
     */
    private BigDecimal accrued(Long loanId, Function<GetLoansLoanIdTransactions, BigDecimal> portion) {
        return getLoanDetails(loanId).getTransactions().stream().filter(t -> !Boolean.TRUE.equals(t.getManuallyReversed())).map(t -> {
            BigDecimal amount = Objects.requireNonNullElse(portion.apply(t), BigDecimal.ZERO);
            return switch (t.getType().getCode()) {
                case "loanTransactionType.accrual" -> amount;
                case "loanTransactionType.accrualAdjustment" -> amount.negate();
                default -> BigDecimal.ZERO;
            };
        }).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private PostLoanProductsRequest progressiveWithInterestRecalculation() {
        return customizeProduct(create4IProgressive(), p -> p//
                .numberOfRepayments(3)//
                .interestRatePerPeriod(12.0)//
                .multiDisburseLoan(false)//
                .disallowExpectedDisbursements(false)//
                .maxTrancheCount(null)//
                .outstandingLoanBalance(null));
    }
}
