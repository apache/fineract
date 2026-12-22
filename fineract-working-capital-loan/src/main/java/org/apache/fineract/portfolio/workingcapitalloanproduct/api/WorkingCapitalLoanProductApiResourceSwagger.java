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
package org.apache.fineract.portfolio.workingcapitalloanproduct.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.glaccount.data.GLAccountData;
import org.apache.fineract.accounting.producttoaccountmapping.data.AdvancedMappingToExpenseAccountData;
import org.apache.fineract.accounting.producttoaccountmapping.data.ChargeToGLAccountMapper;
import org.apache.fineract.accounting.producttoaccountmapping.data.PaymentTypeToGLAccountMapper;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.data.StringEnumOptionData;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.fund.data.FundData;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;
import org.apache.fineract.portfolio.workingcapitalloanbreach.data.WorkingCapitalBreachData;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.data.WorkingCapitalNearBreachData;

/**
 * Swagger documentation classes for Working Capital Loan Products API.
 */
public final class WorkingCapitalLoanProductApiResourceSwagger {

    private WorkingCapitalLoanProductApiResourceSwagger() {}

    @Schema(description = "GetWorkingCapitalLoanNearBreach")
    public static final class GetWorkingCapitalLoanNearBreach {

        private GetWorkingCapitalLoanNearBreach() {}

        @Schema(example = "1")
        public Long id;
        @Schema(example = "Near Breach ABC")
        public String name;
        @Schema(example = "30")
        public Integer frequency;
        public StringEnumOptionData frequencyType;
        @Schema(example = "10.0")
        public BigDecimal threshold;
    }

    @Schema(description = "PostWorkingCapitalLoanProductsRequest")
    public static final class PostWorkingCapitalLoanProductsRequest {

        private PostWorkingCapitalLoanProductsRequest() {}

        // Details category
        @Schema(example = "Working Capital Product 1")
        public String name;
        @Schema(example = "WCP1")
        public String shortName;
        @Schema(example = "Working Capital Loan Product for merchants")
        public String description;
        @Schema(example = "2075e308-d4a8-44d9-8203-f5a947b8c2f4")
        public String externalId;
        @Schema(example = "3")
        public Long fundId;
        @Schema(example = "10 July 2022")
        public String startDate;
        @Schema(example = "10 July 2025")
        public String closeDate;

        // Currency
        @Schema(example = "USD")
        public String currencyCode;
        @Schema(example = "2")
        public Integer digitsAfterDecimal;
        @Schema(example = "1")
        public Integer inMultiplesOf;

        // Core product parameters (related detail: amortization, repayment defaults)
        @Schema(example = "EIR", allowableValues = { "EIR", "FLAT" })
        public String amortizationType;
        @Schema(example = "TPV", allowableValues = { "TPV", "ANNUAL_EIR",
                "PAYMENT_AMOUNT" }, description = "Payment amount calculation strategy: TPV (default), ANNUAL_EIR or PAYMENT_AMOUNT")
        public String paymentAmountCalculationStrategy;
        @Schema(example = "43.7562", description = "Annual EIR percentage (6 decimal places max). Required when strategy is ANNUAL_EIR.")
        public BigDecimal annualEir;
        @Schema(example = "47.22", description = "Payment amount per repayment period, at most the currency's decimal precision. "
                + "Required when strategy is PAYMENT_AMOUNT.")
        public BigDecimal paymentAmount;
        @Schema(example = "1")
        public Long delinquencyBucketId;
        @Schema(example = "365")
        public Integer npvDayCount;

        // Payment allocation
        public List<PostPaymentAllocation> paymentAllocation;

        @Schema(description = "Credit allocation rules: how a chargeback is split into principal, fee and penalty. Optional; "
                + "without a rule a chargeback goes to principal only.")
        public List<PostWorkingCapitalCreditAllocation> creditAllocation;

        // Min/max constraints and default values (related detail: principal, period rate, repayment)
        @Schema(example = "1000.00")
        public BigDecimal minPrincipal;
        @Schema(example = "10000.00")
        public BigDecimal principal;
        @Schema(example = "50000.00")
        public BigDecimal maxPrincipal;
        @Schema(example = "0.5")
        public BigDecimal minPeriodPaymentRate;
        @Schema(example = "1.0")
        public BigDecimal periodPaymentRate;
        @Schema(example = "2.0")
        public BigDecimal maxPeriodPaymentRate;
        @Schema(example = "20.0", description = "Minimum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal minAnnualEir;
        @Schema(example = "50.0", description = "Maximum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal maxAnnualEir;
        @Schema(example = "10.0", description = "Minimum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal minPaymentAmount;
        @Schema(example = "100.0", description = "Maximum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal maxPaymentAmount;
        @Schema(example = "0.0")
        public BigDecimal discount;
        @Schema(example = "30")
        public Integer repaymentEvery;
        @Schema(example = "DAYS", allowableValues = { "DAYS", "WEEKS", "MONTHS", "YEARS" }, description = "Unit of the repayment "
                + "period, which is repaymentEvery of these. DAYS, WEEKS and MONTHS are supported; YEARS is rejected.")
        public String repaymentFrequencyType;
        @Schema(example = "1")
        public Long breachId;
        @Schema(example = "1")
        public Integer delinquencyGraceDays;
        @Schema(example = "LOAN_CREATION", description = "Delinquency start type: LOAN_CREATION or DISBURSEMENT")
        public String delinquencyStartType;
        @Schema(example = "1")
        public Long nearBreachId;
        @Schema(example = "0", description = "Number of days to shift the start of the first breach schedule period after disbursement")
        public Integer breachGraceDays;
        @Schema(example = "DISBURSEMENT", description = "Breach start type: LOAN_CREATION or DISBURSEMENT")
        public String breachStartType;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the delinquency range period that "
                + "contains the chargeback date. True when not given")
        public Boolean chargebackRaisesDelinquencyMinimumPayment;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the breach period that "
                + "contains the chargeback date. True when not given")
        public Boolean chargebackRaisesBreachMinimumPayment;

        // Configurable attributes
        public PostAllowAttributeOverrides allowAttributeOverrides;

        // Accounting
        @Schema(example = "ACC_DEF_REV_AM", description = "NONE or ACC_DEF_REV_AM", allowableValues = { "NONE", "ACC_DEF_REV_AM" })
        public String accountingRule;
        @Schema(example = "1")
        public Long fundSourceAccountId;
        @Schema(example = "2")
        public Long loanPortfolioAccountId;
        @Schema(example = "3")
        public Long transfersInSuspenseAccountId;
        @Schema(example = "4")
        public Long deferredIncomeLiabilityAccountId;
        @Schema(example = "5")
        public Long incomeFromDiscountFeeAccountId;
        @Schema(example = "6")
        public Long incomeFromFeeAccountId;
        @Schema(example = "6")
        public Long incomeFromPenaltyAccountId;
        @Schema(example = "7")
        public Long incomeFromRecoveryAccountId;
        @Schema(example = "8")
        public Long writeOffAccountId;
        @Schema(example = "9")
        public Long overpaymentLiabilityAccountId;
        @Schema(example = "10")
        public Long incomeFromChargeOffFeesAccountId;
        @Schema(example = "11")
        public Long incomeFromChargeOffPenaltyAccountId;
        @Schema(example = "12")
        public Long incomeFromGoodwillCreditFeesAccountId;
        @Schema(example = "13")
        public Long incomeFromGoodwillCreditPenaltyAccountId;
        @Schema(example = "16")
        public Long goodwillCreditAccountId;
        @Schema(example = "17")
        public Long chargeOffExpenseAccountId;
        @Schema(example = "18")
        public Long chargeOffFraudExpenseAccountId;
        @Schema(example = "19")
        public Long receivableFeeAccountId;
        @Schema(example = "20")
        public Long receivablePenaltyAccountId;
        public List<WorkingCapitalLoanPaymentChannelToFundSourceMappings> paymentChannelToFundSourceMappings;
        public List<WorkingCapitalLoanProductChargeToGLAccountMapper> feeToIncomeAccountMappings;
        public List<WorkingCapitalLoanProductChargeToGLAccountMapper> penaltyToIncomeAccountMappings;
        public List<WorkingCapitalPostChargeOffReasonToExpenseAccountMappings> chargeOffReasonToExpenseAccountMappings;
        public List<WorkingCapitalPostWriteOffReasonToExpenseAccountMappings> writeOffReasonsToExpenseMappings;

        @Schema(example = "en_GB")
        public String locale;
        @Schema(example = "dd MMMM yyyy")
        public String dateFormat;

        @Schema(description = "PostPaymentAllocation")
        public static final class PostPaymentAllocation {

            private PostPaymentAllocation() {}

            @Schema(example = "DEFAULT", allowableValues = { "DEFAULT", "REPAYMENT", "PAYOUT_REFUND", "GOODWILL_CREDIT",
                    "CHARGE_ADJUSTMENT" })
            public String transactionType;
            public List<PaymentAllocationOrder> paymentAllocationOrder;

            @Schema(description = "PaymentAllocationOrder")
            public static final class PaymentAllocationOrder {

                private PaymentAllocationOrder() {}

                @Schema(example = "PENALTY")
                public String paymentAllocationRule;
                @Schema(example = "1")
                public Integer order;
            }
        }

        @Schema(description = "PostWorkingCapitalCreditAllocation")
        public static final class PostWorkingCapitalCreditAllocation {

            private PostWorkingCapitalCreditAllocation() {}

            @Schema(example = "CHARGEBACK", description = "CHARGEBACK")
            public String transactionType;
            @Schema(example = "RULE_BASED", description = "RULE_BASED (default) requires creditAllocationOrder, PRINCIPAL_ONLY must not have it")
            public String creditAllocationStrategy;
            @Schema(description = "PENALTY, FEE and PRINCIPAL, each exactly once, with orders 1 to 3")
            public List<WorkingCapitalCreditAllocationOrder> creditAllocationOrder;
        }

        @Schema(description = "WorkingCapitalCreditAllocationOrder")
        public static final class WorkingCapitalCreditAllocationOrder {

            private WorkingCapitalCreditAllocationOrder() {}

            @Schema(example = "PENALTY", description = "PENALTY, FEE or PRINCIPAL")
            public String creditAllocationRule;
            @Schema(example = "1")
            public Integer order;
        }

        @Schema(description = "PostAllowAttributeOverrides")
        public static final class PostAllowAttributeOverrides {

            private PostAllowAttributeOverrides() {}

            @Schema(example = "true")
            public Boolean delinquencyBucketClassification;
            @Schema(example = "true")
            public Boolean breach;
            @Schema(example = "true")
            public Boolean discountDefault;
            @Schema(example = "true")
            public Boolean periodPaymentFrequency;
            @Schema(example = "true")
            public Boolean periodPaymentFrequencyType;
        }

        @Schema(description = "WorkingCapitalLoanPaymentChannelToFundSourceMappings")
        public static final class WorkingCapitalLoanPaymentChannelToFundSourceMappings {

            private WorkingCapitalLoanPaymentChannelToFundSourceMappings() {}

            public Long paymentTypeId;
            public Long fundSourceAccountId;
        }

        @Schema(description = "WorkingCapitalLoanProductChargeToGLAccountMapper")
        public static final class WorkingCapitalLoanProductChargeToGLAccountMapper {

            private WorkingCapitalLoanProductChargeToGLAccountMapper() {}

            public Long chargeId;
            public Long incomeAccountId;
        }

        @Schema(description = "WorkingCapitalPostChargeOffReasonToExpenseAccountMappings")
        public static final class WorkingCapitalPostChargeOffReasonToExpenseAccountMappings {

            private WorkingCapitalPostChargeOffReasonToExpenseAccountMappings() {}

            public Long chargeOffReasonCodeValueId;
            public Long expenseAccountId;
        }

        @Schema(description = "WorkingCapitalPostWriteOffReasonToExpenseAccountMappings")
        public static final class WorkingCapitalPostWriteOffReasonToExpenseAccountMappings {

            private WorkingCapitalPostWriteOffReasonToExpenseAccountMappings() {}

            public Long writeOffReasonCodeValueId;
            public Long expenseAccountId;
        }
    }

    @Schema(description = "PostWorkingCapitalLoanProductsResponse")
    public static final class PostWorkingCapitalLoanProductsResponse {

        private PostWorkingCapitalLoanProductsResponse() {}

        @Schema(example = "1")
        public Long resourceId;
    }

    @Schema(description = "GetWorkingCapitalLoanProductsResponse")
    public static final class GetWorkingCapitalLoanProductsResponse {

        private GetWorkingCapitalLoanProductsResponse() {}

        @Schema(example = "1")
        public Long id;
        @Schema(example = "Working Capital Product 1")
        public String name;
        @Schema(example = "WCP1")
        public String shortName;
        @Schema(example = "Working Capital Loan Product for merchants")
        public String description;
        @Schema(example = "3")
        public Long fundId;
        @Schema(example = "Fund 1")
        public String fundName;
        @Schema(example = "[2022, 7, 10]")
        public LocalDate startDate;
        @Schema(example = "[2025, 7, 10]")
        public LocalDate closeDate;
        @Schema(example = "2075e308-d4a8-44d9-8203-f5a947b8c2f4")
        public String externalId;
        @Schema(example = "ACTIVE")
        public String status;

        // Currency
        public CurrencyData currency;

        // Core product parameters (related detail)
        public StringEnumOptionData amortizationType;
        public GetDelinquencyBucket delinquencyBucket;
        @Schema(example = "365")
        public Integer npvDayCount;
        public List<GetPaymentAllocation> paymentAllocation;
        public List<GetWorkingCapitalCreditAllocation> creditAllocation;

        // Min/max constraints and default values (related detail)
        @Schema(example = "1000.00")
        public BigDecimal minPrincipal;
        @Schema(example = "10000.00")
        public BigDecimal principal;
        @Schema(example = "50000.00")
        public BigDecimal maxPrincipal;
        @Schema(example = "0.5")
        public BigDecimal minPeriodPaymentRate;
        @Schema(example = "1.0")
        public BigDecimal periodPaymentRate;
        @Schema(example = "2.0")
        public BigDecimal maxPeriodPaymentRate;
        @Schema(example = "20.0", description = "Minimum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal minAnnualEir;
        @Schema(example = "50.0", description = "Maximum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal maxAnnualEir;
        @Schema(example = "10.0", description = "Minimum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal minPaymentAmount;
        @Schema(example = "100.0", description = "Maximum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal maxPaymentAmount;
        @Schema(example = "47.22", description = "Configured payment amount per repayment period. Only for PAYMENT_AMOUNT strategy.")
        public BigDecimal paymentAmount;
        @Schema(example = "43.7562", description = "Configured annual EIR percentage. Only for ANNUAL_EIR strategy.")
        public BigDecimal annualEir;
        @Schema(description = "Payment amount calculation strategy: TPV, ANNUAL_EIR or PAYMENT_AMOUNT. Decides which of "
                + "periodPaymentRate, annualEir and paymentAmount (with their min/max) apply.")
        public StringEnumOptionData paymentAmountCalculationStrategy;
        @Schema(example = "0.0")
        public BigDecimal discount;
        @Schema(example = "30")
        public Integer repaymentEvery;
        public StringEnumOptionData repaymentFrequencyType;
        @Schema(description = "Working capital breach (1:1 parity with delinquencyBucket)")
        public GetWorkingCapitalLoanBreach breach;
        public GetWorkingCapitalLoanNearBreach nearBreach;
        @Schema(example = "1")
        public Integer delinquencyGraceDays;
        public StringEnumOptionData delinquencyStartType;
        @Schema(example = "0", description = "Number of days to shift the start of the first breach schedule period after disbursement")
        public Integer breachGraceDays;
        public StringEnumOptionData breachStartType;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the delinquency range period that "
                + "contains the chargeback date")
        public Boolean chargebackRaisesDelinquencyMinimumPayment;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the breach period that "
                + "contains the chargeback date")
        public Boolean chargebackRaisesBreachMinimumPayment;

        // Configurable attributes
        public GetConfigurableAttributes allowAttributeOverrides;

        // Accounting
        public StringEnumOptionData accountingRule;
        public Map<String, GLAccountData> accountingMappings;
        public List<PaymentTypeToGLAccountMapper> paymentChannelToFundSourceMappings;
        public List<ChargeToGLAccountMapper> feeToIncomeAccountMappings;
        public List<ChargeToGLAccountMapper> penaltyToIncomeAccountMappings;
        public List<AdvancedMappingToExpenseAccountData> chargeOffReasonToExpenseAccountMappings;
        public List<AdvancedMappingToExpenseAccountData> writeOffReasonsToExpenseMappings;

        @Schema(description = "GetDelinquencyBucket")
        public static final class GetDelinquencyBucket {

            private GetDelinquencyBucket() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "Bucket 1")
            public String name;
            @Schema(example = "WORKING_CAPITAL")
            public String bucketType;
            public List<GetDelinquencyRange> ranges;

            @Schema(description = "GetDelinquencyRange")
            public static final class GetDelinquencyRange {

                private GetDelinquencyRange() {}

                @Schema(example = "1")
                public Long id;
                @Schema(example = "Range 1")
                public String classification;
                @Schema(example = "1")
                public Integer minimumAgeDays;
                @Schema(example = "15")
                public Integer maximumAgeDays;
            }
        }

        @Schema(description = "GetWorkingCapitalLoanBreach")
        public static final class GetWorkingCapitalLoanBreach {

            private GetWorkingCapitalLoanBreach() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "Default WCL Breach")
            public String name;
            @Schema(example = "30")
            public Integer breachFrequency;
            public StringEnumOptionData breachFrequencyType;
            public StringEnumOptionData breachAmountCalculationType;
            @Schema(example = "10.0")
            public BigDecimal breachAmount;
        }

        @Schema(description = "GetPaymentAllocation")
        public static final class GetPaymentAllocation {

            private GetPaymentAllocation() {}

            @Schema(example = "DEFAULT")
            public String transactionType;
            public List<PaymentAllocationOrder> paymentAllocationOrder;

            @Schema(description = "PaymentAllocationOrder")
            public static final class PaymentAllocationOrder {

                private PaymentAllocationOrder() {}

                @Schema(example = "PENALTY")
                public String paymentAllocationRule;
                @Schema(example = "1")
                public Integer order;
            }
        }

        @Schema(description = "GetWorkingCapitalCreditAllocation")
        public static final class GetWorkingCapitalCreditAllocation {

            private GetWorkingCapitalCreditAllocation() {}

            @Schema(example = "CHARGEBACK")
            public String transactionType;
            @Schema(example = "RULE_BASED")
            public String creditAllocationStrategy;
            @Schema(description = "Empty for PRINCIPAL_ONLY")
            public List<PostWorkingCapitalLoanProductsRequest.WorkingCapitalCreditAllocationOrder> creditAllocationOrder;
        }

        @Schema(description = "GetConfigurableAttributes")
        public static final class GetConfigurableAttributes {

            private GetConfigurableAttributes() {}

            @Schema(example = "true")
            public Boolean delinquencyBucketClassification;
            @Schema(example = "true")
            public Boolean breach;
            @Schema(example = "true")
            public Boolean discountDefault;
            @Schema(example = "true")
            public Boolean periodPaymentFrequency;
            @Schema(example = "true")
            public Boolean periodPaymentFrequencyType;
        }
    }

    @Schema(description = "GetWorkingCapitalLoanProductsTemplateResponse")
    public static final class GetWorkingCapitalLoanProductsTemplateResponse {

        private GetWorkingCapitalLoanProductsTemplateResponse() {}

        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the delinquency range period that "
                + "contains the chargeback date: the default of a new product")
        public Boolean chargebackRaisesDelinquencyMinimumPayment;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the breach period that "
                + "contains the chargeback date: the default of a new product")
        public Boolean chargebackRaisesBreachMinimumPayment;
        public List<FundData> fundOptions;
        public List<PaymentTypeData> paymentTypeOptions;
        public List<ChargeData> chargeOptions;
        public List<ChargeData> penaltyOptions;
        public List<CurrencyData> currencyOptions;
        public List<StringEnumOptionData> amortizationTypeOptions;
        @Schema(description = "Payment amount calculation strategies a product can be created with")
        public List<StringEnumOptionData> paymentAmountCalculationStrategyOptions;
        public List<StringEnumOptionData> periodFrequencyTypeOptions;
        public List<WorkingCapitalBreachData> breachOptions;
        public List<WorkingCapitalNearBreachData> nearBreachOptions;
        public List<StringEnumOptionData> advancedPaymentAllocationTypes;
        public List<StringEnumOptionData> delinquencyStartTypeOptions;
        public List<StringEnumOptionData> breachStartTypeOptions;
        public List<StringEnumOptionData> delinquencyMinimumPaymentTypeOptions;
        public List<EnumOptionData> advancedPaymentAllocationTransactionTypes;
        @Schema(description = "Transaction types a credit allocation rule can be given for")
        public List<EnumOptionData> creditAllocationTransactionTypes;
        @Schema(description = "Allocation types of a RULE_BASED credit allocation order: PENALTY, FEE and PRINCIPAL")
        public List<EnumOptionData> creditAllocationAllocationTypes;
        @Schema(description = "Credit allocation strategies: RULE_BASED and PRINCIPAL_ONLY")
        public List<EnumOptionData> creditAllocationStrategyOptions;
        public List<GetWorkingCapitalLoanProductsResponse.GetDelinquencyBucket> delinquencyBucketOptions;
        public List<StringEnumOptionData> accountingRuleOptions;
        public Map<String, List<GLAccountData>> accountingMappingOptions;
        public List<CodeValueData> chargeOffReasonOptions;
        public List<CodeValueData> writeOffReasonOptions;
    }

    @Schema(description = "GetWorkingCapitalLoanProductsProductIdResponse")
    public static final class GetWorkingCapitalLoanProductsProductIdResponse {

        public Map<String, List<GLAccountData>> accountingMappingOptions;

        private GetWorkingCapitalLoanProductsProductIdResponse() {}

        @Schema(example = "1")
        public Long id;
        @Schema(example = "Working Capital Product 1")
        public String name;
        @Schema(example = "WCP1")
        public String shortName;
        @Schema(example = "Working Capital Loan Product for merchants")
        public String description;
        @Schema(example = "3")
        public Long fundId;
        @Schema(example = "Fund 1")
        public String fundName;
        @Schema(example = "[2022, 7, 10]")
        public LocalDate startDate;
        @Schema(example = "[2025, 7, 10]")
        public LocalDate closeDate;
        @Schema(example = "2075e308-d4a8-44d9-8203-f5a947b8c2f4")
        public String externalId;
        @Schema(example = "ACTIVE")
        public String status;

        // Currency
        public CurrencyData currency;

        // Core product parameters (related detail)
        public StringEnumOptionData amortizationType;
        public GetWorkingCapitalLoanProductsResponse.GetDelinquencyBucket delinquencyBucket;
        @Schema(example = "365")
        public Integer npvDayCount;
        public List<GetWorkingCapitalLoanProductsResponse.GetPaymentAllocation> paymentAllocation;
        public List<GetWorkingCapitalLoanProductsResponse.GetWorkingCapitalCreditAllocation> creditAllocation;

        // Min/max constraints and default values (related detail)
        @Schema(example = "1000.00")
        public BigDecimal minPrincipal;
        @Schema(example = "10000.00")
        public BigDecimal principal;
        @Schema(example = "50000.00")
        public BigDecimal maxPrincipal;
        @Schema(example = "0.5")
        public BigDecimal minPeriodPaymentRate;
        @Schema(example = "1.0")
        public BigDecimal periodPaymentRate;
        @Schema(example = "2.0")
        public BigDecimal maxPeriodPaymentRate;
        @Schema(example = "20.0", description = "Minimum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal minAnnualEir;
        @Schema(example = "50.0", description = "Maximum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal maxAnnualEir;
        @Schema(example = "10.0", description = "Minimum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal minPaymentAmount;
        @Schema(example = "100.0", description = "Maximum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal maxPaymentAmount;
        @Schema(example = "47.22", description = "Configured payment amount per repayment period. Only for PAYMENT_AMOUNT strategy.")
        public BigDecimal paymentAmount;
        @Schema(example = "43.7562", description = "Configured annual EIR percentage. Only for ANNUAL_EIR strategy.")
        public BigDecimal annualEir;
        @Schema(description = "Payment amount calculation strategy: TPV, ANNUAL_EIR or PAYMENT_AMOUNT. Decides which of "
                + "periodPaymentRate, annualEir and paymentAmount (with their min/max) apply.")
        public StringEnumOptionData paymentAmountCalculationStrategy;
        @Schema(example = "0.0")
        public BigDecimal discount;
        @Schema(example = "30")
        public Integer repaymentEvery;
        public StringEnumOptionData repaymentFrequencyType;
        @Schema(description = "Working capital breach (1:1 parity with delinquencyBucket)")
        public GetWorkingCapitalLoanProductsResponse.GetWorkingCapitalLoanBreach breach;
        @Schema(example = "1")
        public Integer delinquencyGraceDays;
        public StringEnumOptionData delinquencyStartType;
        public GetWorkingCapitalLoanNearBreach nearBreach;
        @Schema(example = "0", description = "Number of days to shift the start of the first breach schedule period after disbursement")
        public Integer breachGraceDays;
        public StringEnumOptionData breachStartType;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the delinquency range period that "
                + "contains the chargeback date")
        public Boolean chargebackRaisesDelinquencyMinimumPayment;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the breach period that "
                + "contains the chargeback date")
        public Boolean chargebackRaisesBreachMinimumPayment;

        // Configurable attributes
        public GetWorkingCapitalLoanProductsResponse.GetConfigurableAttributes allowAttributeOverrides;

        // Accounting
        public StringEnumOptionData accountingRule;
        public Map<String, GLAccountData> accountingMappings;
        public List<PaymentTypeToGLAccountMapper> paymentChannelToFundSourceMappings;
        public List<ChargeToGLAccountMapper> feeToIncomeAccountMappings;
        public List<ChargeToGLAccountMapper> penaltyToIncomeAccountMappings;
        public List<AdvancedMappingToExpenseAccountData> chargeOffReasonToExpenseAccountMappings;
        public List<AdvancedMappingToExpenseAccountData> writeOffReasonsToExpenseMappings;
    }

    @Schema(description = "PutWorkingCapitalLoanProductsProductIdRequest")
    public static final class PutWorkingCapitalLoanProductsProductIdRequest {

        private PutWorkingCapitalLoanProductsProductIdRequest() {}

        // Details category
        @Schema(example = "Working Capital Product 1 Updated")
        public String name;
        @Schema(example = "WCP1")
        public String shortName;
        @Schema(example = "Updated Working Capital Loan Product for merchants")
        public String description;
        @Schema(example = "2075e308-d4a8-44d9-8203-f5a947b8c2f4")
        public String externalId;
        @Schema(example = "3")
        public Long fundId;
        @Schema(example = "10 July 2022")
        public String startDate;
        @Schema(example = "10 July 2025")
        public String closeDate;

        // Currency
        @Schema(example = "USD")
        public String currencyCode;
        @Schema(example = "2")
        public Integer digitsAfterDecimal;
        @Schema(example = "1")
        public Integer inMultiplesOf;

        // Core product parameters (related detail)
        @Schema(example = "EIR", allowableValues = { "EIR", "FLAT" })
        public String amortizationType;
        @Schema(example = "1")
        public Long delinquencyBucketId;
        @Schema(example = "365")
        public Integer npvDayCount;

        // Payment allocation
        @Schema(description = "Replaces the payment allocation rules; null or no value keeps them")
        public List<PostWorkingCapitalLoanProductsRequest.PostPaymentAllocation> paymentAllocation;

        @Schema(description = "Replaces the credit allocation rules; an empty list removes them, null or no value keeps them. "
                + "Existing loans keep their own rules.")
        public List<PostWorkingCapitalLoanProductsRequest.PostWorkingCapitalCreditAllocation> creditAllocation;

        // Min/max constraints and default values (related detail)
        @Schema(example = "1000.00")
        public BigDecimal minPrincipal;
        @Schema(example = "10000.00")
        public BigDecimal principal;
        @Schema(example = "50000.00")
        public BigDecimal maxPrincipal;
        @Schema(example = "0.5")
        public BigDecimal minPeriodPaymentRate;
        @Schema(example = "1.0")
        public BigDecimal periodPaymentRate;
        @Schema(example = "2.0")
        public BigDecimal maxPeriodPaymentRate;
        @Schema(example = "20.0", description = "Minimum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal minAnnualEir;
        @Schema(example = "50.0", description = "Maximum annual EIR percentage. Optional; only for ANNUAL_EIR strategy.")
        public BigDecimal maxAnnualEir;
        @Schema(example = "10.0", description = "Minimum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal minPaymentAmount;
        @Schema(example = "100.0", description = "Maximum payment amount per repayment period. Optional; only for PAYMENT_AMOUNT strategy.")
        public BigDecimal maxPaymentAmount;
        @Schema(example = "47.22", description = "Payment amount per repayment period, at most the currency's decimal precision. "
                + "Required when strategy is PAYMENT_AMOUNT.")
        public BigDecimal paymentAmount;
        @Schema(example = "43.7562", description = "Annual EIR percentage (6 decimal places max). Required when strategy is ANNUAL_EIR.")
        public BigDecimal annualEir;
        @Schema(example = "PAYMENT_AMOUNT", allowableValues = { "TPV", "ANNUAL_EIR", "PAYMENT_AMOUNT" }, description = "Switches the "
                + "payment amount calculation strategy. The inputs of the other strategies (periodPaymentRate, annualEir, paymentAmount "
                + "and their min/max) are cleared, so the request must carry the new strategy's input.")
        public String paymentAmountCalculationStrategy;
        @Schema(example = "0.0")
        public BigDecimal discount;
        @Schema(example = "30")
        public Integer repaymentEvery;
        @Schema(example = "DAYS", allowableValues = { "DAYS", "WEEKS", "MONTHS", "YEARS" }, description = "Unit of the repayment "
                + "period, which is repaymentEvery of these. DAYS, WEEKS and MONTHS are supported; YEARS is rejected.")
        public String repaymentFrequencyType;
        @Schema(example = "1")
        public Long breachId;
        @Schema(example = "1")
        public Integer delinquencyGraceDays;
        @Schema(example = "LOAN_CREATION", description = "Delinquency start type: LOAN_CREATION or DISBURSEMENT")
        public String delinquencyStartType;
        @Schema(example = "1")
        public Long nearBreachId;
        @Schema(example = "0", description = "Number of days to shift the start of the first breach schedule period after disbursement")
        public Integer breachGraceDays;
        @Schema(example = "DISBURSEMENT", description = "Breach start type: LOAN_CREATION or DISBURSEMENT")
        public String breachStartType;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the delinquency range period that "
                + "contains the chargeback date. A change applies only to loans created after it")
        public Boolean chargebackRaisesDelinquencyMinimumPayment;
        @Schema(example = "true", description = "Whether a chargeback raises the minimum payment of the breach period that "
                + "contains the chargeback date. A change applies only to loans created after it")
        public Boolean chargebackRaisesBreachMinimumPayment;

        // Configurable attributes
        public PostWorkingCapitalLoanProductsRequest.PostAllowAttributeOverrides allowAttributeOverrides;

        // Accounting
        @Schema(example = "ACC_DEF_REV_AM", description = "NONE or ACC_DEF_REV_AM", allowableValues = { "NONE", "ACC_DEF_REV_AM" })
        public String accountingRule;
        @Schema(example = "1")
        public Long fundSourceAccountId;
        @Schema(example = "2")
        public Long loanPortfolioAccountId;
        @Schema(example = "3")
        public Long transfersInSuspenseAccountId;
        @Schema(example = "4")
        public Long deferredIncomeLiabilityAccountId;
        @Schema(example = "5")
        public Long incomeFromDiscountFeeAccountId;
        @Schema(example = "6")
        public Long incomeFromFeeAccountId;
        @Schema(example = "6")
        public Long incomeFromPenaltyAccountId;
        @Schema(example = "7")
        public Long incomeFromRecoveryAccountId;
        @Schema(example = "8")
        public Long writeOffAccountId;
        @Schema(example = "9")
        public Long overpaymentLiabilityAccountId;
        @Schema(example = "10")
        public Long incomeFromChargeOffFeesAccountId;
        @Schema(example = "11")
        public Long incomeFromChargeOffPenaltyAccountId;
        @Schema(example = "12")
        public Long incomeFromGoodwillCreditFeesAccountId;
        @Schema(example = "13")
        public Long incomeFromGoodwillCreditPenaltyAccountId;
        @Schema(example = "16")
        public Long goodwillCreditAccountId;
        @Schema(example = "17")
        public Long chargeOffExpenseAccountId;
        @Schema(example = "18")
        public Long chargeOffFraudExpenseAccountId;
        @Schema(example = "19")
        public Long receivableFeeAccountId;
        @Schema(example = "20")
        public Long receivablePenaltyAccountId;
        public List<PostWorkingCapitalLoanProductsRequest.WorkingCapitalLoanPaymentChannelToFundSourceMappings> paymentChannelToFundSourceMappings;
        public List<PostWorkingCapitalLoanProductsRequest.WorkingCapitalLoanProductChargeToGLAccountMapper> feeToIncomeAccountMappings;
        public List<PostWorkingCapitalLoanProductsRequest.WorkingCapitalLoanProductChargeToGLAccountMapper> penaltyToIncomeAccountMappings;
        public List<PostWorkingCapitalLoanProductsRequest.WorkingCapitalPostChargeOffReasonToExpenseAccountMappings> chargeOffReasonToExpenseAccountMappings;
        public List<PostWorkingCapitalLoanProductsRequest.WorkingCapitalPostWriteOffReasonToExpenseAccountMappings> writeOffReasonsToExpenseMappings;

        @Schema(example = "en_GB")
        public String locale;
        @Schema(example = "dd MMMM yyyy")
        public String dateFormat;
    }

    @Schema(description = "PutWorkingCapitalLoanProductsProductIdResponse")
    public static final class PutWorkingCapitalLoanProductsProductIdResponse {

        private PutWorkingCapitalLoanProductsProductIdResponse() {}

        static final class PutWorkingCapitalLoanProductChanges {

            private PutWorkingCapitalLoanProductChanges() {}

            @Schema(example = "Working Capital Product 1 Updated")
            public String name;
            @Schema(example = "en_GB")
            public String locale;
        }

        @Schema(example = "1")
        public Long resourceId;
        public PutWorkingCapitalLoanProductChanges changes;
    }

    @Schema(description = "DeleteWorkingCapitalLoanProductsProductIdResponse")
    public static final class DeleteWorkingCapitalLoanProductsProductIdResponse {

        private DeleteWorkingCapitalLoanProductsProductIdResponse() {}

        @Schema(example = "1")
        public Long resourceId;
    }
}
