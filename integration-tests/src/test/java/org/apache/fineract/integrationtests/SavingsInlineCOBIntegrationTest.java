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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.LongStream;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.BusinessStep;
import org.apache.fineract.client.models.GuarantorsRequest;
import org.apache.fineract.client.models.InlineJobRequest;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostSavingsAccountsSavingsAccountIdChargesRequest;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.SavingsAccountSubStatusEnumData;
import org.apache.fineract.client.models.SavingsAccountTransactionData;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGuarantorHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignLoanHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Validates the end-to-end execution of the Savings Close of Business (SAVINGS_COB) job triggered inline, mirroring the
 * way Loan COB is triggered through {@code POST /jobs/{jobName}/inline}.
 */
public class SavingsInlineCOBIntegrationTest extends FeignSavingsTestBase {

    // Default of fineract.api.body-item-size-limit.inline-loan-cob, which the savings inline COB shares with the loan
    // one.
    private static final int INLINE_COB_MAX_SAVINGS_IDS = 1000;
    private static final String SAVINGS_COB_JOB_NAME = "SAVINGS_COB";
    private static final String SAVINGS_JOURNAL_TRANSACTION_PREFIX = "S";
    private static final LocalDate ACTIVATION_DATE = LocalDate.of(2024, 1, 1);
    private static final String ACTIVATION_DATE_STRING = "01 January 2024";
    private static final BigDecimal DEPOSIT_AMOUNT = new BigDecimal("1000");
    // Monthly posting: the January period ends on 2024-01-31, so closing 2024-02-01 (business date 2024-02-02) is the
    // first COB day on which that period is due for posting.
    private static final LocalDate FIRST_PERIOD_END_DATE = LocalDate.of(2024, 1, 31);
    private static final LocalDate COB_DATE_AFTER_FIRST_PERIOD = LocalDate.of(2024, 2, 1);
    private static final int DAYS_IN_FIRST_PERIOD = 31;
    // Daily accruals are rounded one by one, the monthly posting once
    private static final BigDecimal ACCRUAL_ROUNDING_TOLERANCE = new BigDecimal("0.01");
    private static final BigDecimal MONTHLY_FEE_AMOUNT = new BigDecimal("100");
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd MMMM", Locale.ENGLISH);

    @AfterEach
    public void tearDown() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                new PutGlobalConfigurationsRequest().enabled(false));
        globalConfigurationHelper.updateGlobalConfiguration(
                GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING,
                new PutGlobalConfigurationsRequest().enabled(true));
    }

    @Test
    public void inlineSavingsCOBMovesAccountToInactiveSubStatus() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                new PutGlobalConfigurationsRequest().enabled(true));

        final LocalDate activationDate = LocalDate.of(2024, 1, 1);
        // Business date on the day the account is funded; COB date 45 days later so the account is well past the
        // product's 30-day inactivity threshold and should be flagged inactive by
        // UpdateSavingsDormantStatusBusinessStep.
        updateBusinessDate(BusinessDateType.BUSINESS_DATE, activationDate);
        updateBusinessDate(BusinessDateType.COB_DATE, activationDate.minusDays(1));

        final Long clientId = createClient();
        Assertions.assertNotNull(clientId);

        final Long savingsProductId = createDormancyTrackingSavingsProduct();
        Assertions.assertNotNull(savingsProductId);

        final Long savingsId = submitSavingsApplication(clientId, savingsProductId, "01 January 2024").getSavingsId();
        Assertions.assertNotNull(savingsId);

        approveSavings(savingsId, "01 January 2024");
        activateSavings(savingsId, "01 January 2024");
        deposit(savingsId, "5000", "01 January 2024");

        SavingsAccountSubStatusEnumData subStatus = savingsHelper.getSavingsSubStatus(savingsId);
        Assertions.assertTrue(subStatus.getNone(), "Savings sub-status should be NONE right after activation");

        // Advance the COB date past the inactivity threshold and run the Savings COB inline for this account only.
        final LocalDate cobDate = activationDate.plusDays(45);
        updateBusinessDate(BusinessDateType.BUSINESS_DATE, cobDate.plusDays(1));
        updateBusinessDate(BusinessDateType.COB_DATE, cobDate);

        executeInlineSavingsCOB(List.of(savingsId));

        subStatus = savingsHelper.getSavingsSubStatus(savingsId);
        Assertions.assertTrue(subStatus.getInactive(), "Savings sub-status should be INACTIVE after inline Savings COB");
    }

    @Test
    public void inlineSavingsCOBPostsInterestForElapsedPostingPeriod() {
        enableBusinessDateOnActivation();
        final Long savingsId = createFundedInterestBearingSavingsAccount();

        final BigDecimal balanceBeforeCOB = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();
        assertThat(balanceBeforeCOB).isEqualByComparingTo(DEPOSIT_AMOUNT);
        assertThat(activeInterestPostings(savingsId)).as("No interest must be posted before the COB runs").isEmpty();

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(savingsId));

        final List<SavingsAccountTransactionData> interestPostings = activeInterestPostings(savingsId);
        assertThat(interestPostings).as("Inline Savings COB must post interest exactly once for the elapsed January period").hasSize(1);
        final SavingsAccountTransactionData interestPosting = interestPostings.getFirst();
        final BigDecimal interestAmount = interestPosting.getAmount();
        assertThat(interestAmount).as("Interest posted on a positive balance with a positive rate").isNotNull()
                .isGreaterThan(BigDecimal.ZERO);
        assertThat(interestPosting.getDate()).as("Interest posting must be dated within the closed period, not after the COB date")
                .isIn(FIRST_PERIOD_END_DATE, COB_DATE_AFTER_FIRST_PERIOD);

        final BigDecimal balanceAfterCOB = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();
        assertThat(balanceAfterCOB).as("Balance must grow by exactly the posted interest")
                .isEqualByComparingTo(balanceBeforeCOB.add(interestAmount));

        assertJournalEntriesBalanced(interestPosting.getId(), interestAmount);
    }

    @Test
    public void inlineSavingsCOBPostsSameInterestWhenBackdatedTransactionsBeforePostingAreDisallowed() {
        enableBusinessDateOnActivation();
        // Same account twice: default config vs. backdated transactions before posting disallowed (pivot-date mode).
        final Long defaultConfigSavingsId = createFundedInterestBearingSavingsAccount();
        final Long pivotDateConfigSavingsId = createFundedInterestBearingSavingsAccount();

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(defaultConfigSavingsId));

        globalConfigurationHelper.updateGlobalConfiguration(
                GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING,
                new PutGlobalConfigurationsRequest().enabled(false));
        executeInlineSavingsCOB(List.of(pivotDateConfigSavingsId));

        final List<SavingsAccountTransactionData> defaultConfigPostings = activeInterestPostings(defaultConfigSavingsId);
        final List<SavingsAccountTransactionData> pivotDateConfigPostings = activeInterestPostings(pivotDateConfigSavingsId);
        assertThat(defaultConfigPostings).hasSize(1);
        assertThat(pivotDateConfigPostings).as("Inline Savings COB must post interest once with backdated transactions disallowed")
                .hasSize(1);

        final BigDecimal expectedInterest = defaultConfigPostings.getFirst().getAmount();
        final SavingsAccountTransactionData pivotDateConfigPosting = pivotDateConfigPostings.getFirst();
        assertThat(expectedInterest).isGreaterThan(BigDecimal.ZERO);
        assertThat(pivotDateConfigPosting.getAmount())
                .as("Interest posted with backdated transactions disallowed must equal the interest posted under the default configuration")
                .isEqualByComparingTo(expectedInterest);
        assertThat(pivotDateConfigPosting.getDate()).isEqualTo(defaultConfigPostings.getFirst().getDate());

        assertThat(savingsHelper.getSavingsSummary(pivotDateConfigSavingsId).getAccountBalance())
                .as("Summary must be recomputed from the full history, not from an empty pivot-date transaction list")
                .isEqualByComparingTo(DEPOSIT_AMOUNT.add(expectedInterest));
        assertJournalEntriesBalanced(pivotDateConfigPosting.getId(), expectedInterest);
    }

    @Test
    public void inlineSavingsCOBRunTwiceForSameDateDoesNotDuplicateInterestPosting() {
        enableBusinessDateOnActivation();
        final Long savingsId = createFundedInterestBearingSavingsAccount();

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(savingsId));

        final List<SavingsAccountTransactionData> postingsAfterFirstRun = activeInterestPostings(savingsId);
        assertThat(postingsAfterFirstRun).hasSize(1);
        final BigDecimal balanceAfterFirstRun = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();

        // Same COB date again: the account is already closed for it, so nothing must be posted a second time.
        executeInlineSavingsCOB(List.of(savingsId));

        final List<SavingsAccountTransactionData> postingsAfterSecondRun = activeInterestPostings(savingsId);
        assertThat(postingsAfterSecondRun).as("Re-running inline Savings COB for the same date must not post interest again").hasSize(1);
        assertThat(postingsAfterSecondRun.getFirst().getId()).as("The original interest posting must be kept, not replaced")
                .isEqualTo(postingsAfterFirstRun.getFirst().getId());
        assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance())
                .as("Balance must not change when inline Savings COB runs twice for the same date")
                .isEqualByComparingTo(balanceAfterFirstRun);
    }

    @Test
    public void inlineSavingsCOBAccruesInterestBeforePostingItOnPostingDate() {
        enableBusinessDateOnActivation();
        final Account interestPayableAccount = accountHelper.createLiabilityAccount();
        final Long savingsId = createFundedSavingsAccount(createAccrualBasedInterestBearingSavingsProduct(interestPayableAccount));

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(savingsId));

        final List<SavingsAccountTransactionData> januaryAccruals = activeAccrualsUpTo(savingsId, FIRST_PERIOD_END_DATE);
        assertThat(januaryAccruals).as("One accrual per day of the closed January period").hasSize(DAYS_IN_FIRST_PERIOD);
        final List<SavingsAccountTransactionData> interestPostings = activeInterestPostings(savingsId);
        assertThat(interestPostings).as("Interest must be posted once for the closed January period").hasSize(1);
        final SavingsAccountTransactionData interestPosting = interestPostings.getFirst();
        final BigDecimal postedInterest = interestPosting.getAmount();
        assertThat(postedInterest).isGreaterThan(BigDecimal.ZERO);

        // Accruals credit interest payable and the posting debits it: the payable must be funded when the posting
        // books.
        final BigDecimal accruedPayable = januaryAccruals.stream()
                .map(accrual -> interestPayableAmount(accrual.getId(), interestPayableAccount, "CREDIT"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal postedPayable = interestPayableAmount(interestPosting.getId(), interestPayableAccount, "DEBIT");
        assertThat(postedPayable).as("Interest posting must debit interest payable for the posted amount")
                .isEqualByComparingTo(postedInterest);
        assertThat(accruedPayable).as("January accruals must cover the January posting").isCloseTo(postedInterest,
                within(ACCRUAL_ROUNDING_TOLERANCE));
        assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance())
                .as("Accruals must not change the balance; only the posting does").isEqualByComparingTo(DEPOSIT_AMOUNT.add(postedInterest));

        executeInlineSavingsCOB(List.of(savingsId));
        assertThat(activeAccrualsUpTo(savingsId, FIRST_PERIOD_END_DATE)).as("Re-running must not duplicate accruals")
                .hasSize(DAYS_IN_FIRST_PERIOD);
        assertThat(activeInterestPostings(savingsId)).as("Re-running must not duplicate the posting").hasSize(1);
    }

    @Test
    public void inlineSavingsCOBAccruesOnlyTheRequestedAccounts() {
        enableBusinessDateOnActivation();
        final Long savingsProductId = createAccrualBasedInterestBearingSavingsProduct(accountHelper.createLiabilityAccount());
        final Long requestedSavingsId = createFundedSavingsAccount(savingsProductId);
        final Long otherSavingsId = createFundedSavingsAccount(savingsProductId);

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(requestedSavingsId));

        assertThat(activeAccrualsUpTo(requestedSavingsId, FIRST_PERIOD_END_DATE)).as("One accrual per day for the requested account")
                .hasSize(DAYS_IN_FIRST_PERIOD);
        assertThat(savingsTransactionHelper.getAccrualTransactions(otherSavingsId))
                .as("An account on the same product that was not in the request must not be accrued").isEmpty();
    }

    @Test
    public void inlineSavingsCOBPaysChargeDueOnInterestPostingDate() {
        enableBusinessDateOnActivation();
        final Long savingsId = createFundedInterestBearingSavingsAccount();
        // A monthly fee falling due on the last day of the first posting period: the posting and the charge payment
        // happen in the same COB run, on the same account instance, inside the same transaction.
        addMonthlyFeeDueOn(savingsId, FIRST_PERIOD_END_DATE, MONTHLY_FEE_AMOUNT);

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(savingsId));

        final List<SavingsAccountTransactionData> interestPostings = activeInterestPostings(savingsId);
        assertThat(interestPostings).as("Interest must still be posted once when a charge falls due on the posting date").hasSize(1);
        final List<SavingsAccountTransactionData> chargePayments = activeChargePayments(savingsId);
        assertThat(chargePayments).as("The fee due on the posting date must be paid once, in the same COB run").hasSize(1);
        final SavingsAccountTransactionData chargePayment = chargePayments.getFirst();
        assertThat(chargePayment.getAmount()).isEqualByComparingTo(MONTHLY_FEE_AMOUNT);
        assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance())
                .as("Balance must reflect both the posted interest and the paid fee")
                .isEqualByComparingTo(DEPOSIT_AMOUNT.add(interestPostings.getFirst().getAmount()).subtract(MONTHLY_FEE_AMOUNT));
        assertJournalEntriesBalanced(chargePayment.getId(), MONTHLY_FEE_AMOUNT);

        // Same COB date again: the account is already closed for it, nothing may be paid or posted twice.
        executeInlineSavingsCOB(List.of(savingsId));
        assertThat(activeChargePayments(savingsId)).as("Re-running must not pay the fee again").hasSize(1);
        assertThat(activeInterestPostings(savingsId)).as("Re-running must not post interest again").hasSize(1);
    }

    @Test
    public void inlineSavingsCOBSkipsChargeTheBalanceCannotCoverAndStillClosesTheAccount() {
        enableBusinessDateOnActivation();
        final Long savingsId = createFundedInterestBearingSavingsAccount();
        final BigDecimal unaffordableFee = DEPOSIT_AMOUNT.multiply(BigDecimal.TEN);
        final Long chargeId = addMonthlyFeeDueOn(savingsId, FIRST_PERIOD_END_DATE, unaffordableFee);

        moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
        executeInlineSavingsCOB(List.of(savingsId));

        assertThat(activeChargePayments(savingsId)).as("A fee the balance cannot cover is skipped, not paid").isEmpty();
        final List<SavingsAccountTransactionData> interestPostings = activeInterestPostings(savingsId);
        assertThat(interestPostings).as("The skipped fee must not fail the account's COB: its interest is still posted").hasSize(1);
        assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).as("Only the posted interest may change the balance")
                .isEqualByComparingTo(DEPOSIT_AMOUNT.add(interestPostings.getFirst().getAmount()));
        assertThat(BigDecimal.valueOf(getSavingsAccountCharge(savingsId, chargeId).getAmountOutstanding()))
                .as("The skipped fee stays outstanding in full").isEqualByComparingTo(unaffordableFee);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void inlineSavingsCOBSkipsMinimumBalanceShortfallAndPaysAfterTopUp(final boolean annual) {
        runAt(ACTIVATION_DATE_STRING, () -> withChargeStep(annual, () -> {
            updateBusinessDate(BusinessDateType.COB_DATE, ACTIVATION_DATE.minusDays(1));
            final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct().enforceMinRequiredBalance(true)
                    .minRequiredBalance(new BigDecimal("950"))).getResourceId();
            final Long savingsId = createFundedSavingsAccount(productId);
            final Long chargeId = addCOBFee(savingsId, annual);

            moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
            // Fees can override balance rules themselves; a later withdrawal makes the historical shortfall
            // enforceable.
            withdraw(savingsId, "1", COB_DATE_AFTER_FIRST_PERIOD.plusDays(1).format(DAY_MONTH_YEAR));
            executeInlineSavingsCOB(List.of(savingsId));
            assertSkippedCOBFee(savingsId, chargeId, annual);
            final BigDecimal balanceAfterSkip = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();
            executeInlineSavingsCOB(List.of(savingsId));
            assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).isEqualByComparingTo(balanceAfterSkip);

            // Exercise the chunk writer as well: the outstanding installment must not fail COB again the next day.
            moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD.plusDays(1));
            withdraw(savingsId, "1", COB_DATE_AFTER_FIRST_PERIOD.plusDays(2).format(DAY_MONTH_YEAR));
            schedulerHelper.executeAndAwaitJob("Savings COB");
            assertSkippedCOBFee(savingsId, chargeId, annual);

            deposit(savingsId, "200", COB_DATE_AFTER_FIRST_PERIOD.plusDays(2).format(DAY_MONTH_YEAR));
            final BigDecimal balanceBeforePayment = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();
            moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD.plusDays(2));
            executeInlineSavingsCOB(List.of(savingsId));
            // An annual fee remains dated before the later top-up, so only the current-date charge can use it.
            if (annual) {
                assertSkippedCOBFee(savingsId, chargeId, true);
            } else {
                assertThat(activeCOBFeePayments(savingsId, false)).hasSize(1);
                assertThat(activeCOBFeePayments(savingsId, false).getFirst().getAmount()).isEqualByComparingTo(MONTHLY_FEE_AMOUNT);
                assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance())
                        .isEqualByComparingTo(balanceBeforePayment.subtract(MONTHLY_FEE_AMOUNT));
                executeInlineSavingsCOB(List.of(savingsId));
                assertThat(activeCOBFeePayments(savingsId, false)).hasSize(1);
            }
        }));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void inlineSavingsCOBSkipsDatedGuarantorHoldShortfall(final boolean annual) {
        runAt(ACTIVATION_DATE_STRING, () -> withChargeStep(annual, () -> {
            updateBusinessDate(BusinessDateType.COB_DATE, ACTIVATION_DATE.minusDays(1));
            final Long savingsId = createFundedInterestBearingSavingsAccount();
            final Long chargeId = addCOBFee(savingsId, annual);
            final FeignLoanHelper loans = new FeignLoanHelper(fineractClient());
            final Long loanId = createGuarantorHold(loans, savingsId);
            try {
                assertThat(savingsHelper.getSavingsDetails(savingsId).getOnHoldFunds()).isEqualByComparingTo("950");
                moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
                withdraw(savingsId, "1", COB_DATE_AFTER_FIRST_PERIOD.plusDays(1).format(DAY_MONTH_YEAR));
                executeInlineSavingsCOB(List.of(savingsId));
                assertSkippedCOBFee(savingsId, chargeId, annual);
                executeInlineSavingsCOB(List.of(savingsId));
                assertSkippedCOBFee(savingsId, chargeId, annual);
            } finally {
                loans.undoApproval(loanId);
                loans.rejectLoan(loanId,
                        new PostLoansLoanIdRequest().rejectedOnDate(COB_DATE_AFTER_FIRST_PERIOD.plusDays(1).format(DAY_MONTH_YEAR))
                                .dateFormat("dd MMMM yyyy").locale("en"));
            }
        }));
    }

    @Test
    public void inlineSavingsCOBSkipsAnnualFeeWhenInterestCorrectionWouldBreachMinimum() {
        runAt(ACTIVATION_DATE_STRING, () -> withChargeStep(true, () -> {
            updateBusinessDate(BusinessDateType.COB_DATE, ACTIVATION_DATE.minusDays(1));
            final Long productId = createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct().enforceMinRequiredBalance(true)
                    .minRequiredBalance(new BigDecimal("100"))).getResourceId();
            final Long savingsId = createFundedSavingsAccount(productId);
            final Long chargeId = addCOBFee(savingsId, true);
            final FeignBusinessStepHelper steps = new FeignBusinessStepHelper(fineractClient());
            steps.updateSteps("SAVINGS_CLOSE_OF_BUSINESS", "POST_INTEREST_FOR_SAVINGS");
            moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD);
            executeInlineSavingsCOB(List.of(savingsId));
            final SavingsAccountTransactionData originalPosting = activeInterestPostings(savingsId).getFirst();
            final BigDecimal withdrawal = new BigDecimal("800").add(originalPosting.getAmount());
            withdraw(savingsId, withdrawal.toPlainString(), COB_DATE_AFTER_FIRST_PERIOD.plusDays(1).format(DAY_MONTH_YEAR));

            // Old interest would leave exactly 100 after the fee, but correcting January's interest leaves less.
            steps.updateSteps("SAVINGS_CLOSE_OF_BUSINESS", "POST_INTEREST_FOR_SAVINGS", "APPLY_ANNUAL_FEE_FOR_SAVINGS");
            moveCOBDateTo(COB_DATE_AFTER_FIRST_PERIOD.plusDays(1));
            executeInlineSavingsCOB(List.of(savingsId));

            assertThat(activeCOBFeePayments(savingsId, true)).isEmpty();
            assertThat(BigDecimal.valueOf(getSavingsAccountCharge(savingsId, chargeId).getAmountOutstanding()))
                    .isEqualByComparingTo(MONTHLY_FEE_AMOUNT);
            assertThat(activeInterestPostings(savingsId)).hasSize(1);
            assertThat(activeInterestPostings(savingsId).getFirst().getId()).isEqualTo(originalPosting.getId());
            assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).isEqualByComparingTo("200");
        }));
    }

    private void assertSkippedCOBFee(final Long savingsId, final Long chargeId, final boolean annual) {
        assertThat(activeCOBFeePayments(savingsId, annual)).as("Unaffordable fee must remain unpaid").isEmpty();
        assertThat(BigDecimal.valueOf(getSavingsAccountCharge(savingsId, chargeId).getAmountOutstanding()))
                .isEqualByComparingTo(MONTHLY_FEE_AMOUNT);
        assertThat(activeInterestPostings(savingsId)).as("Other COB work must commit despite the skipped fee").hasSize(1);
        assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).isGreaterThanOrEqualTo(DEPOSIT_AMOUNT);
    }

    private void withChargeStep(final boolean annual, final Runnable action) {
        final String jobName = "SAVINGS_CLOSE_OF_BUSINESS";
        final FeignBusinessStepHelper steps = new FeignBusinessStepHelper(fineractClient());
        final List<BusinessStep> original = steps.getConfiguredBusinessStepsByJobName(jobName).getBusinessSteps();
        try {
            // Isolate the annual path: the generic due-charge step otherwise also selects annual fees.
            steps.updateSteps(jobName, "POST_INTEREST_FOR_SAVINGS", annual ? "APPLY_ANNUAL_FEE_FOR_SAVINGS" : "PAY_DUE_SAVINGS_CHARGES");
            action.run();
        } finally {
            steps.updateBusinessSteps(jobName, original);
        }
    }

    private Long addCOBFee(final Long savingsId, final boolean annual) {
        if (!annual) {
            return addMonthlyFeeDueOn(savingsId, FIRST_PERIOD_END_DATE, MONTHLY_FEE_AMOUNT);
        }
        final Long definitionId = chargesHelper.createCharge(SavingsRequestBuilders.savingsAnnualFeeCharge()).getResourceId();
        return savingsChargeHelper.addChargeToSavings(savingsId,
                new PostSavingsAccountsSavingsAccountIdChargesRequest().chargeId(definitionId).amount(MONTHLY_FEE_AMOUNT.floatValue())
                        .dueDate(FIRST_PERIOD_END_DATE.format(DAY_MONTH_YEAR)).feeOnMonthDay(FIRST_PERIOD_END_DATE.format(DAY_MONTH))
                        .locale("en").dateFormat("dd MMMM yyyy").monthDayFormat("dd MMMM"))
                .getResourceId();
    }

    private List<SavingsAccountTransactionData> activeCOBFeePayments(final Long savingsId, final boolean annual) {
        return savingsTransactionHelper.getTransactions(savingsId).stream()
                .filter(t -> !Boolean.TRUE.equals(t.getReversed()) && t.getTransactionType() != null)
                .filter(t -> annual ? Boolean.TRUE.equals(t.getTransactionType().getAnnualFee())
                        : Boolean.TRUE.equals(t.getTransactionType().getPayCharge()))
                .toList();
    }

    private Long createGuarantorHold(final FeignLoanHelper loans, final Long savingsId) {
        final Long borrowerId = createClient();
        final Long productId = loans.createLoanProduct(new PostLoanProductsRequest()
                .name(Utils.uniqueRandomStringGenerator("COB_GUARANTEE_", 6)).shortName(Utils.uniqueRandomStringGenerator("", 4))
                .currencyCode("USD").digitsAfterDecimal(2).inMultiplesOf(0).principal(1000.0).numberOfRepayments(12).repaymentEvery(1)
                .repaymentFrequencyType(2L).interestRatePerPeriod(0.0).interestRateFrequencyType(2).amortizationType(1).interestType(0)
                .interestCalculationPeriodType(1).daysInMonthType(1).daysInYearType(1).isInterestRecalculationEnabled(false)
                .transactionProcessingStrategyCode("mifos-standard-strategy").accountingRule(1).holdGuaranteeFunds(true)
                .mandatoryGuarantee(BigDecimal.ZERO).minimumGuaranteeFromOwnFunds(BigDecimal.ZERO)
                .minimumGuaranteeFromGuarantor(BigDecimal.ZERO).dateFormat("dd MMMM yyyy").locale("en")).getResourceId();
        final Long loanId = loans.applyForLoan(LoanRequestBuilders.applyLoan(borrowerId, productId, ACTIVATION_DATE_STRING, 1000.0, 12))
                .getLoanId();
        final Long guarantorId = savingsHelper.getSavingsDetails(savingsId).getClientId();
        new FeignGuarantorHelper(fineractClient()).createGuarantor(loanId, new GuarantorsRequest().guarantorTypeId(1).entityId(guarantorId)
                .savingsId(savingsId).amount(new BigDecimal("950")).dateFormat("dd MMMM yyyy").locale("en"));
        loans.approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, ACTIVATION_DATE_STRING));
        return loanId;
    }

    @Test
    public void inlineSavingsCOBRejectsRequestOverItemSizeLimit() {
        final List<Long> savingsIds = LongStream.rangeClosed(1, INLINE_COB_MAX_SAVINGS_IDS + 1).boxed().toList();

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient().inlineJob().executeInlineJob(SAVINGS_COB_JOB_NAME, new InlineJobRequest().savingsIds(savingsIds)));

        Assertions.assertEquals(400, exception.getStatus());
        assertThat(exception.getResponseBody()).contains("Size of the savings IDs list cannot be over " + INLINE_COB_MAX_SAVINGS_IDS);
    }

    private void enableBusinessDateOnActivation() {
        globalConfigurationHelper.updateGlobalConfiguration(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                new PutGlobalConfigurationsRequest().enabled(true));
        updateBusinessDate(BusinessDateType.BUSINESS_DATE, ACTIVATION_DATE);
        updateBusinessDate(BusinessDateType.COB_DATE, ACTIVATION_DATE.minusDays(1));
    }

    private void updateBusinessDate(final BusinessDateType type, final LocalDate date) {
        businessDateHelper.updateBusinessDate(type.name(), date.toString());
    }

    private void moveCOBDateTo(final LocalDate cobDate) {
        updateBusinessDate(BusinessDateType.BUSINESS_DATE, cobDate.plusDays(1));
        updateBusinessDate(BusinessDateType.COB_DATE, cobDate);
    }

    /**
     * Creates an active account on {@link #ACTIVATION_DATE} under a cash-based accounting product with the default 10%
     * nominal rate, daily compounding and monthly posting, funded with {@link #DEPOSIT_AMOUNT} on activation.
     */
    private Long createFundedInterestBearingSavingsAccount() {
        return createFundedSavingsAccount(createCashBasedInterestBearingSavingsProduct());
    }

    private Long createFundedSavingsAccount(final Long savingsProductId) {
        Assertions.assertNotNull(savingsProductId);
        final Long clientId = createClient();
        Assertions.assertNotNull(clientId);

        final Long savingsId = submitSavingsApplication(clientId, savingsProductId, ACTIVATION_DATE_STRING).getSavingsId();
        Assertions.assertNotNull(savingsId);

        approveSavings(savingsId, ACTIVATION_DATE_STRING);
        activateSavings(savingsId, ACTIVATION_DATE_STRING);
        deposit(savingsId, DEPOSIT_AMOUNT.toPlainString(), ACTIVATION_DATE_STRING);
        return savingsId;
    }

    private Long createCashBasedInterestBearingSavingsProduct() {
        final Account assetAccount = accountHelper.createAssetAccount();
        final Account liabilityAccount = accountHelper.createLiabilityAccount();
        final Account incomeAccount = accountHelper.createIncomeAccount();
        final Account expenseAccount = accountHelper.createExpenseAccount();
        final PostSavingsProductsRequest request = SavingsRequestBuilders.withCashBasedAccounting(
                SavingsRequestBuilders.defaultSavingsProduct(), assetAccount, liabilityAccount, incomeAccount, expenseAccount);
        return createSavingsProduct(request).getResourceId();
    }

    private Long createAccrualBasedInterestBearingSavingsProduct(final Account interestPayableAccount) {
        final Account assetAccount = accountHelper.createAssetAccount();
        final Account liabilityAccount = accountHelper.createLiabilityAccount();
        final Account incomeAccount = accountHelper.createIncomeAccount();
        final Account expenseAccount = accountHelper.createExpenseAccount();
        // Accruals do not compound within the posting period, so compounding must match the monthly posting for the
        // accruals to add up to the posted interest.
        final PostSavingsProductsRequest request = SavingsRequestBuilders
                .withAccrualAccountingMappings(
                        SavingsRequestBuilders.defaultSavingsProduct().accountingRule(SavingsTestData.AccountingRule.ACCRUAL_PERIODIC)
                                .interestCompoundingPeriodType(SavingsTestData.InterestCompoundingPeriodType.MONTHLY),
                        assetAccount, liabilityAccount, incomeAccount, expenseAccount)
                .interestPayableAccountId(interestPayableAccount.getAccountID().longValue());
        return createSavingsProduct(request).getResourceId();
    }

    private List<SavingsAccountTransactionData> activeAccrualsUpTo(final Long savingsId, final LocalDate lastDate) {
        return savingsTransactionHelper.getAccrualTransactions(savingsId).stream() //
                .filter(t -> !Boolean.TRUE.equals(t.getReversed())) //
                .filter(t -> !t.getDate().isAfter(lastDate)) //
                .toList();
    }

    private BigDecimal interestPayableAmount(final Long savingsTransactionId, final Account interestPayableAccount,
            final String entryType) {
        final List<JournalEntryTransactionItem> entries = journalEntryHelper
                .getJournalEntriesByTransactionId(SAVINGS_JOURNAL_TRANSACTION_PREFIX + savingsTransactionId).getPageItems();
        return sumByEntryType(entries.stream()
                .filter(e -> e.getGlAccountId() != null && e.getGlAccountId().intValue() == interestPayableAccount.getAccountID()).toList(),
                entryType);
    }

    /**
     * Attaches a monthly fee of the given amount to the account, due on {@code dueDate}; the fee recurs every two
     * months, so a single instalment falls due in the first posting period.
     */
    private Long addMonthlyFeeDueOn(final Long savingsId, final LocalDate dueDate, final BigDecimal amount) {
        final Long chargeDefinitionId = chargesHelper.createCharge(SavingsRequestBuilders.savingsMonthlyFeeCharge()).getResourceId();
        final PostSavingsAccountsSavingsAccountIdChargesRequest request = new PostSavingsAccountsSavingsAccountIdChargesRequest() //
                .chargeId(chargeDefinitionId) //
                .amount(amount.floatValue()) //
                .dueDate(dueDate.format(DAY_MONTH_YEAR)) //
                .feeOnMonthDay(dueDate.format(DAY_MONTH)) //
                .locale("en") //
                .dateFormat("dd MMMM yyyy") //
                .monthDayFormat("dd MMMM");
        return savingsChargeHelper.addChargeToSavings(savingsId, request).getResourceId();
    }

    private List<SavingsAccountTransactionData> activeChargePayments(final Long savingsId) {
        return savingsTransactionHelper.getTransactions(savingsId).stream() //
                .filter(t -> t.getTransactionType() != null && Boolean.TRUE.equals(t.getTransactionType().getPayCharge())) //
                .filter(t -> !Boolean.TRUE.equals(t.getReversed())) //
                .toList();
    }

    private List<SavingsAccountTransactionData> activeInterestPostings(final Long savingsId) {
        return savingsTransactionHelper.getTransactions(savingsId).stream() //
                .filter(t -> t.getTransactionType() != null && Boolean.TRUE.equals(t.getTransactionType().getInterestPosting())) //
                .filter(t -> !Boolean.TRUE.equals(t.getReversed())) //
                .toList();
    }

    /**
     * A cash-based transaction (interest posting, charge payment) must book one balanced entry pair for its amount.
     */
    private void assertJournalEntriesBalanced(final Long savingsTransactionId, final BigDecimal expectedAmount) {
        final List<JournalEntryTransactionItem> entries = journalEntryHelper
                .getJournalEntriesByTransactionId(SAVINGS_JOURNAL_TRANSACTION_PREFIX + savingsTransactionId).getPageItems();
        assertThat(entries).as("A transaction on a cash-based product must produce journal entries").isNotEmpty();

        // The generated client exposes the entry amount as Double; BigDecimal.valueOf keeps its shortest decimal form.
        final BigDecimal debits = sumByEntryType(entries, "DEBIT");
        final BigDecimal credits = sumByEntryType(entries, "CREDIT");
        assertThat(debits).as("Journal entries of the transaction must be balanced").isEqualByComparingTo(credits);
        assertThat(debits).as("Journal entries must book the transaction amount").isEqualByComparingTo(expectedAmount);
    }

    private static BigDecimal sumByEntryType(final List<JournalEntryTransactionItem> entries, final String entryType) {
        return entries.stream() //
                .filter(e -> e.getEntryType() != null && entryType.equals(e.getEntryType().getValue())) //
                .map(e -> BigDecimal.valueOf(e.getAmount())) //
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Long createDormancyTrackingSavingsProduct() {
        // defaultSavingsProduct() already configures daily compounding, monthly posting and daily-balance calculation;
        // here we only add the dormancy thresholds the UpdateSavingsDormantStatusBusinessStep relies on.
        final PostSavingsProductsRequest request = SavingsRequestBuilders.defaultSavingsProduct() //
                .isDormancyTrackingActive(true) //
                .daysToInactive(30L) //
                .daysToDormancy(60L) //
                .daysToEscheat(90L);
        return createSavingsProduct(request).getResourceId();
    }

    private void executeInlineSavingsCOB(final List<Long> savingsIds) {
        ok(() -> fineractClient().inlineJob().executeInlineJob(SAVINGS_COB_JOB_NAME, new InlineJobRequest().savingsIds(savingsIds)));
    }
}
