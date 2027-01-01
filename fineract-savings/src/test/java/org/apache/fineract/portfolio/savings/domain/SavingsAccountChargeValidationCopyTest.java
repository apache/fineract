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
package org.apache.fineract.portfolio.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Maintenance contract for the handwritten charge-preview copies. Every new application field must be reviewed here:
 * copy it (and verify its value), rebuild it without sharing mutable state, or document why preview does not need it.
 */
@ExtendWith(MockitoExtension.class)
class SavingsAccountChargeValidationCopyTest {

    private static final LocalDate DATE = LocalDate.of(2024, 1, 15);
    private static final MonetaryCurrency CURRENCY = new MonetaryCurrency("USD", 2, 0);

    // format for rebuilt and omitted fields: {reason, setOf(fields)}
    private record CopyPolicy(Class<?> type, Set<String> copied, Map<String, Set<String>> rebuilt, Map<String, Set<String>> omitted) {

        @Override
        public String toString() {
            return type.getSimpleName();
        }
    }

    private static final CopyPolicy ACCOUNT = new CopyPolicy(SavingsAccount.class,
            Set.of("status", "submittedOnDate", "closedOnDate", "client", "group", "currency", "activatedOnDate",
                    "nominalAnnualInterestRate", "nominalAnnualInterestRateOverdraft", "interestCompoundingPeriodType",
                    "interestPostingPeriodType", "interestCalculationType", "interestCalculationDaysInYearType",
                    "startInterestCalculationDate", "lockedInUntilDate", "allowOverdraft", "overdraftLimit",
                    "minOverdraftForInterestCalculation", "enforceMinRequiredBalance", "minRequiredBalance",
                    "minBalanceForInterestCalculation", "onHoldFunds", "savingsOnHoldAmount", "withHoldTax", "taxGroup"),
            Map.of("Summary and transaction history must be independent; verified below", Set.of("summary", "transactions")),
            Map.of("Persistence identity/display metadata; preview is never saved",
                    Set.of("version", "accountNumber", "externalId", "accountNumberRequiresAutoGeneration", "identifiers", "depositType"),

                    "Application/approval/officer/lien-creation policy is not executed by charge calculation",
                    Set.of("gsim", "product", "savingsOfficer", "sub_status", "accountType", "submittedBy", "rejectedOnDate", "rejectedBy",
                            "withdrawnOnDate", "withdrawnBy", "approvedOnDate", "approvedBy", "activatedBy", "closedBy", "reasonForBlock",
                            "minRequiredOpeningBalance", "lockinPeriodFrequency", "lockinPeriodFrequencyType",
                            "withdrawalFeeApplicableForTransfer", "lienAllowed", "maxAllowedLienLimit", "savingsOfficerHistory"),

                    "Preview adds only the candidate transaction; it does not pay or reschedule charges", Set.of("charges"),

                    "COB charge preview uses full history (backdatedTxnsAllowedTill=false), not pivot transactions",
                    Set.of("savingsAccountTransactions"),

                    "Replacements are fresh calculation output, not input", Set.of("transactionReplacements"),

                    "Accrual and COB progress markers are not read by charge interest/balance calculation",
                    Set.of("accruedTillDate", "lastClosedBusinessDate")));

    private static final CopyPolicy SUMMARY = new CopyPolicy(SavingsAccountSummary.class,
            Set.of("totalDeposits", "totalWithdrawals", "totalInterestEarned", "totalInterestPosted", "totalWithdrawalFees",
                    "totalFeeCharge", "totalPenaltyCharge", "totalAnnualFees", "accountBalance", "totalFeeChargesWaived",
                    "totalPenaltyChargesWaived", "totalOverdraftInterestDerived", "totalWithholdTax", "lastInterestCalculationDate",
                    "interestPostedTillDate", "runningBalanceOnInterestPostingTillDate"),
            Map.of(), Map.of());

    private static final CopyPolicy TRANSACTION = new CopyPolicy(SavingsAccountTransaction.class,
            Set.of("office", "paymentDetail", "typeOf", "dateOf", "transactionTime", "transactionTimeOffset", "amount", "reversed",
                    "forceTransaction", "runningBalance", "cumulativeBalance", "balanceEndDate", "balanceNumberOfDays", "overdraftAmount",
                    "createdDateToRemove", "submittedOnDate", "isManualTransaction", "isLoanDisbursement", "reversalTransaction",
                    "originalTxnId", "releaseIdOfHoldAmountTransaction", "lienTransaction", "refNo"),
            Map.of("Account association must point at the preview", Set.of("savingsAccount"),

                    "New paid-by links retain read-only charge classification, never original mutable links",
                    Set.of("savingsAccountChargesPaid")),
            Map.of("External reference and hold-block explanation do not affect calculation", Set.of("externalId", "reasonForBlock"),

                    "Existing tax-detail allocations are not read; tax correction creates new transactions/details", Set.of("taxDetails")));

    private static final CopyPolicy FIXED = new CopyPolicy(FixedDepositAccount.class, Set.of("accountTermAndPreClosure", "chart"), Map.of(),
            Map.of("Assembly/configuration services are not used by the generic charge interest workflow",
                    Set.of("chartAssembler", "configurationDomainService")));

    private static final CopyPolicy RECURRING = new CopyPolicy(RecurringDepositAccount.class, Set.of("accountTermAndPreClosure", "chart"),
            Map.of(), Map.of("Schedule generation/collection is not part of charge interest calculation",
                    Set.of("recurringDetail", "depositScheduleInstallments")));

    static Stream<CopyPolicy> policies() {
        return Stream.of(ACCOUNT, SUMMARY, TRANSACTION, FIXED, RECURRING);
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("default");
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest(name = "{0}: every field has an explicit preview policy")
    @MethodSource("policies")
    void everyFieldIsExplicitlyAccountedFor(final CopyPolicy policy) {
        assertFieldInventory(policy);
    }

    @ParameterizedTest(name = "{0}: fields classified as copied retain non-default values")
    @MethodSource("policies")
    void copiedFieldsReallyAreCopied(final CopyPolicy policy) throws ReflectiveOperationException {
        final Object source = policy.type().getDeclaredConstructor().newInstance();
        Object copy;
        if (source instanceof SavingsAccount account) {
            seedCopiedFields(ACCOUNT, source);
            account.summary = new SavingsAccountSummary();
            copy = account.copyForChargeValidation(candidateCharge(), BigDecimal.ONE, DATE);
        } else {
            seedCopiedFields(policy, source);
            if (source instanceof SavingsAccountSummary summary) {
                copy = summary.copyForChargeValidation();
            } else {
                copy = ((SavingsAccountTransaction) source).copyForChargeValidation(new SavingsAccount());
            }
        }
        assertThat(copy).isNotSameAs(source);
        assertCopiedValues(policy, source, copy);
    }

    @Test
    void rebuiltStateIsIndependentAndTransactionLinksPointAtThePreview() throws ReflectiveOperationException {
        final SavingsAccount account = new SavingsAccount();
        account.currency = CURRENCY;
        account.summary = new SavingsAccountSummary();
        seedCopiedFields(SUMMARY, account.summary);
        final SavingsAccountTransaction transaction = new SavingsAccountTransaction();
        seedCopiedFields(TRANSACTION, transaction);
        final SavingsAccountCharge originalCharge = mock(SavingsAccountCharge.class);
        final SavingsAccountChargePaidBy paidBy = SavingsAccountChargePaidBy.instance(transaction, originalCharge, BigDecimal.TEN);
        transaction.getSavingsAccountChargesPaid().add(paidBy);
        account.transactions.add(transaction);

        final SavingsAccount preview = account.copyForChargeValidation(candidateCharge(), BigDecimal.ONE, DATE);
        final SavingsAccountTransaction copiedTransaction = preview.transactions.getFirst();

        assertThat(preview.summary).isNotSameAs(account.summary);
        assertCopiedValues(SUMMARY, account.summary, preview.summary);
        assertThat(preview.transactions).isNotSameAs(account.transactions).hasSize(2);
        assertThat(account.transactions).containsExactly(transaction);
        assertThat(copiedTransaction).isNotSameAs(transaction);
        assertCopiedValues(TRANSACTION, transaction, copiedTransaction);
        assertThat(copiedTransaction.getSavingsAccount()).isSameAs(preview);
        assertThat(copiedTransaction.getSavingsAccountChargesPaid()).isNotSameAs(transaction.getSavingsAccountChargesPaid()).hasSize(1);
        final SavingsAccountChargePaidBy copiedPaidBy = copiedTransaction.getSavingsAccountChargesPaid().iterator().next();
        assertThat(copiedPaidBy).isNotSameAs(paidBy);
        assertThat(copiedPaidBy.getSavingsAccountTransaction()).isSameAs(copiedTransaction);
        assertThat(copiedPaidBy.getSavingsAccountCharge()).isSameAs(originalCharge);
        assertThat(copiedPaidBy.getAmount()).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(preview.transactions.getLast().getSavingsAccount()).isSameAs(preview);
        assertThat(preview.transactions.getLast().getAmount()).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void inventoryRejectsAnUnclassifiedNewField() {
        final CopyPolicy incomplete = new CopyPolicy(UnclassifiedField.class, Set.of(), Map.of(), Map.of());
        assertThatThrownBy(() -> assertFieldInventory(incomplete)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("newInterestSetting");
    }

    private static final class UnclassifiedField {

        private String newInterestSetting;
    }

    private static SavingsAccountCharge candidateCharge() {
        final SavingsAccountCharge charge = mock(SavingsAccountCharge.class);
        when(charge.getCharge()).thenReturn(mock(Charge.class));
        return charge;
    }

    private static void seedCopiedFields(final CopyPolicy policy, final Object source) throws ReflectiveOperationException {
        int seed = 1;
        for (final String name : policy.copied().stream().sorted().toList()) {
            final Field field = policy.type().getDeclaredField(name);
            field.setAccessible(true);
            field.set(source, nonDefaultValue(field.getType(), seed++));
        }
    }

    private static Object nonDefaultValue(final Class<?> type, final int seed) {
        if (type == BigDecimal.class) {
            return BigDecimal.valueOf(10000 + seed, 2);
        } else if (type == LocalDate.class) {
            return DATE.minusDays(seed);
        } else if (type == LocalDateTime.class) {
            return DATE.minusDays(seed).atTime(12, 34);
        } else if (type == LocalTime.class) {
            return LocalTime.of(12, 34, seed);
        } else if (type == Integer.class) {
            return 100 + seed;
        } else if (type == Long.class) {
            return 100L + seed;
        } else if (type == Boolean.class || type == boolean.class) {
            return true;
        } else if (type == String.class) {
            return "preview-field-" + seed;
        } else if (type == MonetaryCurrency.class) {
            return CURRENCY;
        }
        return mock(type);
    }

    private static void assertCopiedValues(final CopyPolicy policy, final Object source, final Object copy)
            throws ReflectiveOperationException {
        for (final String name : policy.copied()) {
            final Field field = policy.type().getDeclaredField(name);
            field.setAccessible(true);
            assertThat(field.get(copy)).as("%s.%s is classified as copied but lost its value", policy.type().getSimpleName(), name)
                    .isEqualTo(field.get(source));
        }
    }

    private static void assertFieldInventory(final CopyPolicy policy) {
        final List<String> classified = new ArrayList<>(policy.copied());
        Stream.of(policy.rebuilt(), policy.omitted()).forEach(groups -> groups.forEach((reason, fields) -> {
            assertThat(reason).isNotBlank();
            classified.addAll(fields);
        }));
        assertThat(classified).as("Each %s field needs exactly one policy", policy.type().getSimpleName()).doesNotHaveDuplicates();
        final List<String> actual = Arrays.stream(policy.type().getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers()) && !field.isSynthetic())
                // EclipseLink static weaving adds persistence bookkeeping, not application calculation state.
                .filter(field -> !field.getName().startsWith("_persistence_")).map(Field::getName).toList();
        assertThat(classified)
                .as("%s changed: update its preview copy or document why each new field is not needed", policy.type().getSimpleName())
                .containsExactlyInAnyOrderElementsOf(actual);
    }
}
