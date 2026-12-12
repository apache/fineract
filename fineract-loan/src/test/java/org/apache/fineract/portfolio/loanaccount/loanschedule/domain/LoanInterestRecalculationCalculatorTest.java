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
package org.apache.fineract.portfolio.loanaccount.loanschedule.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInterestRecalculationDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;
import org.apache.fineract.portfolio.loanproduct.domain.InterestRecalculationCompoundingMethod;
import org.junit.jupiter.api.Test;

class LoanInterestRecalculationCalculatorTest {

    @Test
    void shouldReturnTrueForPositiveNominalInterestRate() {
        assertTrue(LoanInterestRecalculationCalculator.isInterestBearing(BigDecimal.valueOf(12.5), false, List.of()));
    }

    @Test
    void shouldReturnFalseForZeroAndNegativeNominalInterestRatesWithoutVariations() {
        assertFalse(LoanInterestRecalculationCalculator.isInterestBearing(BigDecimal.ZERO, false, List.of()));
        assertFalse(LoanInterestRecalculationCalculator.isInterestBearing(BigDecimal.valueOf(-1), false, List.of()));
    }

    @Test
    void shouldReturnTrueForProgressiveLoanWithPositiveInterestRateVariation() {
        LoanTermVariations variation = mock(LoanTermVariations.class);
        when(variation.getTermType()).thenReturn(LoanTermVariationType.INTEREST_RATE_FROM_INSTALLMENT);
        when(variation.getTermValue()).thenReturn(BigDecimal.valueOf(5));

        assertTrue(LoanInterestRecalculationCalculator.isInterestBearing(BigDecimal.ZERO, true, List.of(variation)));
        assertFalse(LoanInterestRecalculationCalculator.isInterestBearing(BigDecimal.ZERO, false, List.of(variation)));
    }

    @Test
    void shouldReturnFalseForProgressiveLoanWithZeroOrNonInterestRateVariation() {
        LoanTermVariations zeroRateVariation = mock(LoanTermVariations.class);
        when(zeroRateVariation.getTermType()).thenReturn(LoanTermVariationType.INTEREST_RATE_FROM_INSTALLMENT);
        when(zeroRateVariation.getTermValue()).thenReturn(BigDecimal.ZERO);

        LoanTermVariations emiVariation = mock(LoanTermVariations.class);
        when(emiVariation.getTermType()).thenReturn(LoanTermVariationType.EMI_AMOUNT);
        when(emiVariation.getTermValue()).thenReturn(BigDecimal.TEN);

        assertFalse(LoanInterestRecalculationCalculator.isInterestBearing(BigDecimal.ZERO, true, List.of(zeroRateVariation, emiVariation)));
    }

    @Test
    void shouldRequireBothInterestBearingAndRecalculationEnabled() {
        assertTrue(LoanInterestRecalculationCalculator.isInterestBearingAndInterestRecalculationEnabled(BigDecimal.TEN, false, List.of(),
                true));
        assertFalse(LoanInterestRecalculationCalculator.isInterestBearingAndInterestRecalculationEnabled(BigDecimal.TEN, false, List.of(),
                false));
        assertFalse(LoanInterestRecalculationCalculator.isInterestBearingAndInterestRecalculationEnabled(BigDecimal.ZERO, false, List.of(),
                true));
    }

    @Test
    void shouldReturnFalseWhenRecalculationDisabledForFeeCompoundingCheck() {
        LoanInterestRecalculationDetails details = mock(LoanInterestRecalculationDetails.class);

        assertFalse(LoanInterestRecalculationCalculator.isFeeCompoundingEnabledForInterestRecalculation(false, details));
        verifyNoInteractions(details);
    }

    @Test
    void shouldCheckFeeCompoundingMethodWhenRecalculationEnabled() {
        LoanInterestRecalculationDetails feeCompoundingDetails = mock(LoanInterestRecalculationDetails.class);
        when(feeCompoundingDetails.getInterestRecalculationCompoundingMethod()).thenReturn(InterestRecalculationCompoundingMethod.FEE);

        LoanInterestRecalculationDetails interestOnlyDetails = mock(LoanInterestRecalculationDetails.class);
        when(interestOnlyDetails.getInterestRecalculationCompoundingMethod()).thenReturn(InterestRecalculationCompoundingMethod.INTEREST);

        assertTrue(LoanInterestRecalculationCalculator.isFeeCompoundingEnabledForInterestRecalculation(true, feeCompoundingDetails));
        assertFalse(LoanInterestRecalculationCalculator.isFeeCompoundingEnabledForInterestRecalculation(true, interestOnlyDetails));
    }
}
