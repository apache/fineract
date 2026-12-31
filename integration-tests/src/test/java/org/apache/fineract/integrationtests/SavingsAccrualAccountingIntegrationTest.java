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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.SavingsAccountTransactionData;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestValidators;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@Order(2)
public class SavingsAccrualAccountingIntegrationTest extends FeignSavingsTestBase {

    private static final String ACCRUAL_JOB = "Add Accrual Transactions For Savings";
    private static final String POST_INTEREST_JOB = "Post Interest For Savings";
    private static final String SAVINGS_TRANSACTION_ID_PREFIX = "S";
    private static final String DEBIT = "DEBIT";
    private static final String CREDIT = "CREDIT";

    private static final String BUSINESS_DATE = "2021-08-12";
    // after the August month end, so an account opened on the start date gets exactly one monthly interest posting
    private static final String POST_INTEREST_BUSINESS_DATE = "2021-09-02";
    private static final LocalDate TODAY = LocalDate.of(2021, 8, 12);
    private static final int DAYS_TO_SUBTRACT = 10;
    private static final String CLIENT_ACTIVATION_DATE = "01 January 2020";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.US);

    private static final String AMOUNT = "10000";
    private static final Double INTEREST_RATE = 10.0;
    private static final Double OVERDRAFT_INTEREST_RATE = 21.0;
    private static final BigDecimal OVERDRAFT_LIMIT = new BigDecimal("10000");
    private static final BigDecimal OVERDRAWN_BY = new BigDecimal("10");
    private static final int DAYS_IN_CREDIT = 7;
    // after the withdrawal and before the August month end posting
    private static final String BACKDATED_DEPOSIT_DATE = "20 August 2021";
    private static final String BACKDATED_DEPOSIT = "100";

    private static final BigDecimal PERCENT = new BigDecimal("100");
    private static final int DIGITS_AFTER_DECIMAL = 4;

    private final List<Long> createdSavingsAccountIds = new ArrayList<>();
    private AccrualAccounts accounts;

    @BeforeAll
    public void createAccrualAccounts() {
        accounts = createDistinctAccrualAccounts();
    }

    @Test
    public void testAverageDailyBalanceAccruesOneDayAtATimeAcrossMissedJobDays() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();

            final PostSavingsProductsRequest product = withMappings(
                    accrualProduct(SavingsTestData.InterestCompoundingPeriodType.MONTHLY, SavingsTestData.InterestPostingPeriodType.MONTHLY,
                            SavingsTestData.InterestCalculationType.AVERAGE_DAILY_BALANCE, INTEREST_RATE),
                    accounts);

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create average daily balance savings product.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            deposit(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            final List<SavingsAccountTransactionData> accrualTransactions = savingsTransactionHelper
                    .getAccrualTransactions(savingsAccountId);
            verifyDailyAccruals(accrualTransactions, INTEREST_RATE);

            final List<String> firstRun = accrualDatesAndAmounts(accrualTransactions);
            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
            assertEquals(firstRun, accrualDatesAndAmounts(savingsTransactionHelper.getAccrualTransactions(savingsAccountId)),
                    "Re-running the accrual job changed the accrual transactions.");
        });
    }

    @Test
    public void testAnniversaryPostingAccruesOneDayAtATime() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();

            final PostSavingsProductsRequest product = withMappings(accrualProduct(SavingsTestData.InterestCompoundingPeriodType.MONTHLY,
                    SavingsTestData.InterestPostingPeriodType.ANNIVERSARY_MONTHLY, SavingsTestData.InterestCalculationType.DAILY_BALANCE,
                    INTEREST_RATE), accounts);

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create anniversary posting savings product.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            deposit(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            verifyDailyAccruals(savingsTransactionHelper.getAccrualTransactions(savingsAccountId), INTEREST_RATE);
        });
    }

    @Test
    public void testDailyCompoundingWithMonthlyPostingCompoundsEachDay() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();

            final PostSavingsProductsRequest product = withMappings(
                    accrualProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY, SavingsTestData.InterestPostingPeriodType.MONTHLY,
                            SavingsTestData.InterestCalculationType.DAILY_BALANCE, INTEREST_RATE),
                    accounts);

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create daily compounding savings product.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            deposit(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            final List<SavingsAccountTransactionData> accrualTransactions = savingsTransactionHelper
                    .getAccrualTransactions(savingsAccountId);
            verifyDailyAccrualDates(accrualTransactions);

            final List<SavingsAccountTransactionData> byDate = accrualTransactions.stream()
                    .sorted(Comparator.comparing(SavingsAccountTransactionData::getDate)).toList();
            verifyDailyCompounding(byDate, INTEREST_RATE);
        });
    }

    @Test
    public void testNegativeAccrualPostsCorrectJournalEntries() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final PostSavingsProductsRequest product = withMappings(accrualProduct(OVERDRAFT_INTEREST_RATE).allowOverdraft(true), accounts)
                    .overdraftLimit(OVERDRAFT_LIMIT)//
                    .nominalAnnualInterestRateOverdraft(BigDecimal.valueOf(OVERDRAFT_INTEREST_RATE));

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Savings product with overdraft creation failed.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            withdraw(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            final List<SavingsAccountTransactionData> accrualTransactions = savingsTransactionHelper
                    .getAccrualTransactions(savingsAccountId);
            assertFalse(accrualTransactions.isEmpty(), "No accrual transactions were found for overdraft.");

            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(accrualTransactions.get(0));
            assertFalse(journalEntries.isEmpty(), "No journal entries found for negative accrual.");
            assertHasEntry(journalEntries, DEBIT, accounts.interestReceivable(),
                    "DEBIT to Interest Receivable (Asset) Account not found for negative accrual.");
            assertHasEntry(journalEntries, CREDIT, accounts.incomeFromInterest(),
                    "CREDIT to Overdraft Interest Income Account not found for negative accrual.");

            verifyEveryAccrualIsOneDayOfInterest(accrualTransactions, OVERDRAFT_INTEREST_RATE);
        });
    }

    /**
     * FINERACT-3602: a product that allows overdraft but has no Interest Receivable account still accrues the interest
     * earned on a positive balance to Interest Payable.
     */
    @Test
    public void testOverdraftProductWithoutInterestReceivableAccruesInterestOnAPositiveBalance() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();
            final Long savingsAccountId = createActiveSavingsAccount(createOverdraftProductWithoutInterestReceivable(accounts));
            deposit(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            final List<SavingsAccountTransactionData> accrualTransactions = savingsTransactionHelper
                    .getAccrualTransactions(savingsAccountId);
            assertFalse(accrualTransactions.isEmpty(), "No accrual transactions were found for the positive balance.");
            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(accrualTransactions.get(0));
            assertHasEntry(journalEntries, DEBIT, accounts.interestOnSavings(),
                    "DEBIT to Interest on Savings (Expense) Account not found for positive accrual.");
            assertHasEntry(journalEntries, CREDIT, accounts.interestPayable(),
                    "CREDIT to Interest Payable (Liability) Account not found for positive accrual.");
            verifyEveryAccrualIsOneDayOfInterest(accrualTransactions, INTEREST_RATE);
        });
    }

    /**
     * FINERACT-3602: without an Interest Receivable account, the overdraft interest itself is still not accrued, and
     * the job does not fail.
     */
    @Test
    public void testOverdraftProductWithoutInterestReceivableDoesNotAccrueOverdraftInterest() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();
            final Long savingsAccountId = createActiveSavingsAccount(createOverdraftProductWithoutInterestReceivable(accounts));
            withdraw(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            assertTrue(savingsTransactionHelper.getAccrualTransactions(savingsAccountId).isEmpty(),
                    "Overdraft interest was accrued although the product has no Interest Receivable account.");
        });
    }

    private Long createOverdraftProductWithoutInterestReceivable(final AccrualAccounts accounts) {
        final PostSavingsProductsRequest product = withMappings(accrualProduct(INTEREST_RATE), accounts)//
                .interestReceivableAccountId(null)//
                .allowOverdraft(true)//
                .overdraftLimit(OVERDRAFT_LIMIT)//
                .nominalAnnualInterestRateOverdraft(BigDecimal.valueOf(OVERDRAFT_INTEREST_RATE));
        final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
        assertNotNull(savingsProductId, "Failed to create savings product with overdraft and no Interest Receivable account.");
        return savingsProductId;
    }

    @Test
    public void testPostInterestJobPostsCashBasedJournalEntries() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final PostSavingsProductsRequest product = withCashMappings(accrualProduct(INTEREST_RATE), accounts);

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create cash-based savings product.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            deposit(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);

            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(interestPostingOf(savingsAccountId));
            assertHasEntry(journalEntries, DEBIT, accounts.interestOnSavings(),
                    "DEBIT to Interest on Savings (Expense) Account not found for cash-based interest posting.");
            assertHasEntry(journalEntries, CREDIT, accounts.savingsControl(),
                    "CREDIT to Savings Control (Liability) Account not found for cash-based interest posting.");
        });
    }

    @Test
    public void testPostInterestCommandPostsCashBasedOverdraftJournalEntries() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final PostSavingsProductsRequest product = withCashMappings(accrualProduct(OVERDRAFT_INTEREST_RATE), accounts)//
                    .allowOverdraft(true)//
                    .overdraftLimit(OVERDRAFT_LIMIT)//
                    .nominalAnnualInterestRateOverdraft(BigDecimal.valueOf(OVERDRAFT_INTEREST_RATE));

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create cash-based savings product with overdraft.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            withdraw(savingsAccountId, AMOUNT, startDateString());

            savingsHelper.postInterest(savingsAccountId);

            // the account is overdrawn, so the interest the client owes is added to the overdraft portfolio
            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(overdraftInterestPostingOf(savingsAccountId));
            assertHasEntry(journalEntries, DEBIT, accounts.overdraftPortfolioControl(),
                    "DEBIT to Overdraft Portfolio Control (Asset) Account not found for cash-based overdraft interest.");
            assertHasEntry(journalEntries, CREDIT, accounts.incomeFromInterest(),
                    "CREDIT to Overdraft Interest Income Account not found for cash-based overdraft interest.");
        });
    }

    @Test
    public void testPostInterestCommandClearsAccruedOverdraftInterestFromInterestReceivable() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();
            final Long savingsAccountId = createOverdrawnAccrualAccount(accounts);

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
            savingsHelper.postInterest(savingsAccountId);

            final SavingsAccountTransactionData posting = overdraftInterestPostingOf(savingsAccountId);
            final BigDecimal posted = posting.getAmount();
            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(posting);
            assertHasEntry(journalEntries, DEBIT, accounts.overdraftPortfolioControl(), posted,
                    "DEBIT to Overdraft Portfolio Control (Asset) Account not found for accrued overdraft interest.");
            assertHasEntry(journalEntries, CREDIT, accounts.interestReceivable(), posted,
                    "CREDIT to Interest Receivable (Asset) Account not found for accrued overdraft interest.");
            assertEquals(2, journalEntries.size(), () -> "Accrued interest was booked as income again: " + journalEntries);
        });
    }

    @Test
    public void testPostInterestCommandBooksUnaccruedOverdraftInterestAsIncome() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();
            final Long savingsAccountId = createOverdrawnAccrualAccount(accounts);

            savingsHelper.postInterest(savingsAccountId);

            final SavingsAccountTransactionData posting = overdraftInterestPostingOf(savingsAccountId);
            final BigDecimal posted = posting.getAmount();
            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(posting);
            assertHasEntry(journalEntries, DEBIT, accounts.overdraftPortfolioControl(), posted,
                    "DEBIT to Overdraft Portfolio Control (Asset) Account not found for unaccrued overdraft interest.");
            assertHasEntry(journalEntries, CREDIT, accounts.incomeFromInterest(), posted,
                    "CREDIT to Overdraft Interest Income Account not found for unaccrued overdraft interest.");
            assertEquals(2, journalEntries.size(), () -> "Unexpected entries for unaccrued overdraft interest: " + journalEntries);
        });
    }

    @Test
    public void testPostInterestCommandClearsOnlyWhatIsAccruedAcrossSeveralPostings() {
        final AccrualAccounts accounts = createDistinctAccrualAccounts();
        final List<Long> accountId = new ArrayList<>();
        runAtWithRestoredBusinessDate("2021-08-31", () -> {
            accountId.add(createOverdrawnAccrualAccount(accounts));
            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
        });

        runAtWithSavingsCleanup("2021-10-02", () -> {
            // August and September are posted together, and only August is accrued
            savingsHelper.postInterest(accountId.get(0));

            assertPostingsClearedWhatIsAccrued(accountId.get(0), accounts);
        });
    }

    @Test
    public void testPostInterestCommandRepostedAfterABackdatedDepositClearsOnlyWhatIsStillAccrued() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final AccrualAccounts accounts = createDistinctAccrualAccounts();
            final Long savingsAccountId = createOverdrawnAccrualAccount(accounts);
            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
            savingsHelper.postInterest(savingsAccountId);
            final SavingsAccountTransactionData posting = overdraftInterestPostingOf(savingsAccountId);

            // the deposit reverses the posting and the accruals from its date, and posts the interest again in the
            // same batch: the reversals must be booked before the new posting looks up what is accrued
            deposit(savingsAccountId, BACKDATED_DEPOSIT, BACKDATED_DEPOSIT_DATE);

            assertReversed(savingsAccountId, posting);
            assertPostingsClearedWhatIsAccrued(savingsAccountId, accounts);
        });
    }

    /**
     * Interest Receivable holds nothing once more is posted than accrued, and income is then the interest posted.
     */
    private void assertPostingsClearedWhatIsAccrued(final Long savingsAccountId, final AccrualAccounts accounts) {
        final List<SavingsAccountTransactionData> transactions = savingsTransactionHelper.getTransactions(savingsAccountId);
        final List<JournalEntryTransactionItem> journalEntries = transactions.stream()
                .flatMap(transaction -> journalEntriesOf(transaction).stream()).toList();
        assertEquals(0, balanceOf(journalEntries, accounts.interestReceivable()).signum(),
                () -> "The postings did not clear exactly what was accrued: " + journalEntries);
        final BigDecimal posted = transactions.stream()
                .filter(transaction -> Boolean.TRUE.equals(transaction.getTransactionType().getOverdraftInterest())
                        && !Boolean.TRUE.equals(transaction.getReversed()))
                .map(SavingsAccountTransactionData::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, posted.negate().compareTo(balanceOf(journalEntries, accounts.incomeFromInterest())),
                () -> "Income is not the posted interest " + posted + ", entries " + journalEntries);
    }

    @Test
    public void testPostInterestCommandLeavesAccrualsOfPostingsAlreadyBookedAsIncome() {
        final AccrualAccounts accounts = createDistinctAccrualAccounts();
        final List<Long> accountId = new ArrayList<>();
        // August is booked as income and its accrual stays in Interest Receivable, as for interest posted twice before
        runAtWithRestoredBusinessDate(POST_INTEREST_BUSINESS_DATE, () -> {
            accountId.add(createOverdrawnAccrualAccount(accounts));
            savingsHelper.postInterest(accountId.get(0));
            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
        });

        runAtWithSavingsCleanup("2021-10-02", () -> {
            final BigDecimal august = overdraftInterestPostingOf(accountId.get(0)).getAmount();

            // September is accrued only in part
            savingsHelper.postInterest(accountId.get(0));

            final List<JournalEntryTransactionItem> journalEntries = savingsTransactionHelper.getTransactions(accountId.get(0)).stream()
                    .flatMap(transaction -> journalEntriesOf(transaction).stream()).toList();
            assertEquals(0, august.compareTo(balanceOf(journalEntries, accounts.interestReceivable())),
                    () -> "September cleared the accrual of August " + august + ", entries " + journalEntries);
        });
    }

    /** Debits less credits of the entries on one GL account. */
    private BigDecimal balanceOf(final List<JournalEntryTransactionItem> journalEntries, final Account account) {
        final Long accountId = SavingsRequestBuilders.accountId(account);
        return journalEntries.stream().filter(entry -> accountId.equals(entry.getGlAccountId())).map(this::signedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal signedAmount(final JournalEntryTransactionItem entry) {
        return DEBIT.equals(entry.getEntryType().getValue()) ? BigDecimal.valueOf(entry.getAmount())
                : BigDecimal.valueOf(entry.getAmount()).negate();
    }

    private Long createOverdrawnAccrualAccount(final AccrualAccounts accounts) {
        final PostSavingsProductsRequest product = withMappings(accrualProduct(OVERDRAFT_INTEREST_RATE), accounts)//
                .allowOverdraft(true)//
                .overdraftLimit(OVERDRAFT_LIMIT)//
                .nominalAnnualInterestRateOverdraft(BigDecimal.valueOf(OVERDRAFT_INTEREST_RATE));
        final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
        assertNotNull(savingsProductId, "Failed to create savings product with overdraft.");

        final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
        withdraw(savingsAccountId, AMOUNT, startDateString());
        return savingsAccountId;
    }

    @Test
    public void testPostInterestJobPostsAccrualJournalEntries() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final PostSavingsProductsRequest product = withMappings(accrualProduct(INTEREST_RATE), accounts);

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create savings product.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            deposit(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);

            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(interestPostingOf(savingsAccountId));
            assertHasEntry(journalEntries, DEBIT, accounts.interestPayable(),
                    "DEBIT to Interest Payable (Liability) Account not found for accrual interest posting.");
            assertHasEntry(journalEntries, CREDIT, accounts.savingsControl(),
                    "CREDIT to Savings Control (Liability) Account not found for accrual interest posting.");
        });
    }

    /**
     * With backdated transactions before the interest posting date disallowed, the job takes its pivot date path. It
     * has to book the same entries there.
     */
    @Test
    public void testPostInterestJobPostsAccrualJournalEntriesWithPivotDateConfiguration() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final PostSavingsProductsRequest product = withMappings(accrualProduct(INTEREST_RATE), accounts);

            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create savings product.");

            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            deposit(savingsAccountId, AMOUNT, startDateString());

            final GlobalConfigurationPropertyData originalConfiguration = globalConfigurationHelper
                    .retrieveConfigurationByName(GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING);
            assertAll("Post interest and restore pivot date configuration", () -> {
                globalConfigurationHelper.updateGlobalConfiguration(
                        GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING,
                        new PutGlobalConfigurationsRequest().enabled(false));
                schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);
            }, () -> globalConfigurationHelper.updateGlobalConfiguration(
                    GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING,
                    new PutGlobalConfigurationsRequest().enabled(originalConfiguration.getEnabled())));

            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(interestPostingOf(savingsAccountId));
            assertHasEntry(journalEntries, DEBIT, accounts.interestPayable(),
                    "DEBIT to Interest Payable (Liability) Account not found for accrual interest posting.");
            assertHasEntry(journalEntries, CREDIT, accounts.savingsControl(),
                    "CREDIT to Savings Control (Liability) Account not found for accrual interest posting.");
        });
    }

    @Test
    public void testBackdatedDepositReversesAndReaccruesWithPivotDateConfiguration() {
        verifyBackdatedTransactionWithPivotDateConfiguration((savingsAccountId, date) -> deposit(savingsAccountId, AMOUNT, date),
                new BigDecimal("5.4795"), new BigDecimal("5.5050"));
    }

    @Test
    public void testBackdatedWithdrawalReversesAndReaccruesWithPivotDateConfiguration() {
        verifyBackdatedTransactionWithPivotDateConfiguration((savingsAccountId, date) -> withdraw(savingsAccountId, "2000", date),
                new BigDecimal("2.1918"), new BigDecimal("2.2137"));
    }

    private void verifyBackdatedTransactionWithPivotDateConfiguration(final BiConsumer<Long, String> backdatedTransaction,
            final BigDecimal expectedBeforePosting, final BigDecimal expectedOnOrAfterPosting) {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final Long savingsProductId = savingsProductHelper.createSavingsProduct(withMappings(accrualProduct(INTEREST_RATE), accounts))
                    .getResourceId();
            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);

            deposit(savingsAccountId, AMOUNT, startDateString());

            // Generate accruals and post interest before making the backdated transaction.
            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
            schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);

            final LocalDate interestPostingDate = interestPostingOf(savingsAccountId).getDate();
            final LocalDate backdatedTransactionDate = interestPostingDate.minusDays(4);
            final String transactionDate = DATE_FORMATTER.format(backdatedTransactionDate);

            final List<SavingsAccountTransactionData> accrualsBefore = savingsTransactionHelper.getAccrualTransactions(savingsAccountId);

            assertFalse(accrualsBefore.isEmpty(), "No accrual transactions were found.");

            boolean foundEarlierAccrual = false;
            boolean foundLaterAccrual = false;

            for (SavingsAccountTransactionData accrual : accrualsBefore) {
                if (accrual.getDate().isBefore(backdatedTransactionDate)) {
                    foundEarlierAccrual = true;
                } else {
                    foundLaterAccrual = true;
                }
            }

            assertTrue(foundEarlierAccrual, "No accruals were found before the backdated transaction date.");
            assertTrue(foundLaterAccrual, "No accruals were found on or after the backdated transaction date.");

            try {
                globalConfigurationHelper.updateGlobalConfiguration(
                        GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING,
                        new PutGlobalConfigurationsRequest().enabled(false));

                globalConfigurationHelper.updateGlobalConfiguration(
                        GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING_DATE_FOR_DAYS,
                        new PutGlobalConfigurationsRequest().enabled(true).value(5L));

                backdatedTransaction.accept(savingsAccountId, transactionDate);
            } finally {
                globalConfigurationHelper.updateGlobalConfiguration(
                        GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING,
                        new PutGlobalConfigurationsRequest().enabled(true));

                globalConfigurationHelper.updateGlobalConfiguration(
                        GlobalConfigurationConstants.ALLOW_BACKDATED_TRANSACTION_BEFORE_INTEREST_POSTING_DATE_FOR_DAYS,
                        new PutGlobalConfigurationsRequest().enabled(false).value(0L));
            }

            final List<SavingsAccountTransactionData> accrualsAfterReversal = savingsTransactionHelper
                    .getAccrualTransactions(savingsAccountId);

            boolean foundUnreversedEarlierAccrual = false;
            boolean foundReversedLaterAccrual = false;

            for (SavingsAccountTransactionData accrual : accrualsAfterReversal) {
                final List<JournalEntryTransactionItem> entries = journalEntriesOf(accrual);

                if (accrual.getDate().isBefore(backdatedTransactionDate)) {
                    foundUnreversedEarlierAccrual = true;

                    assertFalse(Boolean.TRUE.equals(accrual.getReversed()),
                            "Accrual before the backdated transaction date was incorrectly reversed: " + accrual.getDate());
                } else {
                    foundReversedLaterAccrual = true;

                    assertTrue(Boolean.TRUE.equals(accrual.getReversed()),
                            "Accrual on or after the backdated transaction date was not reversed: " + accrual.getDate());

                    assertHasEntry(entries, CREDIT, accounts.interestPayable(), "Original accrual entry missing for " + accrual.getDate());

                    assertHasEntry(entries, DEBIT, accounts.interestPayable(), "Reversal entry missing for " + accrual.getDate());
                }
            }

            assertTrue(foundUnreversedEarlierAccrual, "No unreversed accruals were found before the transaction date.");
            assertTrue(foundReversedLaterAccrual, "No reversed accruals were found on or after the transaction date.");

            // Recalculate accruals using the updated savings balance.
            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);

            final List<SavingsAccountTransactionData> accrualsAfterReaccrual = savingsTransactionHelper
                    .getAccrualTransactions(savingsAccountId);

            final List<SavingsAccountTransactionData> newAccruals = accrualsAfterReaccrual.stream()
                    .filter(accrual -> !Boolean.TRUE.equals(accrual.getReversed()))
                    .filter(accrual -> !accrual.getDate().isBefore(backdatedTransactionDate)).toList();

            assertFalse(newAccruals.isEmpty(), "No new unreversed accruals were generated on or after the backdated transaction date.");

            for (SavingsAccountTransactionData accrual : newAccruals) {
                final BigDecimal expectedDailyAccrual = accrual.getDate().isBefore(interestPostingDate) ? expectedBeforePosting
                        : expectedOnOrAfterPosting;
                SavingsTestValidators.verifyAmount(expectedDailyAccrual, accrual.getAmount(),
                        "Verifying recalculated accrual of " + accrual.getDate());
            }
        });
    }

    @Test
    public void testReversingACashBasedJobPostingThatPaysDownAnOverdraftNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final Long savingsAccountId = createAccountOverdrawnAtPostingDate(withCashMappings(accrualProduct(INTEREST_RATE), accounts));

            verifyReversedJobPostingNetsEveryAccountToZero(savingsAccountId, accounts, accounts.interestOnSavings());
        });
    }

    @Test
    public void testReversingAnAccrualJobPostingThatPaysDownAnOverdraftNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final Long savingsAccountId = createAccountOverdrawnAtPostingDate(withMappings(accrualProduct(INTEREST_RATE), accounts));

            // the interest was already expensed when it accrued, so both parts still come out of Interest Payable
            verifyReversedJobPostingNetsEveryAccountToZero(savingsAccountId, accounts, accounts.interestPayable());
        });
    }

    @Test
    public void testReversingAJobPostedOverdraftInterestPostingNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            final PostSavingsProductsRequest product = withCashMappings(accrualProduct(OVERDRAFT_INTEREST_RATE), accounts)//
                    .allowOverdraft(true)//
                    .overdraftLimit(OVERDRAFT_LIMIT)//
                    .nominalAnnualInterestRateOverdraft(BigDecimal.valueOf(OVERDRAFT_INTEREST_RATE));
            final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
            assertNotNull(savingsProductId, "Failed to create cash-based savings product with overdraft.");
            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            withdraw(savingsAccountId, AMOUNT, startDateString());

            schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);
            final SavingsAccountTransactionData posting = overdraftInterestPostingOf(savingsAccountId);
            assertHasEntry(journalEntriesOf(posting), CREDIT, accounts.incomeFromInterest(),
                    "CREDIT to Overdraft Interest Income Account not found for the job's overdraft interest posting.");

            // the deposit lowers the overdraft, and with it the overdraft interest of the period, so the posting is
            // reversed and posted again
            deposit(savingsAccountId, BACKDATED_DEPOSIT, BACKDATED_DEPOSIT_DATE);

            assertReversed(savingsAccountId, posting);
            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(posting);
            assertHasEntry(journalEntries, DEBIT, accounts.overdraftPortfolioControl(),
                    "DEBIT to Overdraft Portfolio Control (Asset) Account not found for the job's overdraft interest posting.");
            // the job books overdraft interest from its own rule; the reversal mirrors those entries
            assertEveryAccountNetsToZero(journalEntries);
        });
    }

    @Test
    public void testUndoingCashBasedDepositsAndWithdrawalsNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            verifyUndoingDepositsAndWithdrawalsNetsEveryAccountToZero(withCashMappings(accrualProduct(INTEREST_RATE), accounts), accounts);
        });
    }

    @Test
    public void testUndoingAccrualDepositsAndWithdrawalsNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            verifyUndoingDepositsAndWithdrawalsNetsEveryAccountToZero(withMappings(accrualProduct(INTEREST_RATE), accounts), accounts);
        });
    }

    @Test
    public void testReversingACashBasedDepositAfterInterestPostingNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            verifyReversingADepositAfterInterestPostingNetsEveryAccountToZero(withCashMappings(accrualProduct(INTEREST_RATE), accounts),
                    accounts);
        });
    }

    @Test
    public void testReversingAnAccrualDepositAfterInterestPostingNetsEveryAccountToZero() {
        runAtWithSavingsCleanup(POST_INTEREST_BUSINESS_DATE, () -> {
            verifyReversingADepositAfterInterestPostingNetsEveryAccountToZero(withMappings(accrualProduct(INTEREST_RATE), accounts),
                    accounts);
        });
    }

    /**
     * Every reversed savings transaction mirrors the entries stored for it, not only interest postings. The second
     * withdrawal takes the account past zero, so it is booked in two parts: Savings Control for what was in credit and
     * Overdraft Portfolio Control for the rest.
     */
    private void verifyUndoingDepositsAndWithdrawalsNetsEveryAccountToZero(final PostSavingsProductsRequest product,
            final AccrualAccounts accounts) {
        final Long savingsProductId = savingsProductHelper.createSavingsProduct(product//
                .allowOverdraft(true)//
                .overdraftLimit(OVERDRAFT_LIMIT)//
                .nominalAnnualInterestRateOverdraft(BigDecimal.ZERO)).getResourceId();
        assertNotNull(savingsProductId, "Failed to create savings product with overdraft.");
        final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
        final Long depositId = deposit(savingsAccountId, AMOUNT, startDateString()).getResourceId();
        final Long withdrawalId = withdraw(savingsAccountId, OVERDRAWN_BY.toPlainString(), startDateString()).getResourceId();
        final Long overdrawingWithdrawalId = withdraw(savingsAccountId, AMOUNT, startDateString()).getResourceId();

        // the deposit last, so that no undo takes the account past its overdraft limit
        for (final Long transactionId : List.of(overdrawingWithdrawalId, withdrawalId, depositId)) {
            savingsTransactionHelper.undoTransaction(savingsAccountId, transactionId);

            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(transactionId);
            assertFalse(journalEntries.isEmpty(), "No journal entries found for savings transaction " + transactionId);
            assertEveryAccountNetsToZero(journalEntries);
        }
        final List<JournalEntryTransactionItem> overdrawingWithdrawal = journalEntriesOf(overdrawingWithdrawalId);
        assertHasEntry(overdrawingWithdrawal, DEBIT, accounts.overdraftPortfolioControl(), OVERDRAWN_BY,
                "DEBIT to Overdraft Portfolio Control (Asset) Account not found for the withdrawal into overdraft.");
        assertHasEntry(overdrawingWithdrawal, CREDIT, accounts.overdraftPortfolioControl(), OVERDRAWN_BY,
                "CREDIT to Overdraft Portfolio Control (Asset) Account not found for the undo of the withdrawal into overdraft.");
    }

    /**
     * Reversing a deposit made before the last interest posting also reverses that posting and posts the interest
     * again, so the reversal books entries for transactions it has only just created.
     */
    private void verifyReversingADepositAfterInterestPostingNetsEveryAccountToZero(final PostSavingsProductsRequest product,
            final AccrualAccounts accounts) {
        final Long savingsProductId = savingsProductHelper.createSavingsProduct(product).getResourceId();
        assertNotNull(savingsProductId, "Failed to create savings product.");
        final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
        deposit(savingsAccountId, AMOUNT, startDateString());
        final Long depositId = deposit(savingsAccountId, BACKDATED_DEPOSIT, BACKDATED_DEPOSIT_DATE).getResourceId();
        schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);
        final SavingsAccountTransactionData posting = interestPostingOf(savingsAccountId);

        savingsTransactionHelper.reverseTransaction(savingsAccountId, depositId);

        assertTrue(Boolean.TRUE.equals(savingsTransactionHelper.getTransaction(savingsAccountId, posting.getId()).getReversed()),
                "Reversing the deposit did not reverse the interest posting after it.");
        // the reversal mirrors the entries stored for the deposit and for the reversed posting
        final List<JournalEntryTransactionItem> depositEntries = journalEntriesOf(depositId);
        assertHasEntry(depositEntries, CREDIT, accounts.savingsControl(), "CREDIT to Savings Control not found for the deposit.");
        assertHasEntry(depositEntries, DEBIT, accounts.savingsControl(),
                "DEBIT to Savings Control not found for the reversal of the deposit.");
        assertEveryAccountNetsToZero(depositEntries);
        assertEveryAccountNetsToZero(journalEntriesOf(posting));
    }

    /**
     * The job posts the interest that pays down the overdraft to Overdraft Portfolio Control and the rest to Savings
     * Control. Reversals don't go through the job: the accounting processor reverses the entries stored for the
     * reversed posting, so they cancel the job's entries whichever rules booked them.
     */
    private void verifyReversedJobPostingNetsEveryAccountToZero(final Long savingsAccountId, final AccrualAccounts accounts,
            final Account interestDebitAccount) {
        schedulerHelper.executeAndAwaitJob(POST_INTEREST_JOB);
        final SavingsAccountTransactionData posting = interestPostingOf(savingsAccountId);

        final List<JournalEntryTransactionItem> postingEntries = journalEntriesOf(posting);
        final BigDecimal restOfInterest = posting.getAmount().subtract(OVERDRAWN_BY);
        assertHasEntry(postingEntries, CREDIT, accounts.overdraftPortfolioControl(), OVERDRAWN_BY,
                "CREDIT to Overdraft Portfolio Control (Asset) Account not found for the interest that paid down the overdraft.");
        assertHasEntry(postingEntries, CREDIT, accounts.savingsControl(), restOfInterest,
                "CREDIT to Savings Control (Liability) Account not found for the rest of the interest.");
        assertHasEntry(postingEntries, DEBIT, interestDebitAccount, OVERDRAWN_BY,
                "DEBIT to the interest expense side not found for the interest that paid down the overdraft.");
        assertHasEntry(postingEntries, DEBIT, interestDebitAccount, restOfInterest,
                "DEBIT to the interest expense side not found for the rest of the interest.");

        // the deposit changes the interest of the posting period, so the posting is reversed and posted again
        deposit(savingsAccountId, BACKDATED_DEPOSIT, BACKDATED_DEPOSIT_DATE);

        assertReversed(savingsAccountId, posting);
        final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(posting);
        assertHasEntry(journalEntries, CREDIT, accounts.overdraftPortfolioControl(), OVERDRAWN_BY,
                "CREDIT to Overdraft Portfolio Control (Asset) Account not found for the job's posting.");
        assertHasEntry(journalEntries, DEBIT, accounts.overdraftPortfolioControl(), OVERDRAWN_BY,
                "DEBIT to Overdraft Portfolio Control (Asset) Account not found for the reversal of the job's posting.");
        assertEveryAccountNetsToZero(journalEntries);
    }

    private void assertReversed(final Long savingsAccountId, final SavingsAccountTransactionData posting) {
        assertTrue(Boolean.TRUE.equals(savingsTransactionHelper.getTransaction(savingsAccountId, posting.getId()).getReversed()),
                "The backdated deposit did not reverse the posting.");
    }

    private void assertEveryAccountNetsToZero(final List<JournalEntryTransactionItem> journalEntries) {
        final Map<Long, BigDecimal> balances = journalEntries.stream().collect(Collectors.groupingBy(
                JournalEntryTransactionItem::getGlAccountId, Collectors.reducing(BigDecimal.ZERO, this::signedAmount, BigDecimal::add)));
        balances.forEach((accountId, balance) -> assertEquals(0, balance.compareTo(BigDecimal.ZERO),
                () -> "GL account " + accountId + " does not net to zero after the reversal, entries " + journalEntries));
    }

    /**
     * The deposit earns interest for a week, then a withdrawal leaves the account overdrawn until the month end
     * posting, so the posted interest first pays down the overdraft. No overdraft interest is charged, which keeps the
     * overdraft at exactly the amount withdrawn beyond the deposit.
     */
    private Long createAccountOverdrawnAtPostingDate(final PostSavingsProductsRequest product) {
        final Long savingsProductId = savingsProductHelper.createSavingsProduct(product//
                .allowOverdraft(true)//
                .overdraftLimit(OVERDRAFT_LIMIT)//
                .nominalAnnualInterestRateOverdraft(BigDecimal.ZERO)).getResourceId();
        assertNotNull(savingsProductId, "Failed to create savings product with overdraft.");

        final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
        deposit(savingsAccountId, AMOUNT, startDateString());
        withdraw(savingsAccountId, new BigDecimal(AMOUNT).add(OVERDRAWN_BY).toPlainString(),
                DATE_FORMATTER.format(TODAY.minusDays(DAYS_TO_SUBTRACT).plusDays(DAYS_IN_CREDIT)));
        return savingsAccountId;
    }

    @Test
    public void testUndoingTheDepositReversesItsAccrualsAndTheirJournalEntries() {
        verifyAccrualsAreReversedWithTheDeposit(
                (savingsAccountId, depositId) -> savingsTransactionHelper.undoTransaction(savingsAccountId, depositId));
    }

    @Test
    public void testReversingTheDepositReversesItsAccrualsAndTheirJournalEntries() {
        verifyAccrualsAreReversedWithTheDeposit(
                (savingsAccountId, depositId) -> savingsTransactionHelper.reverseTransaction(savingsAccountId, depositId));
    }

    /**
     * FINERACT-2994: accrue interest on a deposit, then take the deposit back. The accruals on the money that is gone
     * must be reversed with their journal entries, so Interest Payable goes back to 0.
     */
    private void verifyAccrualsAreReversedWithTheDeposit(final BiConsumer<Long, Long> takeBackDeposit) {
        runAtWithSavingsCleanup(BUSINESS_DATE, () -> {
            final Long savingsProductId = savingsProductHelper.createSavingsProduct(withMappings(accrualProduct(INTEREST_RATE), accounts))
                    .getResourceId();
            final Long savingsAccountId = createActiveSavingsAccount(savingsProductId);
            final Long depositId = deposit(savingsAccountId, AMOUNT, startDateString()).getResourceId();

            schedulerHelper.executeAndAwaitJob(ACCRUAL_JOB);
            final List<SavingsAccountTransactionData> accruals = savingsTransactionHelper.getAccrualTransactions(savingsAccountId);
            assertFalse(accruals.isEmpty(), "No accrual transactions were found.");
            final List<JournalEntryTransactionItem> journalEntries = journalEntriesOf(accruals.get(0));
            assertHasEntry(journalEntries, DEBIT, accounts.interestOnSavings(),
                    "DEBIT to Interest on Savings (Expense) Account not found for positive accrual.");
            assertHasEntry(journalEntries, CREDIT, accounts.interestPayable(),
                    "CREDIT to Interest Payable (Liability) Account not found for positive accrual.");
            verifyEveryAccrualIsOneDayOfInterest(accruals, INTEREST_RATE);
            assertTrue(interestPayableBalance(accruals, accounts).signum() > 0, "The accruals did not credit Interest Payable.");

            takeBackDeposit.accept(savingsAccountId, depositId);

            final List<SavingsAccountTransactionData> afterUndo = savingsTransactionHelper.getAccrualTransactions(savingsAccountId);
            for (SavingsAccountTransactionData accrual : afterUndo) {
                assertTrue(Boolean.TRUE.equals(accrual.getReversed()), "The accrual of " + accrual.getDate() + " was not reversed.");
                final List<JournalEntryTransactionItem> entries = journalEntriesOf(accrual);
                assertHasEntry(entries, CREDIT, accounts.interestPayable(), "No accrual entry for " + accrual.getDate() + ".");
                assertHasEntry(entries, DEBIT, accounts.interestPayable(), "No reversal entry for " + accrual.getDate() + ".");
            }
            assertEquals(0, interestPayableBalance(afterUndo, accounts).signum(), "Interest Payable did not return to 0.");
        });
    }

    /** Credits minus debits on Interest Payable over the journal entries of the given accruals. */
    private BigDecimal interestPayableBalance(final List<SavingsAccountTransactionData> accruals, final AccrualAccounts accounts) {
        final Long interestPayableId = SavingsRequestBuilders.accountId(accounts.interestPayable());
        BigDecimal balance = BigDecimal.ZERO;
        for (SavingsAccountTransactionData accrual : accruals) {
            for (JournalEntryTransactionItem entry : journalEntriesOf(accrual)) {
                if (!interestPayableId.equals(entry.getGlAccountId()) || entry.getEntryType() == null || entry.getAmount() == null) {
                    continue;
                }
                final BigDecimal amount = BigDecimal.valueOf(entry.getAmount());
                balance = CREDIT.equals(entry.getEntryType().getValue()) ? balance.add(amount) : balance.subtract(amount);
            }
        }
        return balance;
    }

    private SavingsAccountTransactionData interestPostingOf(final Long savingsAccountId) {
        return firstPostingOf(savingsAccountId, transaction -> Boolean.TRUE.equals(transaction.getTransactionType().getInterestPosting()));
    }

    private SavingsAccountTransactionData overdraftInterestPostingOf(final Long savingsAccountId) {
        return firstPostingOf(savingsAccountId,
                transaction -> Boolean.TRUE.equals(transaction.getTransactionType().getOverDraftInterestPosting()));
    }

    private SavingsAccountTransactionData firstPostingOf(final Long savingsAccountId, final Predicate<SavingsAccountTransactionData> type) {
        final List<SavingsAccountTransactionData> postings = savingsTransactionHelper.getTransactions(savingsAccountId).stream()
                .filter(transaction -> transaction.getTransactionType() != null).filter(type).toList();
        assertFalse(postings.isEmpty(), "No interest was posted.");
        // the API lists the newest transaction first
        return postings.stream().min(Comparator.comparing(SavingsAccountTransactionData::getId)).orElseThrow();
    }

    private void verifyEveryAccrualIsOneDayOfInterest(final List<SavingsAccountTransactionData> accrualTransactions,
            final Double interestRate) {
        final BigDecimal expectedDailyInterest = dailyInterest(interestRate);
        for (SavingsAccountTransactionData accrual : accrualTransactions) {
            SavingsTestValidators.verifyAmount(expectedDailyInterest, accrual.getAmount(), "Verifying the accrual of " + accrual.getDate());
        }
    }

    /** Ordered the way the server does it: the annual rate becomes a daily one before it is applied. */
    private BigDecimal dailyInterest(final Double interestRate) {
        return dailyInterestOn(new BigDecimal(AMOUNT), interestRate);
    }

    private BigDecimal dailyInterestOn(final BigDecimal balance, final Double interestRate) {
        final BigDecimal interestRateAsFraction = BigDecimal.valueOf(interestRate).divide(PERCENT);
        final BigDecimal multiplicand = BigDecimal.ONE
                .divide(BigDecimal.valueOf(SavingsTestData.InterestCalculationDaysInYearType.DAYS_365), MathContext.DECIMAL64);
        final BigDecimal dailyInterestRate = interestRateAsFraction.multiply(multiplicand, MathContext.DECIMAL64);
        return balance.multiply(dailyInterestRate, MathContext.DECIMAL64).setScale(DIGITS_AFTER_DECIMAL, RoundingMode.HALF_EVEN);
    }

    private List<JournalEntryTransactionItem> journalEntriesOf(final SavingsAccountTransactionData transaction) {
        return journalEntriesOf(transaction.getId());
    }

    private List<JournalEntryTransactionItem> journalEntriesOf(final Long transactionId) {
        final List<JournalEntryTransactionItem> pageItems = journalEntryHelper
                .getJournalEntriesByTransactionId(SAVINGS_TRANSACTION_ID_PREFIX + transactionId).getPageItems();
        return pageItems == null ? List.of() : pageItems;
    }

    private void assertHasEntry(final List<JournalEntryTransactionItem> journalEntries, final String entryType, final Account account,
            final String message) {
        final Long expectedAccountId = SavingsRequestBuilders.accountId(account);
        assertTrue(journalEntries.stream().anyMatch(entry -> entry.getEntryType() != null
                && entryType.equals(entry.getEntryType().getValue()) && expectedAccountId.equals(entry.getGlAccountId())), message);
    }

    private void assertHasEntry(final List<JournalEntryTransactionItem> journalEntries, final String entryType, final Account account,
            final BigDecimal amount, final String message) {
        final Long expectedAccountId = SavingsRequestBuilders.accountId(account);
        assertTrue(
                journalEntries.stream()
                        .anyMatch(entry -> entry.getEntryType() != null && entryType.equals(entry.getEntryType().getValue())
                                && expectedAccountId.equals(entry.getGlAccountId()) && entry.getAmount() != null
                                && amount.compareTo(BigDecimal.valueOf(entry.getAmount())) == 0),
                () -> message + " Amount " + amount + ", entries " + journalEntries);
    }

    /**
     * Every mapping gets its own account so that a journal entry posted against the wrong one cannot satisfy an
     * assertion aimed at another.
     */
    private AccrualAccounts createDistinctAccrualAccounts() {
        return new AccrualAccounts(accountHelper.createAssetAccount("Savings Reference"),
                accountHelper.createAssetAccount("Overdraft Portfolio Control"), accountHelper.createAssetAccount("Fees Receivable"),
                accountHelper.createAssetAccount("Penalties Receivable"), accountHelper.createAssetAccount("Interest Receivable (Asset)"),
                accountHelper.createLiabilityAccount("Savings Control"), accountHelper.createLiabilityAccount("Transfers In Suspense"),
                accountHelper.createLiabilityAccount("Interest Payable (Liability)"), accountHelper.createIncomeAccount("Income from Fees"),
                accountHelper.createIncomeAccount("Income from Penalties"), accountHelper.createIncomeAccount("Overdraft Interest Income"),
                accountHelper.createExpenseAccount("Interest on Savings (Expense)"), accountHelper.createExpenseAccount("Write Off"));
    }

    private PostSavingsProductsRequest withMappings(final PostSavingsProductsRequest request, final AccrualAccounts accounts) {
        return request//
                .savingsReferenceAccountId(SavingsRequestBuilders.accountId(accounts.savingsReference()))//
                .overdraftPortfolioControlId(SavingsRequestBuilders.accountId(accounts.overdraftPortfolioControl()))//
                .feesReceivableAccountId(SavingsRequestBuilders.accountId(accounts.feesReceivable()))//
                .penaltiesReceivableAccountId(SavingsRequestBuilders.accountId(accounts.penaltiesReceivable()))//
                .interestReceivableAccountId(SavingsRequestBuilders.accountId(accounts.interestReceivable()))//
                .savingsControlAccountId(SavingsRequestBuilders.accountId(accounts.savingsControl()))//
                .transfersInSuspenseAccountId(SavingsRequestBuilders.accountId(accounts.transfersInSuspense()))//
                .interestPayableAccountId(SavingsRequestBuilders.accountId(accounts.interestPayable()))//
                .incomeFromFeeAccountId(SavingsRequestBuilders.accountId(accounts.incomeFromFee()))//
                .incomeFromPenaltyAccountId(SavingsRequestBuilders.accountId(accounts.incomeFromPenalty()))//
                .incomeFromInterestId(SavingsRequestBuilders.accountId(accounts.incomeFromInterest()))//
                .interestOnSavingsAccountId(SavingsRequestBuilders.accountId(accounts.interestOnSavings()))//
                .writeOffAccountId(SavingsRequestBuilders.accountId(accounts.writeOff()));
    }

    /** Switches the product to cash-based accounting, which takes no receivable or payable mappings. */
    private PostSavingsProductsRequest withCashMappings(final PostSavingsProductsRequest request, final AccrualAccounts accounts) {
        return request//
                .accountingRule(SavingsTestData.AccountingRule.CASH_BASED)//
                .savingsReferenceAccountId(SavingsRequestBuilders.accountId(accounts.savingsReference()))//
                .overdraftPortfolioControlId(SavingsRequestBuilders.accountId(accounts.overdraftPortfolioControl()))//
                .savingsControlAccountId(SavingsRequestBuilders.accountId(accounts.savingsControl()))//
                .transfersInSuspenseAccountId(SavingsRequestBuilders.accountId(accounts.transfersInSuspense()))//
                .incomeFromFeeAccountId(SavingsRequestBuilders.accountId(accounts.incomeFromFee()))//
                .incomeFromPenaltyAccountId(SavingsRequestBuilders.accountId(accounts.incomeFromPenalty()))//
                .incomeFromInterestId(SavingsRequestBuilders.accountId(accounts.incomeFromInterest()))//
                .interestOnSavingsAccountId(SavingsRequestBuilders.accountId(accounts.interestOnSavings()))//
                .writeOffAccountId(SavingsRequestBuilders.accountId(accounts.writeOff()));
    }

    private record AccrualAccounts(Account savingsReference, Account overdraftPortfolioControl, Account feesReceivable,
            Account penaltiesReceivable, Account interestReceivable, Account savingsControl, Account transfersInSuspense,
            Account interestPayable, Account incomeFromFee, Account incomeFromPenalty, Account incomeFromInterest,
            Account interestOnSavings, Account writeOff) {
    }

    private void runAtWithSavingsCleanup(final String businessDate, final Runnable scenario) {
        runAtWithRestoredBusinessDate(businessDate,
                () -> assertAll("Savings scenario and cleanup", scenario::run, () -> closeCreatedSavingsAccounts(businessDate)));
    }

    private void closeCreatedSavingsAccounts(final String businessDate) {
        final List<Long> accountIds = List.copyOf(createdSavingsAccountIds);
        createdSavingsAccountIds.clear();
        final String closedOnDate = DATE_FORMATTER.format(LocalDate.parse(businessDate));

        final List<Executable> cleanups = new ArrayList<>();
        for (Long savingsAccountId : accountIds) {
            cleanups.add(() -> cleanupSavingsAccount(savingsAccountId, closedOnDate));
        }
        assertAll("Close savings accounts created by the test", cleanups);
    }

    private Long createActiveSavingsAccount(final Long savingsProductId) {
        final Long clientId = createClient(CLIENT_ACTIVATION_DATE);
        assertNotNull(clientId);

        final String startDateString = startDateString();
        final Long savingsAccountId = submitSavingsApplication(clientId, savingsProductId, startDateString).getSavingsId();
        assertNotNull(savingsAccountId);
        createdSavingsAccountIds.add(savingsAccountId);

        approveSavings(savingsAccountId, startDateString);
        activateSavings(savingsAccountId, startDateString);
        SavingsTestValidators.verifySavingsIsActive(savingsHelper.getSavingsStatus(savingsAccountId));
        return savingsAccountId;
    }

    private String startDateString() {
        return DATE_FORMATTER.format(TODAY.minusDays(DAYS_TO_SUBTRACT));
    }

    private PostSavingsProductsRequest accrualProduct(final Double nominalAnnualInterestRate) {
        return accrualProduct(SavingsTestData.InterestCompoundingPeriodType.MONTHLY, SavingsTestData.InterestPostingPeriodType.MONTHLY,
                SavingsTestData.InterestCalculationType.DAILY_BALANCE, nominalAnnualInterestRate);
    }

    private PostSavingsProductsRequest accrualProduct(final int interestCompoundingPeriodType, final int interestPostingPeriodType,
            final int interestCalculationType, final Double nominalAnnualInterestRate) {
        return SavingsRequestBuilders.savingsProduct(interestCompoundingPeriodType, interestPostingPeriodType, interestCalculationType)
                .nominalAnnualInterestRate(nominalAnnualInterestRate)//
                .accountingRule(SavingsTestData.AccountingRule.ACCRUAL_PERIODIC);
    }

    private void verifyDailyAccruals(final List<SavingsAccountTransactionData> accrualTransactions, final Double interestRate) {
        assertFalse(accrualTransactions.isEmpty(), "No accrual transactions were found.");
        verifyEveryAccrualIsOneDayOfInterest(accrualTransactions, interestRate);
        verifyDailyAccrualDates(accrualTransactions);
    }

    private void verifyDailyAccrualDates(final List<SavingsAccountTransactionData> accrualTransactions) {
        assertFalse(accrualTransactions.isEmpty(), "No accrual transactions were found.");
        assertTrue(accrualTransactions.stream().noneMatch(accrual -> Boolean.TRUE.equals(accrual.getReversed())),
                "Some accrual transactions were reversed.");
        final List<LocalDate> dates = accrualTransactions.stream().map(SavingsAccountTransactionData::getDate).sorted().toList();
        assertEquals(dates.stream().distinct().count(), dates.size(), "More than one accrual was booked for a day.");
        assertEquals(TODAY.minusDays(DAYS_TO_SUBTRACT), dates.get(0), "The activation day was not accrued.");
        for (int i = 1; i < dates.size(); i++) {
            assertEquals(dates.get(i - 1).plusDays(1), dates.get(i), "Accrual dates skip a day before " + dates.get(i));
        }
        assertEquals(TODAY, dates.get(dates.size() - 1), "The last accrual date should be the business date.");
        assertEquals(DAYS_TO_SUBTRACT + 1, dates.size(), "Expected one daily accrual for each day from activation to the business date.");
    }

    private void verifyDailyCompounding(final List<SavingsAccountTransactionData> accrualTransactions, final Double interestRate) {
        BigDecimal accrued = BigDecimal.ZERO;
        for (SavingsAccountTransactionData accrual : accrualTransactions) {
            final BigDecimal expected = dailyInterestOn(new BigDecimal(AMOUNT).add(accrued), interestRate);
            SavingsTestValidators.verifyAmount(expected, accrual.getAmount(), "Verifying the accrual of " + accrual.getDate());
            accrued = accrued.add(expected);
        }
    }

    private List<String> accrualDatesAndAmounts(final List<SavingsAccountTransactionData> accrualTransactions) {
        return accrualTransactions.stream()
                .map(accrual -> accrual.getDate() + "=" + accrual.getAmount().stripTrailingZeros().toPlainString()).sorted()
                .collect(Collectors.toList());
    }
}
