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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper.errorCodesOf;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AdvancedPaymentData;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.LoanProductChargeData;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleProcessingType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class LoanProductUpdateApiTest extends FeignLoanTestBase {

    private static final String DEFAULT_TRANSACTION_TYPE = "DEFAULT";
    private static final String ADVANCED_PAYMENT_ALLOCATION_STRATEGY = "advanced-payment-allocation-strategy";
    // The read of a charge shows only charges in an organisation currency. USD is an organisation currency in all test
    // databases, thus the attached charge must use USD.
    private static final String PRODUCT_CURRENCY = "USD";
    private static final String OTHER_CURRENCY = "EUR";
    private static final double FEE_AMOUNT = 50.0;

    @Test
    public void loanProductModifyForAdvancedPaymentAllocationRuleTest() {
        // create loan product with Advanced Payment Allocation Strategy with default allocation with future installment
        // allocation as NEXT_INSTALLMENT
        String futureInstallmentAllocationRule = "NEXT_INSTALLMENT";
        AdvancedPaymentData defaultAllocation = createDefaultPaymentAllocation(futureInstallmentAllocationRule);

        Long loanProductId = createAdvancedPaymentAllocationProduct(defaultAllocation);
        Assertions.assertNotNull(loanProductId);

        // verify allocation rule
        GetLoanProductsProductIdResponse loanProduct = retrieveLoanProduct(loanProductId);
        Assertions.assertNotNull(loanProduct.getPaymentAllocation());

        Optional<AdvancedPaymentData> defaultAllocationAfterCreate = loanProduct.getPaymentAllocation().stream()
                .filter(advancedPaymentData -> DEFAULT_TRANSACTION_TYPE.equals(advancedPaymentData.getTransactionType())).findFirst();
        Assertions.assertTrue(defaultAllocationAfterCreate.isPresent());
        Assertions.assertEquals(futureInstallmentAllocationRule, defaultAllocationAfterCreate.get().getFutureInstallmentAllocationRule());

        // Change future installment allocation rule to "LAST_INSTALLMENT" and update loan product
        futureInstallmentAllocationRule = "LAST_INSTALLMENT";
        defaultAllocation = createDefaultPaymentAllocation(futureInstallmentAllocationRule);

        loanProductId = updatePaymentAllocation(loanProductId, defaultAllocation);
        Assertions.assertNotNull(loanProductId);

        loanProduct = retrieveLoanProduct(loanProductId);
        Assertions.assertNotNull(loanProduct.getPaymentAllocation());

        // verify allocation rule
        Optional<AdvancedPaymentData> defaultAllocationAfterUpdate = loanProduct.getPaymentAllocation().stream()
                .filter(advancedPaymentData -> DEFAULT_TRANSACTION_TYPE.equals(advancedPaymentData.getTransactionType())).findFirst();
        Assertions.assertTrue(defaultAllocationAfterUpdate.isPresent());
        Assertions.assertEquals(futureInstallmentAllocationRule, defaultAllocationAfterUpdate.get().getFutureInstallmentAllocationRule());

    }

    @Test
    public void loanProductWithInterestCalculationTypeDailyModifyForAdvancedPaymentAllocationRuleTest() {
        // create loan product with Advanced Payment Allocation Strategy with default allocation with future installment
        // allocation as NEXT_INSTALLMENT
        String futureInstallmentAllocationRule = "NEXT_INSTALLMENT";
        AdvancedPaymentData defaultAllocation = createDefaultPaymentAllocation(futureInstallmentAllocationRule);

        Long loanProductId = createAdvancedPaymentAllocationProductWithInterestCalculationPeriodTypeDaily(defaultAllocation);
        Assertions.assertNotNull(loanProductId);

        // verify allocation rule
        GetLoanProductsProductIdResponse loanProduct = retrieveLoanProduct(loanProductId);
        Assertions.assertNotNull(loanProduct.getPaymentAllocation());

        Optional<AdvancedPaymentData> defaultAllocationAfterCreate = loanProduct.getPaymentAllocation().stream()
                .filter(advancedPaymentData -> DEFAULT_TRANSACTION_TYPE.equals(advancedPaymentData.getTransactionType())).findFirst();
        Assertions.assertTrue(defaultAllocationAfterCreate.isPresent());
        Assertions.assertEquals(futureInstallmentAllocationRule, defaultAllocationAfterCreate.get().getFutureInstallmentAllocationRule());

        // Change future installment allocation rule to "LAST_INSTALLMENT" and update loan product
        futureInstallmentAllocationRule = "LAST_INSTALLMENT";
        defaultAllocation = createDefaultPaymentAllocation(futureInstallmentAllocationRule);

        loanProductId = updatePaymentAllocation(loanProductId, defaultAllocation);
        Assertions.assertNotNull(loanProductId);

        loanProduct = retrieveLoanProduct(loanProductId);
        Assertions.assertNotNull(loanProduct.getPaymentAllocation());

        // verify allocation rule
        Optional<AdvancedPaymentData> defaultAllocationAfterUpdate = loanProduct.getPaymentAllocation().stream()
                .filter(advancedPaymentData -> DEFAULT_TRANSACTION_TYPE.equals(advancedPaymentData.getTransactionType())).findFirst();
        Assertions.assertTrue(defaultAllocationAfterUpdate.isPresent());
        Assertions.assertEquals(futureInstallmentAllocationRule, defaultAllocationAfterUpdate.get().getFutureInstallmentAllocationRule());

    }

    @Test
    public void loanProductUpdateAttachesChargeWithoutCurrencyCodeTest() {
        final Long productId = createLoanProduct(fourInstallmentsProgressiveWithAdvancedAllocation().currencyCode(PRODUCT_CURRENCY));
        final Long chargeId = chargesHelper.createCharge(ChargeRequestBuilders.loanDisbursementFee(FEE_AMOUNT, PRODUCT_CURRENCY))
                .getResourceId();

        // the request does not send currencyCode: the check must use the currency of the product
        updateLoanProduct(productId, new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE)
                .charges(List.of(new LoanProductChargeData().id(chargeId))));

        final GetLoanProductsProductIdResponse loanProduct = retrieveLoanProduct(productId);
        Assertions.assertEquals(PRODUCT_CURRENCY, loanProduct.getCurrency().getCode());
        Assertions.assertNotNull(loanProduct.getCharges());
        Assertions.assertTrue(loanProduct.getCharges().stream().anyMatch(charge -> chargeId.equals(charge.getId())));
    }

    @Test
    public void loanProductUpdateWithoutCurrencyCodeRejectsChargeInOtherCurrencyTest() {
        final Long productId = createLoanProduct(fourInstallmentsProgressiveWithAdvancedAllocation().currencyCode(PRODUCT_CURRENCY));
        final Long chargeId = chargesHelper.createCharge(ChargeRequestBuilders.loanDisbursementFee(FEE_AMOUNT, OTHER_CURRENCY))
                .getResourceId();

        final CallFailedRuntimeException failure = loanHelper.updateLoanProductExpectingError(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE)
                        .charges(List.of(new LoanProductChargeData().id(chargeId))));

        Assertions.assertEquals(403, failure.getStatus(), () -> "unexpected response " + failure.getResponseBody());
        Assertions.assertEquals(List.of("error.msg.charge.attach.to.loan.product.invalid.currency"), errorCodesOf(failure));
        final GetLoanProductsProductIdResponse loanProduct = retrieveLoanProduct(productId);
        Assertions.assertTrue(
                loanProduct.getCharges() == null || loanProduct.getCharges().stream().noneMatch(charge -> chargeId.equals(charge.getId())));
    }

    @Test
    public void loanProductCurrencyChangeRejectsAttachedChargeInOldCurrencyTest() {
        final Long productId = createLoanProduct(fourInstallmentsProgressiveWithAdvancedAllocation().currencyCode(PRODUCT_CURRENCY));
        final Long chargeId = chargesHelper.createCharge(ChargeRequestBuilders.loanDisbursementFee(FEE_AMOUNT, PRODUCT_CURRENCY))
                .getResourceId();
        updateLoanProduct(productId, new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE)
                .charges(List.of(new LoanProductChargeData().id(chargeId))));

        // the request changes only the currency: the attached charge still has the old currency
        final CallFailedRuntimeException failure = loanHelper.updateLoanProductExpectingError(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE).currencyCode(OTHER_CURRENCY));

        Assertions.assertEquals(403, failure.getStatus(), () -> "unexpected response " + failure.getResponseBody());
        Assertions.assertEquals(List.of("error.msg.charge.attach.to.loan.product.invalid.currency"), errorCodesOf(failure));
        final GetLoanProductsProductIdResponse loanProduct = retrieveLoanProduct(productId);
        Assertions.assertEquals(PRODUCT_CURRENCY, loanProduct.getCurrency().getCode());
        Assertions.assertNotNull(loanProduct.getCharges());
        Assertions.assertTrue(loanProduct.getCharges().stream().anyMatch(charge -> chargeId.equals(charge.getId())));
    }

    @Test
    public void loanProductCurrencyChangeReplacesChargesWithChargesInNewCurrencyTest() {
        final Long productId = createLoanProduct(fourInstallmentsProgressiveWithAdvancedAllocation().currencyCode(PRODUCT_CURRENCY));
        final Long oldChargeId = chargesHelper.createCharge(ChargeRequestBuilders.loanDisbursementFee(FEE_AMOUNT, PRODUCT_CURRENCY))
                .getResourceId();
        final Long newChargeId = chargesHelper.createCharge(ChargeRequestBuilders.loanDisbursementFee(FEE_AMOUNT, OTHER_CURRENCY))
                .getResourceId();
        updateLoanProduct(productId, new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE)
                .charges(List.of(new LoanProductChargeData().id(oldChargeId))));

        // the request changes the currency and replaces the charges with charges in the new currency
        updateLoanProduct(productId, new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE).currencyCode(OTHER_CURRENCY)
                .charges(List.of(new LoanProductChargeData().id(newChargeId))));

        final GetLoanProductsProductIdResponse loanProduct = retrieveLoanProduct(productId);
        Assertions.assertEquals(OTHER_CURRENCY, loanProduct.getCurrency().getCode());
        Assertions.assertTrue(loanProduct.getCharges() == null
                || loanProduct.getCharges().stream().noneMatch(charge -> oldChargeId.equals(charge.getId())));
    }

    private Long updatePaymentAllocation(Long loanProductId, AdvancedPaymentData... advancedPaymentData) {
        final PutLoanProductsProductIdRequest requestModifyLoan = new PutLoanProductsProductIdRequest()
                .transactionProcessingStrategyCode(ADVANCED_PAYMENT_ALLOCATION_STRATEGY)
                .paymentAllocation(Arrays.stream(advancedPaymentData).toList()).locale("en");
        return updateLoanProduct(loanProductId, requestModifyLoan).getResourceId();
    }

    private Long createAdvancedPaymentAllocationProduct(AdvancedPaymentData... advancedPaymentData) {
        return createLoanProduct(new LoanProductTestBuilder().withPrincipal("15,000.00").withNumberOfRepayments("4")
                .withRepaymentAfterEvery("1").withRepaymentTypeAsMonth().withinterestRatePerPeriod("1")
                .withInterestRateFrequencyTypeAsMonths().withAmortizationTypeAsEqualInstallments().withInterestTypeAsDecliningBalance()
                .addAdvancedPaymentAllocation(advancedPaymentData).withLoanScheduleType(LoanScheduleType.PROGRESSIVE)
                .withLoanScheduleProcessingType(LoanScheduleProcessingType.HORIZONTAL).buildRequest());
    }

    private Long createAdvancedPaymentAllocationProductWithInterestCalculationPeriodTypeDaily(AdvancedPaymentData... advancedPaymentData) {
        return createLoanProduct(new LoanProductTestBuilder().withPrincipal("15,000.00").withNumberOfRepayments("4")
                .withRepaymentAfterEvery("1").withRepaymentTypeAsMonth().withinterestRatePerPeriod("1")
                .withInterestRateFrequencyTypeAsMonths().withAmortizationTypeAsEqualInstallments().withInterestTypeAsDecliningBalance()
                .withInterestCalculationPeriodTypeAsDays().withAllowPartialPeriodInterestCalculation(false)
                .addAdvancedPaymentAllocation(advancedPaymentData).withLoanScheduleType(LoanScheduleType.PROGRESSIVE)
                .withLoanScheduleProcessingType(LoanScheduleProcessingType.HORIZONTAL).buildRequest());
    }
}
