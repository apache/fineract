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
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

public class LoanChargeTest {

    private MockedStatic<MoneyHelper> moneyHelperMock;

    @BeforeEach
    public void setUp() {
        moneyHelperMock = Mockito.mockStatic(MoneyHelper.class);
        moneyHelperMock.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_UP);
        moneyHelperMock.when(MoneyHelper::getMathContext).thenReturn(new MathContext(19, RoundingMode.HALF_UP));
    }

    @AfterEach
    public void tearDown() {
        moneyHelperMock.close();
    }

    @Test
    public void testMinimumAndMaximumCapRoundsCappedValuesToLoanCurrencyScale() {
        final MonetaryCurrency usd = new MonetaryCurrency("USD", 2, null);
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(usd);

        final LoanCharge charge = new LoanCharge();
        charge.update(loan);
        ReflectionTestUtils.setField(charge, "minCap", new BigDecimal("10.555000"));
        ReflectionTestUtils.setField(charge, "maxCap", new BigDecimal("25.999000"));

        // Below minCap -> clamped to minCap and rounded to 2 decimal places
        assertEquals(new BigDecimal("10.56"), charge.minimumAndMaximumCap(new BigDecimal("2.00")));
        // Above maxCap -> clamped to maxCap and rounded to 2 decimal places
        assertEquals(new BigDecimal("26.00"), charge.minimumAndMaximumCap(new BigDecimal("100.00")));
        // Within [minCap, maxCap] -> rounded to 2 decimal places
        assertEquals(new BigDecimal("15.68"), charge.minimumAndMaximumCap(new BigDecimal("15.6789")));
    }

    @Test
    public void testMinimumAndMaximumCapRoundsCappedValuesForZeroDecimalCurrency() {
        final MonetaryCurrency jpy = new MonetaryCurrency("JPY", 0, null);
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(jpy);

        final LoanCharge charge = new LoanCharge();
        charge.update(loan);
        ReflectionTestUtils.setField(charge, "minCap", new BigDecimal("10.500000"));
        ReflectionTestUtils.setField(charge, "maxCap", new BigDecimal("99.600000"));

        assertEquals(new BigDecimal("11"), charge.minimumAndMaximumCap(new BigDecimal("5.00")));
        assertEquals(new BigDecimal("100"), charge.minimumAndMaximumCap(new BigDecimal("150.00")));
    }

    @Test
    public void testMinimumAndMaximumCapWithoutLoanReturnsUnroundedCap() {
        final LoanCharge charge = new LoanCharge();
        ReflectionTestUtils.setField(charge, "minCap", new BigDecimal("10.555000"));
        ReflectionTestUtils.setField(charge, "maxCap", new BigDecimal("25.999000"));

        assertEquals(new BigDecimal("10.555000"), charge.minimumAndMaximumCap(new BigDecimal("2.00")));
        assertEquals(new BigDecimal("25.999000"), charge.minimumAndMaximumCap(new BigDecimal("100.00")));
    }
}
