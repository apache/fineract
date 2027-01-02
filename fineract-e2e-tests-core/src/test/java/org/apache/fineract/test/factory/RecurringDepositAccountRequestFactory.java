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

import org.apache.fineract.client.models.PostRecurringDepositAccountsAccountIdRequest;
import org.apache.fineract.client.models.PostRecurringDepositAccountsRequest;

public final class RecurringDepositAccountRequestFactory {

    public static final String DATE_FORMAT = "dd MMMM yyyy";
    public static final String MONTH_DAY_FORMAT = "dd MMM";
    public static final String DEFAULT_LOCALE = "en";

    private RecurringDepositAccountRequestFactory() {}

    public static PostRecurringDepositAccountsRequest defaultRecurringDepositAccountRequest() {
        return new PostRecurringDepositAccountsRequest()//
                .depositAmount(RecurringDepositProductRequestFactory.DEFAULT_DEPOSIT_AMOUNT)//
                .mandatoryRecommendedDepositAmount(RecurringDepositProductRequestFactory.DEFAULT_DEPOSIT_AMOUNT)//
                .depositPeriodFrequencyId(RecurringDepositProductRequestFactory.DEFAULT_TERM_TYPE_ID)//
                .recurringFrequency(RecurringDepositProductRequestFactory.DEFAULT_RECURRING_FREQUENCY)//
                .recurringFrequencyType(RecurringDepositProductRequestFactory.DEFAULT_TERM_TYPE_ID)//
                .isCalendarInherited(false)//
                .interestCompoundingPeriodType(RecurringDepositProductRequestFactory.DEFAULT_INTEREST_COMPOUNDING_PERIOD_TYPE)//
                .interestPostingPeriodType(RecurringDepositProductRequestFactory.DEFAULT_INTEREST_POSTING_PERIOD_TYPE)//
                .interestCalculationType(RecurringDepositProductRequestFactory.DEFAULT_INTEREST_CALCULATION_TYPE)//
                .interestCalculationDaysInYearType(RecurringDepositProductRequestFactory.DEFAULT_INTEREST_CALCULATION_DAYS_IN_YEAR_TYPE)//
                .monthDayFormat(MONTH_DAY_FORMAT)//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE);//
    }

    public static PostRecurringDepositAccountsAccountIdRequest defaultCommandRequest() {
        return new PostRecurringDepositAccountsAccountIdRequest()//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE);//
    }
}
