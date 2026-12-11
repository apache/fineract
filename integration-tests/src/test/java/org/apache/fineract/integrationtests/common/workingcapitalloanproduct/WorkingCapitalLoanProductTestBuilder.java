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
package org.apache.fineract.integrationtests.common.workingcapitalloanproduct;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.models.PaymentAllocationOrder;
import org.apache.fineract.client.models.PostAllowAttributeOverrides;
import org.apache.fineract.client.models.PostPaymentAllocation;
import org.apache.fineract.client.models.PostWorkingCapitalCreditAllocation;
import org.apache.fineract.client.models.PostWorkingCapitalLoanProductsRequest;
import org.apache.fineract.client.models.PostWorkingCapitalLoanProductsRequest.AccountingRuleEnum;
import org.apache.fineract.client.models.PutWorkingCapitalLoanProductsProductIdRequest;
import org.apache.fineract.client.models.WorkingCapitalCreditAllocationOrder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;

@Slf4j
public class WorkingCapitalLoanProductTestBuilder {

    private static final String DEFAULT_NAME = "Test WCP Product";
    private static final String DEFAULT_SHORT_NAME = "TWCP";
    private static final String DEFAULT_CURRENCY_CODE = "USD";
    private static final Integer DEFAULT_DECIMAL_PLACE = 2;
    private static final Integer DEFAULT_CURRENCY_IN_MULTIPLES_OF = 1;
    private static final String DEFAULT_AMORTIZATION = WorkingCapitalAmortizationType.EIR.name();
    private static final Integer DEFAULT_NPV_DAY_COUNT = 360;
    private static final BigDecimal DEFAULT_PRINCIPAL_AMOUNT = BigDecimal.valueOf(10000);
    public static final BigDecimal DEFAULT_PERIOD_PAYMENT_RATE_PERCENT = BigDecimal.valueOf(18);
    public static final BigDecimal DEFAULT_MIN_PERIOD_PAYMENT_RATE_PERCENT = BigDecimal.valueOf(5);
    public static final BigDecimal DEFAULT_MAX_PERIOD_PAYMENT_RATE_PERCENT = BigDecimal.valueOf(25);
    private static final Integer DEFAULT_PERIOD_PAYMENT_FREQUENCY = 1;
    private static final String DEFAULT_PERIOD_PAYMENT_FREQUENCY_TYPE = WorkingCapitalLoanPeriodFrequencyType.DAYS.name();
    private static final List<String> DEFAULT_PAYMENT_ALLOCATION_TYPES = List.of("DUE_PENALTY", "DUE_FEE", "DUE_PRINCIPAL",
            "IN_ADVANCE_PENALTY", "IN_ADVANCE_FEE", "IN_ADVANCE_PRINCIPAL");
    private static final AccountingRuleEnum DEFAULT_ACCOUNTING_RULE = AccountingRuleEnum.NONE;

    private String name = DEFAULT_NAME;
    private String shortName = DEFAULT_SHORT_NAME;
    private String description;
    private Long fundId;
    private String externalId;
    private String currencyCode = DEFAULT_CURRENCY_CODE;
    private Integer decimalPlace = DEFAULT_DECIMAL_PLACE;
    private Integer currencyInMultiplesOf = DEFAULT_CURRENCY_IN_MULTIPLES_OF;
    private String amortizationType = DEFAULT_AMORTIZATION;
    private Long delinquencyBucketId;
    private Integer npvDayCount = DEFAULT_NPV_DAY_COUNT;
    private BigDecimal principalAmountMin;
    private BigDecimal principalAmountDefault = DEFAULT_PRINCIPAL_AMOUNT;
    private BigDecimal principalAmountMax;
    private BigDecimal minPeriodPaymentRate;
    private BigDecimal periodPaymentRate = DEFAULT_PERIOD_PAYMENT_RATE_PERCENT;
    private BigDecimal maxPeriodPaymentRate;
    private String paymentAmountCalculationStrategy;
    private BigDecimal annualEir;
    private BigDecimal minAnnualEir;
    private BigDecimal maxAnnualEir;
    private BigDecimal paymentAmount;
    private BigDecimal minPaymentAmount;
    private BigDecimal maxPaymentAmount;
    private BigDecimal discount;
    private Integer repaymentEvery = DEFAULT_PERIOD_PAYMENT_FREQUENCY;
    private String repaymentFrequencyType = DEFAULT_PERIOD_PAYMENT_FREQUENCY_TYPE;
    private Long breachId;
    private List<String> paymentAllocationTypes = DEFAULT_PAYMENT_ALLOCATION_TYPES;
    private final List<PostPaymentAllocation> additionalPaymentAllocations = new ArrayList<>();
    private List<PostWorkingCapitalCreditAllocation> creditAllocation;
    private Map<String, Boolean> allowAttributeOverrides;
    private Integer delinquencyGraceDays;
    private String delinquencyStartType;
    private Integer breachGraceDays;
    private String breachStartType;
    private AccountingRuleEnum accountingRule = DEFAULT_ACCOUNTING_RULE;
    private Long nearBreachId;

    // GL account IDs for accrual with deferred revenue amortization accounting
    private Long fundSourceAccountId;
    private Long loanPortfolioAccountId;
    private Long transfersInSuspenseAccountId;
    private Long incomeFromDiscountFeeAccountId;
    private Long receivableFeeAccountId;
    private Long receivablePenaltyAccountId;
    private Long incomeFromFeeAccountId;
    private Long incomeFromPenaltyAccountId;
    private Long incomeFromRecoveryAccountId;
    private Long writeOffAccountId;
    private Long overpaymentLiabilityAccountId;
    private Long deferredIncomeLiabilityAccountId;
    private Long chargeOffExpenseAccountId;
    private Long incomeFromChargeOffFeesAccountId;
    private Long incomeFromChargeOffPenaltyAccountId;
    private Long goodwillCreditAccountId;

    public WorkingCapitalLoanProductTestBuilder withName(final String name) {
        this.name = name;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withShortName(final String shortName) {
        this.shortName = shortName;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDescription(final String description) {
        this.description = description;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withFundId(final Long fundId) {
        this.fundId = fundId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withExternalId(final String externalId) {
        this.externalId = externalId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withCurrencyCode(final String currencyCode) {
        this.currencyCode = currencyCode;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDecimalPlace(final Integer decimalPlace) {
        this.decimalPlace = decimalPlace;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withCurrencyInMultiplesOf(final Integer currencyInMultiplesOf) {
        this.currencyInMultiplesOf = currencyInMultiplesOf;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withAmortizationType(final String amortizationType) {
        this.amortizationType = amortizationType;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDelinquencyBucketId(final Long delinquencyBucketId) {
        this.delinquencyBucketId = delinquencyBucketId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withNpvDayCount(final Integer npvDayCount) {
        this.npvDayCount = npvDayCount;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPaymentAllocationTypes(final List<String> paymentAllocationTypes) {
        this.paymentAllocationTypes = paymentAllocationTypes;
        return this;
    }

    /**
     * Adds a payment allocation rule scoped to a specific transaction type (e.g. GOODWILL_CREDIT, CHARGE_ADJUSTMENT),
     * on top of the DEFAULT rule. {@code allocationOrder} must contain every
     * {@link org.apache.fineract.client.models.PaymentAllocationOrder} rule exactly once.
     */
    public WorkingCapitalLoanProductTestBuilder withPaymentAllocationForTransactionType(
            final PostPaymentAllocation.TransactionTypeEnum transactionType, final List<String> allocationOrder) {
        this.additionalPaymentAllocations.add(buildPaymentAllocationEntry(transactionType, allocationOrder));
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPrincipalAmountMin(final BigDecimal principalAmountMin) {
        this.principalAmountMin = principalAmountMin;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPrincipalAmountDefault(final BigDecimal principalAmountDefault) {
        this.principalAmountDefault = principalAmountDefault;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPrincipalAmountMax(final BigDecimal principalAmountMax) {
        this.principalAmountMax = principalAmountMax;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withMinPeriodPaymentRate(final BigDecimal minPeriodPaymentRate) {
        this.minPeriodPaymentRate = minPeriodPaymentRate;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPeriodPaymentRate(final BigDecimal periodPaymentRate) {
        this.periodPaymentRate = periodPaymentRate;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withMaxPeriodPaymentRate(final BigDecimal maxPeriodPaymentRate) {
        this.maxPeriodPaymentRate = maxPeriodPaymentRate;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPaymentAmountCalculationStrategy(final String paymentAmountCalculationStrategy) {
        this.paymentAmountCalculationStrategy = paymentAmountCalculationStrategy;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withAnnualEir(final BigDecimal annualEir) {
        this.annualEir = annualEir;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withMinAnnualEir(final BigDecimal minAnnualEir) {
        this.minAnnualEir = minAnnualEir;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withMaxAnnualEir(final BigDecimal maxAnnualEir) {
        this.maxAnnualEir = maxAnnualEir;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withPaymentAmount(final BigDecimal paymentAmount) {
        this.paymentAmount = paymentAmount;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withMinPaymentAmount(final BigDecimal minPaymentAmount) {
        this.minPaymentAmount = minPaymentAmount;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withMaxPaymentAmount(final BigDecimal maxPaymentAmount) {
        this.maxPaymentAmount = maxPaymentAmount;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDiscount(final BigDecimal discount) {
        this.discount = discount;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withRepaymentEvery(final Integer repaymentEvery) {
        this.repaymentEvery = repaymentEvery;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withRepaymentFrequencyType(final String repaymentFrequencyType) {
        this.repaymentFrequencyType = repaymentFrequencyType;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withBreachId(final Long breachId) {
        this.breachId = breachId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withNearBreachId(final Long nearBreachId) {
        this.nearBreachId = nearBreachId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withAllowAttributeOverrides(final Map<String, Boolean> allowAttributeOverrides) {
        this.allowAttributeOverrides = allowAttributeOverrides;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDelinquencyGraceDays(final Integer delinquencyGraceDays) {
        this.delinquencyGraceDays = delinquencyGraceDays;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDelinquencyStartType(final String delinquencyStartType) {
        this.delinquencyStartType = delinquencyStartType;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withBreachGraceDays(final Integer breachGraceDays) {
        this.breachGraceDays = breachGraceDays;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withBreachStartType(final String breachStartType) {
        this.breachStartType = breachStartType;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withAccountingRule(final AccountingRuleEnum accountingRule) {
        this.accountingRule = accountingRule;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withFundSourceAccountId(final Long fundSourceAccountId) {
        this.fundSourceAccountId = fundSourceAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withLoanPortfolioAccountId(final Long loanPortfolioAccountId) {
        this.loanPortfolioAccountId = loanPortfolioAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withTransfersInSuspenseAccountId(final Long transfersInSuspenseAccountId) {
        this.transfersInSuspenseAccountId = transfersInSuspenseAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withIncomeFromDiscountFeeAccountId(final Long incomeFromDiscountFeeAccountId) {
        this.incomeFromDiscountFeeAccountId = incomeFromDiscountFeeAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withReceivableFeeAccountId(final Long receivableFeeAccountId) {
        this.receivableFeeAccountId = receivableFeeAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withReceivablePenaltyAccountId(final Long receivablePenaltyAccountId) {
        this.receivablePenaltyAccountId = receivablePenaltyAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withIncomeFromFeeAccountId(final Long incomeFromFeeAccountId) {
        this.incomeFromFeeAccountId = incomeFromFeeAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withIncomeFromPenaltyAccountId(final Long incomeFromPenaltyAccountId) {
        this.incomeFromPenaltyAccountId = incomeFromPenaltyAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withIncomeFromRecoveryAccountId(final Long incomeFromRecoveryAccountId) {
        this.incomeFromRecoveryAccountId = incomeFromRecoveryAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withWriteOffAccountId(final Long writeOffAccountId) {
        this.writeOffAccountId = writeOffAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withOverpaymentLiabilityAccountId(final Long overpaymentLiabilityAccountId) {
        this.overpaymentLiabilityAccountId = overpaymentLiabilityAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withDeferredIncomeLiabilityAccountId(final Long deferredIncomeLiabilityAccountId) {
        this.deferredIncomeLiabilityAccountId = deferredIncomeLiabilityAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withChargeOffExpenseAccountId(final Long chargeOffExpenseAccountId) {
        this.chargeOffExpenseAccountId = chargeOffExpenseAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withIncomeFromChargeOffFeesAccountId(final Long incomeFromChargeOffFeesAccountId) {
        this.incomeFromChargeOffFeesAccountId = incomeFromChargeOffFeesAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withIncomeFromChargeOffPenaltyAccountId(final Long incomeFromChargeOffPenaltyAccountId) {
        this.incomeFromChargeOffPenaltyAccountId = incomeFromChargeOffPenaltyAccountId;
        return this;
    }

    public WorkingCapitalLoanProductTestBuilder withGoodwillCreditAccountId(final Long goodwillCreditAccountId) {
        this.goodwillCreditAccountId = goodwillCreditAccountId;
        return this;
    }

    /**
     * Sets the {@code creditAllocation} parameter; null leaves it out of the request.
     */
    public WorkingCapitalLoanProductTestBuilder withCreditAllocation(final List<PostWorkingCapitalCreditAllocation> creditAllocation) {
        this.creditAllocation = creditAllocation;
        return this;
    }

    /** A chargeback credit allocation rule with the PRINCIPAL_ONLY strategy. */
    public static PostWorkingCapitalCreditAllocation principalOnlyChargebackRule() {
        return new PostWorkingCapitalCreditAllocation().transactionType("CHARGEBACK").creditAllocationStrategy("PRINCIPAL_ONLY");
    }

    /**
     * A chargeback credit allocation rule with the RULE_BASED strategy and the given allocation order (order 1, 2,
     * ...).
     */
    public static PostWorkingCapitalCreditAllocation ruleBasedChargebackRule(final String... allocationOrder) {
        return new PostWorkingCapitalCreditAllocation().transactionType("CHARGEBACK").creditAllocationStrategy("RULE_BASED")
                .creditAllocationOrder(IntStream.range(0, allocationOrder.length).mapToObj(
                        index -> new WorkingCapitalCreditAllocationOrder().creditAllocationRule(allocationOrder[index]).order(index + 1))
                        .toList());
    }

    public PostWorkingCapitalLoanProductsRequest build() {
        final PostWorkingCapitalLoanProductsRequest request = new PostWorkingCapitalLoanProductsRequest();
        populateCommonFields(request);
        setPaymentAllocation(request);
        request.setCreditAllocation(this.creditAllocation);
        setAllowAttributeOverrides(request);
        return request;
    }

    public PutWorkingCapitalLoanProductsProductIdRequest buildUpdateRequest() {
        final PutWorkingCapitalLoanProductsProductIdRequest request = new PutWorkingCapitalLoanProductsProductIdRequest();
        populateCommonFields(request);
        setPaymentAllocation(request);
        request.setCreditAllocation(this.creditAllocation);
        setAllowAttributeOverrides(request);
        return request;
    }

    private void populateCommonFields(final PostWorkingCapitalLoanProductsRequest request) {
        request.setName(this.name);
        request.setShortName(this.shortName);
        request.setDescription(this.description);
        request.setFundId(this.fundId);
        request.setExternalId(this.externalId);
        request.setCurrencyCode(this.currencyCode);
        request.setDigitsAfterDecimal(this.decimalPlace);
        request.setInMultiplesOf(this.currencyInMultiplesOf);
        if (this.amortizationType != null) {
            request.setAmortizationType(PostWorkingCapitalLoanProductsRequest.AmortizationTypeEnum.valueOf(this.amortizationType));
        }
        request.setDelinquencyBucketId(this.delinquencyBucketId);
        request.setNpvDayCount(this.npvDayCount);
        request.setMinPrincipal(this.principalAmountMin);
        request.setPrincipal(this.principalAmountDefault);
        request.setMaxPrincipal(this.principalAmountMax);
        request.setMinPeriodPaymentRate(this.minPeriodPaymentRate);
        request.setPeriodPaymentRate(this.periodPaymentRate);
        request.setMaxPeriodPaymentRate(this.maxPeriodPaymentRate);
        if (this.paymentAmountCalculationStrategy != null) {
            request.setPaymentAmountCalculationStrategy(PostWorkingCapitalLoanProductsRequest.PaymentAmountCalculationStrategyEnum
                    .valueOf(this.paymentAmountCalculationStrategy));
        }
        request.setAnnualEir(this.annualEir);
        request.setMinAnnualEir(this.minAnnualEir);
        request.setMaxAnnualEir(this.maxAnnualEir);
        request.setPaymentAmount(this.paymentAmount);
        request.setMinPaymentAmount(this.minPaymentAmount);
        request.setMaxPaymentAmount(this.maxPaymentAmount);
        request.setDiscount(this.discount);
        request.setRepaymentEvery(this.repaymentEvery);
        if (this.repaymentFrequencyType != null) {
            request.setRepaymentFrequencyType(
                    PostWorkingCapitalLoanProductsRequest.RepaymentFrequencyTypeEnum.valueOf(this.repaymentFrequencyType));
        }
        request.setDelinquencyGraceDays(this.delinquencyGraceDays);
        request.setDelinquencyStartType(this.delinquencyStartType);
        request.setBreachGraceDays(this.breachGraceDays);
        request.setBreachStartType(this.breachStartType);
        request.setBreachId(this.breachId);
        request.setAccountingRule(this.accountingRule);
        request.setNearBreachId(this.nearBreachId);
        request.setFundSourceAccountId(this.fundSourceAccountId);
        request.setLoanPortfolioAccountId(this.loanPortfolioAccountId);
        request.setTransfersInSuspenseAccountId(this.transfersInSuspenseAccountId);
        request.setIncomeFromDiscountFeeAccountId(this.incomeFromDiscountFeeAccountId);
        request.setReceivableFeeAccountId(this.receivableFeeAccountId);
        request.setReceivablePenaltyAccountId(this.receivablePenaltyAccountId);
        request.setIncomeFromFeeAccountId(this.incomeFromFeeAccountId);
        request.setIncomeFromPenaltyAccountId(this.incomeFromPenaltyAccountId);
        request.setIncomeFromRecoveryAccountId(this.incomeFromRecoveryAccountId);
        request.setWriteOffAccountId(this.writeOffAccountId);
        request.setOverpaymentLiabilityAccountId(this.overpaymentLiabilityAccountId);
        request.setDeferredIncomeLiabilityAccountId(this.deferredIncomeLiabilityAccountId);
        request.setChargeOffExpenseAccountId(this.chargeOffExpenseAccountId);
        request.setIncomeFromChargeOffFeesAccountId(this.incomeFromChargeOffFeesAccountId);
        request.setIncomeFromChargeOffPenaltyAccountId(this.incomeFromChargeOffPenaltyAccountId);
        request.setGoodwillCreditAccountId(this.goodwillCreditAccountId);
        request.setLocale("en_US");
        request.setDateFormat("yyyy-MM-dd");
    }

    private void populateCommonFields(final PutWorkingCapitalLoanProductsProductIdRequest request) {
        request.setName(this.name);
        request.setShortName(this.shortName);
        request.setDescription(this.description);
        request.setFundId(this.fundId);
        request.setCurrencyCode(this.currencyCode);
        request.setDigitsAfterDecimal(this.decimalPlace);
        request.setInMultiplesOf(this.currencyInMultiplesOf);
        if (this.amortizationType != null) {
            request.setAmortizationType(PutWorkingCapitalLoanProductsProductIdRequest.AmortizationTypeEnum.valueOf(this.amortizationType));
        }
        request.setDelinquencyBucketId(this.delinquencyBucketId);
        request.setNpvDayCount(this.npvDayCount);
        request.setMinPrincipal(this.principalAmountMin);
        request.setPrincipal(this.principalAmountDefault);
        request.setMaxPrincipal(this.principalAmountMax);
        request.setMinPeriodPaymentRate(this.minPeriodPaymentRate);
        request.setPeriodPaymentRate(this.periodPaymentRate);
        request.setMaxPeriodPaymentRate(this.maxPeriodPaymentRate);
        request.setDiscount(this.discount);
        request.setRepaymentEvery(this.repaymentEvery);
        if (this.repaymentFrequencyType != null) {
            request.setRepaymentFrequencyType(
                    PutWorkingCapitalLoanProductsProductIdRequest.RepaymentFrequencyTypeEnum.valueOf(this.repaymentFrequencyType));
        }
        request.setDelinquencyGraceDays(this.delinquencyGraceDays);
        request.setDelinquencyStartType(this.delinquencyStartType);
        request.setBreachGraceDays(this.breachGraceDays);
        request.setBreachStartType(this.breachStartType);
        request.setBreachId(this.breachId);
        if (this.accountingRule != null) {
            request.setAccountingRule(PutWorkingCapitalLoanProductsProductIdRequest.AccountingRuleEnum.valueOf(this.accountingRule.name()));
        }
        request.setNearBreachId(this.nearBreachId);
        request.setLocale("en_US");
        request.setDateFormat("yyyy-MM-dd");
    }

    private void setPaymentAllocation(final PostWorkingCapitalLoanProductsRequest request) {
        final List<PostPaymentAllocation> allocations = buildPaymentAllocations();
        if (!allocations.isEmpty()) {
            request.setPaymentAllocation(allocations);
        }
    }

    private void setPaymentAllocation(final PutWorkingCapitalLoanProductsProductIdRequest request) {
        final List<PostPaymentAllocation> allocations = buildPaymentAllocations();
        if (!allocations.isEmpty()) {
            request.setPaymentAllocation(allocations);
        }
    }

    private List<PostPaymentAllocation> buildPaymentAllocations() {
        final List<PostPaymentAllocation> allocations = new ArrayList<>();
        if (this.paymentAllocationTypes != null && !this.paymentAllocationTypes.isEmpty()) {
            allocations.add(buildPaymentAllocationEntry(PostPaymentAllocation.TransactionTypeEnum.DEFAULT, this.paymentAllocationTypes));
        }
        allocations.addAll(this.additionalPaymentAllocations);
        return allocations;
    }

    private static PostPaymentAllocation buildPaymentAllocationEntry(final PostPaymentAllocation.TransactionTypeEnum transactionType,
            final List<String> allocationOrder) {
        final PostPaymentAllocation paymentAllocation = new PostPaymentAllocation();
        paymentAllocation.setTransactionType(transactionType);
        paymentAllocation.setPaymentAllocationOrder(IntStream.range(0, allocationOrder.size()).mapToObj(index -> {
            PaymentAllocationOrder paymentAllocationOrder = new PaymentAllocationOrder();
            paymentAllocationOrder.setOrder(index + 1);
            paymentAllocationOrder.setPaymentAllocationRule(allocationOrder.get(index));
            return paymentAllocationOrder;
        }).toList());
        return paymentAllocation;
    }

    private void setAllowAttributeOverrides(final PostWorkingCapitalLoanProductsRequest request) {
        PostAllowAttributeOverrides defaultAllowAttributeOverrides = buildPostAllowAttributeOverrides();
        request.setAllowAttributeOverrides(defaultAllowAttributeOverrides);
    }

    private void setAllowAttributeOverrides(final PutWorkingCapitalLoanProductsProductIdRequest request) {
        PostAllowAttributeOverrides defaultAllowAttributeOverrides = buildPostAllowAttributeOverrides();
        request.setAllowAttributeOverrides(defaultAllowAttributeOverrides);
    }

    private PostAllowAttributeOverrides buildPostAllowAttributeOverrides() {
        if (allowAttributeOverrides != null) {
            PostAllowAttributeOverrides defaultAllowAttributeOverrides = new PostAllowAttributeOverrides();
            for (final Map.Entry<String, Boolean> entry : this.allowAttributeOverrides.entrySet()) {
                switch (entry.getKey()) {
                    case "breach" -> defaultAllowAttributeOverrides.breach(entry.getValue());
                    case "delinquencyBucketClassification" ->
                        defaultAllowAttributeOverrides.delinquencyBucketClassification(entry.getValue());
                    case "periodPaymentFrequency" -> defaultAllowAttributeOverrides.periodPaymentFrequency(entry.getValue());
                    case "periodPaymentFrequencyType" -> defaultAllowAttributeOverrides.periodPaymentFrequencyType(entry.getValue());
                    case "discountDefault" -> defaultAllowAttributeOverrides.discountDefault(entry.getValue());
                    default -> throw new IllegalArgumentException("Unknown allow attribute override " + entry.getKey());
                }
            }
            return defaultAllowAttributeOverrides;
        } else {
            return null;
        }
    }
}
