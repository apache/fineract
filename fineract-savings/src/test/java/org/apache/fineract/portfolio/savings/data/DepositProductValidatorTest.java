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
package org.apache.fineract.portfolio.savings.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.interestratechart.domain.InterestRateChart;
import org.apache.fineract.portfolio.interestratechart.domain.InterestRateChartFields;
import org.apache.fineract.portfolio.savings.SavingsCompoundingInterestPeriodType;
import org.apache.fineract.portfolio.savings.SavingsPostingInterestPeriodType;
import org.apache.fineract.portfolio.savings.domain.DepositProductTermAndPreClosure;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;
import org.apache.fineract.portfolio.savings.domain.FixedDepositProduct;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositProduct;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class DepositProductValidatorTest {

    @Test
    void productWithNominalRateAndValidTermsPasses() {
        FixedDepositProduct product = fixedDepositProduct(false, null, new BigDecimal("6.5"));

        assertDoesNotThrow(() -> DepositProductValidator.validateFixedDepositProduct(product));
    }

    @Test
    void productWithChartsAndNoNominalRatePasses() {
        FixedDepositProduct product = fixedDepositProduct(false, Set.of(chart(false)), null);

        assertDoesNotThrow(() -> DepositProductValidator.validateFixedDepositProduct(product));
    }

    @Test
    void minTermGreaterThanMaxTermIsRejected() {
        FixedDepositProduct product = fixedDepositProduct(true, null, BigDecimal.TEN);

        List<ApiParameterError> errors = errors(() -> DepositProductValidator.validateFixedDepositProduct(product));

        assertEquals(1, errors.size());
        assertEquals("maxDepositTerm", errors.get(0).getParameterName());
        assertEquals("validation.msg.fixeddepositproduct.max.term.lessthan.min.term", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void zeroNominalRateWithoutChartsIsRejected() {
        FixedDepositProduct product = fixedDepositProduct(false, null, BigDecimal.ZERO);

        List<ApiParameterError> errors = errors(() -> DepositProductValidator.validateFixedDepositProduct(product));

        assertEquals(1, errors.size());
        assertEquals("nominalAnnualInterestRate", errors.get(0).getParameterName());
        assertEquals("validation.msg.fixeddepositproduct.interest.chart.or.nominal.interest.rate.required",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void overlappingChartsAreRejected() {
        Set<InterestRateChart> charts = new LinkedHashSet<>(List.of(chart(true), chart(true)));
        FixedDepositProduct product = fixedDepositProduct(false, charts, null);

        List<ApiParameterError> errors = errors(() -> DepositProductValidator.validateFixedDepositProduct(product));

        // each chart is reported against the other one, as before
        assertEquals(2, errors.size());
        assertEquals("validation.msg.fixeddepositproduct.chart.overlapping.from.and.end.dates",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void allRuleViolationsAreReportedTogether() {
        FixedDepositProduct product = fixedDepositProduct(true, null, null);
        when(product.interestCompoundingPeriodType()).thenReturn(SavingsCompoundingInterestPeriodType.ANNUAL);

        List<ApiParameterError> errors = errors(() -> DepositProductValidator.validateFixedDepositProduct(product));

        assertEquals(3, errors.size());
        assertEquals("validation.msg.fixeddepositproduct.posting.period.type.is.less.than.compound.period.type",
                errors.get(2).getUserMessageGlobalisationCode());
    }

    @Test
    void recurringDepositProductErrorsUseItsResourceName() {
        RecurringDepositProduct product = mock(RecurringDepositProduct.class);
        stub(product, true, null, BigDecimal.ONE);

        List<ApiParameterError> errors = errors(() -> DepositProductValidator.validateRecurringDepositProduct(product));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositproduct.max.term.lessthan.min.term", errors.get(0).getUserMessageGlobalisationCode());
    }

    private static FixedDepositProduct fixedDepositProduct(boolean minTermGreaterThanMax, Set<InterestRateChart> charts,
            BigDecimal nominalAnnualInterestRate) {
        FixedDepositProduct product = mock(FixedDepositProduct.class);
        stub(product, minTermGreaterThanMax, charts, nominalAnnualInterestRate);
        return product;
    }

    private static void stub(FixedDepositProduct product, boolean minTermGreaterThanMax, Set<InterestRateChart> charts,
            BigDecimal nominalAnnualInterestRate) {
        DepositTermDetail termDetail = mock(DepositTermDetail.class);
        when(termDetail.isMinDepositTermGreaterThanMaxDepositTerm()).thenReturn(minTermGreaterThanMax);
        when(termDetail.maxDepositTerm()).thenReturn(3);
        DepositProductTermAndPreClosure termAndPreClosure = mock(DepositProductTermAndPreClosure.class);
        when(termAndPreClosure.depositTermDetail()).thenReturn(termDetail);

        when(product.depositProductTermAndPreClosure()).thenReturn(termAndPreClosure);
        when(product.hasInterestRateCharts()).thenReturn(charts != null);
        when(product.setOfCharts()).thenReturn(charts);
        when(product.nominalAnnualInterestRate()).thenReturn(nominalAnnualInterestRate);
        when(product.interestPostingPeriodType()).thenReturn(SavingsPostingInterestPeriodType.MONTHLY);
        when(product.interestCompoundingPeriodType()).thenReturn(SavingsCompoundingInterestPeriodType.DAILY);
    }

    private static InterestRateChart chart(boolean overlapsOthers) {
        InterestRateChartFields fields = mock(InterestRateChartFields.class);
        when(fields.isOverlapping(any())).thenReturn(overlapsOthers);
        InterestRateChart chart = mock(InterestRateChart.class);
        when(chart.chartFields()).thenReturn(fields);
        when(chart.getFromDate()).thenReturn(LocalDate.of(2026, 1, 1));
        return chart;
    }

    private static List<ApiParameterError> errors(Executable validation) {
        return assertThrows(PlatformApiDataValidationException.class, validation).getErrors();
    }
}
