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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.savings.SavingsCompoundingInterestPeriodType;
import org.apache.fineract.portfolio.savings.SavingsInterestCalculationDaysInYearType;
import org.apache.fineract.portfolio.savings.SavingsInterestCalculationType;
import org.apache.fineract.portfolio.savings.SavingsPostingInterestPeriodType;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestServiceImpl;
import org.apache.fineract.portfolio.tax.domain.TaxComponent;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.apache.fineract.portfolio.tax.domain.TaxGroupMappings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SavingsAccountChargeBalanceTest {

    private static final MonetaryCurrency CURRENCY = new MonetaryCurrency("USD", 2, 0);
    private static final LocalDate OPENED = LocalDate.of(2024, 1, 1);
    private static final LocalDate FEE_DATE = LocalDate.of(2024, 1, 15);
    private static final LocalDate TODAY = LocalDate.of(2024, 2, 3);
    private final Office office = mock(Office.class);
    private SavingsAccountInterestCalculationServiceImpl calculation;
    private SavingsAccountPostInterestServiceImpl posting;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        final AccountTransfersReadPlatformService transfers = mock(AccountTransfersReadPlatformService.class);
        when(transfers.fetchPostInterestTransactionIds(anyLong())).thenReturn(List.of());
        calculation = new SavingsAccountInterestCalculationServiceImpl(new SavingsHelper(transfers));
        posting = new SavingsAccountPostInterestServiceImpl(calculation);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void rejectsMinimumBalanceShortfallWithoutMutatingAccountOrCharge() {
        final SavingsAccount account = account("0", "100");
        deposit(account, "150", OPENED);
        final SavingsAccountCharge charge = charge(false);
        final SavingsAccount preview = preview(account, charge, "51", TODAY);

        assertThat(preview.hasBalanceForCharge(null, false, null)).isFalse();
        assertThatThrownBy(() -> preview.validateAccountBalanceConstraints(".paycharge", null, false))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertThat(account.getTransactions()).hasSize(1);
        assertThat(account.getTransactions().getFirst().getRunningBalance()).isNull();
        assertThat(account.getSummary().getAccountBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(charge, never()).pay(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void acceptsPaymentLeavingExactlyTheMinimum() {
        final SavingsAccount account = account("0", "100");
        deposit(account, "150", OPENED);
        assertThat(preview(account, charge(false), "50", TODAY).hasBalanceForCharge(null, false, null)).isTrue();
    }

    @Test
    void pastForceWithdrawalBelowMinimum_followedByDepositAllowsPayableChargeOnlyWhenEnabled() {
        final SavingsAccount account = account("0", "100");
        final SavingsAccountTransaction forceWithdrawal = SavingsAccountTransaction.withdrawal(account, office, null, OPENED.plusDays(1),
                money("200"), null);
        forceWithdrawal.markAsForceTransaction();
        account.addTransaction(forceWithdrawal);
        deposit(account, "350", TODAY.minusDays(1));

        final SavingsAccountCharge charge = charge(false);
        final SavingsAccount enabledPreview = preview(account, charge, "50", TODAY);
        final SavingsAccount disabledPreview = preview(account, charge, "50", TODAY);

        assertThat(enabledPreview.hasBalanceForCharge(null, true, 200L)).isTrue();
        assertThat(disabledPreview.hasBalanceForCharge(null, false, 200L)).isFalse();
    }

    @Test
    void datedHoldRaisesRequiredBalanceAndReleaseRestoresAffordability() {
        final SavingsAccount account = account("0", "0");
        deposit(account, "150", OPENED);
        final SavingsAccount preview = preview(account, charge(false), "51", TODAY);
        final DepositAccountOnHoldTransaction hold = DepositAccountOnHoldTransaction.hold(account, new BigDecimal("100"), FEE_DATE);
        final DepositAccountOnHoldTransaction release = DepositAccountOnHoldTransaction.release(account, BigDecimal.ONE, TODAY);

        assertThat(preview.hasBalanceForCharge(List.of(hold), false, null)).isFalse();
        assertThat(preview.hasBalanceForCharge(List.of(hold, release), false, null)).isTrue();
        assertThat(account.getTransactions()).hasSize(1);
        assertThat(hold.getAmount()).isEqualByComparingTo("100");
    }

    @Test
    void laterDepositCannotFundAHistoricalAnnualFee() {
        final SavingsAccount account = account("0", "100");
        deposit(account, "150", OPENED);
        deposit(account, "1000", TODAY);
        assertThat(preview(account, charge(true), "51", FEE_DATE).hasBalanceForCharge(null, false, null)).isFalse();
    }

    @Test
    void holdAfterHistoricalFeeDoesNotRetroactivelyBlockIt() {
        final SavingsAccount account = account("0", "0");
        deposit(account, "150", OPENED);
        final DepositAccountOnHoldTransaction hold = DepositAccountOnHoldTransaction.hold(account, new BigDecimal("100"), TODAY);
        assertThat(preview(account, charge(true), "51", FEE_DATE).hasBalanceForCharge(List.of(hold), false, null)).isTrue();
    }

    @Test
    void laterWithdrawalMustStillRespectHeldFundsAfterHistoricalFee() {
        final SavingsAccount account = account("0", "0");
        deposit(account, "200", OPENED);
        account.addTransaction(SavingsAccountTransaction.withdrawal(account, office, null, TODAY, money("51"), null));
        final DepositAccountOnHoldTransaction hold = DepositAccountOnHoldTransaction.hold(account, new BigDecimal("100"), TODAY);
        assertThat(preview(account, charge(true), "50", FEE_DATE).hasBalanceForCharge(List.of(hold), false, null)).isFalse();
    }

    @Test
    void preservesSameDateOrderingAndReversalStateWithoutSharingMutableTransactions() {
        final SavingsAccount account = account("0", "100");
        final SavingsAccountTransaction deposit = SavingsAccountTransaction.deposit(account, office, null, TODAY, money("150"), null);
        deposit.setId(1L);
        deposit.setCreatedDate(OffsetDateTime.parse("2024-02-03T01:00:00Z"));
        account.addTransaction(deposit);
        final SavingsAccountTransaction reversed = SavingsAccountTransaction.withdrawal(account, office, null, TODAY, money("1000"), null);
        reversed.reverse();
        account.addTransaction(reversed);
        final SavingsAccount preview = preview(account, charge(false), "50", TODAY);

        assertThat(preview.hasBalanceForCharge(null, false, null)).isTrue();
        assertThat(preview.getTransactions().getFirst()).isNotSameAs(deposit);
        assertThat(preview.getTransactions().getFirst().getId()).isEqualTo(1L);
        assertThat(preview.getTransactions().getFirst().getCreatedDate()).isEqualTo(deposit.getCreatedDate());
        assertThat(deposit.getRunningBalance()).isNull();
        assertThat(reversed.isReversed()).isTrue();
    }

    @Test
    void checksFinalOverdraftLimitWithoutChangingItsPolicy() {
        final SavingsAccount account = account("0", "0");
        set(account, "allowOverdraft", true);
        set(account, "overdraftLimit", new BigDecimal("100"));
        deposit(account, "10", OPENED);
        assertThat(preview(account, charge(false), "110", TODAY).hasBalanceForCharge(null, false, null)).isTrue();
        assertThat(preview(account, charge(false), "111", TODAY).hasBalanceForCharge(null, false, null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void historicalFeeIsRejectedWhenCorrectedInterestMakesLaterWithdrawalUnaffordable(final boolean withTax) {
        final SavingsAccount account = account("12", "100");
        if (withTax) {
            enableWithholdingTax(account);
        }
        deposit(account, "1000", OPENED);
        post(account);
        final SavingsAccountTransaction originalInterest = account.findInterestPostingTransactionFor(LocalDate.of(2024, 2, 1));
        final BigDecimal originalInterestAmount = originalInterest.getAmount();
        final SavingsAccountTransaction originalTax = account.findWithHoldTransactions().stream().findFirst().orElse(null);
        final BigDecimal taxAmount = originalTax == null ? BigDecimal.ZERO : originalTax.getAmount();
        final BigDecimal withdrawalAmount = new BigDecimal("800").add(originalInterestAmount).subtract(taxAmount);
        account.addTransaction(SavingsAccountTransaction.withdrawal(account, office, null, LocalDate.of(2024, 2, 2),
                Money.of(CURRENCY, withdrawalAmount), null));
        final BigDecimal originalSummaryBalance = account.getSummary().getAccountBalance();
        final SavingsAccount naive = account.copyForChargeValidation(charge(true), new BigDecimal("100"), FEE_DATE);
        assertThat(naive.hasBalanceForCharge(null, false, null)).as("Stale interest hides the shortfall").isTrue();

        final SavingsAccount preview = preview(account, charge(true), "100", FEE_DATE);

        assertThat(preview.hasBalanceForCharge(null, false, null)).isFalse();
        assertThat(preview.findInterestPostingTransactionFor(LocalDate.of(2024, 2, 1)).getAmount()).isLessThan(originalInterestAmount);
        assertThat(originalInterest.isReversed()).isFalse();
        assertThat(originalInterest.getAmount()).isEqualByComparingTo(originalInterestAmount);
        assertThat(account.getTransactions()).hasSize(withTax ? 4 : 3);
        if (withTax) {
            assertThat(originalTax.isReversed()).isFalse();
            assertThat(originalTax.getAmount()).isEqualByComparingTo(taxAmount);
            assertThat(preview.findWithHoldTransactions().getFirst().getAmount()).isLessThan(taxAmount);
        }
        assertThat(account.getSummary().getAccountBalance()).isEqualByComparingTo(originalSummaryBalance);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void affordableHistoricalPreviewMatchesLiveInterestReposting(final boolean withTax) {
        final SavingsAccount account = account("12", "100");
        if (withTax) {
            enableWithholdingTax(account);
        }
        deposit(account, "1000", OPENED);
        post(account);
        final SavingsAccountCharge charge = charge(true);
        final SavingsAccount preview = preview(account, charge, "100", FEE_DATE);
        assertThat(preview.hasBalanceForCharge(null, false, null)).isTrue();

        account.payCharge(charge, money("100"), FEE_DATE, false, null);
        post(account);
        account.validateAccountBalanceConstraints(".paycharge", null, false);

        assertThat(preview.getSummary().getAccountBalance()).isEqualByComparingTo(account.getSummary().getAccountBalance());
        assertThat(preview.findInterestPostingTransactionFor(LocalDate.of(2024, 2, 1)).getAmount())
                .isEqualByComparingTo(account.findInterestPostingTransactionFor(LocalDate.of(2024, 2, 1)).getAmount());
    }

    @Test
    void preservesChargeRuleOverrideButChecksALaterWithdrawal() {
        final SavingsAccount account = account("0", "100");
        deposit(account, "150", OPENED);
        final SavingsAccountCharge charge = charge(true);
        when(charge.canOverriteSavingAccountRules()).thenReturn(true);
        assertThat(preview(account, charge, "51", FEE_DATE).hasBalanceForCharge(null, false, null)).isTrue();
        account.addTransaction(SavingsAccountTransaction.withdrawal(account, office, null, TODAY, money("1"), null));
        assertThat(preview(account, charge, "51", FEE_DATE).hasBalanceForCharge(null, false, null)).isFalse();
    }

    @Test
    void historicalFeeIncludesIncreasedOverdraftInterestInFinalLimitCheck() {
        final SavingsAccount account = account("0", "0");
        set(account, "allowOverdraft", true);
        set(account, "overdraftLimit", new BigDecimal("1000"));
        account.nominalAnnualInterestRateOverdraft = new BigDecimal("12");
        deposit(account, "100", OPENED);
        account.addTransaction(SavingsAccountTransaction.withdrawal(account, office, null, OPENED.plusDays(1), money("200"), null));
        post(account);
        final SavingsAccountTransaction originalInterest = account.findInterestPostingTransactionFor(LocalDate.of(2024, 2, 1));
        final BigDecimal originalInterestAmount = originalInterest.getAmount();
        set(account, "overdraftLimit", new BigDecimal("110").add(originalInterestAmount));
        final SavingsAccountCharge charge = charge(true);
        when(charge.canOverriteSavingAccountRules()).thenReturn(true);
        final SavingsAccount naive = account.copyForChargeValidation(charge, BigDecimal.TEN, FEE_DATE);
        assertThat(naive.hasBalanceForCharge(null, false, null)).isTrue();

        final SavingsAccount preview = preview(account, charge, "10", FEE_DATE);

        assertThat(preview.hasBalanceForCharge(null, false, null)).isFalse();
        assertThat(preview.findInterestPostingTransactionFor(LocalDate.of(2024, 2, 1)).getAmount()).isGreaterThan(originalInterestAmount);
        assertThat(originalInterest.isReversed()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void snapshotPreservesDepositRateAndMaturityPolicy(final boolean recurring) {
        final SavingsAccount account = account(recurring ? new RecurringDepositAccount() : new FixedDepositAccount(), "12", "0");
        final DepositAccountTermAndPreClosure term = mock(DepositAccountTermAndPreClosure.class);
        when(term.depositPeriod()).thenReturn(1);
        when(term.depositPeriodFrequencyType()).thenReturn(org.apache.fineract.portfolio.savings.SavingsPeriodFrequencyType.MONTHS);
        final DepositAccountInterestRateChart chart = mock(DepositAccountInterestRateChart.class);
        when(chart.getApplicableInterestRate(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(new BigDecimal("7"));
        set(account, "accountTermAndPreClosure", term);
        set(account, "chart", chart);
        deposit(account, "1000", OPENED);

        final SavingsAccount preview = account.copyForChargeValidation(charge(true), BigDecimal.TEN, FEE_DATE);
        calculation.calculateInterestUsing(preview, MathContext.DECIMAL64, TODAY, false, false, 1, null, false, false);

        assertThat(preview.getClass()).isEqualTo(account.getClass());
        assertThat(preview.interestCalculationUpToDate(TODAY)).isEqualTo(LocalDate.of(2024, 1, 31));
        assertThat(preview.nominalAnnualInterestRate).isEqualByComparingTo("7");
        assertThat(account.nominalAnnualInterestRate).isEqualByComparingTo("12");
        assertThat(account.getTransactions()).hasSize(1);
        assertThat(account.getTransactions().getFirst().getRunningBalance()).isNull();
    }

    private void enableWithholdingTax(final SavingsAccount account) {
        final TaxComponent component = TaxComponent.createTaxComponent("Interest tax", new BigDecimal("10"), null, null, null, null,
                OPENED.minusDays(1));
        set(account, "taxGroup",
                TaxGroup.createTaxGroup("Interest tax", Set.of(TaxGroupMappings.createTaxGroupMappings(component, OPENED.minusDays(1)))));
        account.withHoldTax = true;
    }

    private SavingsAccount preview(final SavingsAccount account, final SavingsAccountCharge charge, final String amount,
            final LocalDate date) {
        final SavingsAccount preview = account.copyForChargeValidation(charge, new BigDecimal(amount), date);
        if (preview.isBeforeLastPostingPeriod(date, false)) {
            post(preview);
        } else {
            calculation.calculateInterestUsing(preview, MathContext.DECIMAL64, TODAY, false, false, 1, null, false, false);
        }
        return preview;
    }

    private void post(final SavingsAccount account) {
        posting.postInterest(account, MathContext.DECIMAL64, TODAY, false, false, 1, null, false, false);
    }

    private SavingsAccount account(final String rate, final String minimum) {
        return account(new SavingsAccount(), rate, minimum);
    }

    private SavingsAccount account(final SavingsAccount account, final String rate, final String minimum) {
        account.setId(1L);
        account.currency = CURRENCY;
        account.activatedOnDate = OPENED;
        account.nominalAnnualInterestRate = new BigDecimal(rate);
        account.nominalAnnualInterestRateOverdraft = BigDecimal.ZERO;
        account.interestCompoundingPeriodType = SavingsCompoundingInterestPeriodType.DAILY.getValue();
        account.interestPostingPeriodType = SavingsPostingInterestPeriodType.MONTHLY.getValue();
        account.interestCalculationType = SavingsInterestCalculationType.DAILY_BALANCE.getValue();
        account.interestCalculationDaysInYearType = SavingsInterestCalculationDaysInYearType.DAYS_365.getValue();
        account.summary = new SavingsAccountSummary();
        account.client = mock(Client.class);
        when(account.client.getOffice()).thenReturn(office);
        set(account, "enforceMinRequiredBalance", true);
        set(account, "minRequiredBalance", new BigDecimal(minimum));
        return account;
    }

    private SavingsAccountCharge charge(final boolean annual) {
        final SavingsAccountCharge charge = mock(SavingsAccountCharge.class);
        when(charge.getCharge()).thenReturn(mock(Charge.class));
        when(charge.isAnnualFee()).thenReturn(annual);
        return charge;
    }

    private void deposit(final SavingsAccount account, final String amount, final LocalDate date) {
        account.addTransaction(SavingsAccountTransaction.deposit(account, office, null, date, money(amount), null));
    }

    private static Money money(final String amount) {
        return Money.of(CURRENCY, new BigDecimal(amount));
    }

    private static void set(final SavingsAccount account, final String fieldName, final Object value) {
        Class<?> type = account.getClass();
        while (type != null) {
            try {
                final Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(account, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalArgumentException("Unknown field " + fieldName);
    }
}
