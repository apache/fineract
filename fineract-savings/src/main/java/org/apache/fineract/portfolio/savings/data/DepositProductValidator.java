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

import static org.apache.fineract.portfolio.savings.DepositsApiConstants.FIXED_DEPOSIT_PRODUCT_RESOURCE_NAME;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.RECURRING_DEPOSIT_PRODUCT_RESOURCE_NAME;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.maxDepositTermParamName;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.nominalAnnualInterestRateParamName;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.interestratechart.data.InterestRateChartValidator;
import org.apache.fineract.portfolio.interestratechart.domain.InterestRateChart;
import org.apache.fineract.portfolio.savings.SavingsCompoundingInterestPeriodType;
import org.apache.fineract.portfolio.savings.SavingsPostingInterestPeriodType;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;
import org.apache.fineract.portfolio.savings.domain.FixedDepositProduct;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositProduct;

/**
 * Checks a fixed deposit product or recurring deposit product after it has been created or updated from a request, so
 * that rules spanning several fields are checked against the resulting values.
 */
public final class DepositProductValidator {

    private static final List<SavingsCompoundingInterestPeriodType> UP_TO_MONTHLY = List.of(SavingsCompoundingInterestPeriodType.DAILY,
            SavingsCompoundingInterestPeriodType.MONTHLY);
    private static final List<SavingsCompoundingInterestPeriodType> UP_TO_QUARTERLY = List.of(SavingsCompoundingInterestPeriodType.DAILY,
            SavingsCompoundingInterestPeriodType.MONTHLY, SavingsCompoundingInterestPeriodType.QUATERLY);
    private static final List<SavingsCompoundingInterestPeriodType> UP_TO_BIANNUAL = List.of(SavingsCompoundingInterestPeriodType.DAILY,
            SavingsCompoundingInterestPeriodType.MONTHLY, SavingsCompoundingInterestPeriodType.QUATERLY,
            SavingsCompoundingInterestPeriodType.BI_ANNUAL);
    private static final List<SavingsCompoundingInterestPeriodType> UP_TO_ANNUAL = List.of(SavingsCompoundingInterestPeriodType.DAILY,
            SavingsCompoundingInterestPeriodType.MONTHLY, SavingsCompoundingInterestPeriodType.QUATERLY,
            SavingsCompoundingInterestPeriodType.BI_ANNUAL, SavingsCompoundingInterestPeriodType.ANNUAL);

    /** Compounding period types allowed for each interest posting period type. */
    private static final Map<SavingsPostingInterestPeriodType, List<SavingsCompoundingInterestPeriodType>> ALLOWED_COMPOUNDING = Map.of(
            SavingsPostingInterestPeriodType.MONTHLY, UP_TO_MONTHLY, //
            SavingsPostingInterestPeriodType.QUATERLY, UP_TO_QUARTERLY, //
            SavingsPostingInterestPeriodType.BIANNUAL, UP_TO_BIANNUAL, //
            SavingsPostingInterestPeriodType.ANNUAL, UP_TO_ANNUAL, //
            SavingsPostingInterestPeriodType.ANNIVERSARY_MONTHLY, UP_TO_MONTHLY, //
            SavingsPostingInterestPeriodType.ANNIVERSARY_QUARTERLY, UP_TO_QUARTERLY, //
            SavingsPostingInterestPeriodType.ANNIVERSARY_BIANNUAL, UP_TO_BIANNUAL, //
            SavingsPostingInterestPeriodType.ANNIVERSARY_ANNUAL, UP_TO_ANNUAL);

    private DepositProductValidator() {}

    public static void validateFixedDepositProduct(final FixedDepositProduct product) {
        validate(product, FIXED_DEPOSIT_PRODUCT_RESOURCE_NAME);
    }

    public static void validateRecurringDepositProduct(final RecurringDepositProduct product) {
        validate(product, RECURRING_DEPOSIT_PRODUCT_RESOURCE_NAME);
    }

    private static void validate(final FixedDepositProduct product, final String resourceName) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource(resourceName);

        validateDepositTerm(product.depositProductTermAndPreClosure().depositTermDetail(), baseDataValidator);
        validateChartsOrNominalInterestRate(product, baseDataValidator);
        validateInterestPostingAndCompoundingPeriodTypes(product.interestPostingPeriodType(), product.interestCompoundingPeriodType(),
                baseDataValidator);

        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }

    static void validateDepositTerm(final DepositTermDetail termDetail, final DataValidatorBuilder baseDataValidator) {
        if (termDetail.isMinDepositTermGreaterThanMaxDepositTerm()) {
            baseDataValidator.reset().parameter(maxDepositTermParamName).value(termDetail.maxDepositTerm())
                    .failWithCodeNoParameterAddedToErrorCode("max.term.lessthan.min.term");
        }
    }

    static void validateChartsOrNominalInterestRate(final FixedDepositProduct product, final DataValidatorBuilder baseDataValidator) {
        if (product.hasInterestRateCharts()) {
            final Set<InterestRateChart> charts = product.setOfCharts();
            for (InterestRateChart chart : charts) {
                InterestRateChartValidator.validateNoOverlapWithOtherCharts(chart, charts, baseDataValidator);
            }
            return;
        }
        final BigDecimal nominalAnnualInterestRate = product.nominalAnnualInterestRate();
        if (nominalAnnualInterestRate == null || nominalAnnualInterestRate.compareTo(BigDecimal.ZERO) == 0) {
            baseDataValidator.reset().parameter(nominalAnnualInterestRateParamName).value(nominalAnnualInterestRate)
                    .failWithCodeNoParameterAddedToErrorCode("interest.chart.or.nominal.interest.rate.required");
        }
    }

    static void validateInterestPostingAndCompoundingPeriodTypes(final SavingsPostingInterestPeriodType postingPeriodType,
            final SavingsCompoundingInterestPeriodType compoundingPeriodType, final DataValidatorBuilder baseDataValidator) {
        final List<SavingsCompoundingInterestPeriodType> allowed = ALLOWED_COMPOUNDING.get(postingPeriodType);
        if (allowed == null || !allowed.contains(compoundingPeriodType)) {
            baseDataValidator.failWithCodeNoParameterAddedToErrorCode("posting.period.type.is.less.than.compound.period.type",
                    postingPeriodType.name(), compoundingPeriodType.name());
        }
    }
}
