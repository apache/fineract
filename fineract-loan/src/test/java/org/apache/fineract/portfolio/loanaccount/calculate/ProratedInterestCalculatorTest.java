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
package org.apache.fineract.portfolio.loanaccount.calculate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ProratedInterestCalculatorTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, 0);
    private static final MathContext MATH_CONTEXT = new MathContext(19, RoundingMode.HALF_EVEN);
    private static final MockedStatic<MoneyHelper> MONEY_HELPER = mockStatic(MoneyHelper.class);

    @BeforeAll
    static void setUp() {
        MONEY_HELPER.when(MoneyHelper::getMathContext).thenReturn(MATH_CONTEXT);
    }

    @AfterAll
    static void tearDown() {
        MONEY_HELPER.close();
    }

    @Test
    void shouldCalculateProratedInterestForElapsedPeriod() {
        final Money result = ProratedInterestCalculator.calculate(Money.of(USD, new BigDecimal("300.00")), LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 16), Money.zero(USD));

        assertTrue(Money.of(USD, new BigDecimal("150.00")).isEqualTo(result));
    }

    @Test
    void shouldMultiplyBeforeDividingToPreserveHalfEvenRounding() {
        final LocalDate fromDate = LocalDate.of(2026, 2, 1);
        final LocalDate dueDate = LocalDate.of(2026, 3, 1);
        final LocalDate midDate = LocalDate.of(2026, 2, 15);

        // 10.21 * 14 / 28 = 5.105 -> rounds to 5.10 under HALF_EVEN
        final Money evenResult = ProratedInterestCalculator.calculate(Money.of(USD, new BigDecimal("10.21")), fromDate, dueDate, midDate,
                Money.zero(USD));
        assertTrue(Money.of(USD, new BigDecimal("5.10")).isEqualTo(evenResult));

        // 10.23 * 14 / 28 = 5.115 -> rounds to 5.12 under HALF_EVEN
        final Money oddResult = ProratedInterestCalculator.calculate(Money.of(USD, new BigDecimal("10.23")), fromDate, dueDate, midDate,
                Money.zero(USD));
        assertTrue(Money.of(USD, new BigDecimal("5.12")).isEqualTo(oddResult));
    }

    @Test
    void shouldReturnSettledInterestWhenItExceedsProratedInterest() {
        final Money result = ProratedInterestCalculator.calculate(Money.of(USD, new BigDecimal("300.00")), LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 11), Money.of(USD, new BigDecimal("120.00")));

        assertTrue(Money.of(USD, new BigDecimal("120.00")).isEqualTo(result));
    }

    @Test
    void shouldReturnNonPositiveInterestWithoutProrating() {
        final Money interestCharged = Money.of(USD, new BigDecimal("-10.00"));

        final Money result = ProratedInterestCalculator.calculate(interestCharged, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 1), Money.zero(USD));

        assertEquals(interestCharged, result);
    }

    @Test
    void shouldReturnFullInterestAtEndOfInstallmentPeriod() {
        final Money result = ProratedInterestCalculator.calculate(Money.of(USD, new BigDecimal("300.00")), LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 31), Money.zero(USD));

        assertTrue(Money.of(USD, new BigDecimal("300.00")).isEqualTo(result));
    }
}
