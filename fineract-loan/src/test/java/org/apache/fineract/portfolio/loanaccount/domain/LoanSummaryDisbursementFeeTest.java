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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Set;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

class LoanSummaryDisbursementFeeTest {

    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(19, RoundingMode.HALF_EVEN));
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
    }

    // fees of any other charge time are counted from the installments, so counting them here would count them twice
    @ParameterizedTest
    @CsvSource({ "DISBURSEMENT, 10", "TRANCHE_DISBURSEMENT, 10", "SPECIFIED_DUE_DATE, 0", "INSTALMENT_FEE, 0" })
    void onlyFeesDueAtDisbursementAreCountedAsRepaidAtDisbursement(final ChargeTimeType chargeTime, final BigDecimal expected) {
        final MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);
        final LoanCharge charge = Mockito.mock(LoanCharge.class, Mockito.CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(charge, "chargeTime", chargeTime.getValue());
        Mockito.doReturn(Money.of(currency, BigDecimal.TEN)).when(charge).getAmountPaid(currency);

        final Money repaid = LoanSummary.create(BigDecimal.ZERO).calculateTotalChargesRepaidAtDisbursement(Set.of(charge), currency);

        assertThat(repaid.getAmount()).isEqualByComparingTo(expected);
    }
}
