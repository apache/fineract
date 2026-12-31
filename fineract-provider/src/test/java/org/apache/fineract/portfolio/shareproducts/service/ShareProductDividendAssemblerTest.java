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
package org.apache.fineract.portfolio.shareproducts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.products.service.ShareProductReadPlatformService;
import org.apache.fineract.portfolio.shareaccounts.data.ShareAccountData;
import org.apache.fineract.portfolio.shareaccounts.data.ShareAccountTransactionData;
import org.apache.fineract.portfolio.shareaccounts.domain.PurchasedSharesStatusType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountDividendDetails;
import org.apache.fineract.portfolio.shareaccounts.service.ShareAccountReadPlatformService;
import org.apache.fineract.portfolio.shareproducts.data.ShareProductData;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProductDividendPayOutDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShareProductDividendAssemblerTest {

    private static final Long PRODUCT_ID = 1L;
    private static final LocalDate START = LocalDate.of(2026, 7, 1);
    private static final LocalDate END = LocalDate.of(2026, 8, 1);
    private static final CurrencyData CURRENCY = new CurrencyData("USD", 2, 0);

    @Mock
    private ShareProductReadPlatformService productReadService;
    @Mock
    private ShareAccountReadPlatformService accountReadService;
    @InjectMocks
    private ShareProductDividendAssembler assembler;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "dividend-test", "Dividend Test", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("dividend-test", 4); // HALF_UP
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("dividend-test");
        ThreadLocalContextUtil.reset();
    }

    @Test
    void longstandingHoldingQualifiesForWindowShorterThanMinimumPeriod() {
        givenAccounts(90, account(1L, purchase(LocalDate.of(2026, 1, 1), 100)));

        assertAllocations(calculate(), "100.00");
    }

    @Test
    void holdingExactlyMinimumAgeQualifies() {
        givenAccounts(90, account(1L, purchase(END.minusDays(90), 100)));

        assertAllocations(calculate(), "100.00");
    }

    @Test
    void holdingOneDayBelowMinimumAgeDoesNotQualify() {
        givenAccounts(90, account(1L, purchase(END.minusDays(89), 100)));

        assertThat(calculate()).isNull();
    }

    @Test
    void olderPurchaseDatesDoNotIncreaseInWindowWeights() {
        givenAccounts(90, account(1L, purchase(START.minusYears(1), 100)), account(2L, purchase(LocalDate.of(2026, 1, 1), 100)));

        assertAllocations(calculate(), "50.00", "50.00");
    }

    @Test
    void recentPurchaseDoesNotDiluteEligibleHolding() {
        givenAccounts(90, account(1L, purchase(START.minusDays(100), 100), purchase(END.minusDays(10), 900)),
                account(2L, purchase(START.minusDays(100), 100)));

        assertAllocations(calculate(), "50.00", "50.00");
    }

    @Test
    void eligibleInWindowPurchaseContributesFromPurchaseDate() {
        givenAccounts(10, account(1L, purchase(START.minusDays(100), 100)), account(2L, purchase(START.plusDays(11), 100)));

        assertAllocations(calculate(), "60.78", "39.22");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0 })
    void absentOrZeroMinimumPreservesWeighting(Integer minimumActivePeriod) {
        givenAccounts(minimumActivePeriod, account(1L, purchase(START.minusDays(100), 100)),
                account(2L, purchase(START.plusDays(11), 100)));

        assertAllocations(calculate(), "60.78", "39.22");
    }

    @ParameterizedTest(name = "{0} accounts, {1} decimals, multiples of {2}, declared {3}")
    @CsvSource({ //
            "7, 2, 0, 100.00", // rounding each account on its own gives 7 x 14.29 = 100.03
            "6, 2, 0, 1.00", // 6 x 0.17 = 1.02
            "3, 2, 0, 1000.00", // 3 x 333.33 = 999.99
            "3, 0, 50, 1000", // 3 x 350 = 1050
            "7, 0, 100, 10000" // 7 x 1400 = 9800
    })
    void allocationsAddUpToDeclaredAmountForEqualHoldings(int accounts, int decimals, int inMultiplesOf, String declared) {
        CurrencyData currency = new CurrencyData("USD", decimals, inMultiplesOf);
        List<ShareAccountData> holders = new ArrayList<>();
        for (long id = 1; id <= accounts; id++) {
            holders.add(account(id, currency, purchase(START.minusDays(100), 10)));
        }
        givenAccounts(currency, null, holders.toArray(ShareAccountData[]::new));

        ShareProductDividendPayOutDetails payout = calculate(declared);

        assertThat(payout).isNotNull();
        assertThat(payout.getAccountDividendDetails()).hasSize(accounts);
        assertThat(sumOfAllocations(payout)).isEqualByComparingTo(declared);
    }

    @Test
    void leftoverUnitGoesToLowerAccountIdOnTie() {
        // ids chosen so that neither list order nor HashMap order (32, 17, 3) puts the lowest id first
        givenAccounts(null, account(32L, purchase(START.minusDays(100), 10)), account(17L, purchase(START.minusDays(100), 10)),
                account(3L, purchase(START.minusDays(100), 10)));

        assertAllocations(calculate(), "33.33", "33.33", "33.34");
    }

    @Test
    void leftoverUnitGoesToLargestRemainderNotLargestHolding() {
        // exact shares 14.29%, 28.57%, 57.14% of 1.00: cut-off remainders are 2/7, 4/7 and 1/7 of a cent
        givenAccounts(null, account(1L, purchase(START.minusDays(100), 1)), account(2L, purchase(START.minusDays(100), 2)),
                account(3L, purchase(START.minusDays(100), 4)));

        assertAllocations(calculate("1.00"), "0.14", "0.29", "0.57");
    }

    @Test
    void allocationsAddUpWhenAnAccountHasNegativeShareDays() {
        // accounts 2 and 3 redeem shares whose purchase is too recent to count, so each ends up with -30 share-days;
        // rounding those towards zero instead of down would hand out one unit more than the total
        givenAccounts(10, account(1L, purchase(START.minusDays(100), 100)),
                account(2L, purchase(END.minusDays(5), 10), redemption(END.minusDays(3), 10)),
                account(3L, purchase(END.minusDays(5), 10), redemption(END.minusDays(3), 10)));

        ShareProductDividendPayOutDetails payout = calculate();

        assertThat(payout.getAccountDividendDetails()).hasSize(3);
        assertThat(sumOfAllocations(payout)).isEqualByComparingTo("100.00");
    }

    @ParameterizedTest(name = "{0} of 100 shares redeemed")
    @ValueSource(longs = { 40, 100 })
    void redemptionAfterPeriodEndDoesNotChangeAllocations(long redeemedShares) {
        givenAccounts(null, account(1L, purchase(START.minusDays(100), 100), redemption(END.plusDays(31), redeemedShares)),
                account(2L, purchase(START.minusDays(100), 100)));

        assertAllocations(calculate(), "50.00", "50.00");
    }

    @Test
    void redemptionWithinPeriodStopsCountingFromRedemptionDate() {
        // 11 of 31 days x 100 shares against 31 x 100
        givenAccounts(null, account(1L, purchase(START.minusDays(100), 100), redemption(START.plusDays(11), 100)),
                account(2L, purchase(START.minusDays(100), 100)));

        assertAllocations(calculate(), "26.19", "73.81");
    }

    @Test
    void declaredAmountNotInMultiplesOfCurrencyIsRejected() {
        givenProduct(new CurrencyData("USD", 0, 50), null);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, () -> calculate("1020"));

        assertThat(exception.getErrors()).extracting(ApiParameterError::getUserMessageGlobalisationCode)
                .containsExactly("validation.msg.sharesproduct.dividend.processing.dividendAmount.not.in.multiples.of");
    }

    private void givenAccounts(Integer minimumActivePeriod, ShareAccountData... accounts) {
        givenAccounts(CURRENCY, minimumActivePeriod, accounts);
    }

    private void givenAccounts(CurrencyData currency, Integer minimumActivePeriod, ShareAccountData... accounts) {
        givenProduct(currency, minimumActivePeriod);
        when(accountReadService.retrieveAllShareAccountDataForDividends(PRODUCT_ID, false, START)).thenReturn(List.of(accounts));
    }

    private void givenProduct(CurrencyData currency, Integer minimumActivePeriod) {
        ShareProductData product = ShareProductData.data(PRODUCT_ID, "Shares", "SHR", null, null, currency, 10000L, 10000L, BigDecimal.ONE,
                BigDecimal.valueOf(10000), 1L, 100L, 10000L, List.of(), List.of(), false, null, null, minimumActivePeriod, null, null);
        when(productReadService.retrieveOne(PRODUCT_ID, false)).thenReturn(product);
    }

    private ShareProductDividendPayOutDetails calculate() {
        return calculate("100.00");
    }

    private ShareProductDividendPayOutDetails calculate(String amount) {
        return assembler.calculateDividends(PRODUCT_ID, new BigDecimal(amount), START, END);
    }

    private static void assertAllocations(ShareProductDividendPayOutDetails payout, String... amounts) {
        assertThat(payout).isNotNull();
        assertThat(payout.getAccountDividendDetails()).hasSize(amounts.length);
        for (int i = 0; i < amounts.length; i++) {
            assertThat(payout.getAccountDividendDetails().get(i).getAmount()).isEqualByComparingTo(amounts[i]);
        }
    }

    private static BigDecimal sumOfAllocations(ShareProductDividendPayOutDetails payout) {
        return payout.getAccountDividendDetails().stream().map(ShareAccountDividendDetails::getAmount).reduce(BigDecimal.ZERO,
                BigDecimal::add);
    }

    private static ShareAccountData account(Long id, ShareAccountTransactionData... transactions) {
        return account(id, CURRENCY, transactions);
    }

    private static ShareAccountData account(Long id, CurrencyData currency, ShareAccountTransactionData... transactions) {
        return new ShareAccountData(id, "SHARE-" + id, null, null, null, null, null, PRODUCT_ID, "Shares", null, null, currency, null,
                List.of(), List.of(transactions), null, null, null, null, false);
    }

    private static ShareAccountTransactionData purchase(LocalDate date, long shares) {
        return transaction(date, shares, PurchasedSharesStatusType.PURCHASED);
    }

    private static ShareAccountTransactionData redemption(LocalDate date, long shares) {
        return transaction(date, shares, PurchasedSharesStatusType.REDEEMED);
    }

    private static ShareAccountTransactionData transaction(LocalDate date, long shares, PurchasedSharesStatusType type) {
        PurchasedSharesStatusType status = PurchasedSharesStatusType.APPROVED;
        return new ShareAccountTransactionData(1L, 1L, date, shares, BigDecimal.ONE,
                new EnumOptionData(status.getValue().longValue(), status.getCode(), status.name()),
                new EnumOptionData(type.getValue().longValue(), type.getCode(), type.name()), BigDecimal.valueOf(shares), BigDecimal.ZERO,
                BigDecimal.valueOf(shares), null);
    }
}
