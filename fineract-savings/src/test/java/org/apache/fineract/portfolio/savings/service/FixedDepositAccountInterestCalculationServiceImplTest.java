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
package org.apache.fineract.portfolio.savings.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.apache.fineract.infrastructure.core.api.JsonQuery;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.savings.data.DepositAccountDataValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class FixedDepositAccountInterestCalculationServiceImplTest {

    private MockedStatic<MoneyHelper> moneyHelper;
    private FixedDepositAccountInterestCalculationServiceImpl underTest;

    @BeforeEach
    void setUp() {
        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.UP));
        underTest = new FixedDepositAccountInterestCalculationServiceImpl(new DepositAccountDataValidator(new FromJsonHelper(), null),
                new FromJsonHelper());
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
    }

    @Test
    void rejectsCompoundingPeriodOutsideTheAllowedValues() {
        final JsonQuery query = query(100, 5, 12, 3, 7);
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.calculateInterest(query));
        assertEquals("Validation errors exist.", exception.getMessage());
    }

    @Test
    void rejectsTenureThatIsNotAMultipleOfTheCompoundingPeriod() {
        final JsonQuery query = query(100, 5, 15, 3, 6);
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.calculateInterest(query));
        assertEquals("Validation errors exist.", exception.getMessage());
    }

    @Test
    void calculatesMaturityAmountForValidInput() {
        final BigDecimal maturityAmount = new BigDecimal(
                underTest.calculateInterest(query(10000, 5, 12, 3, 6)).get("maturityAmount").toString());
        assertEquals(new BigDecimal("10506.250000"), maturityAmount);
    }

    private static JsonQuery query(final int principalAmount, final int annualInterestRate, final int tenureInMonths,
            final int interestPostingPeriodInMonths, final int interestCompoundingPeriodInMonths) {
        final JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("principalAmount", principalAmount);
        jsonObject.addProperty("annualInterestRate", annualInterestRate);
        jsonObject.addProperty("tenureInMonths", tenureInMonths);
        jsonObject.addProperty("interestPostingPeriodInMonths", interestPostingPeriodInMonths);
        jsonObject.addProperty("interestCompoundingPeriodInMonths", interestCompoundingPeriodInMonths);
        final String json = jsonObject.toString();
        return new JsonQuery(json, JsonParser.parseString(json), new FromJsonHelper());
    }
}
