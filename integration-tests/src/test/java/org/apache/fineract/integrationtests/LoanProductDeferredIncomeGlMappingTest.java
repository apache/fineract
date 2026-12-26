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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;

/**
 * Deferred income product mapping accepts an Asset or a Liability GL account and still rejects other GL types.
 */
public class LoanProductDeferredIncomeGlMappingTest extends FeignLoanTestBase {

    private static final int DOMAIN_RULE_VIOLATION = 403;
    private static final String INVALID_ACCOUNT_TYPE = "error.msg.deferredIncomeLiabilityAccountId.invalid.account.type";

    @Test
    public void capitalizedIncomeProductAcceptsAssetDeferredIncomeMapping() {
        assertMappedAccount(createLoanProduct(capitalizedIncomeProduct().deferredIncomeLiabilityAccountId(assetAccountId())),
                assetAccountId());
    }

    @Test
    public void buyDownFeeProductAcceptsAssetDeferredIncomeMapping() {
        assertMappedAccount(createLoanProduct(buyDownFeeProduct().deferredIncomeLiabilityAccountId(assetAccountId())), assetAccountId());
    }

    @Test
    public void chargeAmortizationProductAcceptsAssetDeferredIncomeMapping() {
        assertMappedAccount(createLoanProduct(chargeAmortizationProduct().deferredIncomeLiabilityAccountId(assetAccountId())),
                assetAccountId());
    }

    @Test
    public void capitalizedIncomeProductStillAcceptsLiabilityDeferredIncomeMapping() {
        assertMappedAccount(createLoanProduct(capitalizedIncomeProduct()), liabilityAccountId());
    }

    @Test
    public void incomeGlAccountIsRejectedForDeferredIncomeMapping() {
        assertRejected(loanHelper.createLoanProductExpectingError(
                capitalizedIncomeProduct().deferredIncomeLiabilityAccountId(getIncomeAccountId("feeIncome"))));
    }

    @Test
    public void expenseGlAccountIsRejectedForDeferredIncomeMapping() {
        assertRejected(loanHelper.createLoanProductExpectingError(
                chargeAmortizationProduct().deferredIncomeLiabilityAccountId(getExpenseAccountId("writtenOff"))));
    }

    @Test
    public void updateFromLiabilityToAssetDeferredIncomeMappingSucceeds() {
        final Long productId = createLoanProduct(capitalizedIncomeProduct());

        updateLoanProduct(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE).deferredIncomeLiabilityAccountId(assetAccountId()));

        assertMappedAccount(productId, assetAccountId());
    }

    @Test
    public void updateThatDoesNotChangeDeferredIncomeMappingKeepsTheLiabilityAccount() {
        final Long productId = createLoanProduct(capitalizedIncomeProduct());

        updateLoanProduct(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE).description("deferred income mapping unchanged"));
        updateLoanProduct(productId,
                new PutLoanProductsProductIdRequest().locale(LoanTestData.LOCALE).deferredIncomeLiabilityAccountId(liabilityAccountId()));

        assertMappedAccount(productId, liabilityAccountId());
    }

    @Test
    public void updateToIncomeGlAccountIsRejectedForDeferredIncomeMapping() {
        final Long productId = createLoanProduct(buyDownFeeProduct().deferredIncomeLiabilityAccountId(liabilityAccountId()));

        assertRejected(loanHelper.updateLoanProductExpectingError(productId, new PutLoanProductsProductIdRequest()
                .locale(LoanTestData.LOCALE).deferredIncomeLiabilityAccountId(getIncomeAccountId("feeIncome"))));
        assertMappedAccount(productId, liabilityAccountId());
    }

    private PostLoanProductsRequest capitalizedIncomeProduct() {
        return create4IProgressiveWithCapitalizedIncome();
    }

    private PostLoanProductsRequest buyDownFeeProduct() {
        return create4IProgressive().enableBuyDownFee(true)
                .buyDownFeeCalculationType(PostLoanProductsRequest.BuyDownFeeCalculationTypeEnum.FLAT)
                .buyDownFeeStrategy(PostLoanProductsRequest.BuyDownFeeStrategyEnum.EQUAL_AMORTIZATION)
                .buyDownFeeIncomeType(PostLoanProductsRequest.BuyDownFeeIncomeTypeEnum.FEE).merchantBuyDownFee(true)
                .buyDownExpenseAccountId(getAccounts().getBuyDownExpenseAccount().getAccountID().longValue())
                .incomeFromBuyDownAccountId(getIncomeAccountId("feeIncome")).deferredIncomeLiabilityAccountId(liabilityAccountId());
    }

    private PostLoanProductsRequest chargeAmortizationProduct() {
        return fourInstallmentsProgressiveWithAdvancedAllocation().enableChargeAmortization(true)
                .deferredIncomeLiabilityAccountId(liabilityAccountId());
    }

    private void assertMappedAccount(final Long productId, final Long expectedAccountId) {
        final GetLoanProductsProductIdResponse product = retrieveLoanProduct(productId);
        assertNotNull(product.getAccountingMappings());
        assertNotNull(product.getAccountingMappings().getDeferredIncomeLiabilityAccount());
        assertEquals(expectedAccountId, product.getAccountingMappings().getDeferredIncomeLiabilityAccount().getId());
    }

    private Long liabilityAccountId() {
        return getLiabilityAccountId("deferredIncomeLiability");
    }

    private Long assetAccountId() {
        return getAssetAccountId("feeReceivable");
    }

    private static void assertRejected(final CallFailedRuntimeException failure) {
        assertEquals(DOMAIN_RULE_VIOLATION, failure.getStatus(), () -> "unexpected response " + failure.getResponseBody());
        final List<String> codes = errorCodesOf(failure);
        assertFalse(codes.isEmpty(), () -> "no error code in " + failure.getResponseBody());
        assertEquals(List.of(INVALID_ACCOUNT_TYPE), codes);
    }
}
