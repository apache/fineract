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
package org.apache.fineract.test.factory;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.apache.fineract.client.models.PostRecurringDepositProductsChartSlabs;
import org.apache.fineract.client.models.PostRecurringDepositProductsCharts;
import org.apache.fineract.client.models.PostRecurringDepositProductsRequest;
import org.apache.fineract.test.data.AccountingRule;

public final class RecurringDepositProductRequestFactory {

    public static final String DEFAULT_RECURRING_DEPOSIT_PRODUCT_NAME = "RDEUR";
    public static final String DEFAULT_RECURRING_DEPOSIT_PRODUCT_DESCRIPTION = "EUR recurring deposit product";
    public static final String DEFAULT_CURRENCY_CODE = "EUR";
    public static final String DATE_FORMAT = "dd MMMM yyyy";
    public static final String LOCALE_EN = "en";
    public static final Integer DEFAULT_DIGITS_AFTER_DECIMAL = 2;
    public static final Integer DEFAULT_IN_MULTIPLES_OF = 0;
    // Annual, so that the interest of a short deposit is posted once, at maturity
    public static final Integer DEFAULT_INTEREST_COMPOUNDING_PERIOD_TYPE = 7;
    public static final Integer DEFAULT_INTEREST_POSTING_PERIOD_TYPE = 7;
    public static final Integer DEFAULT_INTEREST_CALCULATION_TYPE = 1;
    public static final Integer DEFAULT_INTEREST_CALCULATION_DAYS_IN_YEAR_TYPE = 360;
    public static final Integer DEFAULT_TERM_TYPE_ID = 2;
    public static final Integer DEFAULT_MIN_DEPOSIT_TERM = 1;
    public static final Integer DEFAULT_MAX_DEPOSIT_TERM = 120;
    public static final Integer DEFAULT_RECURRING_FREQUENCY = 1;
    public static final BigDecimal DEFAULT_DEPOSIT_AMOUNT = new BigDecimal("100");
    public static final Double DEFAULT_ANNUAL_INTEREST_RATE = 12.0;
    public static final String DEFAULT_CHART_FROM_DATE = "1 January 2022";

    private RecurringDepositProductRequestFactory() {}

    public static PostRecurringDepositProductsRequest defaultRecurringDepositProductRequest() {
        String uniqueId = UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase(Locale.ROOT);

        return new PostRecurringDepositProductsRequest()//
                .name(DEFAULT_RECURRING_DEPOSIT_PRODUCT_NAME + "-" + uniqueId)//
                .shortName(uniqueId)//
                .description(DEFAULT_RECURRING_DEPOSIT_PRODUCT_DESCRIPTION)//
                .currencyCode(DEFAULT_CURRENCY_CODE)//
                .digitsAfterDecimal(DEFAULT_DIGITS_AFTER_DECIMAL)//
                .inMultiplesOf(DEFAULT_IN_MULTIPLES_OF)//
                .depositAmount(DEFAULT_DEPOSIT_AMOUNT)//
                .interestCompoundingPeriodType(DEFAULT_INTEREST_COMPOUNDING_PERIOD_TYPE)//
                .interestPostingPeriodType(DEFAULT_INTEREST_POSTING_PERIOD_TYPE)//
                .interestCalculationType(DEFAULT_INTEREST_CALCULATION_TYPE)//
                .interestCalculationDaysInYearType(DEFAULT_INTEREST_CALCULATION_DAYS_IN_YEAR_TYPE)//
                .minDepositTerm(DEFAULT_MIN_DEPOSIT_TERM)//
                .minDepositTermTypeId(DEFAULT_TERM_TYPE_ID)//
                .maxDepositTerm(DEFAULT_MAX_DEPOSIT_TERM)//
                .maxDepositTermTypeId(DEFAULT_TERM_TYPE_ID)//
                .recurringFrequency(DEFAULT_RECURRING_FREQUENCY)//
                .recurringFrequencyType(DEFAULT_TERM_TYPE_ID)//
                .isMandatoryDeposit(false)//
                .accountingRule(AccountingRule.NONE.value)//
                .charts(Set.of(defaultChart()))//
                .dateFormat(DATE_FORMAT)//
                .locale(LOCALE_EN);//
    }

    // A recurring deposit product is only valid with an interest rate chart, so one open ended slab is added
    private static PostRecurringDepositProductsCharts defaultChart() {
        PostRecurringDepositProductsChartSlabs slab = new PostRecurringDepositProductsChartSlabs()//
                .description("All terms")//
                .periodType(DEFAULT_TERM_TYPE_ID)//
                .fromPeriod(1)//
                .annualInterestRate(DEFAULT_ANNUAL_INTEREST_RATE)//
                .locale(LOCALE_EN);

        return new PostRecurringDepositProductsCharts()//
                .fromDate(DEFAULT_CHART_FROM_DATE)//
                .chartSlabs(Set.of(slab))//
                .dateFormat(DATE_FORMAT)//
                .locale(LOCALE_EN);
    }
}
