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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.models.BusinessDateResponse;
import org.apache.fineract.client.models.InlineJobRequest;
import org.apache.fineract.client.models.PostSavingsAccountsSavingsAccountIdChargesRequest;
import org.apache.fineract.client.models.SavingsAccountTransactionData;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Remove {@code @Disabled} to run manually against a disposable tenant. Optional environment variables
 * {@code SAVINGS_COB_PERFORMANCE_ACCOUNTS}, {@code SAVINGS_COB_PERFORMANCE_HISTORY}, and
 * {@code SAVINGS_COB_PERFORMANCE_CHARGES} accept comma-separated positive counts (defaults: 100,1000; 10,1000; and
 * 1,5).
 */
@Disabled("Manual performance test. Remove this annotation to run against an isolated server.")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Slf4j
public class SavingsCOBPerformanceRestTest extends FeignSavingsTestBase {

    private static final LocalDate ACTIVATION_DATE = LocalDate.of(2024, 1, 1);
    private static final LocalDate FIRST_COB_DATE = LocalDate.of(2024, 2, 1);
    private static final LocalDate SECOND_COB_DATE = LocalDate.of(2024, 3, 1);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);
    private static final BigDecimal INITIAL_DEPOSIT = new BigDecimal("10000");
    private static final BigDecimal FEE = new BigDecimal("100");
    // Stay below the default 1,000-item inline request limit. Timings include every batch.
    private static final int INLINE_BATCH_SIZE = 100;
    private final List<Measurement> measurements = new ArrayList<>();

    private record Measurement(int accounts, int history, int charges, long setupMs, long firstCobNanos, long secondCobNanos) {
    }

    @AfterAll
    public void printConsolidatedReport() {
        log.info("SAVINGS INLINE COB PERFORMANCE: setup excludes COB; COB timings exclude verification and lifecycle cleanup");
        log.info(
                "accounts | initial txns/account | due charges/account/period | setup ms | first COB ms | ms/account | accounts/s | second COB ms | ms/account | accounts/s");
        for (final Measurement measurement : measurements) {
            final double firstMs = measurement.firstCobNanos() / 1_000_000.0;
            final double secondMs = measurement.secondCobNanos() / 1_000_000.0;
            log.info(String.format(Locale.ROOT, "%d | %d | %d | %d | %.3f | %.3f | %.3f | %.3f | %.3f | %.3f", measurement.accounts(),
                    measurement.history(), measurement.charges(), measurement.setupMs(), firstMs, firstMs / measurement.accounts(),
                    measurement.accounts() * 1000.0 / firstMs, secondMs, secondMs / measurement.accounts(),
                    measurement.accounts() * 1000.0 / secondMs));
        }
    }

    @ParameterizedTest(name = "{0} savings accounts with {1} transactions and {2} due charges each")
    @MethodSource("workloads")
    public void testSavingsCOBPerformance(final int accountCount, final int historyCount, final int chargeCount) {
        org.assertj.core.api.Assertions
                .assertThat(new FeignBusinessStepHelper(fineractClient()).getConfiguredBusinessStepsByJobName("SAVINGS_CLOSE_OF_BUSINESS")
                        .getBusinessSteps().stream().map(step -> step.getStepName()).toList())
                .contains("POST_INTEREST_FOR_SAVINGS", "PAY_DUE_SAVINGS_CHARGES");
        final LocalDate originalCobDate = ok(() -> fineractClient().businessDateManagement().getBusinessDates()).stream()
                .filter(date -> date.getType() == BusinessDateResponse.TypeEnum.COB_DATE).map(BusinessDateResponse::getDate)
                .filter(date -> date != null).findFirst().orElse(ACTIVATION_DATE.minusDays(1));
        runAt(ACTIVATION_DATE.format(DATE_FORMAT), () -> {
            try {
                setDate(BusinessDateType.COB_DATE, ACTIVATION_DATE.minusDays(1));
                final long setupStart = System.nanoTime();
                final List<Long> savingsIds = createSavingsAccounts(accountCount, historyCount, chargeCount);
                final long setupMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - setupStart);
                final long firstCobNanos = measureCOB(savingsIds, FIRST_COB_DATE);
                verifyPaymentsAndInterest(savingsIds, historyCount, chargeCount, 1);
                final long secondCobNanos = measureCOB(savingsIds, SECOND_COB_DATE);
                verifyPaymentsAndInterest(savingsIds, historyCount, chargeCount, 2);
                measurements.add(new Measurement(accountCount, historyCount, chargeCount, setupMs, firstCobNanos, secondCobNanos));
                log.info(
                        "Completed savings workload: {} accounts, {} initial transactions/account, {} due charges/account/period, setup {} ms, first COB {} ms, second COB {} ms",
                        accountCount, historyCount, chargeCount, setupMs, TimeUnit.NANOSECONDS.toMillis(firstCobNanos),
                        TimeUnit.NANOSECONDS.toMillis(secondCobNanos));
            } finally {
                setDate(BusinessDateType.COB_DATE, originalCobDate);
            }
        });
    }

    private List<Long> createSavingsAccounts(final int accountCount, final int historyCount, final int chargeCount) {
        final Long clientId = createClient();
        final Long productId = createSavingsProduct(SavingsRequestBuilders.withCashBasedAccounting(
                SavingsRequestBuilders.defaultSavingsProduct(), accountHelper.createAssetAccount(), accountHelper.createLiabilityAccount(),
                accountHelper.createIncomeAccount(), accountHelper.createExpenseAccount())).getResourceId();
        final List<Long> feeIds = new ArrayList<>();
        for (int charge = 0; charge < chargeCount; charge++) {
            feeIds.add(chargesHelper.createCharge(SavingsRequestBuilders.savingsMonthlyFeeCharge().feeInterval(1)).getResourceId());
        }
        final List<Long> ids = new ArrayList<>();
        for (int i = 0; i < accountCount; i++) {
            setDate(BusinessDateType.BUSINESS_DATE, ACTIVATION_DATE);
            final String activationDate = ACTIVATION_DATE.format(DATE_FORMAT);
            final Long savingsId = submitSavingsApplication(clientId, productId, activationDate).getSavingsId();
            approveSavings(savingsId, activationDate);
            activateSavings(savingsId, activationDate);
            deposit(savingsId, INITIAL_DEPOSIT.toPlainString(), activationDate);
            for (int transaction = 1; transaction < historyCount; transaction++) {
                final LocalDate date = ACTIVATION_DATE.plusDays((long) transaction * 28 / historyCount);
                setDate(BusinessDateType.BUSINESS_DATE, date);
                deposit(savingsId, "1", date.format(DATE_FORMAT));
            }
            for (final Long feeId : feeIds) {
                savingsChargeHelper.addChargeToSavings(savingsId,
                        new PostSavingsAccountsSavingsAccountIdChargesRequest().chargeId(feeId).amount(FEE.floatValue())
                                .dueDate("31 January 2024").feeOnMonthDay("31 January").locale("en").dateFormat("dd MMMM yyyy")
                                .monthDayFormat("dd MMMM"));
            }
            ids.add(savingsId);
            if ((i + 1) % 10 == 0 || i + 1 == accountCount) {
                log.info("Created {}/{} savings accounts with {} transactions each", i + 1, accountCount, historyCount);
            }
        }
        return ids;
    }

    private long measureCOB(final List<Long> ids, final LocalDate cobDate) {
        setDate(BusinessDateType.BUSINESS_DATE, cobDate.plusDays(1));
        setDate(BusinessDateType.COB_DATE, cobDate);
        final long start = System.nanoTime();
        for (int offset = 0; offset < ids.size(); offset += INLINE_BATCH_SIZE) {
            final List<Long> batch = ids.subList(offset, Math.min(offset + INLINE_BATCH_SIZE, ids.size()));
            ok(() -> fineractClient().inlineJob().executeInlineJob("SAVINGS_COB", new InlineJobRequest().savingsIds(batch)));
        }
        return System.nanoTime() - start;
    }

    private void verifyPaymentsAndInterest(final List<Long> ids, final int historyCount, final int chargeCount, final int periods) {
        for (final Long savingsId : ids) {
            final List<SavingsAccountTransactionData> transactions = savingsTransactionHelper.getTransactions(savingsId).stream()
                    .filter(transaction -> !Boolean.TRUE.equals(transaction.getReversed())).toList();
            final List<SavingsAccountTransactionData> payments = transactions.stream()
                    .filter(transaction -> Boolean.TRUE.equals(transaction.getTransactionType().getPayCharge())).toList();
            final List<SavingsAccountTransactionData> postings = transactions.stream()
                    .filter(transaction -> Boolean.TRUE.equals(transaction.getTransactionType().getInterestPosting())).toList();
            assertThat(payments).as("Account %s must pay every fee in each COB period", savingsId).hasSize(chargeCount * periods);
            payments.forEach(payment -> assertThat(payment.getAmount()).isEqualByComparingTo(FEE));
            assertThat(postings).as("Account %s must post interest each period", savingsId).hasSize(periods);
            postings.forEach(posting -> assertThat(posting.getAmount()).isPositive());
            final BigDecimal interest = postings.stream().map(SavingsAccountTransactionData::getAmount).reduce(BigDecimal.ZERO,
                    BigDecimal::add);
            final BigDecimal expectedBalance = INITIAL_DEPOSIT.add(BigDecimal.valueOf(historyCount - 1L)).add(interest)
                    .subtract(FEE.multiply(BigDecimal.valueOf((long) chargeCount * periods)));
            assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).as("Account %s balance", savingsId)
                    .isEqualByComparingTo(expectedBalance);
        }
    }

    private void setDate(final BusinessDateType type, final LocalDate date) {
        businessDateHelper.updateBusinessDate(type.name(), date.toString());
    }

    static Stream<Arguments> workloads() {
        final List<Integer> accounts = counts("SAVINGS_COB_PERFORMANCE_ACCOUNTS", "100,1000");
        final List<Integer> histories = counts("SAVINGS_COB_PERFORMANCE_HISTORY", "10,1000");
        final List<Integer> charges = counts("SAVINGS_COB_PERFORMANCE_CHARGES", "1,5");
        return accounts.stream().flatMap(count -> histories.stream()
                .flatMap(history -> charges.stream().map(chargeCount -> Arguments.of(count, history, chargeCount))));
    }

    private static List<Integer> counts(final String variable, final String fallback) {
        final String value = System.getenv().getOrDefault(variable, fallback);
        final List<Integer> counts = Arrays.stream(value.split(",")).map(String::trim).map(Integer::parseInt).distinct().toList();
        if (counts.isEmpty() || counts.stream().anyMatch(count -> count < 1)) {
            throw new IllegalArgumentException(variable + " must contain positive counts");
        }
        return counts;
    }
}
