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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.LongConsumer;
import org.apache.fineract.client.models.FloatingRateCreateRequest;
import org.apache.fineract.client.models.FloatingRateCreateResponse;
import org.apache.fineract.client.models.FloatingRatePeriodRequest;
import org.apache.fineract.client.models.FloatingRateUpdateRequest;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.junit.jupiter.api.Test;

/**
 * Integration test for Inconsistent Interest Recalculation between exact repayment and over-payment for Cumulative Loan
 * with Floating Rates.
 *
 * @see org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanApplicationTerms#updateAnnualNominalInterestRate
 */
public class FloatingRateInterestRecalculationTest extends FeignLoanTestBase {

    private static final BigDecimal INITIAL_INTEREST_RATE = new BigDecimal("12");
    private static final BigDecimal CHANGED_INTEREST_RATE = new BigDecimal("6");

    @Test
    void backdatedRepaymentPostedOnRateChangeDatePreservesTheInterestSplit() {
        runAt("01 February 2024", () -> {
            Long rateId = createFloatingRateWithSinglePeriod(INITIAL_INTEREST_RATE, "01 March 2024");
            Long productId = createCumulativeFloatingRateLoanProduct(rateId, accountHelper.createAssetAccount("floatingRateAsset"),
                    accountHelper.createIncomeAccount("floatingRateIncome"), accountHelper.createExpenseAccount("floatingRateExpense"),
                    accountHelper.createLiabilityAccount("floatingRateOverpayment"));
            Long clientId = createClient();

            updateBusinessDate("15 March 2024");
            Long loanId = createAndDisburseLoan(clientId, productId, "15 March 2024");
            addFloatingRatePeriod(rateId, CHANGED_INTEREST_RATE, "01 May 2024");
            var first = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().get(1);

            updateBusinessDate("01 May 2024");
            makeRepayment("15 April 2024", first.getTotalDueForPeriod().floatValue(), loanId);

            var second = getLoanDetails(loanId).getRepaymentSchedule().getPeriods().get(2);
            // The repayment is effective on 15 April. Only the rate changes on the posting date, 1 May.
            // On 9,211.51 outstanding, 16/30 of a month at 12% is 49.13 and 14/31 at 6% is 20.80.
            assertThat(first.getPrincipalLoanBalanceOutstanding()).isEqualByComparingTo("9211.51");
            assertThat(second.getInterestDue()).isEqualByComparingTo("69.93");
        });
    }

    @Test
    public void testExactRepaymentRecalculatesEmiOnFloatingRateChange() {
        runFloatingRateRecalculationScenario(false);
    }

    @Test
    public void testOverPaymentRecalculatesEmiOnFloatingRateChange() {
        runFloatingRateRecalculationScenario(true);
    }

    /**
     * FINERACT-2921: a floating rate period added after the loan is already active has no repayment to trigger
     * recalculation - only the nightly "Recalculate Interest For Loans" job selects it. That selection used to filter
     * on m_floating_rates_periods.created_date, which is never written (the entity only populates created_on_utc via
     * JPA auditing), so the job never picked up loans affected by a rate change like this one.
     */
    @Test
    public void testScheduledJobRecalculatesEmiOnFloatingRateChangeAddedAfterDisbursement() {
        runFloatingRateChangeAfterDisbursementScenario("job",
                loanId -> SchedulerJobHelper.executeAndAwaitJob("Recalculate Interest For Loans"));
    }

    /**
     * FINERACT-3559: the Loan COB business step also recalculates the interest after a floating rate change. The loan
     * has no overdue installment, thus only the rate change starts the recalculation.
     */
    @Test
    public void testLoanCobRecalculatesEmiOnFloatingRateChangeAddedAfterDisbursement() {
        new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient()).updateSteps("LOAN_CLOSE_OF_BUSINESS",
                "APPLY_CHARGE_TO_OVERDUE_LOANS", "LOAN_DELINQUENCY_CLASSIFICATION", "CHECK_LOAN_REPAYMENT_DUE",
                "CHECK_LOAN_REPAYMENT_OVERDUE", "UPDATE_LOAN_ARREARS_AGING", "ADD_PERIODIC_ACCRUAL_ENTRIES",
                "EXTERNAL_ASSET_OWNER_TRANSFER", "CHECK_DUE_INSTALLMENTS", "ACCRUAL_ACTIVITY_POSTING", "LOAN_INTEREST_RECALCULATION");
        runFloatingRateChangeAfterDisbursementScenario("COB", this::executeInlineCOB);
    }

    private void runFloatingRateChangeAfterDisbursementScenario(String trigger, LongConsumer recalculation) {
        runAt("01 February 2024", () -> {
            Long floatingRateId = createFloatingRateWithSinglePeriod(INITIAL_INTEREST_RATE, "01 March 2024");

            final Account assetAccount = accountHelper.createAssetAccount("floatingRateAsset2");
            final Account incomeAccount = accountHelper.createIncomeAccount("floatingRateIncome2");
            final Account expenseAccount = accountHelper.createExpenseAccount("floatingRateExpense2");
            final Account overpaymentAccount = accountHelper.createLiabilityAccount("floatingRateOverpayment2");

            Long loanProductId = createCumulativeFloatingRateLoanProduct(floatingRateId, assetAccount, incomeAccount, expenseAccount,
                    overpaymentAccount);
            assertNotNull(loanProductId);

            final Long clientId = createClient();

            updateBusinessDate("15 March 2024");
            final Long loanId = createAndDisburseLoan(clientId, loanProductId, "15 March 2024");
            assertNotNull(loanId);

            BigDecimal initialEmi = emiForPeriod(getLoanDetails(loanId), 2);
            assertNotNull(initialEmi, "Could not find initial EMI for period 2");

            // fromDate must be strictly after the business date, so add the period before advancing it - this is
            // just an input validation rule, unrelated to the bug (which is about created_on_utc, the row's
            // insert timestamp, not fromDate).
            addFloatingRatePeriod(floatingRateId, CHANGED_INTEREST_RATE, "17 March 2024");
            updateBusinessDate("20 March 2024");

            recalculation.accept(loanId);

            BigDecimal updatedEmi = emiForPeriod(getLoanDetails(loanId), 2);
            assertNotNull(updatedEmi, "Could not find updated EMI for period 2");
            assertTrue(updatedEmi.compareTo(initialEmi) < 0,
                    "Period 2 EMI (" + updatedEmi + ") should be lower than the initial EMI (" + initialEmi
                            + ") after the floating rate changed from " + INITIAL_INTEREST_RATE + "% to " + CHANGED_INTEREST_RATE
                            + "% via the " + trigger + ", with no repayment to trigger recalculation otherwise");
        });
    }

    private void runFloatingRateRecalculationScenario(boolean overPayment) {
        runAt("01 February 2024", () -> {
            Long floatingRateId = createFloatingRate();

            final Account assetAccount = accountHelper.createAssetAccount("floatingRateAsset");
            final Account incomeAccount = accountHelper.createIncomeAccount("floatingRateIncome");
            final Account expenseAccount = accountHelper.createExpenseAccount("floatingRateExpense");
            final Account overpaymentAccount = accountHelper.createLiabilityAccount("floatingRateOverpayment");

            Long loanProductId = createCumulativeFloatingRateLoanProduct(floatingRateId, assetAccount, incomeAccount, expenseAccount,
                    overpaymentAccount);
            assertNotNull(loanProductId);

            final Long clientId = createClient();

            updateBusinessDate("15 March 2024");
            final Long loanId = createAndDisburseLoan(clientId, loanProductId, "15 March 2024");
            assertNotNull(loanId);

            GetLoansLoanIdResponse initialLoan = getLoanDetails(loanId);
            assertNotNull(initialLoan.getRepaymentSchedule());
            List<GetLoansLoanIdRepaymentPeriod> initialPeriods = initialLoan.getRepaymentSchedule().getPeriods();

            BigDecimal initialEmi = null;
            for (GetLoansLoanIdRepaymentPeriod period : initialPeriods) {
                if (period.getPeriod() != null && period.getPeriod() == 1) {
                    initialEmi = period.getTotalDueForPeriod();
                    break;
                }
            }
            assertNotNull(initialEmi, "Could not find initial EMI for period 1");
            assertTrue(initialEmi.compareTo(BigDecimal.ZERO) > 0, "Initial EMI should be greater than zero");
            final BigDecimal capturedInitialEmi = initialEmi;

            updateBusinessDate("10 April 2024");
            String repaymentDate = "10 April 2024";
            float repaymentAmount = overPayment ? capturedInitialEmi.floatValue() + 0.01f : capturedInitialEmi.floatValue();
            makeRepayment(repaymentDate, repaymentAmount, loanId);

            GetLoansLoanIdResponse updatedLoan = getLoanDetails(loanId);
            assertNotNull(updatedLoan.getRepaymentSchedule());
            List<GetLoansLoanIdRepaymentPeriod> updatedPeriods = updatedLoan.getRepaymentSchedule().getPeriods();

            boolean foundRecalculatedPeriod = false;
            for (GetLoansLoanIdRepaymentPeriod period : updatedPeriods) {
                if (period.getPeriod() != null && period.getPeriod() > 1) {
                    BigDecimal updatedEmi = period.getTotalDueForPeriod();
                    assertNotNull(updatedEmi, "EMI for period " + period.getPeriod() + " should not be null");
                    assertTrue(updatedEmi.compareTo(capturedInitialEmi) < 0,
                            "Period " + period.getPeriod() + " EMI (" + updatedEmi + ") should be lower than initial EMI ("
                                    + capturedInitialEmi + ") after rate drop from " + INITIAL_INTEREST_RATE + "% to "
                                    + CHANGED_INTEREST_RATE + "%");
                    foundRecalculatedPeriod = true;
                }
            }
            assertTrue(foundRecalculatedPeriod, "Should have found at least one recalculated period after the rate change");
        });
    }

    private BigDecimal emiForPeriod(GetLoansLoanIdResponse loan, int periodNumber) {
        assertNotNull(loan.getRepaymentSchedule());
        for (GetLoansLoanIdRepaymentPeriod period : loan.getRepaymentSchedule().getPeriods()) {
            if (period.getPeriod() != null && period.getPeriod() == periodNumber) {
                return period.getTotalDueForPeriod();
            }
        }
        return null;
    }

    private Long createFloatingRateWithSinglePeriod(BigDecimal rate, String fromDate) {
        FloatingRatePeriodRequest period = new FloatingRatePeriodRequest().fromDate(fromDate).interestRate(rate)
                .isDifferentialToBaseLendingRate(false).locale("en").dateFormat("dd MMMM yyyy");
        FloatingRateCreateRequest floatingRateRequest = new FloatingRateCreateRequest()
                .name(Utils.uniqueRandomStringGenerator("FLOAT_RATE_", 6)).isBaseLendingRate(false).isActive(true)
                .ratePeriods(List.of(period));
        FloatingRateCreateResponse response = ok(() -> fineractClient().floatingRates().createFloatingRate(floatingRateRequest));
        assertNotNull(response);
        assertNotNull(response.getResourceId());
        return response.getResourceId();
    }

    private void addFloatingRatePeriod(Long floatingRateId, BigDecimal rate, String fromDate) {
        FloatingRatePeriodRequest newPeriod = new FloatingRatePeriodRequest().fromDate(fromDate).interestRate(rate)
                .isDifferentialToBaseLendingRate(false).locale("en").dateFormat("dd MMMM yyyy");
        FloatingRateUpdateRequest updateRequest = new FloatingRateUpdateRequest().ratePeriods(List.of(newPeriod));
        ok(() -> fineractClient().floatingRates().updateFloatingRate(floatingRateId, updateRequest));
    }

    private Long createFloatingRate() {
        FloatingRatePeriodRequest initialPeriod = new FloatingRatePeriodRequest().fromDate("01 March 2024")
                .interestRate(INITIAL_INTEREST_RATE).isDifferentialToBaseLendingRate(false).locale("en").dateFormat("dd MMMM yyyy");

        FloatingRatePeriodRequest changedPeriod = new FloatingRatePeriodRequest().fromDate("01 April 2024")
                .interestRate(CHANGED_INTEREST_RATE).isDifferentialToBaseLendingRate(false).locale("en").dateFormat("dd MMMM yyyy");

        FloatingRateCreateRequest floatingRateRequest = new FloatingRateCreateRequest()
                .name(Utils.uniqueRandomStringGenerator("FLOAT_RATE_", 6)).isBaseLendingRate(false).isActive(true)
                .ratePeriods(List.of(initialPeriod, changedPeriod));

        FloatingRateCreateResponse response = ok(() -> fineractClient().floatingRates().createFloatingRate(floatingRateRequest));
        assertNotNull(response);
        assertNotNull(response.getResourceId());
        return response.getResourceId();
    }

    private Long createCumulativeFloatingRateLoanProduct(Long floatingRateId, Account... accounts) {
        return createLoanProduct(new LoanProductTestBuilder().withPrincipal("10000").withNumberOfRepayments("12").withRepaymentTypeAsMonth()
                .withRepaymentAfterEvery("1").withInterestTypeAsDecliningBalance().withAmortizationTypeAsEqualInstallments()
                .withInterestCalculationPeriodTypeAsRepaymentPeriod(true)
                .withInterestRecalculationDetails(LoanProductTestBuilder.RECALCULATION_COMPOUNDING_METHOD_NONE,
                        LoanProductTestBuilder.RECALCULATION_STRATEGY_REDUCE_EMI_AMOUN,
                        LoanProductTestBuilder.INTEREST_APPLICABLE_STRATEGY_ON_PRE_CLOSE_DATE)
                .withInterestRecalculationRestFrequencyDetails(LoanProductTestBuilder.RECALCULATION_FREQUENCY_TYPE_DAILY, "1", null, null)
                .withDaysInMonth("30").withDaysInYear("360").withAccountingRulePeriodicAccrual(accounts).buildRequest()//
                .interestRatePerPeriod(null)//
                .interestRateFrequencyType(null)//
                .isLinkedToFloatingInterestRates(true)//
                .floatingRatesId(floatingRateId)//
                .interestRateDifferential(BigDecimal.ZERO)//
                .isFloatingInterestRateCalculationAllowed(true)//
                .minDifferentialLendingRate(BigDecimal.ZERO)//
                .defaultDifferentialLendingRate(BigDecimal.ZERO)//
                .maxDifferentialLendingRate(BigDecimal.valueOf(50)));
    }

    private Long createAndDisburseLoan(Long clientId, Long loanProductId, String disburseDateStr) {
        // the product supplies the rate, so the application sends no interestRatePerPeriod
        final Long loanId = applyForLoan(LoanRequestBuilders
                .legacyIndividualApplication(clientId, loanProductId, "10000", 12, null, disburseDateStr).isFloatingInterestRate(true)//
                .interestRateDifferential(BigDecimal.ZERO));
        approveLoan(loanId, approveLoanRequest(10000.0, disburseDateStr));
        disburseLoanWithNetDisbursalAmount(loanId, disburseDateStr, "10000");
        return loanId;
    }
}
