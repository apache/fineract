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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.NoteCreateRequest;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * An overdue loan with an outdated interest schedule model must get the same installments, balances and accruals as a
 * loan with a current model. The rebuild of the outdated model does not change the installments. When the rebuilt model
 * was saved for the current business date, the next interest recalculation found no change, and the installments of a
 * loan past maturity stayed behind the model.
 */
public class FeignOutdatedProgressiveLoanModelTest extends FeignLoanTestBase {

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

    @ParameterizedTest(name = "same as repayment period rest: {0}")
    @ValueSource(booleans = { false, true })
    void modelRebuiltInCloseOfBusinessAfterMaturity(boolean restOnRepaymentPeriod) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long currentLoanId = createLoan(restOnRepaymentPeriod);
            Long outdatedLoanId = createLoan(restOnRepaymentPeriod);

            updateBusinessDate("10 May 2026");
            outdateModel(outdatedLoanId);

            executeInlineCOB(List.of(currentLoanId, outdatedLoanId));

            assertInterestCharged(40.0, outdatedLoanId);
            assertSameLoan(currentLoanId, outdatedLoanId);
        });
    }

    @ParameterizedTest(name = "same as repayment period rest: {0}")
    @ValueSource(booleans = { false, true })
    void modelRebuiltByWriteRequestOnMaturityDate(boolean restOnRepaymentPeriod) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long currentLoanId = createLoan(restOnRepaymentPeriod);
            Long outdatedLoanId = createLoan(restOnRepaymentPeriod);

            updateBusinessDate("01 May 2026");
            outdateModel(outdatedLoanId);
            addNote(outdatedLoanId);

            executeInlineCOB(List.of(currentLoanId, outdatedLoanId));
            assertInterestCharged(40.0, outdatedLoanId);
            assertSameLoan(currentLoanId, outdatedLoanId);

            // the accrual of the maturity date depends on the interest of the installments
            updateBusinessDate("02 May 2026");
            executeInlineCOB(List.of(currentLoanId, outdatedLoanId));
            assertInterestCharged(40.0, outdatedLoanId);
            assertSameLoan(currentLoanId, outdatedLoanId);
        });
    }

    @ParameterizedTest(name = "same as repayment period rest: {0}")
    @ValueSource(booleans = { false, true })
    void modelRebuiltByWriteRequestBeforeMaturity(boolean restOnRepaymentPeriod) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long currentLoanId = createLoan(restOnRepaymentPeriod);
            Long outdatedLoanId = createLoan(restOnRepaymentPeriod);

            updateBusinessDate("10 April 2026");
            outdateModel(outdatedLoanId);
            addNote(outdatedLoanId);

            // the close of business on the day of the rebuild
            executeInlineCOB(List.of(currentLoanId, outdatedLoanId));
            assertInterestCharged(restOnRepaymentPeriod ? 40.0 : 34.83, outdatedLoanId);
            assertSameLoan(currentLoanId, outdatedLoanId);

            updateBusinessDate("10 May 2026");
            executeInlineCOB(List.of(currentLoanId, outdatedLoanId));
            assertInterestCharged(40.0, outdatedLoanId);
            assertSameLoan(currentLoanId, outdatedLoanId);
        });
    }

    /**
     * A model without a saved date is built up to the current business date, and the installments are not changed. This
     * is also the state of a loan whose model was rebuilt before the rebuild kept the saved date.
     */
    @ParameterizedTest(name = "same as repayment period rest: {0}")
    @ValueSource(booleans = { false, true })
    void installmentsBehindCurrentModelAreUpdatedAfterMaturity(boolean restOnRepaymentPeriod) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long currentLoanId = createLoan(restOnRepaymentPeriod);
            Long behindLoanId = createLoan(restOnRepaymentPeriod);

            updateBusinessDate("10 May 2026");
            deleteModel(behindLoanId);
            addNote(behindLoanId);
            assertInterestCharged(25.13, behindLoanId);

            updateBusinessDate("12 May 2026");
            executeInlineCOB(List.of(currentLoanId, behindLoanId));

            // the saved models differ, because they are saved for different dates
            assertInterestCharged(40.0, behindLoanId);
            assertSameBalances(currentLoanId, behindLoanId);
        });
    }

    private Long createLoan(boolean restOnRepaymentPeriod) {
        Long clientId = createClient(DISBURSEMENT_DATE);
        Long productId = createLoanProduct(progressiveWithInterestRecalculation(restOnRepaymentPeriod));
        Long loanId = applyForLoan(LoanRequestBuilders.applyProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, 1000.0, 4, 12.0));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, DISBURSEMENT_DATE));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(1000.0, DISBURSEMENT_DATE));
        return loanId;
    }

    private void outdateModel(Long loanId) {
        ok(() -> fineractClient().progressiveLoan().outdateInternalProgressiveLoan(loanId));
    }

    private void deleteModel(Long loanId) {
        ok(() -> fineractClient().progressiveLoan().deleteInternalProgressiveLoan(loanId));
    }

    /**
     * A write request that rebuilds the outdated model and changes nothing on the loan itself.
     */
    private void addNote(Long loanId) {
        ok(() -> fineractClient().notes().addNewNote("loans", loanId, new NoteCreateRequest().note("model rebuild")));
    }

    private void assertInterestCharged(double expected, Long loanId) {
        assertEquals(expected, Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getInterestCharged()));
    }

    private void assertSameLoan(Long expectedLoanId, Long actualLoanId) {
        assertSameBalances(expectedLoanId, actualLoanId);
        assertEquals(fetchModel(expectedLoanId), fetchModel(actualLoanId), "model");
    }

    private void assertSameBalances(Long expectedLoanId, Long actualLoanId) {
        GetLoansLoanIdResponse expected = getLoanDetails(expectedLoanId);
        GetLoansLoanIdResponse actual = getLoanDetails(actualLoanId);
        assertEquals(periodRows(expected), periodRows(actual), "schedule");
        assertEquals(transactionRows(expected), transactionRows(actual), "transactions");
        assertEquals(Utils.getDoubleValue(expected.getSummary().getTotalOutstanding()),
                Utils.getDoubleValue(actual.getSummary().getTotalOutstanding()), "total outstanding");
    }

    private Map<String, Object> fetchModel(Long loanId) {
        return ok(() -> fineractClient().progressiveLoan().retrieveOneInternalProgressiveLoan(loanId));
    }

    private static List<String> periodRows(GetLoansLoanIdResponse loan) {
        return loan.getRepaymentSchedule().getPeriods().stream().map(FeignOutdatedProgressiveLoanModelTest::periodRow).toList();
    }

    private static String periodRow(GetLoansLoanIdRepaymentPeriod period) {
        return period.getDueDate() + " principal " + Utils.getDoubleValue(period.getPrincipalDue()) + " interest "
                + Utils.getDoubleValue(period.getInterestDue());
    }

    private static List<String> transactionRows(GetLoansLoanIdResponse loan) {
        return loan.getTransactions().stream()
                .map(t -> t.getType().getCode() + " " + t.getDate() + " " + Utils.getDoubleValue(t.getAmount())).toList();
    }

    private PostLoanProductsRequest progressiveWithInterestRecalculation(boolean restOnRepaymentPeriod) {
        return customizeProduct(create4IProgressive(), p -> p//
                .numberOfRepayments(4)//
                .interestRatePerPeriod(12.0)//
                .recalculationRestFrequencyType(restOnRepaymentPeriod ? LoanTestData.RecalculationRestFrequencyType.SAME_AS_REPAYMENT_PERIOD
                        : LoanTestData.RecalculationRestFrequencyType.DAILY)//
                .preClosureInterestCalculationStrategy(
                        restOnRepaymentPeriod ? LoanTestData.PreClosureInterestCalculationStrategy.TILL_REST_FREQUENCY_DATE
                                : LoanTestData.PreClosureInterestCalculationStrategy.TILL_PRE_CLOSE_DATE)//
                .multiDisburseLoan(false)//
                .disallowExpectedDisbursements(false)//
                .maxTrancheCount(null)//
                .outstandingLoanBalance(null));
    }
}
