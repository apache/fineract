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

import static org.apache.fineract.portfolio.savings.DepositsApiConstants.RECURRING_DEPOSIT_ACCOUNT_RESOURCE_NAME;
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
import org.apache.fineract.portfolio.savings.domain.DepositAccountInterestRateChart;
import org.apache.fineract.portfolio.savings.domain.DepositAccountTermAndPreClosure;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;

/**
 * Checks a recurring deposit account after it has been created or its application modified from a request, so that
 * rules spanning the deposit term, the lock-in period, the expected first deposit date and the interest rate are
 * checked against the resulting values.
 */
public final class RecurringDepositAccountValidator {

    private RecurringDepositAccountValidator() {}

    /**
     * Checks a new recurring deposit account and throws {@link PlatformApiDataValidationException} listing every term
     * rule it breaks.
     */
    public static void validateRecurringDepositAccount(final RecurringDepositAccount account) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(RECURRING_DEPOSIT_ACCOUNT_RESOURCE_NAME);
        validateRecurringDepositDomainRules(account, baseDataValidator);
        account.validateInterestPostingAndCompoundingPeriodTypes(baseDataValidator);
        throwExceptionIfValidationErrorsExist(dataValidationErrors);
    }

    /**
     * Adds an error to {@code baseDataValidator} for each deposit term, lock-in or first deposit date rule the account
     * breaks.
     */
    public static void validateRecurringDepositDomainRules(final RecurringDepositAccount account,
            final DataValidatorBuilder baseDataValidator) {
        final DepositAccountTermAndPreClosure termAndPreClosure = account.accountTermAndPreClosure();
        final DepositTermDetail termDetail = termAndPreClosure.depositTermDetail();

        if (termDetail.isMinDepositTermGreaterThanMaxDepositTerm()) {
            baseDataValidator.reset().parameter(maxDepositTermParamName).value(termDetail.maxDepositTerm())
                    .failWithCodeNoParameterAddedToErrorCode("max.term.lessthan.min.term");
        }

        // deposit period should be within min and max deposit term
        final Integer depositPeriod = termAndPreClosure.depositPeriod();
        if (termDetail.maxDepositTerm() != null) {
            baseDataValidator.reset().parameter(depositPeriodParamName).value(depositPeriod).notNull();
        }
        if (depositPeriod != null) {
            if (!termDetail.isDepositBetweenMinAndMax(account.depositStartDate(), account.calculateMaturityDate())) {
                baseDataValidator.reset().parameter(depositPeriodParamName).value(depositPeriod)
                        .failWithCodeNoParameterAddedToErrorCode("deposit.period.not.between.min.and.max.deposit.term");
            } else if (termDetail.inMultiplesOfDepositTerm() != null
                    && !termDetail.isValidInMultiplesOfPeriod(depositPeriod, termAndPreClosure.depositPeriodFrequencyType())) {
                baseDataValidator.reset().parameter(depositPeriodParamName).value(depositPeriod)
                        .failWithCodeNoParameterAddedToErrorCode("deposit.period.not.multiple.of.term");
            }
            if (account.isLockedOnMaturityDate()) {
                baseDataValidator.reset().parameter(depositPeriodParamName).value(depositPeriod).failWithCode(
                        "deposit.period.must.be.greater.than.lock.in.period",
                        "Deposit period must be greater than account lock-in period.");
            }
        }

        if (account.firstDepositDateBeforeAccountSubmittedOrActivationDate()) {
            baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(
                    "expected.first.deposit.date.must.be.after.account.submitted.or.activation.date");
        }
    }

    /**
     * Checks that the account's interest rate chart, unless overridden, covers its submitted or activation date and
     * gives a rate for its deposit amount and period, or else that it has a nominal interest rate.
     */
    public static void validateApplicableInterestRate(final RecurringDepositAccount account) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(RECURRING_DEPOSIT_ACCOUNT_RESOURCE_NAME);
        final DepositAccountTermAndPreClosure termAndPreClosure = account.accountTermAndPreClosure();
        final DepositAccountInterestRateChart chart = account.chart();

        if (chart != null && !termAndPreClosure.isRateChartOverridden()) {
            final LocalDate chartEndDate = chart.getEndDate() == null ? DateUtils.getBusinessLocalDate() : chart.getEndDate();
            final LocalDateInterval chartInterval = LocalDateInterval.create(chart.getFromDate(), chartEndDate);
            if (!chartInterval.contains(account.accountSubmittedOrActivationDate())) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("no.valid.interest.rate.slab.available.for.date.range");
            }

            LocalDate maturityDate = account.calculateMaturityDate();
            if (maturityDate == null) {
                maturityDate = DateUtils.getBusinessLocalDate();
            }
            final BigDecimal applicableInterestRate = chart.getApplicableInterestRate(termAndPreClosure.depositAmount(),
                    account.depositStartDate(), maturityDate, account.getClient());
            if (applicableInterestRate.compareTo(BigDecimal.ZERO) == 0) {
                baseDataValidator.reset()
                        .failWithCodeNoParameterAddedToErrorCode("no.applicable.interest.rate.is.found.based.on.amount.and.deposit.period");
            }
        } else {
            final BigDecimal nominalAnnualInterestRate = account.getNominalAnnualInterestRate();
            if (nominalAnnualInterestRate == null || nominalAnnualInterestRate.compareTo(BigDecimal.ZERO) == 0) {
                baseDataValidator.reset().parameter(nominalAnnualInterestRateParamName).value(nominalAnnualInterestRate)
                        .failWithCodeNoParameterAddedToErrorCode("interest.chart.or.nominal.interest.rate.required");
            }
        }
        throwExceptionIfValidationErrorsExist(dataValidationErrors);
    }

    private static void throwExceptionIfValidationErrorsExist(final List<ApiParameterError> dataValidationErrors) {
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }
}
