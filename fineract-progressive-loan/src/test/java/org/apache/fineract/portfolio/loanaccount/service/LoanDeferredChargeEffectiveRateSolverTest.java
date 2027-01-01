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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoanDeferredChargeEffectiveRateSolverTest {

    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, java.time.LocalDate.of(2026, 1, 1))));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void solveMatchesWorkedExampleAnnualRate() {
        final List<BigDecimal> cashFlows = List.of(new BigDecimal("1725.48"), new BigDecimal("1725.48"), new BigDecimal("1725.48"),
                new BigDecimal("1725.48"), new BigDecimal("1725.48"), new BigDecimal("1725.51"));
        final List<BigDecimal> yearFractions = List.of(frac(1), frac(2), frac(3), frac(4), frac(5), frac(6));

        final BigDecimal rate = LoanDeferredChargeEffectiveRateSolver.solve(new BigDecimal("9700"), cashFlows, yearFractions);

        assertThat(rate).isCloseTo(new BigDecimal("0.25245"), org.assertj.core.data.Offset.offset(new BigDecimal("0.00001")));
        final BigDecimal npv = LoanDeferredChargeEffectiveRateSolver.npv(new BigDecimal("9700"), cashFlows, yearFractions, rate,
                MoneyHelper.getMathContext());
        assertThat(npv.abs()).isLessThan(new BigDecimal("0.0001"));
    }

    @Test
    void solveFailsWhenCarryingAmountIsNotPositive() {
        final GeneralPlatformDomainRuleException error = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> LoanDeferredChargeEffectiveRateSolver.solve(BigDecimal.ZERO, List.of(BigDecimal.TEN), List.of(BigDecimal.ONE)));
        assertThat(error.getGlobalisationMessageCode()).isEqualTo("error.msg.loan.effective.rate.carrying.amount.not.positive");
    }

    @Test
    void solveFallsBackToBisectionWhenNewtonCannotStartAndFailsWithoutARoot() {
        final GeneralPlatformDomainRuleException error = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> LoanDeferredChargeEffectiveRateSolver.solve(new BigDecimal("100"), List.of(BigDecimal.ZERO),
                        List.of(BigDecimal.ONE)));
        assertThat(error.getGlobalisationMessageCode()).isEqualTo("error.msg.loan.effective.rate.did.not.converge");
    }

    @Test
    void solveFailsWhenTheRateIsAboveTheStoredPrecision() {
        // 100 / 80 in one day is a yearly rate of about 1E+35.
        final BigDecimal oneDay = BigDecimal.ONE.divide(new BigDecimal("360"), MoneyHelper.getMathContext());

        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> LoanDeferredChargeEffectiveRateSolver.solve(new BigDecimal("80"), List.of(new BigDecimal("100")), List.of(oneDay)));
    }

    @Test
    void rateIsZeroWhenTheCashFlowsEqualTheCarryingAmount() {
        final BigDecimal rate = LoanDeferredChargeEffectiveRateSolver.solve(new BigDecimal("100"), List.of(new BigDecimal("100")),
                List.of(BigDecimal.ONE));

        assertThat(rate.abs()).isLessThan(new BigDecimal("0.0001"));
    }

    @Test
    void singlePaymentAfterOneYearSolvesTheKnownRate() {
        final BigDecimal rate = LoanDeferredChargeEffectiveRateSolver.solve(new BigDecimal("100"), List.of(new BigDecimal("110")),
                List.of(BigDecimal.ONE));

        assertThat(rate).isCloseTo(new BigDecimal("0.10"), org.assertj.core.data.Offset.offset(new BigDecimal("0.0001")));
    }

    private static BigDecimal frac(final int months) {
        return BigDecimal.valueOf(months).divide(BigDecimal.valueOf(12), new MathContext(19, RoundingMode.HALF_EVEN));
    }
}
