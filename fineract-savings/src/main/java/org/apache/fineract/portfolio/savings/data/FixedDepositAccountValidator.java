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

import static org.apache.fineract.portfolio.savings.DepositsApiConstants.FIXED_DEPOSIT_ACCOUNT_RESOURCE_NAME;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.depositPeriodParamName;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.maxDepositTermParamName;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.nominalAnnualInterestRateParamName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.domain.LocalDateInterval;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.savings.SavingsPeriodFrequencyType;
import org.apache.fineract.portfolio.savings.domain.DepositAccountInterestRateChart;
import org.apache.fineract.portfolio.savings.domain.DepositAccountTermAndPreClosure;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccount;

/**
 * Checks a fixed deposit account after it has been created or its application modified from a request, so that rules
 * spanning the deposit term, the interest rate chart and the nominal interest rate are checked against the resulting
 * values.
 */
public final class FixedDepositAccountValidator {

    private FixedDepositAccountValidator() {}

    /**
     * Checks a new fixed deposit account and throws {@link PlatformApiDataValidationException} listing every rule it
     * breaks.
     */
    public static void validateFixedDepositAccount(final FixedDepositAccount account) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(FIXED_DEPOSIT_ACCOUNT_RESOURCE_NAME);
        validateFixedDepositDomainRules(account, baseDataValidator);
        account.validateInterestPostingAndCompoundingPeriodTypes(baseDataValidator);
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }

    /**
     * Adds an error to {@code baseDataValidator} for each deposit term or interest rate rule the account breaks.
     */
    public static void validateFixedDepositDomainRules(final FixedDepositAccount account, final DataValidatorBuilder baseDataValidator) {
        final DepositAccountTermAndPreClosure termAndPreClosure = account.accountTermAndPreClosure();
        final DepositTermDetail termDetail = termAndPreClosure.depositTermDetail();
        final LocalDate depositStartDate = account.depositStartDate();
        final LocalDate maturityDate = account.calculateMaturityDate();

        if (termDetail.isMinDepositTermGreaterThanMaxDepositTerm()) {
            baseDataValidator.reset().parameter(maxDepositTermParamName).value(termDetail.maxDepositTerm())
                    .failWithCodeNoParameterAddedToErrorCode("max.term.lessthan.min.term");
        }

        // deposit period should be within min and max deposit term
        final Integer depositPeriod = termAndPreClosure.depositPeriod();
        final SavingsPeriodFrequencyType depositPeriodFrequencyType = termAndPreClosure.depositPeriodFrequencyType();
        if (!termDetail.isDepositBetweenMinAndMax(depositStartDate, maturityDate)) {
            baseDataValidator.reset().parameter(depositPeriodParamName).value(depositPeriod)
                    .failWithCodeNoParameterAddedToErrorCode("deposit.period.not.between.min.and.max.deposit.term");
        } else if (termDetail.inMultiplesOfDepositTerm() != null
                && !termDetail.isValidInMultiplesOfPeriod(depositPeriod, depositPeriodFrequencyType)) {
            baseDataValidator.reset().parameter(depositPeriodParamName).value(depositPeriod)
                    .failWithCodeNoParameterAddedToErrorCode("deposit.period.not.multiple.of.term");
        }

        final DepositAccountInterestRateChart chart = account.chart();
        if (chart != null && !termAndPreClosure.isRateChartOverridden()) {
            final LocalDate chartEndDate = chart.getEndDate() == null ? DateUtils.getBusinessLocalDate() : chart.getEndDate();
            final LocalDateInterval chartInterval = LocalDateInterval.create(chart.getFromDate(), chartEndDate);
            if (!chartInterval.contains(account.accountSubmittedOrActivationDate())) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("no.valid.interest.rate.slab.available");
            }

            final BigDecimal applicableInterestRate = chart.getApplicableInterestRate(termAndPreClosure.depositAmount(), depositStartDate,
                    maturityDate, account.getClient());
            if (applicableInterestRate.compareTo(BigDecimal.ZERO) == 0) {
                baseDataValidator.reset()
                        .failWithCodeNoParameterAddedToErrorCode("no.applicable.interest.rate.is.found.based.on.amount.and.deposit.period");
            }
        } else {
            final BigDecimal nominalAnnualInterestRate = account.getNominalAnnualInterestRate();
            if (nominalAnnualInterestRate == null || nominalAnnualInterestRate.compareTo(BigDecimal.ZERO) == 0) {
                baseDataValidator.reset().parameter(nominalAnnualInterestRateParamName).value(nominalAnnualInterestRate)
                        .failWithCodeNoParameterAddedToErrorCode("valid.interest.chart.or.nominal.interest.rate.required");
            }
        }
    }
}
