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
package org.apache.fineract.portfolio.loanaccount.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil.AmortizationAdjustment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EqualAmortizationUtilTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, null);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void fullTerm_onePerDayUntilWindowEnd() {
        final LocalDate windowEnd = LocalDate.of(2026, 7, 1);
        final BigDecimal amount = new BigDecimal("181.00");

        final Money afterOneDay = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd,
                START.plusDays(1), USD);
        assertEquals(new BigDecimal("1.00"), afterOneDay.getAmount());

        final Money afterNinety = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd,
                START.plusDays(90), USD);
        assertEquals(new BigDecimal("90.00"), afterNinety.getAmount());

        final Money atWindowEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd, windowEnd,
                USD);
        assertEquals(new BigDecimal("181.00"), atWindowEnd.getAmount());
    }

    @Test
    void numberOfDaysWindow_shorterThanMaturity() {
        final LocalDate windowEnd = START.plusDays(30);
        final BigDecimal amount = new BigDecimal("30.00");

        final Money afterTen = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd,
                START.plusDays(10), USD);
        assertEquals(new BigDecimal("10.00"), afterTen.getAmount());

        final Money atWindowEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd, windowEnd,
                USD);
        assertEquals(new BigDecimal("30.00"), atWindowEnd.getAmount());
    }

    @Test
    void waiverMidWindow_reducesUnrecognizedFromThatDate() {
        final LocalDate windowEnd = START.plusDays(100);
        final BigDecimal amount = new BigDecimal("100.00");
        final List<AmortizationAdjustment> waiver = List.of(adj(START.plusDays(40), "20.00"));

        final Money tillDay70 = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, waiver, windowEnd,
                START.plusDays(70), USD);
        assertEquals(new BigDecimal("60.00"), tillDay70.getAmount());
    }

    @Test
    void differentWindowEndFromOrigin_changesDailyRecognizable() {
        // Same origin + amount, different windowEnd → different recognizable(till) (recalculation from the start).
        final BigDecimal amount = new BigDecimal("180.00");
        final LocalDate till = START.plusDays(90);
        final LocalDate shortWindow = START.plusDays(180);
        final LocalDate longWindow = START.plusDays(360);

        final Money withShort = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), shortWindow, till, USD);
        final Money withLong = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), longWindow, till, USD);

        assertEquals(new BigDecimal("90.00"), withShort.getAmount());
        assertEquals(new BigDecimal("45.00"), withLong.getAmount());
    }

    @Test
    void maturityChange_rebasedRemaining_spreadsOverDaysLeft() {
        // After recognizing 90 of 180 over 180 days, maturity extends; caller rebases
        // amount=90, balanceDate=day 90, windowEnd=day 360 → remaining spreads over 270 days.
        final LocalDate changeDate = START.plusDays(90);
        final LocalDate newWindowEnd = START.plusDays(360);
        final BigDecimal remaining = new BigDecimal("90.00");

        final Money thirtyDaysAfterChange = EqualAmortizationUtil.calculateTotalAmortizationTillDate(remaining, changeDate, List.of(),
                newWindowEnd, changeDate.plusDays(30), USD);
        assertEquals(new BigDecimal("10.00"), thirtyDaysAfterChange.getAmount());

        final Money atNewWindowEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(remaining, changeDate, List.of(),
                newWindowEnd, newWindowEnd, USD);
        assertEquals(new BigDecimal("90.00"), atNewWindowEnd.getAmount());
    }

    @Test
    void currencyPrecision_roundsViaMoneyOf() {
        final LocalDate windowEnd = START.plusDays(3);
        final BigDecimal amount = new BigDecimal("1.00");

        final Money twoDays = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd,
                START.plusDays(2), USD);
        assertEquals(2, twoDays.getAmount().scale());
        assertEquals(new BigDecimal("0.67"), twoDays.getAmount());
    }

    @Test
    void tillDateAfterWindowEnd_clampedToWindowEnd() {
        final LocalDate windowEnd = START.plusDays(30);
        final BigDecimal amount = new BigDecimal("30.00");

        final Money atWindowEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd, windowEnd,
                USD);
        final Money pastWindowEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd,
                windowEnd.plusDays(10), USD);

        assertEquals(new BigDecimal("30.00"), atWindowEnd.getAmount());
        assertEquals(atWindowEnd.getAmount(), pastWindowEnd.getAmount());
    }

    @Test
    void balanceStartsOnWindowEnd_tillDateAfterWindowEnd_recognizesFullAmount() {
        final LocalDate windowEnd = START;
        final BigDecimal amount = new BigDecimal("25.00");

        final Money result = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(), windowEnd,
                windowEnd.plusDays(5), USD);
        assertEquals(new BigDecimal("25.00"), result.getAmount());
    }

    @Test
    void balanceDateAfterWindowEnd_ciStyleTillDateClampedToMaturity_recognizesFullAmount() {
        // Inverted window (e.g. specified due date after maturity). Callers may clamp tillDate to maturity
        // (= windowEnd) before balanceDate. Recognition must not depend on tillDate >= balanceDate.
        final LocalDate maturity = LocalDate.of(2026, 10, 14);
        final LocalDate balanceDate = LocalDate.of(2026, 10, 20);
        final BigDecimal amount = new BigDecimal("10.00");

        final Money beforeWindowEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, balanceDate, List.of(), maturity,
                maturity.minusDays(1), USD);
        assertEquals(new BigDecimal("0.00"), beforeWindowEnd.getAmount());

        final Money tillClampedToMaturity = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, balanceDate, List.of(),
                maturity, maturity, USD);
        assertEquals(new BigDecimal("10.00"), tillClampedToMaturity.getAmount());

        final Money onBalance = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, balanceDate, List.of(), maturity,
                balanceDate, USD);
        assertEquals(new BigDecimal("10.00"), onBalance.getAmount());

        final Money afterBalance = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, balanceDate, List.of(), maturity,
                balanceDate.plusMonths(1), USD);
        assertEquals(new BigDecimal("10.00"), afterBalance.getAmount());
    }

    @Test
    void waiverOnWindowEnd_netAmountFullyRecognized() {
        // Full window amortized, then waiver on the last day reduces the net recognizable total.
        final LocalDate windowEnd = START.plusDays(50);
        final BigDecimal amount = new BigDecimal("100.00");
        final List<AmortizationAdjustment> waiver = List.of(adj(windowEnd, "10.00"));

        final Money result = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, waiver, windowEnd,
                windowEnd.plusDays(3), USD);
        assertEquals(new BigDecimal("90.00"), result.getAmount());
    }

    @Test
    void adjustmentAfterWindowEnd_clampedToWindowEnd() {
        final LocalDate windowEnd = START.plusDays(30);
        final BigDecimal amount = new BigDecimal("30.00");

        final Money withLateWaiver = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START,
                List.of(adj(windowEnd.plusDays(10), "5.00")), windowEnd, windowEnd, USD);
        final Money withWaiverOnEnd = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START,
                List.of(adj(windowEnd, "5.00")), windowEnd, windowEnd, USD);

        assertEquals(new BigDecimal("25.00"), withLateWaiver.getAmount());
        assertEquals(withWaiverOnEnd.getAmount(), withLateWaiver.getAmount());
    }

    @Test
    void adjustmentBeforeBalanceDate_clampedToBalanceDate() {
        final LocalDate windowEnd = START.plusDays(30);
        final BigDecimal amount = new BigDecimal("30.00");

        final Money withEarlyWaiver = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START,
                List.of(adj(START.minusDays(5), "5.00")), windowEnd, windowEnd, USD);
        final Money withWaiverOnStart = EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, START, List.of(adj(START, "5.00")),
                windowEnd, windowEnd, USD);

        assertEquals(new BigDecimal("25.00"), withEarlyWaiver.getAmount());
        assertEquals(withWaiverOnStart.getAmount(), withEarlyWaiver.getAmount());
    }

    private static AmortizationAdjustment adj(final LocalDate date, final String amount) {
        return new AmortizationAdjustment(date, new BigDecimal(amount));
    }
}
