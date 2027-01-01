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
package org.apache.fineract.test.stepdef.loan;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AdvancedPaymentData;
import org.apache.fineract.client.models.ChargeUpdateRequest;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.LoanProductChargeData;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.test.data.AccountingRule;
import org.apache.fineract.test.data.ChargeOffBehaviour;
import org.apache.fineract.test.data.DaysInMonthType;
import org.apache.fineract.test.data.DaysInYearType;
import org.apache.fineract.test.data.RepaymentFrequencyType;
import org.apache.fineract.test.data.accounttype.AccountTypeResolver;
import org.apache.fineract.test.data.accounttype.DefaultAccountType;
import org.apache.fineract.test.factory.LoanProductsRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;

/**
 * Steps for the {@code enableChargeAmortization} flag of a loan product. The charge used is the one created by
 * {@link ChargeAmortizationStepDef}. In the data tables an empty cell means the field is not sent.
 */
@RequiredArgsConstructor
public class LoanProductChargeAmortizationStepDef extends AbstractStepDef {

    private static final String PRODUCT_ID = "chargeAmortizationLoanProductId";
    static final String CUMULATIVE_PRODUCT = "chargeAmortizationLoanProductCumulative";
    private static final String LOCALE_EN = "en";
    private static final String LOAN_SCHEDULE_TYPE = "loanScheduleType";
    private static final String ACCOUNTING_RULE = "accountingRule";
    private static final String ENABLE_CHARGE_AMORTIZATION = "enableChargeAmortization";
    private static final String ENABLE_ACCRUAL_ACTIVITY_POSTING = "enableAccrualActivityPosting";
    private static final String DEFERRED_INCOME_LIABILITY_MAPPED = "deferredIncomeLiabilityMapped";
    private static final String DEFERRED_INCOME_ACCOUNT_TYPE = "deferredIncomeAccountType";
    private static final String ATTACH_CHARGE = "attachCharge";
    private static final String MULTI_DISBURSE = "multiDisburse";
    private static final String IN_ARREARS_TOLERANCE = "inArrearsTolerance";
    private static final String ENABLE_DOWN_PAYMENT = "enableDownPayment";
    private static final String CHARGE_OFF_BEHAVIOUR = "chargeOffBehaviour";
    private static final String PRINCIPAL_BEFORE_FEE = "principalBeforeFee";
    private static final String FUTURE_INSTALLMENT_ALLOCATION_RULE = "futureInstallmentAllocationRule";
    private static final String DAYS_IN_YEAR_TYPE = "daysInYearType";
    private static final String DAYS_IN_MONTH_TYPE = "daysInMonthType";
    private static final String REPAYMENT_FREQUENCY_TYPE = "repaymentFrequencyType";
    private static final String REPAYMENT_EVERY = "repaymentEvery";
    private static final String INTEREST_RECALCULATION = "isInterestRecalculationEnabled";
    private static final String SUPPORTED_FEE_REFUND_TYPES = "supportedFeeRefundTypes";

    private final FineractFeignClient fineractClient;
    private final LoanProductsRequestFactory loanProductsRequestFactory;
    private final AccountTypeResolver accountTypeResolver;

    @When("Admin creates a loan product with the following charge amortization settings:")
    public void createLoanProduct(final DataTable table) {
        final PostLoanProductsRequest request = productRequest(table.asMaps().getFirst());
        final Long productId = ok(() -> fineractClient.loanProducts().createLoanProduct(request)).getResourceId();
        testContext().set(PRODUCT_ID, productId);
        testContext().set(CUMULATIVE_PRODUCT, "CUMULATIVE".equals(cell(table.asMaps().getFirst(), LOAN_SCHEDULE_TYPE)));
    }

    @Then("Creating a loan product with the following charge amortization settings results an error:")
    public void createLoanProductFails(final DataTable table) {
        final Map<String, String> data = table.asMaps().get(0);
        final PostLoanProductsRequest request = productRequest(data);
        assertFailure(fail(() -> fineractClient.loanProducts().createLoanProduct(request)), data);
    }

    @When("Admin updates the loan product with the following charge amortization settings:")
    public void updateLoanProduct(final DataTable table) {
        final PutLoanProductsProductIdRequest request = updateRequest(table.asMaps().get(0));
        ok(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(), request));
    }

    @Then("Updating the loan product with the following charge amortization settings results an error:")
    public void updateLoanProductFails(final DataTable table) {
        final Map<String, String> data = table.asMaps().get(0);
        final PutLoanProductsProductIdRequest request = updateRequest(data);
        assertFailure(fail(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(), request)), data);
    }

    @When("Admin updates the loan product attaching the charge without the currency code in the request")
    public void attachChargeWithoutCurrencyCode() {
        ok(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(), attachChargeOnlyRequest()));
    }

    @Then("Updating the loan product attaching the charge without the currency code in the request results an error:")
    public void attachChargeWithoutCurrencyCodeFails(final DataTable table) {
        final PutLoanProductsProductIdRequest request = attachChargeOnlyRequest();
        assertFailure(fail(() -> fineractClient.loanProducts().updateLoanProduct(createdProductId(), request)), table.asMaps().get(0));
    }

    @Then("The loan product has the charge attached: {string}")
    public void verifyChargeAttached(final String attached) {
        final GetLoanProductsProductIdResponse product = ok(() -> fineractClient.loanProducts().retrieveOneLoanProduct(createdProductId()));
        final boolean found = product.getCharges() != null
                && product.getCharges().stream().anyMatch(charge -> createdChargeId().equals(charge.getId()));
        assertThat(found).as("charge attached to the loan product").isEqualTo(Boolean.parseBoolean(attached));
    }

    @Then("The loan product has charge amortization {string} and the deferred income liability account mapped {string}")
    public void verifyLoanProduct(final String enabled, final String deferredIncomeLiabilityMapped) {
        final GetLoanProductsProductIdResponse product = ok(() -> fineractClient.loanProducts().retrieveOneLoanProduct(createdProductId()));
        assertThat(product.getEnableChargeAmortization()).as(ENABLE_CHARGE_AMORTIZATION).isEqualTo(Boolean.valueOf(enabled));
        final boolean mapped = product.getAccountingMappings() != null
                && product.getAccountingMappings().getDeferredIncomeLiabilityAccount() != null;
        assertThat(mapped).as("deferred income liability account mapped").isEqualTo(Boolean.parseBoolean(deferredIncomeLiabilityMapped));
    }

    @Then("Amortizing the charge over the full loan term results an error:")
    public void amortizeChargeFails(final DataTable table) {
        final ChargeUpdateRequest request = new ChargeUpdateRequest().locale(LOCALE_EN).amortizationPeriodType("FULL_LOAN_TERM");
        assertFailure(fail(() -> fineractClient.charges().updateCharge(createdChargeId(), request)), table.asMaps().get(0));
    }

    private PostLoanProductsRequest productRequest(final Map<String, String> data) {
        final PostLoanProductsRequest request = "CUMULATIVE".equals(cell(data, LOAN_SCHEDULE_TYPE))
                ? loanProductsRequestFactory.defaultLoanProductsRequestLP1()
                : loanProductsRequestFactory.defaultLoanProductsRequestLP2EmiAdvancedPaymentAllocation();
        final String accountingRule = cell(data, ACCOUNTING_RULE);
        if (accountingRule != null) {
            request.accountingRule(AccountingRule.valueOf(accountingRule).value);
            if (!accountingRule.startsWith("ACCRUAL")) {
                // accrual activity posting may not even be sent for a product without accrual accounting
                request.enableAccrualActivityPosting(null);
            }
        }
        final String enableAccrualActivityPosting = cell(data, ENABLE_ACCRUAL_ACTIVITY_POSTING);
        if (enableAccrualActivityPosting != null) {
            request.enableAccrualActivityPosting(Boolean.valueOf(enableAccrualActivityPosting));
        }
        final String enableChargeAmortization = cell(data, ENABLE_CHARGE_AMORTIZATION);
        request.enableChargeAmortization(enableChargeAmortization == null ? null : Boolean.valueOf(enableChargeAmortization)) //
                .deferredIncomeLiabilityAccountId(deferredIncomeLiabilityAccountId(data)) //
                .charges(Boolean.parseBoolean(cell(data, ATTACH_CHARGE)) ? List.of(new LoanProductChargeData().id(createdChargeId()))
                        : List.of());
        if (accountingRule != null && accountingRule.startsWith("ACCRUAL")) {
            request.chargeOffReasonToExpenseAccountMappings(loanProductsRequestFactory.defaultChargeOffReasonToExpenseAccountMappings());
        }
        if (Boolean.parseBoolean(cell(data, MULTI_DISBURSE))) {
            // Expected tranches so TRANCHE_DISBURSEMENT charges are created per tranche at submit.
            request.multiDisburseLoan(true).disallowExpectedDisbursements(false).maxTrancheCount(10);
        }
        final String inArrearsTolerance = cell(data, IN_ARREARS_TOLERANCE);
        if (inArrearsTolerance != null) {
            request.inArrearsTolerance(Integer.valueOf(inArrearsTolerance));
        }
        if (Boolean.parseBoolean(cell(data, ENABLE_DOWN_PAYMENT))) {
            request.enableDownPayment(true).enableAutoRepaymentForDownPayment(true)
                    .disbursedAmountPercentageForDownPayment(new BigDecimal("25"));
        }
        final String chargeOffBehaviour = cell(data, CHARGE_OFF_BEHAVIOUR);
        if (chargeOffBehaviour != null) {
            request.chargeOffBehaviour(ChargeOffBehaviour.valueOf(chargeOffBehaviour).value);
        }
        if (Boolean.parseBoolean(cell(data, PRINCIPAL_BEFORE_FEE))) {
            request.getPaymentAllocation().forEach(LoanProductChargeAmortizationStepDef::allocatePrincipalBeforeFee);
        }
        final String futureInstallmentAllocationRule = cell(data, FUTURE_INSTALLMENT_ALLOCATION_RULE);
        if (futureInstallmentAllocationRule != null) {
            request.getPaymentAllocation()
                    .forEach(allocation -> allocation.setFutureInstallmentAllocationRule(futureInstallmentAllocationRule));
        }
        final String daysInYearType = cell(data, DAYS_IN_YEAR_TYPE);
        if (daysInYearType != null) {
            request.daysInYearType(DaysInYearType.valueOf(daysInYearType).value);
        }
        final String daysInMonthType = cell(data, DAYS_IN_MONTH_TYPE);
        if (daysInMonthType != null) {
            request.daysInMonthType(DaysInMonthType.valueOf(daysInMonthType).value);
        }
        final String repaymentFrequencyType = cell(data, REPAYMENT_FREQUENCY_TYPE);
        if (repaymentFrequencyType != null) {
            request.repaymentFrequencyType(RepaymentFrequencyType.valueOf(repaymentFrequencyType).value.longValue());
        }
        final String repaymentEvery = cell(data, REPAYMENT_EVERY);
        if (repaymentEvery != null) {
            request.repaymentEvery(Integer.valueOf(repaymentEvery));
        }
        if (Boolean.parseBoolean(cell(data, INTEREST_RECALCULATION))) {
            request.isInterestRecalculationEnabled(true).preClosureInterestCalculationStrategy(1).rescheduleStrategyMethod(4)
                    .interestRecalculationCompoundingMethod(0).recalculationRestFrequencyType(2).recalculationRestFrequencyInterval(1);
        }
        final String supportedFeeRefundTypes = cell(data, SUPPORTED_FEE_REFUND_TYPES);
        if (supportedFeeRefundTypes != null) {
            request.supportedFeeRefundTypes(List.of(supportedFeeRefundTypes.split(",\\s*")));
        }
        return request;
    }

    private static void allocatePrincipalBeforeFee(final AdvancedPaymentData allocation) {
        allocation.getPaymentAllocationOrder().forEach(order -> {
            final String rule = order.getPaymentAllocationRule();
            if (rule.endsWith("_FEE")) {
                order.setPaymentAllocationRule(rule.replace("_FEE", "_PRINCIPAL"));
            } else if (rule.endsWith("_PRINCIPAL")) {
                order.setPaymentAllocationRule(rule.replace("_PRINCIPAL", "_FEE"));
            }
        });
    }

    private PutLoanProductsProductIdRequest updateRequest(final Map<String, String> data) {
        final PutLoanProductsProductIdRequest request = new PutLoanProductsProductIdRequest().locale(LOCALE_EN)
                .deferredIncomeLiabilityAccountId(deferredIncomeLiabilityAccountId(data));
        final String accountingRule = cell(data, ACCOUNTING_RULE);
        if (accountingRule != null) {
            request.accountingRule(AccountingRule.valueOf(accountingRule).value);
        }
        final String enableChargeAmortization = cell(data, ENABLE_CHARGE_AMORTIZATION);
        if (enableChargeAmortization != null) {
            request.enableChargeAmortization(Boolean.valueOf(enableChargeAmortization));
        }
        if (Boolean.parseBoolean(cell(data, ATTACH_CHARGE))) {
            request.currencyCode(LoanProductsRequestFactory.CURRENCY_CODE)
                    .charges(List.of(new LoanProductChargeData().id(createdChargeId())));
        }
        return request;
    }

    private PutLoanProductsProductIdRequest attachChargeOnlyRequest() {
        return new PutLoanProductsProductIdRequest().locale(LOCALE_EN).charges(List.of(new LoanProductChargeData().id(createdChargeId())));
    }

    private Long deferredIncomeLiabilityAccountId(final Map<String, String> data) {
        if (!Boolean.parseBoolean(cell(data, DEFERRED_INCOME_LIABILITY_MAPPED))) {
            return null;
        }
        final String accountType = cell(data, DEFERRED_INCOME_ACCOUNT_TYPE);
        if ("ASSET".equals(accountType)) {
            return accountTypeResolver.resolve(DefaultAccountType.DEFERRED_INCOME_ASSET);
        }
        if ("INCOME".equals(accountType)) {
            return accountTypeResolver.resolve(DefaultAccountType.FEE_INCOME);
        }
        return accountTypeResolver.resolve(DefaultAccountType.DEFERRED_CAPITALIZED_INCOME);
    }

    private Long createdProductId() {
        final Long productId = testContext().get(PRODUCT_ID);
        assertThat(productId).as("a loan product must be created first in this scenario").isNotNull();
        return productId;
    }

    private Long createdChargeId() {
        final Long chargeId = testContext().get(ChargeAmortizationStepDef.CHARGE_ID);
        assertThat(chargeId).as("a charge must be created first in this scenario").isNotNull();
        return chargeId;
    }

    private static void assertFailure(final CallFailedRuntimeException failure, final Map<String, String> data) {
        final int expectedHttpCode = Integer.parseInt(data.get("httpCode"));
        final String expectedErrorMessage = data.get("errorMessage").trim();
        assertThat(failure.getStatus()).as("HTTP status code, response: " + failure.getMessage()).isEqualTo(expectedHttpCode);
        assertThat(failure.getMessage()).as("Error message should contain: " + expectedErrorMessage).contains(expectedErrorMessage);
    }

    private static String cell(final Map<String, String> data, final String column) {
        final String value = data.get(column);
        return StringUtils.isBlank(value) ? null : value.trim();
    }
}
