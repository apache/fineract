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
package org.apache.fineract.portfolio.savings.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Created by Chirag Gupta on 12/15/17.
 */
final class FixedDepositAccountsApiResourceSwagger {

    private FixedDepositAccountsApiResourceSwagger() {}

    @Schema(description = "GetFixedDepositAccountsTemplateResponse")
    public static final class GetFixedDepositAccountsTemplateResponse {

        private GetFixedDepositAccountsTemplateResponse() {}

        static final class GetFixedDepositAccountsProductOptions {

            private GetFixedDepositAccountsProductOptions() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "Passbook Savings")
            public String name;
        }

        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "small business")
        public String clientName;
        public Set<GetFixedDepositAccountsProductOptions> productOptions;
    }

    @Schema(description = "GetFixedDepositAccountsResponse")
    public static final class GetFixedDepositAccountsResponse {

        private GetFixedDepositAccountsResponse() {}

        static final class GetFixedDepositAccountsStatus {

            private GetFixedDepositAccountsStatus() {}

            @Schema(example = "100")
            public Long id;
            @Schema(example = "savingsAccountStatusType.submitted.and.pending.approval")
            public String code;
            @Schema(example = "Submitted and pending approval")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
            @Schema(example = "true")
            public Boolean submittedAndPendingApproval;
            @Schema(example = "false")
            public Boolean approved;
            @Schema(example = "false")
            public Boolean rejected;
            @Schema(example = "false")
            public Boolean withdrawnByApplicant;
            @Schema(example = "false")
            public Boolean active;
            @Schema(example = "false")
            public Boolean closed;
            @Schema(example = "false")
            public Boolean prematureClosed;
            @Schema(example = "false")
            public Boolean transferInProgress;
            @Schema(example = "false")
            public Boolean transferOnHold;
            @Schema(example = "false")
            public Boolean matured;
        }

        static final class GetFixedDepositAccountsTimeline {

            private GetFixedDepositAccountsTimeline() {}

            @Schema(example = "[2014, 3, 1]")
            public LocalDate submittedOnDate;
            @Schema(example = "mifos")
            public String submittedByUsername;
            @Schema(example = "App")
            public String submittedByFirstname;
            @Schema(example = "Administrator")
            public String submittedByLastname;
            @Schema(example = "[2014, 3, 1]")
            public LocalDate approvedOnDate;
            @Schema(example = "mifos")
            public String approvedByUsername;
            @Schema(example = "App")
            public String approvedByFirstname;
            @Schema(example = "Administrator")
            public String approvedByLastname;
            @Schema(example = "[2014, 3, 1]")
            public LocalDate activatedOnDate;
            @Schema(example = "mifos")
            public String activatedByUsername;
            @Schema(example = "App")
            public String activatedByFirstname;
            @Schema(example = "Administrator")
            public String activatedByLastname;
        }

        static final class GetFixedDepositAccountsCurrency {

            private GetFixedDepositAccountsCurrency() {}

            @Schema(example = "USD")
            public String code;
            @Schema(example = "US Dollar")
            public String name;
            @Schema(example = "2")
            public Integer decimalPlaces;
            @Schema(example = "1")
            public Integer inMultiplesOf;
            @Schema(example = "$")
            public String displaySymbol;
            @Schema(example = "currency.USD")
            public String nameCode;
            @Schema(example = "US Dollar ($)")
            public String displayLabel;
        }

        static final class GetFixedDepositAccountsInterestCompoundingPeriodType {

            private GetFixedDepositAccountsInterestCompoundingPeriodType() {}

            @Schema(example = "4")
            public Long id;
            @Schema(example = "savings.interest.period.savingsCompoundingInterestPeriodType.monthly")
            public String code;
            @Schema(example = "Monthly")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsInterestPostingPeriodType {

            private GetFixedDepositAccountsInterestPostingPeriodType() {}

            @Schema(example = "4")
            public Long id;
            @Schema(example = "savings.interest.posting.period.savingsPostingInterestPeriodType.monthly")
            public String code;
            @Schema(example = "Monthly")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsInterestCalculationType {

            private GetFixedDepositAccountsInterestCalculationType() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "savingsInterestCalculationType.dailybalance")
            public String code;
            @Schema(example = "Daily Balance")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsInterestCalculationDaysInYearType {

            private GetFixedDepositAccountsInterestCalculationDaysInYearType() {}

            @Schema(example = "365")
            public Long id;
            @Schema(example = "savingsInterestCalculationDaysInYearType.days365")
            public String code;
            @Schema(example = "365 Days")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsSummary {

            private GetFixedDepositAccountsSummary() {}

            public GetFixedDepositAccountsCurrency currency;
            @Schema(example = "0")
            public BigDecimal accountBalance;
            @Schema(example = "5000")
            public BigDecimal totalDeposits;
        }

        static final class GetFixedDepositAccountsMinDepositTermType {

            private GetFixedDepositAccountsMinDepositTermType() {}

            @Schema(example = "2")
            public Long id;
            @Schema(example = "deposit.term.savingsPeriodFrequencyType.months")
            public String code;
            @Schema(example = "Months")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsMaxDepositTermType {

            private GetFixedDepositAccountsMaxDepositTermType() {}

            @Schema(example = "3")
            public Long id;
            @Schema(example = "deposit.term.savingsPeriodFrequencyType.years")
            public String code;
            @Schema(example = "Years")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsDepositPeriodFrequency {

            private GetFixedDepositAccountsDepositPeriodFrequency() {}

            @Schema(example = "2")
            public Long id;
            @Schema(example = "deposit.period.savingsPeriodFrequencyType.months")
            public String code;
            @Schema(example = "Months")
            public String value;
            @Schema(deprecated = true, description = "Not returned by the API, use value instead")
            public String description;
        }

        static final class GetFixedDepositAccountsListDepositType {

            private GetFixedDepositAccountsListDepositType() {}

            @Schema(example = "200")
            public Long id;
            @Schema(example = "depositAccountType.fixedDeposit")
            public String code;
            @Schema(example = "Fixed Deposit")
            public String value;
        }

        @Schema(example = "1")
        public Long id;
        @Schema(example = "000000001")
        public String accountNo;
        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "Sangamesh N")
        public String clientName;
        @Schema(example = "3")
        public Long depositProductId;
        @Schema(example = "FD01")
        public String depositProductName;
        @Schema(deprecated = true, description = "Not returned by the API, use depositProductId instead")
        public Long savingsProductId;
        @Schema(deprecated = true, description = "Not returned by the API, use depositProductName instead")
        public String savingsProductName;
        @Schema(example = "0")
        public Long fieldOfficerId;
        public GetFixedDepositAccountsStatus status;
        public GetFixedDepositAccountsTimeline timeline;
        public GetFixedDepositAccountsCurrency currency;
        public GetFixedDepositAccountsInterestCompoundingPeriodType interestCompoundingPeriodType;
        public GetFixedDepositAccountsInterestPostingPeriodType interestPostingPeriodType;
        public GetFixedDepositAccountsInterestCalculationType interestCalculationType;
        public GetFixedDepositAccountsInterestCalculationDaysInYearType interestCalculationDaysInYearType;
        public GetFixedDepositAccountsSummary summary;
        @Schema(example = "false")
        public Boolean interestFreePeriodApplicable;
        @Schema(example = "false")
        public Boolean preClosurePenalApplicable;
        @Schema(example = "3")
        public Integer minDepositTerm;
        @Schema(example = "4")
        public Integer maxDepositTerm;
        public GetFixedDepositAccountsMinDepositTermType minDepositTermType;
        public GetFixedDepositAccountsMaxDepositTermType maxDepositTermType;
        @Schema(example = "5000")
        public BigDecimal depositAmount;
        @Schema(example = "5140.25")
        public BigDecimal maturityAmount;
        @Schema(example = "[2014, 9, 1]")
        public LocalDate maturityDate;
        @Schema(example = "6")
        public Integer depositPeriod;
        public GetFixedDepositAccountsDepositPeriodFrequency depositPeriodFrequency;
        @Schema(example = "5")
        public BigDecimal nominalAnnualInterestRate;
        @Schema(example = "false", description = "Determines whether product level interest rate chart is overridden by custom nominal annual interest rate")
        public Boolean isRateChartOverridden;
        @Schema(example = "false")
        public Boolean transferInterestToSavings;
        @Schema(example = "false")
        public Boolean withdrawalFeeForTransfers;
        @Schema(example = "false")
        public Boolean withHoldTax;
        public GetFixedDepositAccountsListDepositType depositType;
    }

    @Schema(description = "CalculateFixedDepositInterestRequest")
    public static final class CalculateFixedDepositInterestRequest {

        private CalculateFixedDepositInterestRequest() {}

        @Schema(example = "10000")
        public BigDecimal principalAmount;
        @Schema(example = "5")
        public BigDecimal annualInterestRate;
        @Schema(example = "12")
        public Long tenureInMonths;
        @Schema(example = "3")
        public Long interestPostingPeriodInMonths;
        @Schema(example = "1")
        public Long interestCompoundingPeriodInMonths;

    }

    @Schema(description = "CalculateFixedDepositInterestResponse")
    public static final class CalculateFixedDepositInterestResponse {

        private CalculateFixedDepositInterestResponse() {}

        @Schema(example = "10511.61")
        public BigDecimal maturityAmount;

        @Schema(example = "Accuracy Warning")
        public String warning;
    }

    @Schema(description = "PostFixedDepositAccountsRequest")
    public static final class PostFixedDepositAccountsRequest {

        private PostFixedDepositAccountsRequest() {}

        static final class PostFixedDepositAccountsCharges {

            private PostFixedDepositAccountsCharges() {}

            @Schema(example = "2")
            public Long chargeId;
            @Schema(example = "100")
            public BigDecimal amount;
            @Schema(example = "29 April 2013")
            public String dueDate;
            @Schema(example = "04 March", description = "The recurring day an annual or monthly fee falls due")
            public String feeOnMonthDay;
            @Schema(example = "1")
            public Integer feeInterval;
        }

        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "1")
        public Long productId;
        @Schema(example = "en")
        public String locale;
        @Schema(example = "dd MMMM yyyy")
        public String dateFormat;
        @Schema(example = "dd MMMM")
        public String monthDayFormat;
        @Schema(example = "01 March 2014")
        public String submittedOnDate;
        @Schema(example = "5000")
        public BigDecimal depositAmount;
        @Schema(example = "6")
        public Integer depositPeriod;
        @Schema(example = "2")
        public Long depositPeriodFrequencyId;
        @Schema(example = "1")
        public Integer interestCompoundingPeriodType;
        @Schema(example = "4")
        public Integer interestPostingPeriodType;
        @Schema(example = "1")
        public Integer interestCalculationType;
        @Schema(example = "365")
        public Integer interestCalculationDaysInYearType;
        @Schema(example = "1")
        public Integer lockinPeriodFrequency;
        @Schema(example = "2")
        public Integer lockinPeriodFrequencyType;
        @Schema(example = "true")
        public Boolean preClosurePenalApplicable;
        @Schema(example = "1.75")
        public BigDecimal preClosurePenalInterest;
        @Schema(example = "1")
        public Integer preClosurePenalInterestOnTypeId;
        @Schema(example = "1")
        public Integer minDepositTerm;
        @Schema(example = "2")
        public Integer minDepositTermTypeId;
        @Schema(example = "5")
        public Integer maxDepositTerm;
        @Schema(example = "3")
        public Integer maxDepositTermTypeId;
        @Schema(example = "2")
        public Integer inMultiplesOfDepositTerm;
        @Schema(example = "2")
        public Integer inMultiplesOfDepositTermTypeId;
        @Schema(example = "1")
        public Long linkAccountId;
        @Schema(example = "false")
        public Boolean transferInterestToSavings;
        @Schema(example = "100")
        public Integer maturityInstructionId;
        @Schema(example = "1", description = "Savings account credited at maturity; required when maturityInstructionId is 200 (transfer to savings)")
        public Long transferToSavingsId;
        public List<PostFixedDepositAccountsCharges> charges;
        @Schema(example = "false", description = "Determines whether product level interest rate chart is overridden by custom nominal annual interest rate")
        public Boolean isRateChartOverridden;
        @Schema(example = "5.0", description = "Custom nominal annual interest rate to override product chart slabs")
        public BigDecimal nominalAnnualInterestRate;
    }

    @Schema(description = "PostFixedDepositAccountsResponse")
    public static final class PostFixedDepositAccountsResponse {

        private PostFixedDepositAccountsResponse() {}

        @Schema(example = "2")
        public Long officeId;
        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "1")
        public Long savingsId;
        @Schema(example = "1")
        public Long resourceId;
    }

    @Schema(description = "GetFixedDepositAccountsAccountIdResponse")
    public static final class GetFixedDepositAccountsAccountIdResponse {

        private GetFixedDepositAccountsAccountIdResponse() {}

        static final class GetFixedDepositAccountsAccountChart {

            private GetFixedDepositAccountsAccountChart() {}

            static final class GetFixedDepositAccountsChartSlabs {

                private GetFixedDepositAccountsChartSlabs() {}

                static final class GetFixedDepositAccountsPeriodType {

                    private GetFixedDepositAccountsPeriodType() {}

                    @Schema(example = "0")
                    public Long id;
                    @Schema(example = "interestChartPeriodType.days")
                    public String code;
                    @Schema(example = "Days")
                    public String description;
                }

                static final class GetFixedDepositAccountsAccountChartCurrency {

                    private GetFixedDepositAccountsAccountChartCurrency() {}

                    @Schema(example = "USD")
                    public String code;
                    @Schema(example = "US Dollar")
                    public String name;
                    @Schema(example = "2")
                    public Integer decimalPlaces;
                    @Schema(example = "$")
                    public String displaySymbol;
                    @Schema(example = "currency.USD")
                    public String nameCode;
                    @Schema(example = "US Dollar ($)")
                    public String displayLabel;
                }

                @Schema(example = "13")
                public Long id;
                @Schema(example = "1 to 12 months")
                public String description;
                public GetFixedDepositAccountsPeriodType periodType;
                @Schema(example = "181")
                public Integer fromPeriod;
                @Schema(example = "365")
                public Integer toPeriod;
                @Schema(example = "1000")
                public BigDecimal amountRangeFrom;
                @Schema(example = "5000")
                public BigDecimal amountRangeTo;
                @Schema(example = "5.5")
                public Double annualInterestRate;
                public GetFixedDepositAccountsAccountChartCurrency currency;
            }

            static final class GetFixedDepositAccountsPeriodTypes {

                private GetFixedDepositAccountsPeriodTypes() {}

                @Schema(example = "0")
                public Long id;
                @Schema(example = "interestChartPeriodType.days")
                public String code;
                @Schema(example = "Days")
                public String description;
            }

            @Schema(example = "4")
            public Long id;
            @Schema(example = "[2013, 10, 2]")
            public LocalDate fromDate;
            @Schema(example = "false")
            public Boolean isPrimaryGroupingByAmount;
            @Schema(example = "5")
            public Long accountId;
            @Schema(example = "FD000023")
            public String accountNumber;
            public Set<GetFixedDepositAccountsChartSlabs> chartSlabs;
            public Set<GetFixedDepositAccountsPeriodTypes> periodTypes;
        }

        static final class GetFixedDepositAccountsAccountIdCurrency {

            private GetFixedDepositAccountsAccountIdCurrency() {}

            @Schema(example = "USD")
            public String code;
            @Schema(example = "US Dollar")
            public String name;
            @Schema(example = "2")
            public Integer decimalPlaces;
            @Schema(example = "1")
            public Integer inMultiplesOf;
            @Schema(example = "$")
            public String displaySymbol;
            @Schema(example = "currency.USD")
            public String nameCode;
            @Schema(example = "US Dollar ($)")
            public String displayLabel;
        }

        static final class GetFixedDepositAccountsAccountIdSummary {

            private GetFixedDepositAccountsAccountIdSummary() {}

            public GetFixedDepositAccountsAccountIdCurrency currency;
            @Schema(example = "0")
            public BigDecimal accountBalance;
            @Schema(example = "5000")
            public BigDecimal totalDeposits;
            @Schema(example = "140.25")
            public BigDecimal totalInterestPosted;
            @Schema(example = "14.02")
            public BigDecimal totalWithholdTax;
        }

        static final class GetFixedDepositAccountsDepositType {

            private GetFixedDepositAccountsDepositType() {}

            @Schema(example = "200")
            public Long id;
            @Schema(example = "depositAccountType.fixedDeposit")
            public String code;
            @Schema(example = "Fixed Deposit")
            public String value;
        }

        @Schema(example = "1")
        public Long id;
        @Schema(example = "FD000023")
        public String accountNo;
        @Schema(example = "FD-23")
        public String externalId;
        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "Sangamesh N")
        public String clientName;
        @Schema(example = "3")
        public Long depositProductId;
        @Schema(example = "FD01")
        public String depositProductName;
        @Schema(deprecated = true, description = "Not returned by the API, use depositProductId instead")
        public Long savingsProductId;
        @Schema(deprecated = true, description = "Not returned by the API, use depositProductName instead")
        public String savingsProductName;
        @Schema(example = "0")
        public Long fieldOfficerId;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsStatus status;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsTimeline timeline;
        public GetFixedDepositAccountsAccountIdCurrency currency;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsInterestCompoundingPeriodType interestCompoundingPeriodType;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsInterestPostingPeriodType interestPostingPeriodType;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsInterestCalculationType interestCalculationType;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsInterestCalculationDaysInYearType interestCalculationDaysInYearType;
        @Schema(example = "false")
        public Boolean interestFreePeriodApplicable;
        @Schema(example = "false")
        public Boolean preClosurePenalApplicable;
        @Schema(example = "1.75")
        public BigDecimal preClosurePenalInterest;
        @Schema(example = "5")
        public BigDecimal nominalAnnualInterestRate;
        @Schema(example = "3")
        public Integer minDepositTerm;
        @Schema(example = "4")
        public Integer maxDepositTerm;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsMinDepositTermType minDepositTermType;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsMaxDepositTermType maxDepositTermType;
        @Schema(example = "5000")
        public BigDecimal depositAmount;
        @Schema(example = "5140.25")
        public BigDecimal maturityAmount;
        @Schema(example = "[2014, 9, 1]")
        public LocalDate maturityDate;
        @Schema(example = "6")
        public Integer depositPeriod;
        @Schema(example = "false", description = "Determines whether product level interest rate chart is overridden by custom nominal annual interest rate")
        public Boolean isRateChartOverridden;
        public GetFixedDepositAccountsResponse.GetFixedDepositAccountsDepositPeriodFrequency depositPeriodFrequency;
        public GetFixedDepositAccountsAccountIdSummary summary;
        public GetFixedDepositAccountsAccountChart accountChart;
        @Schema(example = "0")
        public BigDecimal activationCharge;
        @Schema(example = "false")
        public Boolean transferInterestToSavings;
        @Schema(example = "false")
        public Boolean withdrawalFeeForTransfers;
        @Schema(example = "false")
        public Boolean withHoldTax;
        public GetFixedDepositAccountsDepositType depositType;
    }

    @Schema(description = "PutFixedDepositAccountsAccountIdRequest")
    public static final class PutFixedDepositAccountsAccountIdRequest {

        private PutFixedDepositAccountsAccountIdRequest() {}

        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "1")
        public Long productId;
        @Schema(example = "en")
        public String locale;
        @Schema(example = "dd MMMM yyyy")
        public String dateFormat;
        @Schema(example = "dd MMMM")
        public String monthDayFormat;
        @Schema(example = "01 March 2014")
        public String submittedOnDate;
        @Schema(example = "5000")
        public BigDecimal depositAmount;
        @Schema(example = "6")
        public Integer depositPeriod;
        @Schema(example = "2")
        public Long depositPeriodFrequencyId;
        @Schema(example = "1")
        public Integer interestCompoundingPeriodType;
        @Schema(example = "4")
        public Integer interestPostingPeriodType;
        @Schema(example = "1")
        public Integer interestCalculationType;
        @Schema(example = "365")
        public Integer interestCalculationDaysInYearType;
        @Schema(example = "1")
        public Integer lockinPeriodFrequency;
        @Schema(example = "2")
        public Integer lockinPeriodFrequencyType;
        @Schema(example = "true")
        public Boolean preClosurePenalApplicable;
        @Schema(example = "1.75")
        public BigDecimal preClosurePenalInterest;
        @Schema(example = "1")
        public Integer preClosurePenalInterestOnTypeId;
        @Schema(example = "1")
        public Integer minDepositTerm;
        @Schema(example = "2")
        public Integer minDepositTermTypeId;
        @Schema(example = "5")
        public Integer maxDepositTerm;
        @Schema(example = "3")
        public Integer maxDepositTermTypeId;
        @Schema(example = "2")
        public Integer inMultiplesOfDepositTerm;
        @Schema(example = "2")
        public Integer inMultiplesOfDepositTermTypeId;
        @Schema(example = "1")
        public Long linkAccountId;
        @Schema(example = "false")
        public Boolean transferInterestToSavings;
        @Schema(example = "100")
        public Integer maturityInstructionId;
        @Schema(example = "false", description = "Determines whether product level interest rate chart is overridden by custom nominal annual interest rate")
        public Boolean isRateChartOverridden;
        @Schema(example = "5.0", description = "Custom nominal annual interest rate to override product chart slabs")
        public BigDecimal nominalAnnualInterestRate;
    }

    @Schema(description = "PutFixedDepositAccountsAccountIdResponse")
    public static final class PutFixedDepositAccountsAccountIdResponse {

        private PutFixedDepositAccountsAccountIdResponse() {}

        static final class PutFixedDepositAccountsChanges {

            private PutFixedDepositAccountsChanges() {}

            @Schema(example = "6000")
            public BigDecimal depositAmount;
            @Schema(example = "en")
            public String locale;
            @Schema(example = "01 March 2014")
            public String submittedOnDate;
        }

        @Schema(example = "2")
        public Long officeId;
        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "1")
        public Long savingsId;
        @Schema(example = "1")
        public Long resourceId;
        public PutFixedDepositAccountsChanges changes;
    }

    @Schema(description = "PostFixedDepositAccountsAccountIdRequest")
    public static final class PostFixedDepositAccountsAccountIdRequest {

        private PostFixedDepositAccountsAccountIdRequest() {}

        @Schema(example = "en")
        public String locale;
        @Schema(example = "dd MMMM yyyy")
        public String dateFormat;
        @Schema(example = "01 March 2014", description = "command=approve")
        public String approvedOnDate;
        @Schema(example = "01 March 2014", description = "command=activate")
        public String activatedOnDate;
        @Schema(example = "01 March 2014", description = "command=reject")
        public String rejectedOnDate;
        @Schema(example = "01 March 2014", description = "command=withdrawnByApplicant")
        public String withdrawnOnDate;
        @Schema(example = "01 March 2014", description = "command=prematureClose, calculatePrematureAmount")
        public String closedOnDate;
        @Schema(example = "100", description = "command=prematureClose")
        public Integer onAccountClosureId;
        @Schema(example = "1", description = "command=prematureClose, transfer to savings")
        public Long toSavingsAccountId;
        @Schema(example = "Transfer to savings", description = "command=prematureClose, transfer to savings")
        public String transferDescription;
        @Schema(example = "Approved by the branch manager")
        public String note;
    }

    @Schema(description = "PostFixedDepositAccountsAccountIdResponse")
    public static final class PostFixedDepositAccountsAccountIdResponse {

        private PostFixedDepositAccountsAccountIdResponse() {}

        @Schema(example = "1")
        public Long officeId;
        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "1")
        public Long savingsId;
        @Schema(example = "1")
        public Long resourceId;
    }

    @Schema(description = "DeleteFixedDepositAccountsAccountIdResponse")
    public static final class DeleteFixedDepositAccountsAccountIdResponse {

        private DeleteFixedDepositAccountsAccountIdResponse() {}

        @Schema(example = "1")
        public Long officeId;
        @Schema(example = "1")
        public Long clientId;
        @Schema(example = "1")
        public Long resourceId;
    }
}
