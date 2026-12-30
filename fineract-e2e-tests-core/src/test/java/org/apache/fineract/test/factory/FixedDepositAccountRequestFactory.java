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

import org.apache.fineract.client.models.PostFixedDepositAccountsAccountIdRequest;
import org.apache.fineract.client.models.PostFixedDepositAccountsRequest;

public final class FixedDepositAccountRequestFactory {

    public static final String DATE_FORMAT = "dd MMMM yyyy";
    public static final String MONTH_DAY_FORMAT = "dd MMM";
    public static final String DEFAULT_LOCALE = "en";
    public static final String DEFAULT_SUBMITTED_ON_DATE = "";
    public static final String DEFAULT_APPROVED_ON_DATE = "";
    public static final String DEFAULT_ACTIVATED_ON_DATE = "";
    public static final Integer DEFAULT_DEPOSIT_PERIOD = 12;
    public static final Long DEFAULT_DEPOSIT_PERIOD_FREQUENCY_ID = 2L;

    private FixedDepositAccountRequestFactory() {}

    public static PostFixedDepositAccountsRequest defaultFixedDepositAccountRequest() {
        return new PostFixedDepositAccountsRequest()//
                .submittedOnDate(DEFAULT_SUBMITTED_ON_DATE)//
                .depositAmount(FixedDepositProductRequestFactory.DEFAULT_DEPOSIT_AMOUNT)//
                .depositPeriod(DEFAULT_DEPOSIT_PERIOD)//
                .depositPeriodFrequencyId(DEFAULT_DEPOSIT_PERIOD_FREQUENCY_ID)//
                .interestCompoundingPeriodType(FixedDepositProductRequestFactory.DEFAULT_INTEREST_COMPOUNDING_PERIOD_TYPE)//
                .interestPostingPeriodType(FixedDepositProductRequestFactory.DEFAULT_INTEREST_POSTING_PERIOD_TYPE)//
                .interestCalculationType(FixedDepositProductRequestFactory.DEFAULT_INTEREST_CALCULATION_TYPE)//
                .interestCalculationDaysInYearType(FixedDepositProductRequestFactory.DEFAULT_INTEREST_CALCULATION_DAYS_IN_YEAR_TYPE)//
                .minDepositTerm(FixedDepositProductRequestFactory.DEFAULT_MIN_DEPOSIT_TERM)//
                .minDepositTermTypeId(FixedDepositProductRequestFactory.DEFAULT_MIN_DEPOSIT_TERM_TYPE_ID)//
                .maxDepositTerm(FixedDepositProductRequestFactory.DEFAULT_MAX_DEPOSIT_TERM)//
                .maxDepositTermTypeId(FixedDepositProductRequestFactory.DEFAULT_MAX_DEPOSIT_TERM_TYPE_ID)//
                .monthDayFormat(MONTH_DAY_FORMAT)//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE);//
    }

    public static PostFixedDepositAccountsAccountIdRequest defaultApproveRequest() {
        return new PostFixedDepositAccountsAccountIdRequest()//
                .approvedOnDate(DEFAULT_APPROVED_ON_DATE)//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE);//
    }

    public static PostFixedDepositAccountsAccountIdRequest defaultActivateRequest() {
        return new PostFixedDepositAccountsAccountIdRequest()//
                .activatedOnDate(DEFAULT_ACTIVATED_ON_DATE)//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE);//
    }
}
